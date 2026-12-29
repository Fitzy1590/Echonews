package com.fitzy.echonews.engine.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.fitzy.echonews.engine.audio.dsp.Wav
import com.fitzy.echonews.components.reader.ArticleLoader
import com.fitzy.echonews.components.reader.Loaded
import com.fitzy.echonews.engine.news.Extraction
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.summary.isSummary
import com.fitzy.echonews.engine.summary.spokenSummary
import com.fitzy.echonews.engine.queue.EntryState
import com.fitzy.echonews.engine.queue.QueueEntry
import com.fitzy.echonews.engine.queue.StoryQueue
import com.fitzy.echonews.engine.text.ArticleSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerEvent(val message: String, val openWeb: FeedItem? = null)
/** Drives the Undo Jump pill; [serial] makes every jump a new offer. */
data class UndoOffer(val jump: Jump, val serial: Int)

/**
 * Owns the ExoPlayer and the story queue. All calls must be made on the main thread
 * (scope = Dispatchers.Main.immediate). One ExoPlayer playlist holds the chunk files of every READY story,
 * in queue order; stories after the current one are pre-synthesized in the background (LOOKAHEAD).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaylistController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val tts: TTSEngine,
    private val loader: ArticleLoader,
    private val store: QueueStore,
    private val prefs: android.content.SharedPreferences,
    private val serviceClass: Class<*>,
    private val onError: (String) -> Unit = {},
) {
    // Float output switches off Media3's own speed processing, so speed goes through AudioTrack (ARCHITECTURE §5).
    val player: ExoPlayer = ExoPlayer.Builder(context, DefaultRenderersFactory(context)
        .setEnableAudioFloatOutput(true).setEnableAudioTrackPlaybackParams(true))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    private val queue = StoryQueue(store.load().map {
        if (it.state == EntryState.PREPARING || it.state == EntryState.READY || it.state == EntryState.NEEDS_WEB) it.copy(state = EntryState.QUEUED) else it
    })
    private val chunkCounts = HashMap<String, Int>()
    private val chunkMs = HashMap<String, List<Long>>()
    private val chunkTotals = HashMap<String, Int>()
    private var streaming: String? = null // story whose later chunks are still being synthesized
    private var starved = false // playback caught up with synthesis
    private val history = JumpHistory()
    private var jumpSerial = 0
    private var resume: Jump? = prefs.getString("resume_id", null)?.let { Jump(it, prefs.getLong("resume_ms", 0)) }
    private var savedMs = -1L
    private val _undo = MutableStateFlow<UndoOffer?>(null)
    val undo: StateFlow<UndoOffer?> = _undo
    private var pendingPlayId: String? = null
    private var awaitingNext = false
    private var kicking = false
    private var sleepJob: Job? = null
    private var sleepAtEnd = false

    private val _entries = MutableStateFlow(queue.entries)
    val entries: StateFlow<List<QueueEntry>> = _entries
    private val _nowPlaying = MutableStateFlow<String?>(null)
    val nowPlayingId: StateFlow<String?> = _nowPlaying
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress
    private val _part = MutableStateFlow("")
    val partLabel: StateFlow<String> = _part
    private val _speed = MutableStateFlow(prefs.getFloat("speed", 1f).coerceIn(MIN_SPEED, MAX_SPEED))
    val speed: StateFlow<Float> = _speed
    private val _sleep = MutableStateFlow<String?>(null)
    val sleepLabel: StateFlow<String?> = _sleep
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PlayerEvent> = _events

    init {
        tts.trimOrphans(queue.entries.map { it.id }.toSet())
        player.setPlaybackSpeed(_speed.value)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val prev = _nowPlaying.value
                val now = mediaItem?.mediaId?.substringBefore('#')
                if (now == prev) return
                if (prev != null && prev != streaming && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && queue.get(prev)?.state == EntryState.READY) setState(prev, EntryState.PLAYED)
                _nowPlaying.value = now
                updatePauseAtEnd()
                kick()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (streaming != null && streaming == _nowPlaying.value) { starved = true; return }
                    _nowPlaying.value?.let { if (queue.get(it)?.state == EntryState.READY) setState(it, EntryState.PLAYED) }
                    awaitingNext = queue.entries.any { it.state == EntryState.QUEUED || it.state == EntryState.PREPARING }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { _isPlaying.value = isPlaying }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && sleepAtEnd) clearSleep()
            }
            override fun onPlayerError(error: PlaybackException) {
                onError("Player error ${error.errorCodeName}: ${error.message}")
                // Re-preparing a bad last part would fail again forever, so only continue when there is a next one.
                val more = player.hasNextMediaItem()
                _events.tryEmit(PlayerEvent(if (more) "Playback error; skipping to the next part" else "Playback error"))
                if (more) { player.seekToNextMediaItem(); player.prepare() }
            }
        })
        scope.launch { while (true) { delay(500); tick() } }
        if (resume?.let { queue.get(it.storyId)?.state } == EntryState.QUEUED) kick() else resume = null
    }

    // ---- queue API ----
    fun enqueue(item: FeedItem): QueueEntry = queue.add(item).also { publish(); kick() }

    /** 1-click Play Story: queue the story (if needed) and start it as soon as its audio is ready. */
    fun playNow(item: FeedItem) {
        var e = enqueue(item)
        if (e.state == EntryState.NEEDS_WEB) { retry(e.id); e = queue.get(e.id) ?: return } // tapping Play tries again
        pendingPlayId = e.id
        if (e.state == EntryState.READY || e.state == EntryState.PLAYED && firstIndexOf(e.id) >= 0) startEntry(e.id) else kick()
    }

    fun togglePlayPause() {
        when {
            player.isPlaying -> player.pause()
            player.mediaItemCount > 0 -> { ensureService(); if (player.playbackState == Player.STATE_IDLE) player.prepare(); player.play() }
            else -> queue.entries.firstOrNull { it.state == EntryState.QUEUED || it.state == EntryState.READY }?.let { pendingPlayId = it.id; kick() }
        }
    }

    fun remove(id: String) {
        dropAudio(id); if (resume?.storyId == id) resume = null
        queue.remove(id); tts.purge(id); if (pendingPlayId == id) pendingPlayId = null
        publish()
    }
    fun clear() { player.clearMediaItems(); chunkCounts.clear(); chunkMs.clear(); chunkTotals.clear(); history.clear(); _undo.value = null; resume = null; queue.clear(); tts.purgeAll(); pendingPlayId = null; _nowPlaying.value = null; publish() }
    fun move(id: String, to: Int) {
        val from = firstIndexOf(id); val n = chunkCounts[id] ?: 0
        if (!queue.move(id, to)) return
        if (from >= 0 && n > 0) player.moveMediaItems(from, from + n, queue.entries.takeWhile { it.id != id }.sumOf { chunkCounts[it.id] ?: 0 })
        updatePauseAtEnd(); publish(); kick()
    }
    fun retry(id: String) { queue.setState(id, EntryState.QUEUED); publish(); kick() }

    fun hasNextStory(): Boolean = storyNeighbor(+1) != null
    fun nextStory() { storyNeighbor(+1)?.let { startEntry(it, play = player.playWhenReady) } }
    fun previousStory() {
        val cur = _nowPlaying.value
        val i = cur?.let { firstIndexOf(it) } ?: -1
        if (cur != null && (player.currentMediaItemIndex > i || player.currentPosition > 3000)) { remember(); player.seekTo(i, 0); return }
        storyNeighbor(-1)?.let { startEntry(it, play = player.playWhenReady) }
    }

    // ---- timeline / undo ----
    /** Jumps within the current story; [fraction] is of the whole story, not of one chunk. */
    fun seekFraction(fraction: Float) {
        val id = _nowPlaying.value ?: return
        val line = StoryTimeline(chunkMs[id] ?: return)
        remember(); seekStory(id, (fraction * line.totalMs).toLong())
    }
    fun undoJump() {
        val j = history.pop { firstIndexOf(it) >= 0 } ?: return
        seekStory(j.storyId, j.positionMs)
        _undo.value = history.peek { firstIndexOf(it) >= 0 }?.let { UndoOffer(it, ++jumpSerial) }
    }
    private fun seekStory(id: String, ms: Long) {
        val (chunk, offset) = StoryTimeline(chunkMs[id] ?: return).locate(ms)
        val first = firstIndexOf(id); if (first < 0) return
        player.seekTo(first + chunk, offset); if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }
    private fun positionMs(id: String): Long? = chunkMs[id]?.let {
        val part = player.currentMediaItem?.takeIf { m -> m.mediaId.substringBefore('#') == id }?.mediaId?.substringAfter('#')?.toIntOrNull() ?: return null
        StoryTimeline(it).positionOf(part, player.currentPosition)
    }
    private fun remember() {
        val id = _nowPlaying.value ?: return
        val jump = Jump(id, positionMs(id) ?: return)
        if (jump.positionMs == 0L && !player.playWhenReady) return // nothing was being heard
        history.push(jump); _undo.value = UndoOffer(jump, ++jumpSerial)
    }

    // ---- speed / sleep ----
    fun setSpeed(v: Float) {
        val s = v.coerceIn(MIN_SPEED, MAX_SPEED); _speed.value = s; player.setPlaybackSpeed(s); prefs.edit().putFloat("speed", s).apply()
    }
    fun startSleepTimer(minutes: Int) {
        clearSleep(); _sleep.value = "${minutes}m"
        sleepJob = scope.launch { delay(minutes * 60_000L); player.pause(); _sleep.value = null }
    }
    fun sleepAtEndOfStory() { clearSleep(); sleepAtEnd = true; _sleep.value = "end of story"; updatePauseAtEnd() }
    fun clearSleep() { sleepJob?.cancel(); sleepJob = null; sleepAtEnd = false; _sleep.value = null; player.pauseAtEndOfMediaItems = false }

    // ---- internals ----
    private fun setState(id: String, s: EntryState, detail: String? = null) { queue.setState(id, s, detail); publish() }
    private fun publish() { _entries.value = queue.entries; store.save(queue.entries) }
    // Not startForegroundService: Android kills the app if nothing is playing within seconds. Media3 promotes the service itself.
    private fun ensureService() { runCatching { context.startService(Intent(context, serviceClass)) } }

    private fun firstIndexOf(entryId: String): Int {
        for (i in 0 until player.mediaItemCount) if (player.getMediaItemAt(i).mediaId == "$entryId#0") return i
        return -1
    }
    private fun storyNeighbor(dir: Int): String? {
        val list = queue.entries; var i = list.indexOfFirst { it.id == _nowPlaying.value } + dir
        while (i in list.indices) { if (chunkCounts.containsKey(list[i].id)) return list[i].id; i += dir }
        return null
    }
    private fun updatePauseAtEnd() {
        val id = _nowPlaying.value ?: return
        val last = player.currentMediaItem?.mediaId == "$id#${(chunkTotals[id] ?: chunkCounts[id] ?: 1) - 1}"
        player.pauseAtEndOfMediaItems = sleepAtEnd && last
    }
    private fun startEntry(id: String, play: Boolean = true, jump: Boolean = true) {
        val idx = firstIndexOf(id); if (idx < 0) return
        resume = null
        if (jump && _nowPlaying.value != id) remember()
        player.seekTo(idx, 0); if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (play) { ensureService(); player.play() }
        pendingPlayId = null; awaitingNext = false
    }
    private fun tick() {
        val id = _nowPlaying.value; val n = id?.let { chunkCounts[it] } ?: 0
        if (id == null || n == 0) { _progress.value = 0f; _part.value = ""; return }
        val part = player.currentMediaItem?.mediaId?.substringAfter('#')?.toIntOrNull() ?: 0
        _part.value = "${part + 1}/${chunkTotals[id] ?: n}"
        val pos = positionMs(id) ?: return
        val total = chunkMs[id]?.sum()?.takeIf { it > 0 } ?: return
        _progress.value = (pos.toFloat() / total).coerceIn(0f, 1f)
        if (resume == null && (kotlin.math.abs(pos - savedMs) >= 5000 || !player.isPlaying && pos != savedMs)) {
            savedMs = pos; prefs.edit().putString("resume_id", id).putLong("resume_ms", pos).apply()
        }
    }

    private fun kick() {
        if (kicking) return
        kicking = true
        scope.launch {
            try {
                while (true) {
                    val pending = (pendingPlayId ?: resume?.storyId)?.let { queue.get(it) }?.takeIf { it.state == EntryState.QUEUED }
                    val base = queue.indexOf(_nowPlaying.value ?: "").let { if (it >= 0) it else queue.firstUnplayedIndex() }
                    val next = pending ?: queue.nextToPrepare(base, LOOKAHEAD) ?: break
                    prepare(next)
                }
            } finally { kicking = false }
        }
    }

    private suspend fun prepare(e: QueueEntry) {
        setState(e.id, EntryState.PREPARING)
        try {
            val source = if (e.item.isSummary) // the text is already here; nothing to download
                Loaded.Article(e.item.link, Extraction.Ok(e.item.title, null, "", spokenSummary(e.item.title, e.item.summary)))
            else loader.load(e.item)
            when (val l = source) {
                is Loaded.FullWeb -> { setState(e.id, EntryState.NEEDS_WEB, l.reason); announceSkip(e, l.reason); return }
                is Loaded.Article -> {
                    val a = l.article
                    val speech = ArticleSanitizer.normalizeSpeech(if (e.item.isSummary) a.text else a.title.trimEnd('.') + ".\n" + a.text)
                    var back = resume?.takeIf { it.storyId == e.id } // position saved before the app closed
                    // Play from the first chunk, unless a later story is already in the playlist or a saved position is due.
                    val early = back == null && queue.entries.dropWhile { it.id != e.id }.drop(1).none { it.id in chunkCounts }
                    val durations = mutableListOf<Long>()
                    fun offer() {
                        setState(e.id, EntryState.READY)
                        if (pendingPlayId == e.id) startEntry(e.id)
                        else if (awaitingNext && player.playbackState == Player.STATE_ENDED) startEntry(e.id, jump = false)
                    }
                    streaming = e.id; starved = false
                    tts.synthesizeStory(e.id, speech) { i, total, f ->
                        val ms = withContext(Dispatchers.IO) { runCatching { Wav.durationMs(f) }.getOrDefault(0L) }
                        if (queue.indexOf(e.id) < 0) throw Removed()
                        val item = MediaItem.Builder().setMediaId("${e.id}#$i").setUri(Uri.fromFile(f))
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(a.title).setArtist(e.item.sourceName).build()).build()
                        val at = queue.entries.takeWhile { it.id != e.id }.sumOf { chunkCounts[it.id] ?: 0 } + i
                        durations.add(ms); chunkCounts[e.id] = i + 1; chunkMs[e.id] = durations.toList(); chunkTotals[e.id] = total
                        player.addMediaItem(at, item)
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        if (early && i == 0) offer()
                        else if (starved) { starved = false; player.seekTo(at, 0) }
                        updatePauseAtEnd()
                    }
                    streaming = null
                    if (!early) offer()
                    back?.let { seekStory(e.id, it.positionMs); resume = null }
                    trimCache()
                }
            }
        } catch (_: Removed) { tts.purge(e.id)
        } catch (c: CancellationException) { throw c
        } catch (t: Throwable) {
            dropAudio(e.id) // chunks queued before the failure
            setState(e.id, EntryState.FAILED, t.message ?: "Failed")
            onError("Prepare failed for ${e.item.link}: $t")
            if (resume?.storyId == e.id) resume = null
            _events.tryEmit(PlayerEvent("Could not prepare \"${e.item.title.take(40)}\": ${t.message}"))
            if (pendingPlayId == e.id) pendingPlayId = null
        } finally { streaming = null; starved = false }
    }

    private class Removed : Exception()
    private fun dropAudio(id: String) {
        val from = firstIndexOf(id); val n = chunkCounts.remove(id) ?: 0
        if (from >= 0 && n > 0) player.removeMediaItems(from, from + n)
        chunkMs.remove(id); chunkTotals.remove(id)
    }

    /** Over the cap, drop the audio of played stories, oldest first; never the current one. */
    private fun trimCache() {
        val played = queue.entries.filter { it.state == EntryState.PLAYED && it.id != _nowPlaying.value }.map { it.id }
        for (id in tts.overCap(played)) {
            dropAudio(id); tts.purge(id)
        }
    }

    private fun announceSkip(e: QueueEntry, reason: String) {
        if (resume?.storyId == e.id) resume = null
        val user = pendingPlayId == e.id
        if (user) pendingPlayId = null
        _events.tryEmit(PlayerEvent(if (user) "Opening in Full Web: $reason" else "Skipped \"${e.item.title.take(40)}\": $reason", if (user) e.item else null))
    }

    companion object { const val LOOKAHEAD = 1; const val MIN_SPEED = 1.0f; const val MAX_SPEED = 2.5f }
}

package engine.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import components.reader.ArticleLoader
import components.reader.Loaded
import engine.diag.Diag
import engine.news.FeedItem
import engine.queue.EntryState
import engine.queue.QueueEntry
import engine.queue.StoryQueue
import engine.text.ArticleSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PlayerEvent(val message: String, val openWeb: FeedItem? = null)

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
) {
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    private val queue = StoryQueue(store.load().map {
        if (it.state == EntryState.PREPARING || it.state == EntryState.READY) it.copy(state = EntryState.QUEUED) else it
    })
    private val chunkCounts = HashMap<String, Int>()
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
                if (prev != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && queue.get(prev)?.state == EntryState.READY) setState(prev, EntryState.PLAYED)
                _nowPlaying.value = now
                updatePauseAtEnd()
                kick()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    _nowPlaying.value?.let { if (queue.get(it)?.state == EntryState.READY) setState(it, EntryState.PLAYED) }
                    awaitingNext = queue.entries.any { it.state == EntryState.QUEUED || it.state == EntryState.PREPARING }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { _isPlaying.value = isPlaying }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && sleepAtEnd) clearSleep()
            }
            override fun onPlayerError(error: PlaybackException) {
                _events.tryEmit(PlayerEvent("Playback error; skipping to the next part"))
                player.prepare(); if (player.hasNextMediaItem()) player.seekToNextMediaItem()
            }
        })
        scope.launch { while (true) { delay(500); tick() } }
    }

    // ---- queue API ----
    fun enqueue(item: FeedItem): QueueEntry = queue.add(item).also { publish(); kick() }

    /** 1-click Play Story: queue the story (if needed) and start it as soon as its audio is ready. */
    fun playNow(item: FeedItem) {
        if (queue.entries.firstOrNull { it.item.guid == item.guid }?.state == EntryState.NEEDS_WEB) queue.get(queue.add(item).id)?.let { queue.setState(it.id, EntryState.QUEUED) }
        val e = enqueue(item)
        ensureService()
        pendingPlayId = e.id
        if (e.state == EntryState.READY || e.state == EntryState.PLAYED && firstIndexOf(e.id) >= 0) startEntry(e.id) else kick()
    }

    fun togglePlayPause() {
        ensureService()
        when {
            player.isPlaying -> player.pause()
            player.mediaItemCount > 0 -> { if (player.playbackState == Player.STATE_IDLE) player.prepare(); player.play() }
            else -> queue.entries.firstOrNull { it.state == EntryState.QUEUED || it.state == EntryState.READY }?.let { pendingPlayId = it.id; kick() }
        }
    }

    fun remove(id: String) {
        val from = firstIndexOf(id); val n = chunkCounts.remove(id) ?: 0
        if (from >= 0 && n > 0) player.removeMediaItems(from, from + n)
        queue.remove(id); tts.purge(id); if (pendingPlayId == id) pendingPlayId = null
        publish()
    }
    fun clear() { player.clearMediaItems(); chunkCounts.clear(); queue.clear(); tts.purgeAll(); pendingPlayId = null; _nowPlaying.value = null; publish() }
    fun retry(id: String) { queue.setState(id, EntryState.QUEUED); publish(); kick() }

    fun hasNextStory(): Boolean = storyNeighbor(+1) != null
    fun nextStory() { storyNeighbor(+1)?.let { startEntry(it, play = player.playWhenReady) } }
    fun previousStory() {
        val cur = _nowPlaying.value
        val i = cur?.let { firstIndexOf(it) } ?: -1
        if (cur != null && (player.currentMediaItemIndex > i || player.currentPosition > 3000)) { player.seekTo(i, 0); return }
        storyNeighbor(-1)?.let { startEntry(it, play = player.playWhenReady) }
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
    private fun ensureService() { ContextCompat.startForegroundService(context, Intent(context, serviceClass)) }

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
        val last = player.currentMediaItem?.mediaId == "$id#${(chunkCounts[id] ?: 1) - 1}"
        player.pauseAtEndOfMediaItems = sleepAtEnd && last
    }
    private fun startEntry(id: String, play: Boolean = true) {
        val idx = firstIndexOf(id); if (idx < 0) return
        player.seekTo(idx, 0); if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (play) { ensureService(); player.play() }
        pendingPlayId = null; awaitingNext = false
    }
    private fun tick() {
        val id = _nowPlaying.value; val n = id?.let { chunkCounts[it] } ?: 0
        if (id == null || n == 0) { _progress.value = 0f; _part.value = ""; return }
        val part = player.currentMediaItem?.mediaId?.substringAfter('#')?.toIntOrNull() ?: 0
        val dur = player.duration.takeIf { it > 0 } ?: 1L
        _progress.value = ((part + player.currentPosition.toFloat() / dur) / n).coerceIn(0f, 1f)
        _part.value = "${part + 1}/$n"
    }

    private fun kick() {
        if (kicking) return
        kicking = true
        scope.launch {
            try {
                while (true) {
                    val pending = pendingPlayId?.let { queue.get(it) }?.takeIf { it.state == EntryState.QUEUED }
                    val base = queue.indexOf(_nowPlaying.value ?: "").let { if (it >= 0) it else queue.firstUnplayedIndex() }
                    val next = pending ?: queue.nextToPrepare(base, LOOKAHEAD) ?: break
                    prepare(next)
                }
            } finally { kicking = false }
        }
    }

    private suspend fun prepare(e: QueueEntry) {
        setState(e.id, EntryState.PREPARING)
        val t0 = System.currentTimeMillis()
        Diag.log("prep", "start ${e.item.title.take(50)} pending=${pendingPlayId == e.id}")
        try {
            when (val l = loader.load(e.item)) {
                is Loaded.FullWeb -> { setState(e.id, EntryState.NEEDS_WEB, l.reason); announceSkip(e, l.reason); return }
                is Loaded.Article -> {
                    val a = l.article
                    val speech = ArticleSanitizer.normalizeSpeech(a.title.trimEnd('.') + ".\n" + a.text)
                    val files = tts.synthesizeStory(e.id, speech)
                    Diag.log("prep", "synthesized ${files.size} chunk(s), ${speech.length} chars, total ${System.currentTimeMillis() - t0} ms")
                    if (queue.indexOf(e.id) < 0) { tts.purge(e.id); return } // removed while preparing
                    val items = files.mapIndexed { i, f ->
                        MediaItem.Builder().setMediaId("${e.id}#$i").setUri(Uri.fromFile(f))
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(a.title).setArtist(e.item.sourceName).build()).build()
                    }
                    val at = queue.entries.takeWhile { it.id != e.id }.sumOf { chunkCounts[it.id] ?: 0 }
                    player.addMediaItems(at, items); chunkCounts[e.id] = items.size
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    setState(e.id, EntryState.READY)
                    if (pendingPlayId == e.id) startEntry(e.id)
                    else if (awaitingNext && player.playbackState == Player.STATE_ENDED) startEntry(e.id)
                }
            }
        } catch (c: CancellationException) { throw c
        } catch (t: Throwable) {
            Diag.log("prep", "FAILED ${t::class.simpleName}: ${t.message}")
            setState(e.id, EntryState.FAILED, t.message ?: "Failed")
            _events.tryEmit(PlayerEvent("Could not prepare \"${e.item.title.take(40)}\": ${t.message}"))
            if (pendingPlayId == e.id) pendingPlayId = null
        }
    }

    private fun announceSkip(e: QueueEntry, reason: String) {
        val user = pendingPlayId == e.id
        if (user) pendingPlayId = null
        _events.tryEmit(PlayerEvent(if (user) "Opening in Full Web: $reason" else "Skipped \"${e.item.title.take(40)}\": $reason", if (user) e.item else null))
    }

    companion object { const val LOOKAHEAD = 2; const val MIN_SPEED = 1.0f; const val MAX_SPEED = 2.5f }
}

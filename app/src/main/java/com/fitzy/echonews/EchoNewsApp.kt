package com.fitzy.echonews

import android.app.Application
import com.fitzy.echonews.components.reader.ArticleLoader
import com.fitzy.echonews.components.reader.WebViewResolver
import com.fitzy.echonews.engine.audio.FallbackTtsProvider
import com.fitzy.echonews.engine.diag.DiagnosticLog
import com.fitzy.echonews.engine.audio.PlaylistController
import com.fitzy.echonews.engine.audio.VoiceStudioProvider
import com.fitzy.echonews.engine.audio.QueueStore
import com.fitzy.echonews.engine.audio.SystemTtsProvider
import com.fitzy.echonews.engine.audio.TTSEngine
import com.fitzy.echonews.engine.news.FeedAggregator
import com.fitzy.echonews.engine.summary.Summarizer
import com.fitzy.echonews.engine.summary.SummaryModel
import com.fitzy.echonews.ui.Hud
import com.fitzy.echonews.ui.Palettes
import com.fitzy.echonews.update.Updater
import com.fitzy.echonews.voice.SherpaVoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class EchoNewsApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http by lazy { Http(File(cacheDir, "http")) }
    val aggregator by lazy { FeedAggregator { http.get(it) } }
    val loader by lazy { ArticleLoader({ http.get(it) }, WebViewResolver(this)::render) }
    val prefs by lazy { getSharedPreferences("echonews", MODE_PRIVATE) }
    val log = DiagnosticLog()
    val updater by lazy { Updater(this, BuildConfig.VERSION_NAME) }
    override fun onCreate() {
        super.onCreate(); Hud.palette = Palettes.byId(prefs.getString("theme", null))
        log.enabled = prefs.getBoolean("diagnostics", false)
        File(cacheDir, "tts").deleteRecursively() // audio cut with the old chunk sizes
    }
    val summarizer by lazy {
        Summarizer(scope, loader::load, { prefs.getString("claude_key", null) }, { SummaryModel.byId(prefs.getString("summary_model", null)) })
    }
    val sherpa by lazy { SherpaVoice(File(filesDir, "voice")) }
    /** VoiceStudio first when an address is saved, then the phone's own voice (F4-AC5). */
    private fun voices(): FallbackTtsProvider {
        val system = SystemTtsProvider(this)
        return FallbackTtsProvider {
            listOfNotNull(prefs.getString("voice_url", null)?.let { VoiceStudioProvider(it) },
                sherpa.takeIf { prefs.getBoolean("offline_voice", false) && it.installed }, system)
        }
    }
    val controller by lazy {
        PlaylistController(this, scope, TTSEngine(voices(), File(cacheDir, "tts2"), { prefs.getBoolean("clarity", true) }), loader,
            QueueStore(File(filesDir, "queue.json")), prefs, PlaybackService::class.java) { m -> log.add { m } }
    }
}

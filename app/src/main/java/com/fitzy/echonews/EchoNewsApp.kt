package com.fitzy.echonews

import android.app.Application
import com.fitzy.echonews.components.reader.ArticleLoader
import com.fitzy.echonews.components.reader.WebViewResolver
import com.fitzy.echonews.engine.audio.FallbackTtsProvider
import com.fitzy.echonews.engine.audio.PlaylistController
import com.fitzy.echonews.engine.audio.VoiceStudioProvider
import com.fitzy.echonews.engine.audio.QueueStore
import com.fitzy.echonews.engine.audio.SystemTtsProvider
import com.fitzy.echonews.engine.audio.TTSEngine
import com.fitzy.echonews.engine.news.FeedAggregator
import com.fitzy.echonews.ui.Hud
import com.fitzy.echonews.ui.Palettes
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
    override fun onCreate() { super.onCreate(); Hud.palette = Palettes.byId(prefs.getString("theme", null)) }
    /** VoiceStudio first when an address is saved, then the phone's own voice (F4-AC5). */
    private fun voices(): FallbackTtsProvider {
        val system = SystemTtsProvider(this)
        return FallbackTtsProvider { listOfNotNull(prefs.getString("voice_url", null)?.let { VoiceStudioProvider(it) }, system) }
    }
    val controller by lazy {
        PlaylistController(this, scope, TTSEngine(voices(), File(cacheDir, "tts"), { prefs.getBoolean("clarity", true) }), loader,
            QueueStore(File(filesDir, "queue.json")), prefs, PlaybackService::class.java)
    }
}

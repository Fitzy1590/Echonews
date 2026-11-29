package com.echonews

import android.app.Application
import components.reader.ArticleLoader
import components.reader.WebViewResolver
import engine.audio.PlaylistController
import engine.audio.QueueStore
import engine.audio.SystemTtsProvider
import engine.audio.TTSEngine
import engine.news.FeedAggregator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class EchoNewsApp : Application() {
    override fun onCreate() { super.onCreate(); engine.diag.Diag.enabled = prefs.getBoolean("diag", false) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http by lazy { Http() }
    val aggregator by lazy { FeedAggregator { http.get(it) } }
    val updater by lazy { Updater(this, http) }
    private val webResolver by lazy { WebViewResolver(this) }
    val loader by lazy { ArticleLoader({ http.get(it) }, { u -> webResolver.resolve(u) }) }
    val prefs by lazy { getSharedPreferences("echonews", MODE_PRIVATE) }
    val controller by lazy {
        PlaylistController(this, scope, TTSEngine(SystemTtsProvider(this), File(cacheDir, "tts")), loader,
            QueueStore(File(filesDir, "queue.json")), prefs, PlaybackService::class.java)
    }
}

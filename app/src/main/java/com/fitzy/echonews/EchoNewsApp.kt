package com.fitzy.echonews

import android.app.Application
import com.fitzy.echonews.components.reader.ArticleLoader
import com.fitzy.echonews.engine.audio.PlaylistController
import com.fitzy.echonews.engine.audio.QueueStore
import com.fitzy.echonews.engine.audio.SystemTtsProvider
import com.fitzy.echonews.engine.audio.TTSEngine
import com.fitzy.echonews.engine.news.FeedAggregator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class EchoNewsApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http by lazy { Http() }
    val aggregator by lazy { FeedAggregator { http.get(it) } }
    val loader by lazy { ArticleLoader { http.get(it) } }
    val prefs by lazy { getSharedPreferences("echonews", MODE_PRIVATE) }
    val controller by lazy {
        PlaylistController(this, scope, TTSEngine(SystemTtsProvider(this), File(cacheDir, "tts")), loader,
            QueueStore(File(filesDir, "queue.json")), prefs, PlaybackService::class.java)
    }
}

package com.fitzy.echonews.engine.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Android system TextToSpeech -> WAV files (the platform engine cannot stream into ExoPlayer). */
class SystemTtsProvider(private val context: Context) : TTSProvider {
    private var ready: CompletableDeferred<TextToSpeech>? = null

    private suspend fun engine(): TextToSpeech = withContext(Dispatchers.Main) {
        val d = ready ?: CompletableDeferred<TextToSpeech>().also { deferred ->
            ready = deferred
            var tts: TextToSpeech? = null
            tts = TextToSpeech(context) { status ->
                val t = tts
                if (status == TextToSpeech.SUCCESS && t != null) deferred.complete(t)
                else { ready = null; deferred.completeExceptionally(IllegalStateException("System TTS unavailable")) } // retry next time
            }
        }
        d.await()
    }

    override suspend fun synthesize(text: String, out: File) {
        val t = engine()
        withContext(Dispatchers.Main) {
            // A voice engine that never calls back would hold the whole queue in "preparing".
            withTimeoutOrNull(180_000) { suspendCancellableCoroutine<Unit> { c ->
                val id = UUID.randomUUID().toString()
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { if (utteranceId == id && c.isActive) c.resume(Unit) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { if (utteranceId == id && c.isActive) c.resumeWithException(IllegalStateException("TTS synthesis error")) }
                    override fun onError(utteranceId: String?, errorCode: Int) { if (utteranceId == id && c.isActive) c.resumeWithException(IllegalStateException("TTS synthesis error $errorCode")) }
                })
                if (t.synthesizeToFile(text, Bundle(), out, id) != TextToSpeech.SUCCESS) {
                    c.resumeWithException(IllegalStateException("TTS rejected request"))
                }
                c.invokeOnCancellation { t.stop() }
            } } ?: error("The phone's voice stopped responding")
        }
    }
}

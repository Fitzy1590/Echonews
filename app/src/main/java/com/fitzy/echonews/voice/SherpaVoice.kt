package com.fitzy.echonews.voice

import com.fitzy.echonews.engine.audio.TTSProvider
import com.fitzy.echonews.engine.voice.VoiceModel
import com.fitzy.echonews.engine.voice.voiceFiles
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Downloadable offline voice (SPEC F4-AC2): files live in [dir], synthesis runs on the phone with Sherpa-ONNX. */
class SherpaVoice(private val dir: File) : TTSProvider {
    private val ready = File(dir, "ready")
    private var tts: OfflineTts? = null
    val installed: Boolean get() = ready.exists()

    suspend fun download(progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
        fun <T> get(url: String, use: (okhttp3.Response) -> T): T =
            client.newCall(Request.Builder().url(url).header("User-Agent", "EchoNews").build()).execute().use {
                check(it.isSuccessful) { "HTTP ${it.code}" }; use(it)
            }
        val files = voiceFiles(get(VoiceModel.TREE_URL) { it.body.string() })
        check(files.any { it.path == VoiceModel.MODEL }) { "Voice listing is incomplete" }
        val total = files.sumOf { it.size }.coerceAtLeast(1)
        var done = 0L
        for (f in files) {
            ensureActive()
            val out = File(dir, f.path)
            if (!out.exists() || out.length() != f.size) { // finished files are kept, so a retry resumes
                out.parentFile!!.mkdirs()
                val part = File(out.path + ".part")
                val hash = MessageDigest.getInstance("SHA-256")
                get(VoiceModel.fileUrl(f.path)) { r ->
                    val input = r.body.byteStream()
                    part.outputStream().use { sink ->
                        val buffer = ByteArray(64 * 1024)
                        var got = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            got += n
                            check(got <= f.size) { "Voice file is larger than listed" }
                            sink.write(buffer, 0, n); hash.update(buffer, 0, n)
                            progress((done + got).toFloat() / total)
                        }
                    }
                }
                val sha = hash.digest().joinToString("") { "%02x".format(it) }
                check(part.length() == f.size && (f.sha256 == null || sha == f.sha256)) { "Voice download was damaged" }
                check(part.renameTo(out)) { "Could not save the voice" }
            }
            done += f.size
        }
        ready.createNewFile()
    }

    override suspend fun synthesize(text: String, out: File) = withContext(Dispatchers.Default) {
        check(installed) { "Voice not downloaded" }
        val engine = tts ?: OfflineTts(config = OfflineTtsConfig(model = OfflineTtsModelConfig(
            vits = OfflineTtsVitsModelConfig(model = File(dir, VoiceModel.MODEL).path, tokens = File(dir, "tokens.txt").path,
                dataDir = File(dir, "espeak-ng-data").path),
            numThreads = 2,
        ))).also { tts = it }
        val audio = engine.generate(text, 0, 1.0f)
        check(audio.samples.isNotEmpty() && audio.save(out.path)) { "Voice produced no audio" }
    }
}

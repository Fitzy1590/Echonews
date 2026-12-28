package com.fitzy.echonews.engine.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.fitzy.echonews.engine.news.readCapped
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

interface TTSProvider {
    /** Writes spoken audio for [text] to [out]. Throws on failure. One call at a time. */
    suspend fun synthesize(text: String, out: File)
}

/** Tries each engine in order (F4-AC5); [providers] is read per call so a settings change applies at once. */
class FallbackTtsProvider(private val providers: () -> List<TTSProvider>) : TTSProvider {
    override suspend fun synthesize(text: String, out: File) {
        var last: Throwable = IllegalStateException("No speech engine")
        for (p in providers()) {
            try { p.synthesize(text, out); return } catch (c: CancellationException) { throw c } catch (t: Throwable) { last = t; out.delete() }
        }
        throw last
    }
}

/** The address to use, or null when it is not allowed: https anywhere, plain http only on this device (F4-AC4). */
fun voiceStudioUrl(input: String): String? = runCatching {
    val u = URI(input.trim().trimEnd('/'))
    val local = u.host == "localhost" || u.host == "127.0.0.1"
    u.toString().takeIf { u.host != null && (u.scheme == "https" || u.scheme == "http" && local) }
}.getOrNull()

/** VoiceStudio's OpenAI-style speech endpoint (F4-AC3). Request fields are unconfirmed against a live server. */
class VoiceStudioProvider(private val baseUrl: String) : TTSProvider {
    override suspend fun synthesize(text: String, out: File) = withContext(Dispatchers.IO) {
        val base = requireNotNull(voiceStudioUrl(baseUrl)) { "VoiceStudio address must be https, or localhost" }
        val c = URI("$base/v1/audio/speech").toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.instanceFollowRedirects = false
            c.connectTimeout = 3_000; c.readTimeout = 120_000
            c.setRequestProperty("Content-Type", "application/json")
            val body = """{"model":"tts-1","voice":"alloy","response_format":"wav","input":${quote(text)}}"""
            c.outputStream.use { it.write(body.toByteArray()) }
            check(c.responseCode == 200) { "VoiceStudio HTTP ${c.responseCode}" }
            val audio = c.inputStream.use { readCapped(it, 64L * 1024 * 1024) }
            check(audio.size > 44 && String(audio, 0, 4) == "RIFF") { "VoiceStudio did not return WAV audio" }
            out.writeBytes(audio)
        } finally { c.disconnect() }
    }

    private fun quote(s: String) = buildString {
        append('"')
        for (ch in s) when {
            ch == '"' || ch == '\\' -> append('\\').append(ch)
            ch < ' ' -> append("\\u%04x".format(ch.code))
            else -> append(ch)
        }
        append('"')
    }
}

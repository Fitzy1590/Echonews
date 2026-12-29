package com.fitzy.echonews.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitzy.echonews.BuildConfig
import com.fitzy.echonews.EchoNewsApp
import com.fitzy.echonews.engine.update.Release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Header button with speed, AI summary, updates and diagnostics; also checks for a new version once a day. */
@Composable
fun AppSettings(app: EchoNewsApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Release?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var logging by remember { mutableStateOf(app.log.enabled) }
    var offline by remember { mutableStateOf(app.prefs.getBoolean("offline_voice", false)) }
    var installed by remember { mutableStateOf(app.sherpa.installed) }
    fun useOffline(on: Boolean) { offline = on; app.prefs.edit().putBoolean("offline_voice", on).apply() }

    fun attempt(failure: String, block: suspend () -> Unit) {
        busy = true
        scope.launch {
            try { block() } catch (c: CancellationException) { throw c } catch (t: Throwable) {
                status = "$failure: ${t.message}"; app.log.add { "$failure: $t" }
            }
            busy = false
        }
    }
    fun check() = attempt("Update check failed") {
        status = "Checking…"
        found = app.updater.check()
        app.prefs.edit().putLong("update_checked", System.currentTimeMillis()).apply()
        status = if (found == null) "You have the latest version" else ""
    }
    LaunchedEffect(Unit) {
        if (System.currentTimeMillis() - app.prefs.getLong("update_checked", 0) > 24 * 3600_000L) {
            runCatching { app.updater.check() }.onSuccess {
                found = it; if (it != null) open = true
                app.prefs.edit().putLong("update_checked", System.currentTimeMillis()).apply()
            }.onFailure { app.log.add { "Update check failed: $it" } }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        attempt("Export failed") {
            val c = app.controller
            val state = "speed ${c.speed.value}, theme ${Hud.palette.id}, playing ${c.isPlaying.value}\n" +
                c.entries.value.joinToString("\n") { "${it.state} ${it.detail.orEmpty()} ${it.item.link}" }
            val system = "EchoNews ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"
            val report = app.log.report(system, state)
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(report.toByteArray()) } }
            status = "Package saved"
        }
    }

    HudButton("Settings", { open = true })
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text("Version ${BuildConfig.VERSION_NAME}") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SummarySettings(app)
            val release = found
            if (release == null) HudButton("Check for updates", { if (!busy) check() })
            else {
                Text("${release.tag} is available.")
                HudButton("Download and install", {
                    if (!busy) attempt("Update failed") {
                        val apk = app.updater.download(release) { status = "Downloading ${(it * 100).toInt()}%" }
                        status = "Opening installer"; app.updater.install(apk)
                    }
                }, primary = true)
            }
            if (!installed) HudButton("Download offline voice (about 65 MB)", {
                if (!busy) attempt("Voice download failed") {
                    app.sherpa.download { status = "Voice ${(it * 100).toInt()}%" }
                    installed = true; useOffline(true); status = "Offline voice is on for new stories"
                }
            })
            else HudChip("Offline voice " + if (offline) "on" else "off", offline, { useOffline(!offline) }, Hud.Cyan)
            HudChip("Diagnostics " + if (logging) "on" else "off", logging, {
                logging = !logging; app.log.enabled = logging; app.prefs.edit().putBoolean("diagnostics", logging).apply()
            }, Hud.Amber)
            HudButton("Export Diagnostic Package", { export.launch("echonews-diagnostics.txt") })
            if (status.isNotEmpty()) Text(status, color = Hud.Muted, fontFamily = Hud.Mono)
        } },
        confirmButton = { HudButton("Done", { open = false }, primary = true) })
}

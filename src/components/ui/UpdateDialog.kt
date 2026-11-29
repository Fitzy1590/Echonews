package components.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.sp
import com.echonews.Updater
import engine.update.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface Up {
    data object Checking : Up
    data object Current : Up
    data class Available(val r: ReleaseInfo) : Up
    data class Downloading(val pct: Int) : Up
    data class Ready(val apk: File) : Up
    data class Error(val msg: String) : Up
}

/** One-tap in-app update: check GitHub Releases -> download APK -> system installer. */
@Composable
fun UpdateDialog(updater: Updater, onDiagnostics: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<Up>(Up.Checking) }
    LaunchedEffect(Unit) {
        st = try { withContext(Dispatchers.IO) { updater.check() }?.let { Up.Available(it) } ?: Up.Current }
        catch (t: Throwable) { Up.Error(t.message ?: "Could not reach GitHub") }
    }
    fun download(r: ReleaseInfo) {
        st = Up.Downloading(0)
        scope.launch {
            st = try { Up.Ready(withContext(Dispatchers.IO) { updater.download(r) { p -> st = Up.Downloading((p * 100).toInt()) } }) }
            catch (t: Throwable) { Up.Error(t.message ?: "Download failed") }
        }
    }
    fun install(apk: File) {
        if (!updater.canInstall()) { ctx.startActivity(updater.permissionIntent()); return }
        ctx.startActivity(updater.installIntent(apk).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Updates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Installed: v${updater.installed}", fontFamily = Hud.Mono, fontSize = 12.sp)
                Text(when (val s = st) {
                    Up.Checking -> "Checking GitHub releases…"
                    Up.Current -> "You are up to date."
                    is Up.Available -> "New version ${s.r.tag} is available."
                    is Up.Downloading -> "Downloading… ${s.pct}%"
                    is Up.Ready -> if (updater.canInstall()) "Ready. Android will ask you to confirm the install." else "Allow EchoNews to install apps in settings, return here, then tap Install again."
                    is Up.Error -> "Update failed: ${s.msg}"
                }, fontSize = 14.sp)
            }
        },
        confirmButton = {
            when (val s = st) {
                is Up.Available -> HudButton("Download", { download(s.r) }, primary = true)
                is Up.Ready -> HudButton("Install", { install(s.apk) }, primary = true)
                is Up.Error -> HudButton("Close", onDismiss)
                else -> {}
            }
        },
        dismissButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { HudButton("Diagnostics", onDiagnostics); HudButton("Close", onDismiss) } },
    )
}

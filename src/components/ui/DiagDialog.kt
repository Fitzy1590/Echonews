package components.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import engine.diag.Diag

/** Diagnostic logging toggle (default OFF) with one-tap export of a sanitized text package (secrets -> [REDACTED]). */
@Composable
fun DiagDialog(prefs: android.content.SharedPreferences, header: () -> String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Diag.enabled) }
    var note by remember { mutableStateOf("") }
    fun pkg() = "${header()}\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}".let { Diag.export(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Diagnostics") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(on, { on = it; Diag.enabled = it; prefs.edit().putBoolean("diag", it).apply() })
                    Text(if (on) "Logging ON" else "Logging OFF (no overhead)", fontSize = 14.sp)
                }
                Text("Turn on, reproduce the problem, then Copy or Share. Secrets are replaced with [REDACTED].", fontSize = 12.sp, fontFamily = Hud.Mono)
                if (note.isNotEmpty()) Text(note, fontSize = 12.sp, fontFamily = Hud.Mono, color = Hud.Emerald)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudButton("Copy", {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("EchoNews diagnostics", pkg())); note = "Copied to clipboard."
                }, primary = true)
                HudButton("Share", {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "EchoNews diagnostics").putExtra(Intent.EXTRA_TEXT, pkg()), "Share diagnostics").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                })
            }
        },
        dismissButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { HudButton("Clear", { Diag.clear(); note = "Log cleared." }); HudButton("Close", onDismiss) } },
    )
}

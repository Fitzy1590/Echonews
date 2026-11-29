package engine.diag

import engine.text.Redactor
import java.time.LocalTime

/** On-demand diagnostics. OFF by default: when disabled, log() returns immediately (no allocation, no I/O). */
object Diag {
    @Volatile var enabled = false
    private const val MAX = 400
    private val lines = ArrayDeque<String>()

    fun log(tag: String, msg: String) {
        if (!enabled) return
        synchronized(lines) {
            if (lines.size >= MAX) lines.removeFirst()
            lines.addLast("${LocalTime.now()} [$tag] ${Redactor.redact(msg)}")
        }
    }
    fun clear() = synchronized(lines) { lines.clear() }
    /** Single text package: sanitized header + timestamped log. */
    fun export(header: String): String = synchronized(lines) {
        Redactor.redact(header) + "\n--- log (${lines.size} lines) ---\n" + lines.joinToString("\n")
    }
}

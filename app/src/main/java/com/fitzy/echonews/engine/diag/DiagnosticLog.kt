package com.fitzy.echonews.engine.diag

private val secrets = listOf(
    Regex("sk-ant-[\\w-]+") to "[REDACTED]",
    Regex("(?i)\\b(bearer|basic)\\s+[\\w.~+/=-]+") to "$1 [REDACTED]",
    Regex("(?i)\\b(swid|espn_s2|api[_-]?key|token|secret|passw(or)?d|passkey|cookie|authorization)([\"']?\\s*[=:]\\s*[\"']?)(?!bearer|basic)[^\\s;,&\"']+") to "$1$3[REDACTED]",
    Regex("(?i)(https?://)[^/\\s:@]+:[^/\\s@]+@") to "$1[REDACTED]@",
)

fun redact(text: String): String = secrets.fold(text) { s, (pattern, with) -> pattern.replace(s, with) }

/** In-memory log, off by default: when off, the message is never even built. Nothing is written until export. */
class DiagnosticLog(private val limit: Int = 500, private val clock: () -> Long = System::currentTimeMillis) {
    @Volatile var enabled = false
    private val lines = ArrayDeque<String>()

    fun add(message: () -> String) {
        if (!enabled) return
        val line = "${java.time.Instant.ofEpochMilli(clock())} ${redact(message())}"
        synchronized(lines) { lines.addLast(line); if (lines.size > limit) lines.removeFirst() }
    }

    fun report(system: String, state: String): String = synchronized(lines) {
        "== System ==\n${redact(system)}\n== State ==\n${redact(state)}\n== Log ==\n${lines.joinToString("\n")}\n"
    }
}

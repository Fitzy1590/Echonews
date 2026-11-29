package engine.text

/** Masks secrets (tokens, keys, passwords, cookies, SWID/ESPN_S2) before anything is logged or exported. */
object Redactor {
    private const val KEYS = "authorization|bearer|api[_-]?key|access[_-]?token|token|secret|password|passwd|pwd|cookie|set-cookie|swid|espn_s2|session[_-]?id"
    private val kv = Regex("(?i)\\b($KEYS)\\b(\\s*[:=]\\s*|\\s+)(\"?)(?:(?:Bearer|Basic)\\s+)?[^\\s;&\"',]+")
    private val skKey = Regex("\\bsk-[A-Za-z0-9_-]{16,}")
    fun redact(s: String): String = kv.replace(skKey.replace(s, "[REDACTED]")) { "${it.groupValues[1]}${it.groupValues[2]}[REDACTED]" }
}

import engine.diag.Diag
import engine.text.Redactor
import kotlin.test.*

class DiagTest {
    @Test fun redactsSecrets() {
        assertEquals("api_key=[REDACTED] ok", Redactor.redact("api_key=abc123 ok"))
        assertEquals("Authorization: [REDACTED]", Redactor.redact("Authorization: Bearer sk-abcdefghijklmnopqrstuv"))
        assertEquals("cookie: [REDACTED]", Redactor.redact("cookie: SWID={1234-ABCD}"))
        assertEquals("ESPN_S2=[REDACTED]&x=1", Redactor.redact("ESPN_S2=AEB123xyz&x=1"))
        assertEquals("key [REDACTED]", Redactor.redact("key sk-abcdefghijklmnopqrstuv"))
        assertEquals("Publisher page loaded fine", Redactor.redact("Publisher page loaded fine"))
    }
    @Test fun offByDefaultThenCapturesRedacted() {
        Diag.enabled = false; Diag.clear(); Diag.log("t", "should not appear")
        assertFalse(Diag.export("h").contains("should not appear"))
        Diag.enabled = true
        Diag.log("web", "open https://x.test/a?token=SECRET123 now")
        val out = Diag.export("EchoNews header password=hunter2")
        assertTrue(out.contains("[web]") && !out.contains("SECRET123") && !out.contains("hunter2"))
        repeat(500) { Diag.log("n", "line $it") }
        assertTrue(Diag.export("").lines().size <= 410); Diag.enabled = false; Diag.clear()
    }
}

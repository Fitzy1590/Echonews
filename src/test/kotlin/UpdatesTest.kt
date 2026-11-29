import engine.update.*
import kotlin.test.*

class UpdatesTest {
    private val ok = "https://github.com/Fitzy1590/Echonews/releases/download"
    @Test fun versionOrdering() {
        assertTrue(Updates.compareVersions("0.2.0-alpha", "0.1.0-alpha") > 0)
        assertTrue(Updates.compareVersions("v0.10.0", "0.9.0") > 0)
        assertTrue(Updates.compareVersions("0.2.0", "0.2.0-alpha") > 0)
        assertTrue(Updates.compareVersions("0.2.0-alpha", "0.2.0-beta") < 0)
        assertTrue(Updates.compareVersions("0.2.0-alpha.2", "0.2.0-alpha.10") < 0)
        assertEquals(0, Updates.compareVersions("v1.0", "1.0.0"))
    }
    @Test fun parsesAndPicksNewestWithApk() {
        val json = """[
          {"tag_name":"v0.3.0","prerelease":true,"draft":false,"body":"n","assets":[{"name":"EchoNews-0.3.0.apk","browser_download_url":"$ok/v0.3.0/EchoNews-0.3.0.apk"}]},
          {"tag_name":"v0.4.0","prerelease":false,"draft":true,"assets":[{"name":"a.apk","browser_download_url":"$ok/v0.4.0/a.apk"}]},
          {"tag_name":"v0.2.0-alpha","prerelease":true,"draft":false,"assets":[]}]"""
        val r = Updates.parseReleases(json)
        assertEquals(listOf("v0.3.0", "v0.2.0-alpha"), r.map { it.tag }) // draft dropped
        assertEquals("v0.3.0", Updates.pickUpdate(r, "0.2.0-alpha")!!.tag)
        assertNull(Updates.pickUpdate(r, "0.3.0")); assertNull(Updates.pickUpdate(r, "0.3.1"))
    }
    @Test fun parsesRealGitHubResponse() { // recorded from api.github.com on 2026-11-29 (release has no APK asset yet)
        val r = Updates.parseReleases(javaClass.getResource("/releases/echonews_releases.json")!!.readText())
        assertTrue(r.any { it.tag == "v0.1.0-alpha" && it.prerelease && it.apkUrl == null })
        assertNull(Updates.pickUpdate(r, "0.2.0-alpha")) // nothing newer with an APK
    }
    @Test fun ignoresReleaseWithoutApkOrForeignHost() {
        val json = """[{"tag_name":"v9.0.0","assets":[]},
          {"tag_name":"v8.0.0","assets":[{"name":"x.apk","browser_download_url":"https://evil.example/x.apk"}]}]"""
        assertNull(Updates.pickUpdate(Updates.parseReleases(json), "0.1.0"))
    }
}

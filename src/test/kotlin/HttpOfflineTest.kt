import com.fitzy.echonews.Http
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.nio.file.Files
import kotlin.test.*

class HttpOfflineTest {
    private val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    private val tls = HandshakeCertificates.Builder().heldCertificate(cert).addTrustedCertificate(cert.certificate).build()
    private fun client() = OkHttpClient.Builder().sslSocketFactory(tls.sslSocketFactory(), tls.trustManager)

    @Test fun servesTheSavedCopyWhenTheNetworkIsGone() {
        val server = MockWebServer().apply { useHttps(tls.sslSocketFactory()); start() }
        server.enqueue(MockResponse.Builder().addHeader("ETag", "\"v1\"").addHeader("Cache-Control", "max-age=0").body("feed").build())
        val http = Http(Files.createTempDirectory("http").toFile(), client())
        val url = server.url("/rss").newBuilder().host("localhost").build().toString()
        assertEquals("feed", http.get(url))
        server.close()
        assertEquals("feed", http.get(url))
    }
}

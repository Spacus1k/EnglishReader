package app.wordpocket.feature.translation.data.online

import app.wordpocket.R

import app.wordpocket.feature.translation.model.TranslationEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import app.wordpocket.feature.translation.model.TranslationException

class GoogleOnlineClientTest {
    private val payload = """{"sentences":[{"trans":"Наконец она решилась.","orig":"She finally made up her mind."},{"translit":"Nakonets ona reshilas'."}]}"""

    @Test fun `concatenates translated sentences without transcription or invented details`() {
        val result = GoogleOnlineClient.parseResponse("source", 200,
            """{"sentences":[{"trans":"Первая. "},{"trans":"Вторая."},{"translit":"ignored"}]}""")
        assertEquals("source", result.source)
        assertEquals("Первая. Вторая.", result.translation)
        assertEquals("", result.partOfSpeech)
        assertEquals("", result.example)
        assertTrue(result.vocabulary.isEmpty())
        assertEquals("google-online", result.asVocabularyItem(TranslationEngine.GOOGLE_ONLINE.provider).provider)
    }

    @Test fun `empty malformed html and nonstring translations rejected safely`() {
        listOf("not-json-private", "<html>private text</html>", "{}", "{\"sentences\":[]}",
            "{\"sentences\":[{\"trans\":\" \"}]}", "{\"sentences\":[{\"trans\":null}]}",
            "{\"sentences\":[{\"trans\":42}]}").forEach { body ->
            val error = assertThrows(TranslationException::class.java) { GoogleOnlineClient.parseResponse("private", 200, body) }
            assertFalse(error.message!!.contains("private"))
        }
    }

    @Test fun `http errors expose only status and actionable explanation`() {
        listOf(301, 302, 400, 403, 429, 500, 503).forEach { status ->
            val error = assertThrows(TranslationException::class.java) {
                GoogleOnlineClient.parseResponse("private", status, "private-body")
            }
            assertEquals(listOf(status), error.userText.arguments)
            assertEquals(when (status) {
                403, 429 -> R.string.error_online_access
                in 300..399 -> R.string.error_online_redirect
                else -> R.string.error_online_status
            }, error.userText.resource)
            assertFalse(error.message!!.contains("private"))
        }
    }

    @Test fun `request uses exact endpoint parameters and only selected fragment in encoded form`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val original = GoogleOnlineClient.ENDPOINT.toHttpUrl()
            server.enqueue(MockResponse().setBody(payload))
            val endpoint = server.url(original.encodedPath + "?" + original.encodedQuery)
            val source = "Rock & roll + a/b?\nÉlan = 100%"
            GoogleOnlineClient(endpoint = endpoint).translate(source)
            val request = server.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals("POST", request.method)
            assertEquals(original.encodedQuery, request.requestUrl!!.encodedQuery)
            assertEquals(GoogleOnlineClient.USER_AGENT, request.getHeader("User-Agent"))
            assertTrue(request.getHeader("Content-Type")!!.startsWith("application/x-www-form-urlencoded"))
            val fields = request.body.readUtf8().split('&').associate {
                val pair = it.split('=', limit = 2)
                URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair[1], "UTF-8")
            }
            assertEquals(mapOf("sl" to "en", "tl" to "ru", "q" to source), fields)
            assertNull(request.getHeader("x-goog-api-key"))
            assertFalse(request.path!!.contains("Rock"))
        } finally { server.shutdown() }
    }

    @Test fun `redirects not followed and no automatic retry for blocking`() = runBlocking {
        val server = MockWebServer()
        val target = MockWebServer()
        server.start()
        target.start()
        try {
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", target.url("/leak")))
            assertThrows(TranslationException::class.java) { runBlocking { GoogleOnlineClient(endpoint = server.url("/")).translate("hello") } }
            assertEquals(0, target.requestCount)
            server.enqueue(MockResponse().setResponseCode(429).setBody("private-body"))
            assertThrows(TranslationException::class.java) { runBlocking { GoogleOnlineClient(endpoint = server.url("/")).translate("hello") } }
            assertEquals(2, server.requestCount)
        } finally { server.shutdown(); target.shutdown() }
    }

    @Test fun `default client retains TLS verification and bounded timeouts`() {
        val client = GoogleOnlineClient.defaultClient()
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertFalse(client.retryOnConnectionFailure)
        assertEquals(25_000, client.callTimeoutMillis)
        assertTrue(client.connectTimeoutMillis > 0)
        assertTrue(client.readTimeoutMillis > 0)
        assertTrue(client.writeTimeoutMillis > 0)
        assertTrue(GoogleOnlineClient.ENDPOINT.toHttpUrl().isHttps)
    }

    @Test fun `untrusted HTTPS certificate rejected instead of bypassed`() = runBlocking {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val server = MockWebServer()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory(), false)
        server.start()
        try {
            server.enqueue(MockResponse().setBody(payload))
            assertThrows(TranslationException::class.java) { runBlocking { GoogleOnlineClient(endpoint = server.url("/")).translate("hello") } }
            assertEquals(0, server.requestCount)
        } finally { server.shutdown() }
    }

    @Test fun `oversized fixed and chunked responses rejected`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val huge = "a".repeat(256 * 1024 + 1)
            listOf(MockResponse().setBody(huge), MockResponse().setChunkedBody(huge, 4096)).forEach { response ->
                server.enqueue(response)
                val error = assertThrows(TranslationException::class.java) { runBlocking { GoogleOnlineClient(endpoint = server.url("/")).translate("hello") } }
                assertEquals(R.string.error_online_response_size, error.userText.resource)
            }
        } finally { server.shutdown() }
    }

    @Test fun `trusted certificate with wrong hostname still rejected`() = runBlocking {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("wrong.invalid").build()
        val server = MockWebServer()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory(), false)
        server.start()
        try {
            server.enqueue(MockResponse().setBody(payload))
            val trust = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
            val client = GoogleOnlineClient.defaultClient().newBuilder().sslSocketFactory(trust.sslSocketFactory(), trust.trustManager).build()
            assertThrows(TranslationException::class.java) { runBlocking { GoogleOnlineClient(client, server.url("/")).translate("hello") } }
            assertEquals(0, server.requestCount)
        } finally { server.shutdown() }
    }

    @Test fun `whole call timeout ends silent server with safe error`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val client = GoogleOnlineClient.defaultClient().newBuilder().callTimeout(200, TimeUnit.MILLISECONDS).build()
            assertThrows(TranslationException::class.java) { runBlocking { GoogleOnlineClient(client, server.url("/")).translate("hello") } }
            assertEquals(1, server.requestCount)
        } finally { server.shutdown() }
    }

    @Test fun `coroutine cancellation cancels HTTP call`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val client = GoogleOnlineClient.defaultClient()
            val task = async { GoogleOnlineClient(client, server.url("/")).translate("hello") }
            // Start async before the blocking request wait.
            kotlinx.coroutines.yield()
            assertNotNull(server.takeRequest(2, TimeUnit.SECONDS))
            task.cancelAndJoin()
            assertTrue(task.isCancelled)
        } finally { server.shutdown() }
    }

    @Test fun `empty and oversized sources rejected before request`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            listOf(" ", "a".repeat(4001)).forEach { text ->
                assertThrows(IllegalArgumentException::class.java) { runBlocking { GoogleOnlineClient(endpoint = server.url("/")).translate(text) } }
            }
            assertEquals(0, server.requestCount)
        } finally { server.shutdown() }
    }
}

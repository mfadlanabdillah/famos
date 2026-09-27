package id.famos.app.core.ai

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiClientTest {
    private val server = MockWebServer()
    private val client = AiClient()
    private lateinit var base: String

    @Before fun setUp() {
        server.start()
        base = server.url("/v1").toString().trimEnd('/')
    }

    @After fun tearDown() = server.shutdown()

    private fun sse(vararg lines: String) = MockResponse()
        .setHeader("Content-Type", "text/event-stream")
        .setBody(lines.joinToString("\n\n") + "\n\n")

    @Test fun streamsContentAndSendsRequest() = runTest {
        server.enqueue(
            sse(
                """data: {"choices":[{"delta":{"reasoning_content":"mikir"}}]}""",
                """data: {"choices":[{"delta":{"content":"Halo"}}]}""",
                ": keep-alive",
                """data: {"choices":[{"delta":{"content":" dunia"}}]}""",
                "data: [DONE]",
            ),
        )
        val chunks = client.chatStream(base, "test-key", "glm-5.3-flash", listOf(AiMessage("user", "hai"))).toList()
        assertEquals("Halo dunia", chunks.joinToString(""))

        val req = server.takeRequest()
        assertEquals("/v1/chat/completions", req.path)
        assertEquals("Bearer test-key", req.getHeader("Authorization"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"model\":\"glm-5.3-flash\""))
        assertTrue(body.contains("\"stream\":true"))
        assertTrue(body.contains("\"max_tokens\":4000"))
        assertTrue(body.contains("\"content\":\"hai\""))
    }

    @Test fun unauthorized() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"invalid key"}}"""))
        val error = runCatching { client.chatStream(base, "bad", "m", listOf(AiMessage("user", "x"))).toList() }.exceptionOrNull()
        assertTrue(error is AiException)
        assertEquals("API key salah atau tidak berlaku", error!!.message)
    }

    @Test fun streamErrorEvent() = runTest {
        server.enqueue(sse("""data: {"choices":[{"delta":{"content":"Se"}}]}""", """data: {"error":{"message":"quota"}}"""))
        val error = runCatching { client.chatStream(base, "k", "m", listOf(AiMessage("user", "x"))).toList() }.exceptionOrNull()
        assertEquals("Server AI: quota", error!!.message)
    }

    @Test fun nonStreamingFallback() = runTest {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json")
                .setBody("""{"choices":[{"message":{"role":"assistant","content":"Jawaban utuh"}}]}"""),
        )
        assertEquals(listOf("Jawaban utuh"), client.chatStream(base, "k", "m", listOf(AiMessage("user", "x"))).toList())
    }

    @Test fun listModelsFiltersChat() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"data":[{"id":"glm-5.3-flash"},{"id":"text-embedding-3-large","mode":"embedding"},
                   {"id":"gemini/gemini-embedding-001"},{"id":"gpt-5-mini","mode":"chat"},{"id":"img","mode":"image_generation"}]}""",
            ),
        )
        assertEquals(listOf("glm-5.3-flash", "gpt-5-mini"), client.listModels(base, "k"))
        assertEquals("/v1/models", server.takeRequest().path)
    }
}

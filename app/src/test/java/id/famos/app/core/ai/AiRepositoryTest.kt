package id.famos.app.core.ai

import id.famos.app.testutil.fixedClock
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class AiRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val clock = fixedClock(LocalDate.of(2026, 9, 27))

    @Before fun setUp() = server.start()
    @After fun tearDown() = server.shutdown()

    private fun sse(vararg contents: String) = MockResponse().setHeader("Content-Type", "text/event-stream").setBody(
        contents.joinToString("") { "data: {\"choices\":[{\"delta\":{\"content\":\"$it\"}}]}\n\n" } + "data: [DONE]\n\n",
    )

    private fun repo(key: String? = "k", consent: Boolean = true, dir: java.io.File = tmp.newFolder()): AiRepository {
        val base = server.url("/v1").toString().trimEnd('/')
        return AiRepository(
            config = { AiConfig(baseUrl = base, consent = consent) },
            secret = InMemorySecretStore(key),
            client = AiClient(),
            snapshot = { """{"today":"2026-09-27"}""" },
            dir = dir,
            clock = clock,
        )
    }

    @Test fun insightSavedAndReloaded() = runTest {
        server.enqueue(sse("## Ringkasan", "\\nAman."))
        val dir = tmp.newFolder()
        val r = repo(dir = dir)
        assertEquals("## Ringkasan\nAman.", r.generateInsight().last())
        assertEquals("## Ringkasan\nAman.", r.insight.value!!.text)
        assertEquals("glm-5.3-flash", r.insight.value!!.model)
        assertEquals("## Ringkasan\nAman.", repo(dir = dir).insight.value!!.text)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("Data rumah tangga (JSON)"))
    }

    @Test fun emptyAnswerNotSaved() = runTest {
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody("data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"x\"}}]}\n\ndata: [DONE]\n\n"))
        val r = repo()
        val error = runCatching { r.generateInsight().toList() }.exceptionOrNull()
        assertEquals(AiRepository.EMPTY_ANSWER, error!!.message)
        assertNull(r.insight.value)
    }

    @Test fun requiresKeyAndConsent() = runTest {
        assertEquals(AiRepository.NO_KEY, runCatching { repo(key = null).generateInsight().toList() }.exceptionOrNull()!!.message)
        assertTrue(runCatching { repo(consent = false).ask("x").toList() }.exceptionOrNull() is ConsentRequiredException)
        assertEquals(0, server.requestCount)
    }

    @Test fun chatStoresBothAndCaps() = runTest {
        val r = repo()
        repeat(26) {
            server.enqueue(sse("jawab $it"))
            r.ask("tanya $it").toList()
        }
        assertEquals(AiRepository.MAX_CHAT, r.chat.value.size)
        assertEquals("jawab 25", r.chat.value.last().text)
        assertEquals(ChatMessage.Role.USER, r.chat.value[r.chat.value.size - 2].role)
    }

    @Test fun partialKeptOnCancel() = runTest {
        server.enqueue(sse("Sebagian", " lagi", " terakhir"))
        val r = repo()
        r.ask("hai").take(1).toList()
        assertEquals(listOf("hai", "Sebagian …(terputus)"), r.chat.value.map { it.text })
        r.clearChat()
        assertTrue(r.chat.value.isEmpty())
    }
}

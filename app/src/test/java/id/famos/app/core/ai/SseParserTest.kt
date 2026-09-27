package id.famos.app.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SseParserTest {
    @Test fun contentChunk() {
        assertEquals(SseEvent.Content("Hal"), parseSseLine("""data: {"choices":[{"delta":{"content":"Hal","role":"assistant"}}]}"""))
    }

    @Test fun reasoningAndEmptyIgnored() {
        assertNull(parseSseLine("""data: {"choices":[{"delta":{"reasoning_content":"thinking"}}]}"""))
        assertNull(parseSseLine("""data: {"choices":[{"delta":{"content":""}}]}"""))
        assertNull(parseSseLine("""data: {"choices":[{"delta":{"content":null}}]}"""))
        assertNull(parseSseLine("""data: {"choices":[]}"""))
    }

    @Test fun doneAndNoise() {
        assertEquals(SseEvent.Done, parseSseLine("data: [DONE]"))
        assertNull(parseSseLine(": keep-alive"))
        assertNull(parseSseLine(""))
        assertNull(parseSseLine("event: message"))
        assertNull(parseSseLine("data: not json"))
    }

    @Test fun errorPayload() {
        assertEquals(SseEvent.Error("quota exceeded"), parseSseLine("""data: {"error":{"message":"quota exceeded"}}"""))
    }
}

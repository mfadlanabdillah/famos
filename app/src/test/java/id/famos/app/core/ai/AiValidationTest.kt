package id.famos.app.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiValidationTest {
    @Test fun baseUrl() {
        assertNull(AiValidation.baseUrlError("https://ai.sumopod.com/v1"))
        assertEquals("URL harus diawali https://", AiValidation.baseUrlError("http://ai.sumopod.com/v1"))
        assertEquals("URL wajib diisi", AiValidation.baseUrlError("  "))
        assertEquals("URL tidak valid", AiValidation.baseUrlError("https://"))
        assertEquals("https://ai.sumopod.com/v1", AiValidation.normalizeBaseUrl(" https://ai.sumopod.com/v1/ "))
    }

    @Test fun mask() {
        assertEquals("sk-YP••••9g", AiValidation.maskKey("sk-YPabcdefghij9g"))
        assertEquals("••••", AiValidation.maskKey("short"))
    }
}

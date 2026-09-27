package id.famos.app.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class InviteCodeTest {
    @Test fun generate() {
        val r = Random(42)
        repeat(100) {
            val code = InviteCode.generate(r)
            assertEquals(6, code.length)
            assertTrue(code.all { it in InviteCode.ALPHABET })
        }
    }

    @Test fun parse() {
        assertEquals("K7Q2MX", InviteCode.parse("k7q2mx"))
        assertEquals("K7Q2MX", InviteCode.parse(" K7Q-2MX "))
        assertEquals("K7Q2MX", InviteCode.parse(InviteCode.qrPayload("K7Q2MX")))
        assertNull(InviteCode.parse("K7Q2M"))
        assertNull(InviteCode.parse("K7Q2M0"))
        assertNull(InviteCode.parse("https://evil.test"))
    }
}

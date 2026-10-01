package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class KeypadTest {
    private fun type(vararg keys: String) = keys.fold("") { acc, k -> Keypad.press(acc, k) }

    @Test fun digitsAndThousands() {
        assertEquals("45000", type("4", "5", Keypad.THOUSAND))
        assertEquals("15000000", type("1", "5", Keypad.THOUSAND, Keypad.THOUSAND))
        assertEquals(45_000L, Keypad.value("45000"))
        assertEquals(0L, Keypad.value(""))
    }

    @Test fun noLeadingZeros() {
        assertEquals("", type("0", "0", Keypad.THOUSAND))
        assertEquals("7", type("0", "7"))
    }

    @Test fun deleteAndLimit() {
        assertEquals("4", type("4", "5", Keypad.DELETE))
        assertEquals("", type(Keypad.DELETE))
        val max = "9".repeat(Keypad.MAX_DIGITS)
        assertEquals(max, Keypad.press(max, "9"))
        assertEquals(max, Keypad.press(max, Keypad.THOUSAND))
    }
}

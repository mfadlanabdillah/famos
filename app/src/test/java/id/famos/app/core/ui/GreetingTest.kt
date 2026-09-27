package id.famos.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test fun boundaries() {
        assertEquals("Selamat pagi, Fadlan", greeting(4, "Fadlan"))
        assertEquals("Selamat pagi, Fadlan", greeting(10, "Fadlan"))
        assertEquals("Selamat siang, Fadlan", greeting(11, "Fadlan"))
        assertEquals("Selamat siang, Fadlan", greeting(14, "Fadlan"))
        assertEquals("Selamat sore, Fadlan", greeting(15, "Fadlan"))
        assertEquals("Selamat sore, Fadlan", greeting(17, "Fadlan"))
        assertEquals("Selamat malam, Fadlan", greeting(18, "Fadlan"))
        assertEquals("Selamat malam", greeting(2, null))
        assertEquals("Selamat malam", greeting(23, " "))
    }
}

package id.famos.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FormatTest {
    @Test fun rupiah() {
        assertEquals("Rp350.000", formatRupiah(350_000))
        assertEquals("Rp0", formatRupiah(0))
        assertEquals("Rp1.250.000", formatRupiah(1_250_000))
    }

    @Test fun date() {
        assertEquals("27 Sep 2026", formatDate(LocalDate.of(2026, 9, 27)))
        assertEquals("1 Agu 2026", formatDate(LocalDate.of(2026, 8, 1)))
        assertEquals("5 Mei 2026", formatDate(LocalDate.of(2026, 5, 5)))
    }

    @Test fun relative() {
        assertEquals("Hari ini", relativeDays(0))
        assertEquals("Besok", relativeDays(1))
        assertEquals("3 hari lagi", relativeDays(3))
        assertEquals("Telat 2 hari", relativeDays(-2))
    }

    @Test fun stockText() {
        assertEquals("Habis hari ini", stockDueText(0))
        assertEquals("±5 hari lagi", stockDueText(5))
        assertEquals("Telat 2 hari", stockDueText(-2))
    }

    @Test fun parseDigits() {
        assertEquals(350000L, parseAmount("Rp350.000"))
        assertEquals(null, parseAmount(""))
    }
}

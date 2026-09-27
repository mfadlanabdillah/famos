package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationTest {
    @Test fun name() {
        assertEquals("Nama wajib diisi", Validation.name(""))
        assertEquals("Nama wajib diisi", Validation.name("   "))
        assertNull(Validation.name("Listrik"))
    }

    @Test fun amount() {
        assertEquals("Nominal harus lebih dari 0", Validation.amount(null))
        assertEquals("Nominal harus lebih dari 0", Validation.amount(0))
        assertNull(Validation.amount(1))
    }

    @Test fun interval() {
        assertEquals("Interval minimal 1 bulan", Validation.intervalMonths(null))
        assertEquals("Interval minimal 1 bulan", Validation.intervalMonths(0))
        assertNull(Validation.intervalMonths(12))
    }

    @Test fun km() {
        assertEquals("Km tidak boleh turun", Validation.km(9_999, 10_000))
        assertNull(Validation.km(10_000, 10_000))
        assertNull(Validation.km(5, null))
        assertEquals("Km tidak valid", Validation.km(-1, null))
    }

    @Test fun optionalPositive() {
        assertNull(Validation.optionalIntervalKm(null))
        assertEquals("Interval km harus lebih dari 0", Validation.optionalIntervalKm(0))
    }
}

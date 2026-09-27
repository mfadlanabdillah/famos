package id.famos.app.core.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashLogTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun writesAndReadsLastCrash() {
        val log = CrashLog(tmp.root)
        assertNull(log.read())
        log.write(IllegalStateException("boom"))
        val text = log.read()!!
        assertTrue(text.contains("IllegalStateException: boom"))
        log.clear()
        assertNull(log.read())
    }

    @Test fun keepsOnlyLatest() {
        val log = CrashLog(tmp.root)
        log.write(RuntimeException("first"))
        log.write(RuntimeException("second"))
        assertEquals(false, log.read()!!.contains("first"))
    }
}

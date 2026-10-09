package id.famos.app.core.importing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.famos.app.core.data.ImportSink
import id.famos.app.core.domain.ImportCandidate
import id.famos.app.core.settings.ImportSettingsStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class ImportProcessorTest {
    @get:Rule val tmp = TemporaryFolder()
    private val at = Instant.parse("2026-10-09T03:00:00Z")

    private class FakeSink(private val failAdd: Boolean = false) : ImportSink {
        val added = mutableListOf<Triple<String, ImportCandidate, String?>>()
        val samples = mutableListOf<Pair<String, String>>()
        override suspend fun add(packageName: String, postedAt: Instant, rawText: String, candidate: ImportCandidate, walletId: String?): Boolean {
            if (failAdd) error("boom")
            added += Triple(packageName, candidate, walletId)
            return true
        }
        override suspend fun addSample(packageName: String, postedAt: Instant, rawText: String, reason: String) {
            samples += rawText to reason
        }
    }

    private fun kotlinx.coroutines.test.TestScope.store() =
        ImportSettingsStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve("p.preferences_pb") })

    @Test fun enabledPackageIsQueuedOnItsMappedWallet() = runTest {
        val settings = store().also { it.set("id.dana", true, "wallet-dana") }
        val sink = FakeSink()
        ImportProcessor(settings, sink).process("id.dana", "DANA", "Pembayaran Rp 25.000 ke Warung berhasil", at)
        assertEquals(1, sink.added.size)
        assertEquals("wallet-dana", sink.added.single().third)
        assertEquals(25_000L, sink.added.single().second.amount)
    }

    @Test fun disabledOrUnknownPackageStoresNothing() = runTest {
        val settings = store().also { it.set("id.dana", false, null) }
        val sink = FakeSink()
        val processor = ImportProcessor(settings, sink)
        processor.process("id.dana", "DANA", "Pembayaran Rp 25.000 ke Warung berhasil", at)
        processor.process("com.other", "X", "Pembayaran Rp 25.000 ke Warung berhasil", at)
        assertTrue(sink.added.isEmpty())
        assertTrue(sink.samples.isEmpty())
    }

    @Test fun otpIsDroppedWithoutASample() = runTest {
        val settings = store().also { it.set("id.dana", true, null) }
        val sink = FakeSink()
        ImportProcessor(settings, sink).process("id.dana", "DANA", "Kode OTP 123456 jangan berikan", at)
        assertTrue(sink.added.isEmpty())
        assertTrue(sink.samples.isEmpty())
    }

    @Test fun unreadableTextBecomesASample() = runTest {
        val settings = store().also { it.set("id.dana", true, null) }
        val sink = FakeSink()
        ImportProcessor(settings, sink).process("id.dana", "DANA", "Info Rp10.000", at)
        assertEquals(listOf("DANA — Info Rp10.000" to "no-direction"), sink.samples)
    }

    @Test fun aFailingSinkBecomesASampleNotAnException() = runTest {
        val settings = store().also { it.set("id.dana", true, null) }
        val failing = object : ImportSink {
            val samples = mutableListOf<String>()
            override suspend fun add(packageName: String, postedAt: Instant, rawText: String, candidate: ImportCandidate, walletId: String?): Boolean = error("boom")
            override suspend fun addSample(packageName: String, postedAt: Instant, rawText: String, reason: String) { samples += reason }
        }
        ImportProcessor(settings, failing).process("id.dana", "DANA", "Pembayaran Rp 25.000 ke Warung berhasil", at)
        assertEquals(listOf("error"), failing.samples)
    }
}

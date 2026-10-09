package id.famos.app.core.db

import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.TxDraft
import id.famos.app.core.domain.Direction
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class ImportDaoTest {
    private lateinit var db: FamosDatabase
    private val now = Instant.parse("2026-10-09T10:00:00Z")

    @Before fun setUp() { db = inMemoryDb() }
    @After fun tearDown() = db.close()

    private fun item(id: String, fingerprint: String = id, status: ImportStatus = ImportStatus.PENDING, at: Instant = now) =
        ImportItemEntity(id, fingerprint, "id.dana", at, 10_000, Direction.OUT, "Warung", null, null, null, status, "raw $id", null, at, at)

    @Test fun duplicateFingerprintIsIgnored() = runTest {
        assertEquals(true, db.importDao().insert(item("a", "same")) > 0)
        assertEquals(-1L, db.importDao().insert(item("b", "same")))
        assertEquals(1, db.importDao().pending().size)
    }

    @Test fun finishSetsStatusAndClearsRawText() = runTest {
        db.importDao().insert(item("a"))
        assertEquals(1, db.importDao().finish(listOf("a"), ImportStatus.SAVED, "tx1", now))
        val saved = db.importDao().item("a")!!
        assertEquals(ImportStatus.SAVED, saved.status)
        assertEquals("tx1", saved.transactionId)
        assertNull(saved.rawText)
        assertEquals(0, db.importDao().finish(listOf("a"), ImportStatus.DISCARDED, null, now))
    }

    @Test fun samplesKeepOnlyTheNewest() = runTest {
        repeat(60) { i -> db.importDao().insertSample(UnparsedSampleEntity("s$i", "id.dana", now.plusSeconds(i.toLong()), "t$i", "no-amount")) }
        db.importDao().trimSamples(UnparsedSampleEntity.KEEP)
        val rows = db.importDao().observeSamples().first()
        assertEquals(50, rows.size)
        assertEquals("s59", rows.first().id)
        assertEquals("s10", rows.last().id)
    }

    @Test fun cleanupDeletesOnlyOldFinishedAndExpiresOldPending() = runTest {
        val old = now.minusSeconds(100L * 86_400)
        db.importDao().insert(item("done-old", status = ImportStatus.SAVED, at = old))
        db.importDao().insert(item("pending-old", at = old))
        db.importDao().insert(item("pending-new"))
        assertEquals(1, db.importDao().deleteFinishedBefore(now.minusSeconds(30L * 86_400)))
        assertEquals(1, db.importDao().expirePendingBefore(now.minusSeconds(60L * 86_400), now))
        assertEquals(ImportStatus.EXPIRED, db.importDao().item("pending-old")!!.status)
        assertEquals(listOf("pending-new"), db.importDao().pending().map { it.id })
    }

    @Test fun lastCategoryForNoteIgnoresCaseAndTakesNewest() = runTest {
        val ledger = LedgerRepository(db, fixedClock(LocalDate.of(2026, 10, 9)))
        ledger.save(TxDraft(TxType.EXPENSE, LocalDate.of(2026, 10, 1), listOf(LineDraft("wallet-main", "cat-food", -10_000)), note = "Warung Bu Ani"))
        ledger.save(TxDraft(TxType.EXPENSE, LocalDate.of(2026, 10, 5), listOf(LineDraft("wallet-main", "cat-groceries", -20_000)), note = "warung bu ani"))
        assertEquals("cat-groceries", db.ledgerDao().lastCategoryForNote("WARUNG BU ANI", "EXPENSE"))
        assertNull(db.ledgerDao().lastCategoryForNote("Tidak ada", "EXPENSE"))
        assertNull(db.ledgerDao().lastCategoryForNote("Warung Bu Ani", "INCOME"))
    }
}

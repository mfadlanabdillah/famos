package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.ImportStatus
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.Direction
import id.famos.app.core.domain.ImportCandidate
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class ImportRepositoryTest {
    private lateinit var db: FamosDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var repo: ImportRepository
    private val clock = fixedClock(LocalDate.of(2026, 10, 9))
    private val t0 = Instant.parse("2026-10-09T03:00:00Z")

    @Before fun setUp() {
        db = inMemoryDb()
        ledger = LedgerRepository(db, clock)
        repo = ImportRepository(db, ledger, clock)
    }

    @After fun tearDown() = db.close()

    private suspend fun wallet(id: String): String {
        val now = Instant.now(clock)
        ledger.saveWallet(WalletEntity(id = id, name = id, type = WalletType.EWALLET, icon = "📱", openingDate = LocalDate.of(2026, 1, 1), createdAt = now, updatedAt = now))
        return id
    }

    private suspend fun add(text: String, amount: Long, dir: Direction, party: String?, wallet: String?, minutes: Long = 0, pkg: String = "id.dana") =
        repo.add(pkg, t0.plusSeconds(minutes * 60), text, ImportCandidate(amount, dir, party), wallet)

    @Test fun addQueuesPendingAndIgnoresTheSameNotification() = runTest {
        assertTrue(add("t1", 10_000, Direction.OUT, "Warung", "wallet-main"))
        assertFalse(add("t1", 10_000, Direction.OUT, "Warung", "wallet-main"))
        assertEquals(1, repo.observeRows().first().size)
    }

    @Test fun categoryIsGuessedFromAnEarlierTransactionWithTheSameNote() = runTest {
        ledger.save(TxDraft(TxType.EXPENSE, LocalDate.of(2026, 10, 1), listOf(LineDraft("wallet-main", "cat-food", -5_000)), note = "Warung Bu Ani"))
        add("t1", 10_000, Direction.OUT, "warung bu ani", "wallet-main")
        assertEquals("cat-food", repo.observeRows().first().single().categoryId)
    }

    @Test fun oppositeNotificationsBecomeOneTransferAndCanBeSplit() = runTest {
        val gopay = wallet("wallet-gopay")
        add("out", 100_000, Direction.OUT, "GoPay", "wallet-main")
        add("in", 100_000, Direction.IN, null, gopay, minutes = 2)
        val row = repo.observeRows().first().single()
        assertTrue(row.isTransfer)
        assertEquals("wallet-main", row.walletId)
        assertEquals(gopay, row.toWalletId)
        repo.split(row.id)
        val rows = repo.observeRows().first()
        assertEquals(2, rows.size)
        assertTrue(rows.none { it.isTransfer })
    }

    @Test fun discardClearsRawTextAndRemovesFromQueue() = runTest {
        add("secret text", 10_000, Direction.OUT, "Warung", "wallet-main")
        val id = repo.observeRows().first().single().id
        repo.discard(id)
        assertTrue(repo.observeRows().first().isEmpty())
        val item = db.importDao().item(id)!!
        assertEquals(ImportStatus.DISCARDED, item.status)
        assertNull(item.rawText)
    }

    @Test fun saveAllReadySavesRowsWithACategoryAndSkipsTheRest() = runTest {
        ledger.save(TxDraft(TxType.EXPENSE, LocalDate.of(2026, 10, 1), listOf(LineDraft("wallet-main", "cat-food", -5_000)), note = "Warung"))
        add("known", 10_000, Direction.OUT, "Warung", "wallet-main")
        add("unknown", 20_000, Direction.OUT, "Toko Baru", "wallet-main", minutes = 30)
        assertEquals(1, repo.saveAllReady())
        val left = repo.observeRows().first().single()
        assertEquals("Toko Baru", left.counterparty)
        val saved = db.ledgerDao().allTransactions().filter { it.source == TxSource.IMPORT }
        assertEquals(1, saved.size)
        assertEquals("Warung", saved.single().note)
        assertEquals(-10_000L, db.ledgerDao().lines(saved.single().id).single().amount)
    }

    @Test fun transferRowSavesAsOneTransferWithTwoLines() = runTest {
        val gopay = wallet("wallet-gopay")
        add("out", 100_000, Direction.OUT, "GoPay", "wallet-main")
        add("in", 100_000, Direction.IN, null, gopay, minutes = 1)
        assertEquals(1, repo.saveAllReady())
        val tx = db.ledgerDao().allTransactions().single { it.source == TxSource.IMPORT }
        assertEquals(TxType.TRANSFER, tx.type)
        assertEquals(listOf(-100_000L, 100_000L), db.ledgerDao().lines(tx.id).map { it.amount })
        assertTrue(repo.observeRows().first().isEmpty())
    }

    @Test fun markSavedTwiceOnlyCountsOnce() = runTest {
        add("t", 10_000, Direction.OUT, "Warung", "wallet-main")
        val ids = repo.observeRows().first().single().ids
        assertEquals(1, repo.markSaved(ids, "tx"))
        assertEquals(0, repo.markSaved(ids, "tx"))
    }

    @Test fun cleanupRemovesOldFinishedAndExpiresOldPending() = runTest {
        val oldClock = fixedClock(LocalDate.of(2026, 6, 1))
        val old = ImportRepository(db, ledger, oldClock)
        old.add("id.dana", Instant.parse("2026-06-01T00:00:00Z"), "old", ImportCandidate(1_000, Direction.OUT, "A"), null)
        old.add("id.dana", Instant.parse("2026-06-01T00:10:00Z"), "old2", ImportCandidate(2_000, Direction.OUT, "B"), null)
        val rows = old.observeRows().first()
        val discarded = rows.last().id
        val expiring = rows.first().id
        old.discard(discarded)
        repo.cleanup()
        assertNull(db.importDao().item(discarded))
        assertEquals(ImportStatus.EXPIRED, db.importDao().item(expiring)!!.status)
        assertTrue(repo.observeRows().first().isEmpty())
    }

    @Test fun samplesAreStoredAndCapped() = runTest {
        repeat(55) { repo.addSample("id.dana", t0.plusSeconds(it.toLong()), "t$it", "no-amount") }
        assertEquals(50, repo.observeSamples().first().size)
        repo.clearSamples()
        assertTrue(repo.observeSamples().first().isEmpty())
    }
}

package id.famos.app.core.sync

import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.WalletType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

/** Writes rejected by the server rules (before they were republished) reach the partner once rules allow them. */
@RunWith(RobolectricTestRunner::class)
class SyncRepairTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()

    private fun wallet(id: String, name: String) =
        WalletEntity(id, name, WalletType.BANK, "🏦", 1_000_000, LocalDate.of(2026, 9, 1), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test fun rejectedWalletIsResentByManualSync() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        server.deny(SyncCollection.WALLETS)
        LedgerRepository(a.db, a.clock, a.sync).saveWallet(wallet("bca", "BCA"))
        a.bills.save(id.famos.app.core.db.BillEntity(id = "pln", name = "PLN", amount = 1, firstDueDate = LocalDate.of(2026, 10, 1), intervalMonths = 1, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH))

        // Other collections keep syncing; the error names the fix.
        val error = runCatching { b.sync.syncOnce() }.exceptionOrNull()
        assertTrue(error != null)
        assertEquals("PLN", b.db.billDao().get("pln")!!.name)
        assertTrue(b.sync.status.value.error!!.contains("Rules Firestore perlu dipublish ulang"))
        assertNull(b.db.ledgerDao().wallet("bca"))

        server.allowAll()
        a.sync.syncOnce()
        b.sync.syncOnce()
        assertEquals("BCA", b.db.ledgerDao().wallet("bca")!!.name)
        assertNull(b.sync.status.value.error)
        a.close(); b.close()
    }

    /** Room runs on its own threads: advance virtual time (listener backoff) and give real time until [done]. */
    private suspend fun kotlinx.coroutines.test.TestScope.await(done: suspend () -> Boolean) {
        repeat(200) {
            if (done()) return
            advanceTimeBy(1_000)
            runCurrent()
            Thread.sleep(10)
        }
        throw AssertionError("condition not met")
    }

    @Test fun failedListenerRetriesAndRepairs() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        server.deny(SyncCollection.WALLETS)
        LedgerRepository(a.db, a.clock, a.sync).saveWallet(wallet("gopay", "GoPay"))
        a.sync.start(backgroundScope)
        b.sync.start(backgroundScope)
        await { a.sync.status.value.error != null }

        server.allowAll()
        await { b.db.ledgerDao().wallet("gopay") != null }
        assertEquals("GoPay", b.db.ledgerDao().wallet("gopay")!!.name)
        await { a.sync.status.value.error == null }
        a.sync.stop(); b.sync.stop()
        a.close(); b.close()
    }

    @Test fun rejectedEditIsResentAndWins() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        a.sync.uploadAll()
        b.sync.syncOnce()
        server.deny(SyncCollection.CATEGORIES)
        val food = a.db.ledgerDao().category("cat-food")!!
        a.clock = id.famos.app.testutil.fixedClock(LocalDate.of(2030, 1, 1))
        LedgerRepository(a.db, a.clock, a.sync).saveCategory(food.copy(name = "Makan & jajan"))
        server.allowAll()
        a.sync.syncOnce()
        assertEquals("Makan & jajan", a.db.ledgerDao().category("cat-food")!!.name)
        b.sync.syncOnce()
        assertEquals("Makan & jajan", b.db.ledgerDao().category("cat-food")!!.name)
        a.close(); b.close()
    }

    @Test fun partialDocumentFromRejectedCreateIsCompleted() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Syafira"); b.join("u2", "Fadlan")
        val ledger = LedgerRepository(a.db, a.clock, a.sync)
        server.deny(SyncCollection.WALLETS)
        ledger.saveWallet(wallet("bibit", "Tabungan Bibit"))
        server.allowAll()
        // Editing only the opening balance sends just the changed fields: the server now holds a partial document.
        LedgerRepository(a.db, id.famos.app.testutil.fixedClock(LocalDate.of(2026, 9, 28)), a.sync)
            .saveWallet(a.db.ledgerDao().wallet("bibit")!!.copy(openingBalance = 2_300_000))
        val partial = server.collection("h1", SyncCollection.WALLETS).single { it.id == "bibit" }.data
        assertEquals(setOf("openingBalance", "updatedAt"), partial.keys)
        b.sync.syncOnce()
        assertNull(b.db.ledgerDao().wallet("bibit"))

        a.sync.syncOnce()
        b.sync.syncOnce()
        val w = b.db.ledgerDao().wallet("bibit")!!
        assertEquals("Tabungan Bibit", w.name)
        assertEquals(2_300_000L, w.openingBalance)
        a.close(); b.close()
    }
}

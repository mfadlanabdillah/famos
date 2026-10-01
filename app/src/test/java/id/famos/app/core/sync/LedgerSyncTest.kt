package id.famos.app.core.sync

import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class LedgerSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()

    @Test fun twoPhonesAgreeOnBalances() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        val la = LedgerRepository(a.db, a.clock, a.sync)
        val lb = LedgerRepository(b.db, b.clock, b.sync)
        val today = LocalDate.now(a.clock)
        a.sync.uploadAll()
        la.saveWallet(WalletEntity("bca", "BCA", WalletType.BANK, "🏦", 1_000_000, today, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH))
        b.sync.syncOnce()

        a.remote.online = false
        b.remote.online = false
        la.save(TxDraft(TxType.TRANSFER, today, listOf(LineDraft("bca", null, -300_000), LineDraft(LedgerSeed.MAIN_WALLET, null, 300_000))))
        lb.save(TxDraft(TxType.EXPENSE, today, listOf(LineDraft("bca", "cat-food", -45_000))))
        a.remote.online = true
        b.remote.online = true
        a.sync.syncOnce()
        b.sync.syncOnce()

        val ba = la.observeBalances().first().associate { it.wallet.id to it.balance }
        val bb = lb.observeBalances().first().associate { it.wallet.id to it.balance }
        assertEquals(ba, bb)
        assertEquals(655_000L, ba.getValue("bca"))
        assertEquals(300_000L, ba.getValue(LedgerSeed.MAIN_WALLET))
        val doc = server.collection("h1", SyncCollection.TRANSACTIONS).first { it.data["type"] == "TRANSFER" }.data
        assertEquals(2, (doc["lines"] as List<*>).size)
        assertEquals("Rina", b.db.ledgerDao().allTransactions().first { it.type == TxType.EXPENSE }.updatedByName)
        a.close(); b.close()
    }
}

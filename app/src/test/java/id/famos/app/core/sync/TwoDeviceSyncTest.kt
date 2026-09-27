package id.famos.app.core.sync

import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.stockItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class TwoDeviceSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()

    @Test fun offlineEditsToDifferentFieldsBothSurvive() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        val original = bill(name = "Listrik", amount = 300_000)
        a.bills.save(original)
        b.sync.syncOnce()

        a.remote.online = false
        b.remote.online = false
        a.bills.save(a.bills.get(original.id)!!.copy(amount = 350_000))
        b.bills.save(b.bills.get(original.id)!!.copy(name = "Listrik PLN"))
        a.remote.online = true
        b.remote.online = true
        a.sync.syncOnce()
        b.sync.syncOnce()

        listOf(a, b).forEach { d ->
            val merged = d.bills.get(original.id)!!
            assertEquals("Listrik PLN", merged.name)
            assertEquals(350_000L, merged.amount)
        }
        a.close(); b.close()
    }

    @Test fun concurrentOfflineRefillsKeepLatestDate() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        val gas = stockItem(lastRefillDate = LocalDate.of(2026, 9, 1))
        a.stock.create(gas)
        b.sync.syncOnce()

        a.remote.online = false
        b.remote.online = false
        b.stock.refill(gas.id, LocalDate.of(2026, 9, 12), null, null)
        a.stock.refill(gas.id, LocalDate.of(2026, 9, 10), null, null) // written last, older date
        b.remote.online = true
        a.remote.online = true
        a.sync.syncOnce()
        b.sync.syncOnce()
        a.sync.syncOnce()

        listOf(a, b).forEach { d ->
            assertEquals(LocalDate.of(2026, 9, 12), d.stock.get(gas.id)!!.lastRefillDate)
            assertEquals(3, d.stock.refillDates(gas.id).size)
        }
        a.close(); b.close()
    }

    @Test fun paymentAndDeleteReachPartner() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root, fixedClock(LocalDate.of(2026, 9, 27)))
        a.join("u1", "Fadlan"); b.join("u2", "Rina")
        val ipl = bill(name = "IPL", firstDueDate = LocalDate.of(2026, 9, 10))
        a.bills.save(ipl)
        b.sync.syncOnce()
        b.bills.markPaid(ipl.id, LocalDate.of(2026, 9, 9), 250_000, null, null)
        a.sync.syncOnce()
        assertEquals(LocalDate.of(2026, 10, 10), a.bills.activeDue(a.bills.get(ipl.id)!!))
        assertEquals("Rina", a.db.recordDao().all().single().updatedByName)

        a.bills.softDelete(ipl.id)
        b.sync.syncOnce()
        assertEquals(null, b.db.billDao().active().firstOrNull())
        a.close(); b.close()
    }
}

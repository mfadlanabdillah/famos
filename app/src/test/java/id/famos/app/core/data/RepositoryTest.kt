package id.famos.app.core.data

import id.famos.app.core.db.FamosDatabase
import id.famos.app.testutil.asset
import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private lateinit var db: FamosDatabase
    private val clock = fixedClock(LocalDate.of(2026, 5, 1))
    private lateinit var bills: BillRepository
    private lateinit var assets: AssetRepository
    private lateinit var records: RecordRepository

    @Before fun setUp() {
        db = inMemoryDb()
        bills = BillRepository(db, clock)
        assets = AssetRepository(db, clock)
        records = RecordRepository(db, clock)
    }

    @After fun tearDown() = db.close()

    @Test fun markPaidClosesCyclesInOrderAndDeleteReopens() = runTest {
        val b = bill()
        bills.save(b)
        assertEquals(LocalDate.of(2026, 1, 10), bills.activeDue(b))
        bills.markPaid(b.id, LocalDate.of(2026, 1, 9), 350_000, null, null)
        assertEquals(LocalDate.of(2026, 2, 10), bills.activeDue(b))
        bills.markPaid(b.id, LocalDate.of(2026, 2, 9), 350_000, null, null)
        assertEquals(LocalDate.of(2026, 3, 10), bills.activeDue(b))

        val feb = records.observeFor(b.id).first().first { it.periodDueDate == LocalDate.of(2026, 2, 10) }
        records.softDelete(feb.id)
        assertEquals(LocalDate.of(2026, 2, 10), bills.activeDue(b))
    }

    @Test fun completeServiceResetsServiceDateAndKm() = runTest {
        val a = asset(currentKm = 12_000, lastServiceKm = 10_000, intervalKm = 5_000)
        assets.save(a)
        assets.completeService(a.id, LocalDate.of(2026, 4, 30), 12_500, 150_000, "Ganti oli", null)
        val updated = assets.get(a.id)!!
        assertEquals(LocalDate.of(2026, 4, 30), updated.lastServiceDate)
        assertEquals(12_500, updated.lastServiceKm)
        assertEquals(12_500, updated.currentKm)
        val history = records.observeFor(a.id).first()
        assertEquals(1, history.size)
        assertEquals(LocalDate.of(2026, 9, 1), history.single().periodDueDate)
    }

    @Test fun updateKmRejectsDecrease() = runTest {
        val a = asset(currentKm = 12_000)
        assets.save(a)
        assets.updateKm(a.id, 12_100)
        val error = runCatching { assets.updateKm(a.id, 11_000) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("Km tidak boleh turun", error!!.message)
        assertEquals(12_100, assets.get(a.id)!!.currentKm)
    }

    @Test fun softDeletedHiddenFromLists() = runTest {
        val a = asset()
        val b = bill()
        assets.save(a)
        bills.save(b)
        assets.softDelete(a.id)
        bills.softDelete(b.id)
        assertTrue(assets.observeAll().first().isEmpty())
        assertTrue(bills.observeAll().first().isEmpty())
        assertEquals(1, db.assetDao().all().size)
    }
}

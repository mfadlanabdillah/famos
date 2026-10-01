package id.famos.app.core.backup

import androidx.test.core.app.ApplicationProvider
import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.photo.PhotoStore
import id.famos.app.testutil.asset
import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import id.famos.app.testutil.stockItem
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {
    private val clock = fixedClock(LocalDate.of(2026, 5, 1))
    private val photos = PhotoStore(ApplicationProvider.getApplicationContext())
    private lateinit var source: FamosDatabase
    private lateinit var target: FamosDatabase

    @Before fun setUp() {
        source = inMemoryDb()
        target = inMemoryDb()
    }

    @After fun tearDown() {
        source.close()
        target.close()
    }

    private fun manager(db: FamosDatabase) = BackupManager(db, photos, clock, "test", File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "snapshots"))

    private suspend fun seed(): ByteArray {
        val assets = AssetRepository(source, clock)
        val bills = BillRepository(source, clock)
        val a = asset(currentKm = 1000, lastServiceKm = 500, intervalKm = 2000)
        val b = bill()
        assets.save(a)
        bills.save(b)
        val photoFile = File(photos.dir, "p1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        bills.markPaid(b.id, LocalDate.of(2026, 1, 9), 350_000, "lunas", "photos/${photoFile.name}")
        assets.completeService(a.id, LocalDate.of(2026, 4, 1), 1200, null, null, null)
        val deleted = bill(name = "Lama")
        bills.save(deleted)
        bills.softDelete(deleted.id)
        StockRepository(source, clock).create(stockItem())
        id.famos.app.core.data.BudgetRepository(source, clock).setLimit("cat-food", java.time.YearMonth.of(2026, 5), 2_000_000, false)
        id.famos.app.core.data.ReportRepository(source, clock, id.famos.app.core.data.BudgetRepository(source, clock)).let {
            it.addNote(java.time.YearMonth.of(2026, 5), "Nabung 2 jt", "Rina")
            it.setDiscussed(java.time.YearMonth.of(2026, 5), "Rina")
        }
        return ByteArrayOutputStream().also { manager(source).export(it) }.toByteArray()
    }

    @Test fun exportImportRoundTrip() = runTest {
        val zip = seed()
        val manifest = manager(target).inspect(ByteArrayInputStream(zip)).getOrThrow()
        assertEquals(BackupManager.SCHEMA_VERSION, manifest.schemaVersion)
        assertEquals(1, manifest.assets)
        assertEquals(1, manifest.bills)
        assertEquals(3, manifest.records)
        assertEquals(1, manifest.stockItems)

        File(photos.dir, "p1.jpg").delete()
        manager(target).import(ByteArrayInputStream(zip)).getOrThrow()

        assertEquals(source.assetDao().all().toSet(), target.assetDao().all().toSet())
        assertEquals(source.billDao().all().toSet(), target.billDao().all().toSet())
        assertEquals(source.recordDao().all().toSet(), target.recordDao().all().toSet())
        assertEquals(source.stockDao().all().toSet(), target.stockDao().all().toSet())
        assertEquals(source.ledgerDao().allTransactions().toSet(), target.ledgerDao().allTransactions().toSet())
        assertEquals(source.ledgerDao().allLines().toSet(), target.ledgerDao().allLines().toSet())
        assertEquals(source.ledgerDao().allWallets().toSet(), target.ledgerDao().allWallets().toSet())
        assertEquals(source.budgetDao().all().toSet(), target.budgetDao().all().toSet())
        assertEquals(1, target.budgetDao().all().size)
        assertEquals(source.reportDao().allReviews().toSet(), target.reportDao().allReviews().toSet())
        assertEquals("Nabung 2 jt", target.reportDao().allNotes().single().text)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), File(photos.dir, "p1.jpg").readBytes())
    }

    @Test fun corruptZipLeavesDataUntouched() = runTest {
        BillRepository(target, clock).save(bill(name = "Tetap"))
        val result = manager(target).import(ByteArrayInputStream("not a zip".toByteArray()))
        assertTrue(result.isFailure)
        assertEquals("File backup tidak valid", result.exceptionOrNull()!!.message)
        assertEquals(listOf("Tetap"), target.billDao().all().map { it.name })
    }

    @Test fun newerSchemaRejected() = runTest {
        BillRepository(target, clock).save(bill(name = "Tetap"))
        val zip = zipOf(
            "manifest.json" to """{"schemaVersion":99,"appVersion":"x","exportedAt":"2026-01-01T00:00:00Z","assets":0,"bills":0,"records":0}""",
            "data.json" to """{"assets":[],"bills":[],"records":[]}""",
        )
        val result = manager(target).import(ByteArrayInputStream(zip))
        assertEquals("Backup dari versi aplikasi lebih baru", result.exceptionOrNull()!!.message)
        assertEquals(1, target.billDao().all().size)
    }

    @Test fun importsV1Backup() = runTest {
        val zip = zipOf(
            "manifest.json" to """{"schemaVersion":1,"appVersion":"0.1.0","exportedAt":"2026-01-01T00:00:00Z","assets":0,"bills":1,"records":0}""",
            "data.json" to """{"assets":[],"bills":[{"id":"b1","name":"Listrik","amount":350000,"firstDueDate":"2026-01-10","intervalMonths":1,"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"}],"records":[]}""",
        )
        manager(target).import(ByteArrayInputStream(zip)).getOrThrow()
        assertEquals(listOf("Listrik"), target.billDao().all().map { it.name })
        assertEquals(0, target.stockDao().all().size)
        assertEquals(12, target.ledgerDao().allCategories().size)
        assertEquals(listOf("wallet-main"), target.ledgerDao().allWallets().map { it.id })
    }

    @Test fun importsV2BackupAndBackfillsLedger() = runTest {
        val zip = zipOf(
            "manifest.json" to """{"schemaVersion":2,"appVersion":"0.2.0","exportedAt":"2026-01-01T00:00:00Z","assets":0,"bills":1,"records":1}""",
            "data.json" to """{"assets":[],"bills":[{"id":"b1","name":"Listrik","amount":350000,"firstDueDate":"2026-01-10","intervalMonths":1,"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"}],
              "records":[{"id":"r1","refType":"BILL","refId":"b1","periodDueDate":"2026-01-10","doneAt":"2026-01-09","amount":350000,"createdAt":"2026-01-09T00:00:00Z","updatedAt":"2026-01-09T00:00:00Z"}],"stockItems":[]}""",
        )
        manager(target).import(ByteArrayInputStream(zip)).getOrThrow()
        assertEquals("tx-r1", target.recordDao().all().single().transactionId)
        assertEquals(-350_000L, target.ledgerDao().balance("wallet-main", java.time.LocalDate.of(2026, 12, 31)))
    }

    @Test fun zipSlipRejected() = runTest {
        val zip = zipOf(
            "manifest.json" to """{"schemaVersion":1,"appVersion":"x","exportedAt":"2026-01-01T00:00:00Z","assets":0,"bills":0,"records":0}""",
            "data.json" to """{"assets":[],"bills":[],"records":[]}""",
            "photos/../../evil.txt" to "x",
        )
        assertEquals("File backup tidak valid", manager(target).import(ByteArrayInputStream(zip)).exceptionOrNull()!!.message)
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray = ByteArrayOutputStream().also { bos ->
        ZipOutputStream(bos).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()
}

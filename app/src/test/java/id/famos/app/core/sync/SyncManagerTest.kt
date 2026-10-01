package id.famos.app.core.sync

import id.famos.app.testutil.bill
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class SyncManagerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()

    @Test fun localModeSendsNothing() = runTest {
        val d = SyncTestDevice(server, backgroundScope, tmp.root)
        d.sync.load()
        d.bills.save(bill())
        assertTrue(d.remote.log.isEmpty())
        assertNull(d.bills.observeAllOnce().single().updatedBy)
        d.close()
    }

    @Test fun newDocFullThenChangedFieldsOnly() = runTest {
        val d = SyncTestDevice(server, backgroundScope, tmp.root)
        d.join("u1", "Fadlan")
        val b = bill(amount = 100)
        d.bills.save(b)
        d.bills.save(d.bills.get(b.id)!!.copy(amount = 200))
        assertNull(d.remote.log[0].fields)
        assertEquals(setOf("amount"), d.remote.log[1].fields!! - "updatedAt")
        val doc = server.docs.getValue("h1/bills/${b.id}")
        assertEquals(200L, (doc["amount"] as Number).toLong())
        assertEquals("Fadlan", doc["updatedByName"])
        d.close()
    }

    @Test fun photoPathNeverSent() = runTest {
        val d = SyncTestDevice(server, backgroundScope, tmp.root)
        d.join("u1", "Fadlan")
        val b = bill()
        d.bills.save(b)
        d.bills.markPaid(b.id, LocalDate.of(2026, 1, 10), 1, null, "photos/x.jpg")
        val record = server.collection("h1", SyncCollection.RECORDS).single().data
        assertFalse(record.containsKey("photoPath"))
        assertEquals(true, record["hasPhoto"])
        assertEquals("Fadlan", record["photoOwnerName"])
        d.close()
    }

    @Test fun remoteApplyDoesNotEcho() = runTest {
        val a = SyncTestDevice(server, backgroundScope, tmp.root)
        val b = SyncTestDevice(server, backgroundScope, tmp.root)
        a.join("u1", "Fadlan")
        b.join("u2", "Rina")
        a.bills.save(bill(name = "IPL"))
        b.sync.syncOnce()
        assertEquals(listOf("IPL"), b.db.billDao().all().map { it.name })
        // Nothing received is echoed back (B only sends its own default wallet/categories the server lacked).
        assertTrue(b.remote.log.none { it.collection == SyncCollection.BILLS })
        a.close(); b.close()
    }

    @Test fun uploadAllIncludesDeleted() = runTest {
        val d = SyncTestDevice(server, backgroundScope, tmp.root)
        d.sync.load()
        val keep = bill(name = "Keep")
        val gone = bill(name = "Gone")
        d.bills.save(keep)
        d.bills.save(gone)
        d.bills.softDelete(gone.id)
        d.join("u1", "Fadlan")
        d.sync.uploadAll()
        val names = server.collection("h1", SyncCollection.BILLS).map { it.data["name"] }.toSet()
        assertEquals(setOf("Keep", "Gone"), names)
        assertTrue(server.collection("h1", SyncCollection.BILLS).single { it.data["name"] == "Gone" }.data["deletedAt"] != null)
        d.close()
    }
}

private suspend fun id.famos.app.core.data.BillRepository.observeAllOnce() = observeAll().first()

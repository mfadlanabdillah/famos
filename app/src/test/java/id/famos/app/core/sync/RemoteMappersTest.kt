package id.famos.app.core.sync

import id.famos.app.core.db.RecordEntity
import id.famos.app.core.domain.RefType
import id.famos.app.testutil.asset
import id.famos.app.testutil.bill
import id.famos.app.testutil.stockItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RemoteMappersTest {
    private val t = Instant.parse("2026-09-27T01:00:00Z")

    @Test fun roundTrips() {
        val a = asset(currentKm = 12000, lastServiceKm = 10000, intervalKm = 2000).copy(plate = "B 1", updatedBy = "u1", updatedByName = "Fadlan")
        assertEquals(a, RemoteMappers.asset(a.id, RemoteMappers.toRemote(a)))
        val b = bill().copy(accountRef = "123", deletedAt = t)
        assertEquals(b, RemoteMappers.bill(b.id, RemoteMappers.toRemote(b)))
        val s = stockItem().copy(snoozedUntil = LocalDate.of(2026, 10, 1))
        assertEquals(s, RemoteMappers.stock(s.id, RemoteMappers.toRemote(s)))
        val r = record(photoPath = null)
        assertEquals(r, RemoteMappers.record(r.id, RemoteMappers.toRemote(r), local = null))
    }

    @Test fun photoPathIsLocalOnly() {
        val r = record(photoPath = "photos/p.jpg")
        val remote = RemoteMappers.toRemote(r)
        assertFalse(remote.containsKey("photoPath"))
        assertEquals(true, remote["hasPhoto"])
        assertEquals(null, RemoteMappers.record(r.id, remote, local = null).photoPath)
        assertEquals("photos/p.jpg", RemoteMappers.record(r.id, remote, local = r).photoPath)
    }

    @Test fun firestoreNumbersAreLongs() {
        val a = asset(intervalMonths = 6, currentKm = 5)
        val remote = RemoteMappers.toRemote(a).mapValues { (_, v) -> if (v is Int) v.toLong() else v }
        assertEquals(a, RemoteMappers.asset(a.id, remote))
    }

    @Test fun diffFields() {
        val old = RemoteMappers.toRemote(bill(name = "Listrik", amount = 1))
        val new = old + mapOf("amount" to 2L, "updatedAt" to 99L)
        assertEquals(setOf("amount", "updatedAt"), RemoteMappers.diffFields(old, new))
        assertEquals(emptySet<String>(), RemoteMappers.diffFields(old, old))
    }

    private fun record(photoPath: String?) = RecordEntity(
        refType = RefType.BILL, refId = "b1", periodDueDate = LocalDate.of(2026, 9, 10), doneAt = LocalDate.of(2026, 9, 9),
        amount = 350_000, note = "n", photoPath = photoPath, createdAt = t, updatedAt = t,
        hasPhoto = photoPath != null, photoOwnerName = "Fadlan", updatedBy = "u1", updatedByName = "Fadlan",
    )
}

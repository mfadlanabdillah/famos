package id.famos.app.core.sync

import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.RefType
import java.time.Instant
import java.time.LocalDate

/** Firestore collections under households/{hid}. */
enum class SyncCollection(val path: String) { ASSETS("assets"), BILLS("bills"), STOCK("stock"), RECORDS("records") }

/**
 * Converts entities to Firestore maps and back. Dates are ISO strings, instants epoch millis,
 * enums names. `photoPath` is local-only and never leaves the device.
 */
object RemoteMappers {
    fun toRemote(a: AssetEntity): Map<String, Any?> = mapOf(
        "name" to a.name, "type" to a.type.name, "plate" to a.plate,
        "lastServiceDate" to a.lastServiceDate.toString(), "intervalMonths" to a.intervalMonths,
        "currentKm" to a.currentKm, "lastServiceKm" to a.lastServiceKm, "intervalKm" to a.intervalKm, "note" to a.note,
    ) + meta(a.createdAt, a.updatedAt, a.deletedAt, a.updatedBy, a.updatedByName)

    fun toRemote(b: BillEntity): Map<String, Any?> = mapOf(
        "name" to b.name, "amount" to b.amount, "firstDueDate" to b.firstDueDate.toString(),
        "intervalMonths" to b.intervalMonths, "accountRef" to b.accountRef, "penaltyNote" to b.penaltyNote, "note" to b.note,
    ) + meta(b.createdAt, b.updatedAt, b.deletedAt, b.updatedBy, b.updatedByName)

    fun toRemote(s: StockItemEntity): Map<String, Any?> = mapOf(
        "name" to s.name, "icon" to s.icon, "estimateDays" to s.estimateDays,
        "lastRefillDate" to s.lastRefillDate.toString(), "snoozedUntil" to s.snoozedUntil?.toString(), "note" to s.note,
    ) + meta(s.createdAt, s.updatedAt, s.deletedAt, s.updatedBy, s.updatedByName)

    fun toRemote(r: RecordEntity): Map<String, Any?> = mapOf(
        "refType" to r.refType.name, "refId" to r.refId, "periodDueDate" to r.periodDueDate.toString(),
        "doneAt" to r.doneAt.toString(), "amount" to r.amount, "km" to r.km, "note" to r.note,
        "hasPhoto" to (r.hasPhoto || r.photoPath != null), "photoOwnerName" to r.photoOwnerName,
    ) + meta(r.createdAt, r.updatedAt, r.deletedAt, r.updatedBy, r.updatedByName)

    fun asset(id: String, m: Map<String, Any?>) = AssetEntity(
        id = id, name = m.str("name"), type = AssetType.valueOf(m.str("type")), plate = m.strOrNull("plate"),
        lastServiceDate = m.date("lastServiceDate"), intervalMonths = m.int("intervalMonths"),
        currentKm = m.intOrNull("currentKm"), lastServiceKm = m.intOrNull("lastServiceKm"), intervalKm = m.intOrNull("intervalKm"),
        note = m.strOrNull("note"), createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"),
        deletedAt = m.instantOrNull("deletedAt"), updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun bill(id: String, m: Map<String, Any?>) = BillEntity(
        id = id, name = m.str("name"), amount = m.long("amount"), firstDueDate = m.date("firstDueDate"),
        intervalMonths = m.int("intervalMonths"), accountRef = m.strOrNull("accountRef"), penaltyNote = m.strOrNull("penaltyNote"),
        note = m.strOrNull("note"), createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"),
        deletedAt = m.instantOrNull("deletedAt"), updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun stock(id: String, m: Map<String, Any?>) = StockItemEntity(
        id = id, name = m.str("name"), icon = m.str("icon"), estimateDays = m.int("estimateDays"),
        lastRefillDate = m.date("lastRefillDate"), snoozedUntil = m.strOrNull("snoozedUntil")?.let(LocalDate::parse),
        note = m.strOrNull("note"), createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"),
        deletedAt = m.instantOrNull("deletedAt"), updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    /** [local] keeps the device-only `photoPath` when the record already exists here. */
    fun record(id: String, m: Map<String, Any?>, local: RecordEntity?) = RecordEntity(
        id = id, refType = RefType.valueOf(m.str("refType")), refId = m.str("refId"),
        periodDueDate = m.date("periodDueDate"), doneAt = m.date("doneAt"), amount = m.longOrNull("amount"),
        km = m.intOrNull("km"), note = m.strOrNull("note"), photoPath = local?.photoPath,
        createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
        updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
        hasPhoto = m["hasPhoto"] as? Boolean ?: false, photoOwnerName = m.strOrNull("photoOwnerName"),
    )

    /** Keys whose values differ (numbers compared by value, so Int 5 == Long 5). */
    fun diffFields(old: Map<String, Any?>, new: Map<String, Any?>): Set<String> =
        (old.keys + new.keys).filterTo(mutableSetOf()) { norm(old[it]) != norm(new[it]) }

    private fun norm(v: Any?): Any? = if (v is Int) v.toLong() else v

    private fun meta(created: Instant, updated: Instant, deleted: Instant?, by: String?, byName: String?) = mapOf(
        "createdAt" to created.toEpochMilli(), "updatedAt" to updated.toEpochMilli(), "deletedAt" to deleted?.toEpochMilli(),
        "updatedBy" to by, "updatedByName" to byName,
    )

    private fun Map<String, Any?>.str(k: String) = this[k] as String
    private fun Map<String, Any?>.strOrNull(k: String) = this[k] as? String
    private fun Map<String, Any?>.long(k: String) = (this[k] as Number).toLong()
    private fun Map<String, Any?>.longOrNull(k: String) = (this[k] as? Number)?.toLong()
    private fun Map<String, Any?>.int(k: String) = (this[k] as Number).toInt()
    private fun Map<String, Any?>.intOrNull(k: String) = (this[k] as? Number)?.toInt()
    private fun Map<String, Any?>.date(k: String) = LocalDate.parse(str(k))
    private fun Map<String, Any?>.instant(k: String) = Instant.ofEpochMilli(long(k))
    private fun Map<String, Any?>.instantOrNull(k: String) = longOrNull(k)?.let(Instant::ofEpochMilli)
}

package id.famos.app.core.sync

import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BudgetLimitEntity
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.MonthNoteEntity
import id.famos.app.core.db.MonthReviewEntity
import id.famos.app.core.db.TransactionEntity
import id.famos.app.core.db.TransactionLineEntity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.RefType
import java.time.Instant
import java.time.LocalDate

/** Firestore collections under households/{hid}. */
enum class SyncCollection(val path: String) {
    ASSETS("assets"), BILLS("bills"), STOCK("stock"), RECORDS("records"),
    WALLETS("wallets"), CATEGORIES("categories"), TRANSACTIONS("transactions"), BUDGETS("budget_limits"),
    MONTH_REVIEWS("month_reviews"), MONTH_NOTES("month_notes"),
}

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
        "transactionId" to r.transactionId,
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
        transactionId = m.strOrNull("transactionId"),
    )

    fun toRemote(w: WalletEntity): Map<String, Any?> = mapOf(
        "name" to w.name, "type" to w.type.name, "icon" to w.icon, "openingBalance" to w.openingBalance,
        "openingDate" to w.openingDate.toString(), "archived" to w.archived, "sortOrder" to w.sortOrder,
    ) + meta(w.createdAt, w.updatedAt, w.deletedAt, w.updatedBy, w.updatedByName)

    fun toRemote(c: CategoryEntity): Map<String, Any?> = mapOf(
        "name" to c.name, "kind" to c.kind.name, "icon" to c.icon, "systemKey" to c.systemKey,
        "hidden" to c.hidden, "sortOrder" to c.sortOrder,
    ) + meta(c.createdAt, c.updatedAt, c.deletedAt, c.updatedBy, c.updatedByName)

    /** Header plus all lines in one document so a journal entry always syncs whole. */
    fun toRemote(t: TransactionEntity, lines: List<TransactionLineEntity>): Map<String, Any?> = mapOf(
        "type" to t.type.name, "date" to t.date.toString(), "note" to t.note, "source" to t.source.name,
        "lines" to lines.sortedBy { it.id }.map { l ->
            mapOf("id" to l.id, "walletId" to l.walletId, "categoryId" to l.categoryId, "amount" to l.amount, "memo" to l.memo)
        },
    ) + meta(t.createdAt, t.updatedAt, t.deletedAt, t.updatedBy, t.updatedByName)

    fun toRemote(b: BudgetLimitEntity): Map<String, Any?> = mapOf(
        "categoryId" to b.categoryId, "amount" to b.amount, "fromMonth" to b.fromMonth, "onlyThisMonth" to b.onlyThisMonth,
    ) + meta(b.createdAt, b.updatedAt, b.deletedAt, b.updatedBy, b.updatedByName)

    fun budget(id: String, m: Map<String, Any?>) = BudgetLimitEntity(
        id = id, categoryId = m.str("categoryId"), amount = m.long("amount"), fromMonth = m.str("fromMonth"),
        onlyThisMonth = m["onlyThisMonth"] as? Boolean ?: false,
        createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
        updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun toRemote(r: MonthReviewEntity): Map<String, Any?> = mapOf(
        "discussedAt" to r.discussedAt?.toEpochMilli(), "discussedBy" to r.discussedBy, "ai" to r.ai,
    ) + meta(r.createdAt, r.updatedAt, r.deletedAt, r.updatedBy, r.updatedByName)

    fun review(id: String, m: Map<String, Any?>) = MonthReviewEntity(
        id = id, discussedAt = m.instantOrNull("discussedAt"), discussedBy = m.strOrNull("discussedBy"), ai = m.strOrNull("ai"),
        createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
        updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun toRemote(n: MonthNoteEntity): Map<String, Any?> = mapOf(
        "month" to n.month, "text" to n.text, "achieved" to n.achieved, "authorName" to n.authorName,
    ) + meta(n.createdAt, n.updatedAt, n.deletedAt, n.updatedBy, n.updatedByName)

    fun note(id: String, m: Map<String, Any?>) = MonthNoteEntity(
        id = id, month = m.str("month"), text = m.str("text"), achieved = m["achieved"] as? Boolean, authorName = m.strOrNull("authorName"),
        createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
        updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun wallet(id: String, m: Map<String, Any?>) = WalletEntity(
        id = id, name = m.str("name"), type = WalletType.valueOf(m.str("type")), icon = m.str("icon"),
        openingBalance = m.long("openingBalance"), openingDate = m.date("openingDate"),
        archived = m["archived"] as? Boolean ?: false, sortOrder = m.intOrNull("sortOrder") ?: 0,
        createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
        updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun category(id: String, m: Map<String, Any?>) = CategoryEntity(
        id = id, name = m.str("name"), kind = CategoryKind.valueOf(m.str("kind")), icon = m.str("icon"),
        systemKey = m.strOrNull("systemKey"), hidden = m["hidden"] as? Boolean ?: false, sortOrder = m.intOrNull("sortOrder") ?: 0,
        createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
        updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
    )

    fun transaction(id: String, m: Map<String, Any?>): Pair<TransactionEntity, List<TransactionLineEntity>> {
        val tx = TransactionEntity(
            id = id, type = TxType.valueOf(m.str("type")), date = m.date("date"), note = m.strOrNull("note"),
            source = TxSource.valueOf(m.str("source")),
            createdAt = m.instant("createdAt"), updatedAt = m.instant("updatedAt"), deletedAt = m.instantOrNull("deletedAt"),
            updatedBy = m.strOrNull("updatedBy"), updatedByName = m.strOrNull("updatedByName"),
        )
        @Suppress("UNCHECKED_CAST")
        val lines = (m["lines"] as? List<Map<String, Any?>>).orEmpty().map { l ->
            TransactionLineEntity(
                id = l.str("id"), transactionId = id, walletId = l.str("walletId"), categoryId = l.strOrNull("categoryId"),
                amount = l.long("amount"), memo = l.strOrNull("memo"), date = tx.date, deletedAt = tx.deletedAt,
            )
        }
        return tx to lines
    }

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

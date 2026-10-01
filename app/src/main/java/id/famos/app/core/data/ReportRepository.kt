package id.famos.app.core.data

import id.famos.app.core.ai.BudgetAction
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.MonthNoteEntity
import id.famos.app.core.db.MonthReviewEntity
import id.famos.app.core.domain.MonthReportCalculator
import id.famos.app.core.domain.ReportNumbers
import id.famos.app.core.sync.NoSync
import id.famos.app.core.sync.SyncSink
import id.famos.app.core.sync.SyncedWrites
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** AI suggestion saved with the fingerprint of the numbers it was based on. */
@Serializable
data class SavedAdvice(
    val prose: String,
    val actions: List<BudgetAction>,
    val fingerprint: String,
    val model: String,
    val createdAt: String,
)

/** Everything the report screen shows for one month. */
data class MonthReport(
    val numbers: ReportNumbers,
    val categories: Map<String, CategoryEntity>,
    val budgets: List<BudgetRow>,
    /** Decisions written in the previous month's report, to be checked now. */
    val lastNotes: List<MonthNoteEntity>,
    /** Decisions written in this report, for the next month. */
    val notes: List<MonthNoteEntity>,
    val review: MonthReviewEntity?,
    val advice: SavedAdvice?,
    /** Budget limits of the following month, per category. */
    val nextLimits: Map<String, Long>,
) {
    val adviceStale: Boolean get() = advice != null && advice.fingerprint != numbers.fingerprint
    val hasData: Boolean get() = numbers.summary.income != 0L || numbers.summary.expense != 0L
    val discussed: Boolean get() = review?.discussedAt != null
}

/** Monthly report: numbers computed live from the ledger, talk outcomes (notes, discussed, AI) stored and synced. */
class ReportRepository(
    private val db: FamosDatabase,
    private val clock: Clock,
    private val budgets: BudgetRepository,
    sync: SyncSink = NoSync,
) {
    private val dao = db.reportDao()
    private val ledger = db.ledgerDao()
    private val writes = SyncedWrites(db, sync)

    fun today(): LocalDate = LocalDate.now(clock)

    private fun numbersFlow(month: YearMonth): Flow<Pair<ReportNumbers, Map<String, CategoryEntity>>> =
        combine(ledger.observeMonthCategoryTotals(month.minusMonths(3).atDay(1), month.atEndOfMonth()), ledger.observeCategories()) { totals, cats ->
            val byId = cats.associateBy { it.id }
            MonthReportCalculator.compute(month, totals, byId.mapValues { it.value.kind }) to byId
        }

    fun observe(month: YearMonth): Flow<MonthReport> {
        val talk = combine(
            dao.observeNotes(month.minusMonths(1).toString()),
            dao.observeNotes(month.toString()),
            dao.observeReview(month.toString()),
        ) { last, notes, review -> Triple(last, notes, review) }
        return combine(
            numbersFlow(month),
            budgets.observeMonth(month),
            db.budgetDao().observeLimits(month.plusMonths(1).toString()),
            talk,
        ) { (numbers, cats), budgetRows, next, (last, notes, review) ->
            MonthReport(
                numbers = numbers,
                categories = cats,
                budgets = budgetRows,
                lastNotes = last,
                notes = notes,
                review = review,
                advice = review?.ai?.let { runCatching { json.decodeFromString(SavedAdvice.serializer(), it) }.getOrNull() },
                nextLimits = next.associate { it.categoryId to it.amount },
            )
        }
    }

    suspend fun numbers(month: YearMonth): ReportNumbers {
        val totals = ledger.monthCategoryTotals(month.minusMonths(3).atDay(1), month.atEndOfMonth())
        val kinds = ledger.allCategories().associate { it.id to it.kind }
        return MonthReportCalculator.compute(month, totals, kinds)
    }

    suspend fun hasTransactions(month: YearMonth): Boolean = ledger.countInRange(month.atDay(1), month.atEndOfMonth()) > 0

    /** True while [month] has transactions and nobody marked its report discussed. */
    fun observeUndiscussed(month: YearMonth): Flow<Boolean> =
        combine(dao.observeReview(month.toString()), ledger.observeMonthCategoryTotals(month.atDay(1), month.atEndOfMonth())) { review, totals ->
            review?.discussedAt == null && totals.isNotEmpty()
        }

    suspend fun addNote(month: YearMonth, text: String, author: String?) {
        val clean = validNote(text)
        val now = Instant.now(clock)
        writes.note(MonthNoteEntity(UUID.randomUUID().toString(), month.toString(), clean, authorName = author, createdAt = now, updatedAt = now))
    }

    suspend fun editNote(id: String, text: String) {
        val clean = validNote(text)
        val note = dao.note(id) ?: return
        writes.note(note.copy(text = clean, updatedAt = Instant.now(clock)))
    }

    suspend fun deleteNote(id: String) {
        val note = dao.note(id) ?: return
        val now = Instant.now(clock)
        writes.note(note.copy(deletedAt = now, updatedAt = now))
    }

    suspend fun setAchieved(id: String, achieved: Boolean?) {
        val note = dao.note(id) ?: return
        writes.note(note.copy(achieved = achieved, updatedAt = Instant.now(clock)))
    }

    /** Marks the report discussed by [by]; null undoes the mark. */
    suspend fun setDiscussed(month: YearMonth, by: String?) {
        val now = Instant.now(clock)
        val review = review(month, now)
        writes.review(review.copy(discussedAt = if (by == null) null else now, discussedBy = by, updatedAt = now))
    }

    suspend fun saveAdvice(month: YearMonth, advice: SavedAdvice) {
        val now = Instant.now(clock)
        writes.review(review(month, now).copy(ai = json.encodeToString(SavedAdvice.serializer(), advice), updatedAt = now))
    }

    /** Applies a suggested budget from the month after [month] on. */
    suspend fun applyAction(month: YearMonth, action: BudgetAction) =
        budgets.setLimit(action.categoryId, month.plusMonths(1), action.amount, onlyThisMonth = false)

    private suspend fun review(month: YearMonth, now: Instant) =
        dao.review(month.toString())?.copy(deletedAt = null) ?: MonthReviewEntity(month.toString(), createdAt = now, updatedAt = now)

    private fun validNote(text: String): String {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > NOTE_MAX) throw LedgerException("Catatan 1–$NOTE_MAX karakter")
        return clean
    }

    companion object {
        const val NOTE_MAX = 200
        private val json = Json { ignoreUnknownKeys = true }
    }
}

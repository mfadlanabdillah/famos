package id.famos.app.core.ai

import id.famos.app.core.data.MonthReport
import id.famos.app.core.data.ReportRepository
import id.famos.app.core.data.SavedAdvice
import id.famos.app.core.domain.CategoryKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Instant
import java.time.YearMonth

@Serializable
data class MonthAdvicePayload(
    val month: String,
    val income: Long,
    val expense: Long,
    val remainder: Long,
    val categories: List<CategoryLine>,
    val changes: List<String>,
    val notesAchieved: Int,
    val notesTotal: Int,
) {
    @Serializable
    data class CategoryLine(
        val id: String,
        val name: String,
        val spent: Long,
        val lastMonth: Long,
        val avg3: Long,
        val budget: Long? = null,
        val nextBudget: Long? = null,
    )
}

/**
 * AI suggestion for one monthly report: sends only month aggregates (no transactions, wallet
 * names or note texts), streams the prose, and saves the whole result when the stream completes.
 */
class MonthAdvisor(private val ai: AiRepository, private val reports: ReportRepository, private val clock: Clock) {
    private val json = Json { encodeDefaults = false }

    /** Emits the visible prose while streaming; saves prose, valid actions and fingerprint at the end. */
    fun advise(month: YearMonth): Flow<String> = flow {
        val report = reports.observe(month).first()
        var full = ""
        ai.stream(AiPrompts.SYSTEM, AiPrompts.monthMessage(payload(report))).collect {
            full = it
            emit(AiActionParser.visibleProse(it))
        }
        val n = report.numbers
        val expenseIds = report.categories.values.filter { it.kind == CategoryKind.EXPENSE && it.deletedAt == null }.map { it.id }.toSet()
        val parsed = AiActionParser.parse(full, expenseIds, n.avg3ByCategory, n.spentByCategory, report.nextLimits)
        if (parsed.prose.isBlank()) throw AiException(AiRepository.EMPTY_ANSWER)
        reports.saveAdvice(month, SavedAdvice(parsed.prose, parsed.actions, n.fingerprint, ai.currentModel(), Instant.now(clock).toString()))
    }

    fun payload(report: MonthReport): String {
        val n = report.numbers
        val budgets = report.budgets.associate { it.category.id to it.status.limit }
        val ids = (n.spentByCategory.keys + n.avg3ByCategory.keys + n.lastMonthByCategory.keys + budgets.keys + report.nextLimits.keys)
            .filter { report.categories[it]?.kind == CategoryKind.EXPENSE }
            .sorted()
        val p = MonthAdvicePayload(
            month = n.month.toString(),
            income = n.summary.income,
            expense = n.summary.expense,
            remainder = n.summary.remainder,
            categories = ids.map { id ->
                MonthAdvicePayload.CategoryLine(
                    id = id,
                    name = report.categories.getValue(id).name,
                    spent = n.spentByCategory[id] ?: 0,
                    lastMonth = n.lastMonthByCategory[id] ?: 0,
                    avg3 = n.avg3ByCategory[id] ?: 0,
                    budget = budgets[id],
                    nextBudget = report.nextLimits[id],
                )
            },
            changes = n.changes.map { it.categoryId },
            notesAchieved = report.lastNotes.count { it.achieved == true },
            notesTotal = report.lastNotes.size,
        )
        return json.encodeToString(MonthAdvicePayload.serializer(), p)
    }
}

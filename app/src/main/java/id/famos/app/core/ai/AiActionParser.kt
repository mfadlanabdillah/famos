package id.famos.app.core.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A suggested budget for next month that the user can apply with one tap. */
@Serializable
data class BudgetAction(val categoryId: String, val amount: Long, val reason: String = "")

data class ParsedAdvice(val prose: String, val actions: List<BudgetAction>)

/**
 * Splits an AI month answer into the prose shown to the user and the trailing ```json block of
 * budget actions, and keeps only actions that are safe to offer. Never throws: a broken block
 * yields prose without actions.
 */
object AiActionParser {
    private const val FENCE = "```json"
    const val MAX_ACTIONS = 3
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class Payload(val actions: List<BudgetAction> = emptyList())

    /** Prose shown while streaming: cut at the first fence or at a trailing partial fence. */
    fun visibleProse(streamed: String): String {
        val i = streamed.indexOf("```")
        return (if (i >= 0) streamed.substring(0, i) else streamed.trimEnd('`')).trim()
    }

    /**
     * [avg3] and [spent] bound the amount (at most 3× the 3-month average, or 3× this month's
     * spending for a new category); actions equal to [nextLimits] are already applied.
     */
    fun parse(
        full: String,
        expenseCategories: Set<String>,
        avg3: Map<String, Long>,
        spent: Map<String, Long>,
        nextLimits: Map<String, Long>,
    ): ParsedAdvice {
        val prose = visibleProse(full)
        val start = full.indexOf(FENCE)
        if (start < 0) return ParsedAdvice(prose, emptyList())
        val body = full.substring(start + FENCE.length).substringBefore("```").trim()
        val raw = runCatching { json.decodeFromString(Payload.serializer(), body).actions }.getOrDefault(emptyList())
        val actions = raw.asSequence()
            .filter { it.categoryId in expenseCategories && it.amount > 0 }
            .map { it.copy(amount = roundUp(it.amount)) }
            .filter { a ->
                val base = avg3[a.categoryId]?.takeIf { it > 0 } ?: spent[a.categoryId] ?: 0L
                base > 0 && a.amount <= base * 3
            }
            .filter { nextLimits[it.categoryId] != it.amount }
            .distinctBy { it.categoryId to it.amount }
            .take(MAX_ACTIONS)
            .toList()
        return ParsedAdvice(prose, actions)
    }

    private fun roundUp(v: Long) = (v + 9_999) / 10_000 * 10_000
}

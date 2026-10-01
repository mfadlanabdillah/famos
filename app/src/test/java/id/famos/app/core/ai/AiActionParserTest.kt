package id.famos.app.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionParserTest {
    private val cats = setOf("food", "shop")
    private val avg = mapOf("food" to 1_000_000L, "shop" to 2_000_000L)
    private fun p(s: String, next: Map<String, Long> = emptyMap()) = AiActionParser.parse(s, cats, avg, mapOf("food" to 1_200_000L), next)

    @Test fun validActionsRoundedAndProseSplit() {
        val r = p("## Ringkasan\nOke.\n```json\n{\"actions\":[{\"categoryId\":\"food\",\"amount\":1234567,\"reason\":\"naik\"}]}\n```")
        assertEquals("## Ringkasan\nOke.", r.prose)
        assertEquals(listOf(BudgetAction("food", 1_240_000, "naik")), r.actions)
    }

    @Test fun brokenOrMissingJsonGivesProseOnly() {
        assertEquals(emptyList<BudgetAction>(), p("Teks saja").actions)
        assertEquals("Teks", p("Teks\n```json\n{\"actions\":[{\"categ").prose)
        assertEquals(emptyList<BudgetAction>(), p("Teks\n```json\n{\"actions\":[{\"categ").actions)
        assertEquals(emptyList<BudgetAction>(), p("Teks\n```json\n[1,2]\n```").actions)
    }

    @Test fun invalidActionsDropped() {
        val json = """{"actions":[{"categoryId":"salary","amount":5000000},{"categoryId":"ghost","amount":100000},{"categoryId":"food","amount":9000000},{"categoryId":"food","amount":0},{"categoryId":"shop","amount":1500000}]}"""
        assertEquals(listOf("shop"), p("x\n```json\n$json\n```").actions.map { it.categoryId })
    }

    @Test fun equalToCurrentLimitDroppedAndMaxThree() {
        val json = """{"actions":[{"categoryId":"food","amount":1000000},{"categoryId":"shop","amount":1000000},{"categoryId":"shop","amount":1100000},{"categoryId":"food","amount":900000},{"categoryId":"shop","amount":1200000}]}"""
        val r = p("x\n```json\n$json\n```", next = mapOf("food" to 1_000_000L))
        assertEquals(3, r.actions.size)
        assertTrue(r.actions.none { it.categoryId == "food" && it.amount == 1_000_000L })
    }

    @Test fun visibleProseHidesFenceWhileStreaming() {
        assertEquals("Halo", AiActionParser.visibleProse("Halo\n```js"))
        assertEquals("Halo", AiActionParser.visibleProse("Halo\n``"))
        assertEquals("Halo", AiActionParser.visibleProse("Halo"))
    }
}

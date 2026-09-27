package id.famos.app.core.ai

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Optional live check against the real provider. Skipped unless FAMOS_AI_KEY is set in the
 * environment, so the key never lives in the repository.
 */
class LiveAiSmokeTest {
    @Test fun insightFromSampleData() = runBlocking {
        val key = System.getenv("FAMOS_AI_KEY")
        assumeTrue("FAMOS_AI_KEY not set", !key.isNullOrBlank())
        val snapshot = """
            {"today":"2026-09-27",
             "bills":[{"name":"Listrik","amount":350000,"intervalMonths":1,"nextDue":"2026-10-05",
               "payments":[{"date":"2026-07-05","periodDue":"2026-07-05","amount":300000,"daysLate":0},
                           {"date":"2026-08-09","periodDue":"2026-08-05","amount":330000,"daysLate":4},
                           {"date":"2026-09-05","periodDue":"2026-09-05","amount":365000,"daysLate":0}]}],
             "assets":[{"name":"Motor Beat","type":"VEHICLE","intervalMonths":3,"intervalKm":2000,"currentKm":12500,"nextService":"2026-10-01",
               "services":[{"date":"2026-07-01","amount":85000,"km":10400}]}],
             "stock":[{"name":"Gas 3 kg","estimateDays":14,"intervalDays":10,"intervalFromHistory":true,"estimatedEmpty":"2026-09-29",
               "refills":[{"date":"2026-08-30","amount":22000},{"date":"2026-09-09","amount":22000},{"date":"2026-09-19","amount":23000}]}],
             "monthlyTotals":[{"month":"2026-07","bills":300000,"services":85000,"stock":0},
                              {"month":"2026-08","bills":330000,"services":0,"stock":22000},
                              {"month":"2026-09","bills":365000,"services":0,"stock":45000}]}
        """.trimIndent()
        val text = AiClient().chatStream(
            System.getenv("FAMOS_AI_BASE_URL") ?: AiConfig.DEFAULT_BASE_URL,
            key,
            System.getenv("FAMOS_AI_MODEL") ?: AiConfig.DEFAULT_MODEL,
            listOf(
                AiMessage("system", AiPrompts.SYSTEM),
                AiMessage("user", AiPrompts.dataMessage(snapshot) + "\n\n" + AiPrompts.INSIGHT_REQUEST),
            ),
        ).toList().joinToString("")
        println("=== LIVE INSIGHT ===\n$text\n====================")
        assertTrue(text.contains("Saran"))
        assertTrue(text.contains("Listrik"))
    }
}

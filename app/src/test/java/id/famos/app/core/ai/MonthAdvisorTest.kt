package id.famos.app.core.ai

import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.LedgerRepository
import id.famos.app.core.data.ReportRepository
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class MonthAdvisorTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val clock = fixedClock(LocalDate.of(2026, 10, 1))
    private val sep = YearMonth.of(2026, 9)
    private lateinit var db: FamosDatabase
    private lateinit var reports: ReportRepository
    private lateinit var advisor: MonthAdvisor

    @Before fun setUp() {
        server.start()
        db = inMemoryDb()
        val budgets = BudgetRepository(db, clock)
        reports = ReportRepository(db, clock, budgets)
        val ai = AiRepository(
            config = { AiConfig(baseUrl = server.url("/v1").toString().trimEnd('/'), consent = true) },
            secret = InMemorySecretStore("k"),
            client = AiClient(),
            snapshot = { "{}" },
            dir = tmp.newFolder(),
            clock = clock,
        )
        advisor = MonthAdvisor(ai, reports, clock)
    }

    @After fun tearDown() {
        db.close()
        server.shutdown()
    }

    private fun sse(vararg contents: String) = MockResponse().setHeader("Content-Type", "text/event-stream").setBody(
        contents.joinToString("") { "data: {\"choices\":[{\"delta\":{\"content\":\"$it\"}}]}\n\n" } + "data: [DONE]\n\n",
    )

    private suspend fun seed() {
        val ledger = LedgerRepository(db, clock)
        ledger.saveWallet(WalletEntity("bca", "BCA Pribadi", WalletType.BANK, "🏦", 0, LocalDate.of(2026, 1, 1), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH))
        listOf(6, 7, 8, 9).forEach { m ->
            ledger.save(TxDraft(TxType.EXPENSE, LocalDate.of(2026, m, 3), listOf(LineDraft("bca", "cat-food", -1_000_000)), "rahasia"))
        }
        reports.addNote(YearMonth.of(2026, 8), "Nabung 2 jt", "Rina")
    }

    @Test fun savesWholeAdviceOnComplete() = runTest {
        seed()
        server.enqueue(
            sse(
                "## Ringkasan\\nNaik.",
                "\\n```json\\n{\\\"actions\\\":[{\\\"categoryId\\\":\\\"cat-food\\\",\\\"amount\\\":1500000}]}\\n```",
            ),
        )
        val emitted = advisor.advise(sep).toList()
        assertEquals("## Ringkasan\nNaik.", emitted.last())
        assertTrue(emitted.none { it.contains("```") })
        val report = reports.observe(sep).first()
        assertEquals(1_500_000L, report.advice!!.actions.single().amount)
        assertEquals("## Ringkasan\nNaik.", report.advice!!.prose)
        assertFalse(report.adviceStale)
    }

    @Test fun stopSavesNothing() = runTest {
        seed()
        server.enqueue(sse("## Ringkasan", "\\nNaik."))
        advisor.advise(sep).take(1).toList()
        assertNull(reports.observe(sep).first().advice)
    }

    @Test fun payloadExcludesPrivateText() = runTest {
        seed()
        val payload = advisor.payload(reports.observe(sep).first())
        assertFalse(payload.contains("rahasia"))
        assertFalse(payload.contains("BCA Pribadi"))
        assertFalse(payload.contains("Nabung"))
        assertTrue(payload.contains("\"notesTotal\":1"))
        assertTrue(payload.contains("cat-food"))
        server.enqueue(sse("Oke"))
        advisor.advise(sep).last()
        val body = server.takeRequest().body.readUtf8()
        assertFalse(body.contains("rahasia"))
        assertTrue(body.contains("Laporan bulanan (JSON)"))
    }
}

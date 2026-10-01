package id.famos.app.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import id.famos.app.FamosApp
import id.famos.app.MainActivity
import id.famos.app.core.ai.BudgetAction
import id.famos.app.core.data.SavedAdvice
import id.famos.app.core.data.TxDraft
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/** Beranda card → report, write a note, AI without key, apply a saved suggestion, mark discussed. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun talkThroughLastMonth() {
        val c = ApplicationProvider.getApplicationContext<FamosApp>().container
        val month = YearMonth.now().minusMonths(1)
        runBlocking {
            (1L..3L).forEach { back ->
                c.ledger.save(TxDraft(TxType.EXPENSE, month.minusMonths(back).atDay(3), listOf(LineDraft("wallet-main", "cat-food", -1_000_000))))
            }
            c.ledger.save(TxDraft(TxType.EXPENSE, month.atDay(3), listOf(LineDraft("wallet-main", "cat-food", -1_600_000))))
        }
        rule.passOnboarding()
        rule.waitForText("siap")
        rule.onNodeWithText("Buka ›").performScrollTo().performClick()
        rule.waitForText("YANG BERUBAH")
        rule.waitForText("+60%")

        rule.onNodeWithText("+ Tulis catatan").performScrollTo().performClick()
        rule.waitForText("Catatan baru")
        rule.onNode(hasSetTextAction()).performTextInput("Nabung 2 jt")
        rule.onNodeWithText("Simpan").performClick()
        rule.waitForText("Nabung 2 jt")

        rule.onNodeWithText("✨ Minta saran AI").performScrollTo().performClick()
        rule.waitForText("Isi API key di Atur")

        runBlocking {
            val fp = c.reports.numbers(month).fingerprint
            c.reports.saveAdvice(month, SavedAdvice("## Ringkasan\nMakan naik.", listOf(BudgetAction("cat-food", 1_500_000)), fp, "m", "now"))
        }
        rule.waitForText("Terapkan: Makan Rp1.500.000")
        rule.onNodeWithText("Terapkan: Makan Rp1.500.000").performScrollTo().performClick()
        rule.waitForText("✓ Diterapkan: Makan Rp1.500.000")
        assertEquals(1_500_000L, runBlocking { c.budgets.limitFor("cat-food", month.plusMonths(1)) })

        rule.onNodeWithText("✓ Sudah dibahas").performScrollTo().performClick()
        rule.waitForText("Dibahas oleh")
    }
}

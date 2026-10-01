package id.famos.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import id.famos.app.FamosApp
import id.famos.app.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/** Set a budget, cross 80% through quick add, see the Beranda card and the recorded alert. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BudgetFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun keys(vararg k: String) = k.forEach { rule.onNodeWithContentDescription("Tombol $it").performScrollTo().performClick() }

    @Test fun setBudgetAndCrossWarning() {
        rule.passOnboarding()
        rule.openTab("Keuangan", "Anggaran")
        rule.waitForText("Belum ada anggaran")
        rule.onNodeWithText("+ Atur anggaran kategori").performScrollTo().performClick()
        rule.waitForText("Kategori pengeluaran")
        rule.onNodeWithText("🍜  Makan").performScrollTo().performClick()
        keys("1", "0", "0", "000")
        rule.onNodeWithText("Simpan anggaran").performScrollTo().performClick()
        rule.waitForText("dari Rp100.000")
        rule.waitForText("Aman · sisa Rp100.000")

        rule.onNodeWithContentDescription("Catat transaksi").performClick()
        rule.waitForText("Keluar")
        rule.onNodeWithContentDescription("Kategori Makan").performScrollTo().performClick()
        rule.waitForText("Makan: sisa Rp100.000")
        keys("8", "5", "000")
        rule.waitForText("Makan: sisa Rp15.000")
        rule.onNodeWithText("Simpan").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size == 1 }

        rule.waitForText("Rp85.000")
        rule.openTab("Beranda")
        rule.waitForText("1 anggaran perlu perhatian")
        rule.onNodeWithText("Lihat ›").performClick()
        rule.waitForText("Rp85.000")
        rule.waitForText("dari Rp100.000")

        val app = ApplicationProvider.getApplicationContext<FamosApp>()
        rule.waitUntil(10_000) {
            runBlocking { app.container.db.budgetDao().alerts(YearMonth.now().toString()).any { it.categoryId == "cat-food" && it.threshold == 80 } }
        }
    }
}

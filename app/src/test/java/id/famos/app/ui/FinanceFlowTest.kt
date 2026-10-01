package id.famos.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.famos.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RobolectricTestRunner

/** Quick add: income, expense via keypad, transfer, and balances in the Dompet section. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FinanceFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun keys(vararg k: String) = k.forEach { rule.onNodeWithContentDescription(if (it == "DEL") "Hapus angka" else "Tombol $it").performScrollTo().performClick() }

    private fun save() {
        rule.onNodeWithText("Simpan").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size == 1 }
    }

    @Test fun incomeExpenseTransfer() {
        rule.passOnboarding()

        // Income 5.000.000 to Utama
        rule.onNodeWithContentDescription("Catat transaksi").performClick()
        rule.waitForText("Keluar")
        rule.onNodeWithText("Masuk").performClick()
        keys("5", "000", "000")
        rule.onNodeWithContentDescription("Kategori Gaji").performScrollTo().performClick()
        save()

        // Expense 45.000 for food
        rule.onNodeWithContentDescription("Catat transaksi").performClick()
        rule.waitForText("Keluar")
        keys("4", "5", "000")
        rule.onNodeWithContentDescription("Kategori Makan").performScrollTo().performClick()
        save()

        rule.openTab("Keuangan", "Transaksi")
        rule.waitForText("Sisa Rp4.955.000")
        rule.waitForText("−45.000")
        rule.waitForText("+5.000.000")

        rule.openTab("Keuangan", "Dompet")
        rule.waitForText("Total saldo")
        rule.waitForText("Rp4.955.000")
    }

    @Test fun splitMustBalance() {
        rule.passOnboarding()
        rule.onNodeWithContentDescription("Catat transaksi").performClick()
        rule.waitForText("Keluar")
        keys("3", "0", "0", "000")
        rule.onNodeWithContentDescription("Kategori Makan").performScrollTo().performClick()
        rule.onNodeWithText("Split").performScrollTo().performClick()
        // Row 2 is active: 100.000 for groceries
        keys("1", "0", "0", "000")
        rule.onNodeWithContentDescription("Kategori Belanja harian").performScrollTo().performClick()
        rule.waitForText("Lebih Rp100.000")
        // Fix row 1: tap it, delete, type 200.000
        rule.onNodeWithText("🍜 Makan").performScrollTo().performClick()
        repeat(6) { keys("DEL") }
        keys("2", "0", "0", "000")
        rule.waitForText("Pas ✓")
        save()
        rule.openTab("Keuangan", "Transaksi")
        rule.waitForText("split 2")
    }
}

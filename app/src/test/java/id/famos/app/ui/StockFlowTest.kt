package id.famos.app.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import id.famos.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Stock flow: add item, refill from the Stok tab, then switch to dark theme and render again. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StockFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String) = rule.waitForText(text)

    @Test fun addRefillAndDarkTheme() {
        rule.passOnboarding()

        waitForText("Semua aman")
        rule.onNodeWithText("Stok").performClick()
        waitForText("Belum ada stok.")
        rule.onNodeWithContentDescription("Tambah stok").performClick()

        rule.onNode(hasSetTextAction() and hasText("Nama (mis. Gas 3 kg, Galon)")).performTextInput("Gas 3 kg")
        rule.onNode(hasSetTextAction() and hasText("Biasanya habis dalam (hari)")).performTextReplacement("5")
        rule.onNodeWithText("Simpan").performScrollTo().performClick()

        waitForText("±5 hari lagi")
        rule.onNodeWithText("Isi ulang").performClick()
        waitForText("Isi ulang Gas 3 kg")
        rule.onNodeWithText("Simpan").performClick()
        waitForText("Gas 3 kg diisi ulang")

        rule.onNodeWithText("Beranda").performClick()
        waitForText("Stok 1")
        rule.onNodeWithText("Gas 3 kg").assertExists()

        rule.onNodeWithText("Atur").performClick()
        waitForText("Gelap")
        rule.onNodeWithText("Gelap").performClick()
        rule.onNodeWithText("Stok").performClick()
        waitForText("Gas 3 kg")
    }
}

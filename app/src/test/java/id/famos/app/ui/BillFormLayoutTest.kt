package id.famos.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.famos.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** All four frequency chips stay visible on a narrow phone (the last one used to be cut off). */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w320dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BillFormLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun allFrequencyChipsVisible() {
        rule.passOnboarding()
        rule.openTab("Keuangan", "Tagihan")
        rule.waitForText("Belum ada tagihan.")
        rule.onNodeWithContentDescription("Tambah tagihan").performClick()
        rule.waitForText("Frekuensi")
        listOf("Bulanan", "Tiap 3 bulan", "Tiap 6 bulan", "Tahunan").forEach { label ->
            rule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }
    }
}

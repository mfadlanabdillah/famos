package id.famos.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.famos.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On a small phone the save button of the quick-add sheet stays on screen without scrolling. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w320dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuickAddLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun saveButtonAlwaysVisible() {
        rule.passOnboarding()
        rule.onNodeWithContentDescription("Catat transaksi").performClick()
        rule.waitForText("Keluar")
        rule.onNodeWithText("Simpan").assertIsDisplayed()
    }
}

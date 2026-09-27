package id.famos.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.famos.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A build without google-services.json runs in local mode and says so in Atur. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun localModeShownInSettings() {
        rule.passOnboarding()
        rule.onNodeWithText("Atur").performClick()
        rule.waitForText("AKUN & HOUSEHOLD")
        rule.onNodeWithText("Sinkronisasi belum dikonfigurasi").assertExists()
    }
}

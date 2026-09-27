package id.famos.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** Without an API key the AI screen guides the user to Atur → AI. No network is used. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun noKeyGuidesToSettings() {
        rule.passOnboarding()
        rule.onNodeWithText("✨ Analisis AI").performClick()
        rule.waitForText("Isi API key di Atur → AI")
        rule.onNodeWithText("Buka Atur → AI").performClick()
        rule.waitForText("Base URL")
        rule.onNodeWithText("https://ai.sumopod.com/v1").performScrollTo().assertExists()
        rule.onNodeWithText("glm-5.3-flash").performScrollTo().assertExists()
        rule.onNodeWithText("Belum diisi. Ketuk untuk mengisi.").performScrollTo().assertExists()
    }
}

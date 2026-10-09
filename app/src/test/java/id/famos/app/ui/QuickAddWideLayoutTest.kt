package id.famos.app.ui

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import id.famos.app.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On a wide phone the category tiles of the quick-add sheet use the full width instead of leaving dead space on the right. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuickAddWideLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun categoryTilesFillWidth() {
        rule.passOnboarding()
        rule.onNodeWithContentDescription("Catat transaksi").performClick()
        rule.waitForText("Keluar")
        val last = rule.onNodeWithContentDescription("Kategori Semua").getBoundsInRoot()
        // Sheet content is inset by 16 dp on each side of the 411 dp screen.
        assertTrue("right edge ${last.right}", last.right >= 411.dp - 20.dp)
    }
}

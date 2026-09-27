package id.famos.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import id.famos.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** End-to-end smoke test of the main flow on Robolectric: onboarding, add bill, pay, add asset. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String) = rule.waitForText(text)

    private fun input(label: String, value: String) {
        rule.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextInput(value)
    }

    @Test fun addBillPayItAndAddAsset() {
        rule.passOnboarding()

        waitForText("Semua aman")
        rule.onNodeWithText("Tagihan").performClick()
        waitForText("Belum ada tagihan.")
        rule.onNodeWithContentDescription("Tambah tagihan").performClick()

        rule.onNodeWithText("Simpan").performScrollTo().performClick()
        rule.onNodeWithText("Nama wajib diisi").assertExists()

        input("Nama (mis. Listrik, IPL, Cicilan motor)", "Listrik")
        input("Nominal (Rp)", "350000")
        rule.onNodeWithText("Simpan").performScrollTo().performClick()

        waitForText("Rp350.000")
        rule.onNodeWithText("Beranda").performClick()
        waitForText("HARI INI (1)")
        rule.onNodeWithText("Listrik").assertIsDisplayed()

        rule.onNodeWithContentDescription("Tandai lunas Listrik").performScrollTo().performClick()
        waitForText("Bayar Listrik")
        rule.onNodeWithText("✓ Tandai lunas").performScrollTo().performClick()
        waitForText("Semua aman")

        rule.onNodeWithText("Aset").performClick()
        rule.onNodeWithContentDescription("Tambah aset").performClick()
        input("Nama (mis. Motor Beat, AC Kamar)", "Motor Beat")
        input("Km saat ini (opsional)", "12000")
        rule.onNodeWithText("Simpan").performScrollTo().performClick()
        waitForText("Servis berikutnya")
        rule.onNodeWithText("Motor Beat").performClick()
        waitForText("Update km")
        rule.onNodeWithText("Riwayat servis (0)").assertIsDisplayed()

        rule.onNodeWithContentDescription("Kembali").performClick()
        rule.onNodeWithText("Atur").performClick()
        waitForText("Jam notifikasi")
        rule.onNodeWithText("08:00").assertIsDisplayed()
    }
}

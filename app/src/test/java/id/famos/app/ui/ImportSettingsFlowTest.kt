package id.famos.app.ui

import android.content.pm.PackageInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.famos.app.MainActivity
import id.famos.app.famosContainer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportSettingsFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun enableAnAppPickAWalletAndClearSamples() {
        rule.passOnboarding()
        val container = rule.activity.applicationContext.famosContainer
        shadowOf(rule.activity.packageManager).installPackage(PackageInfo().apply { packageName = "id.co.bri.brimo" })
        runBlocking { container.imports.addSample("id.co.bri.brimo", Instant.now(), "BRImo — teks aneh Rp10.000", "no-direction") }

        rule.openTab("Atur")
        rule.waitForText("Impor notifikasi")
        rule.onNodeWithText("Impor notifikasi").performScrollTo().performClick()
        rule.waitForText("Izin akses notifikasi belum aktif")
        rule.onNodeWithText("Buka pengaturan izin").assertExists()

        rule.waitForText("BRImo")
        rule.onNodeWithContentDescription("Aktifkan BRImo").performScrollTo().performClick()
        rule.waitForText("Dompet untuk transaksi dari aplikasi ini")
        rule.onNodeWithText("Utama", substring = true).performClick()
        rule.waitForIdle()
        rule.waitUntil(10_000) { runBlocking(kotlinx.coroutines.Dispatchers.IO) { container.importSettings.current()["id.co.bri.brimo"]?.walletId } == "wallet-main" }
        assertEquals(true, runBlocking { container.importSettings.current().getValue("id.co.bri.brimo").enabled })

        rule.onNodeWithText("Contoh notifikasi").performScrollTo().performClick()
        rule.waitForText("BRImo — teks aneh Rp10.000")
        rule.onNodeWithText("Hapus semua").performClick()
        rule.waitForText("Tidak ada contoh")
        assertNull(runBlocking { container.db.importDao().pending().firstOrNull() })
    }
}

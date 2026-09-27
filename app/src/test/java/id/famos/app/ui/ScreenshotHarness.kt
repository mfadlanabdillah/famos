package id.famos.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import id.famos.app.MainActivity
import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.domain.AssetType
import id.famos.app.core.settings.ThemeMode
import id.famos.app.famosContainer
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** Throwaway: renders current screens to PNG for design review. Not committed. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotHarness {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val out = File(System.getProperty("shots.dir") ?: "/tmp/claude-1000/-home-fadlan-workspace-famos/f816e59a-7851-4c16-bd2d-e271fafee3bd/scratchpad/shots")

    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(300)
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        out.mkdirs()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun seed() = runBlocking {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>().famosContainer
        val t = Instant.now()
        val today = LocalDate.now()
        c.bills.save(BillEntity(id = "ipl", name = "IPL Cluster", amount = 250_000, firstDueDate = today.minusDays(2), intervalMonths = 1, createdAt = t, updatedAt = t))
        c.bills.save(BillEntity(id = "pln", name = "Listrik PLN", amount = 365_000, firstDueDate = today, intervalMonths = 1, createdAt = t, updatedAt = t))
        c.bills.save(BillEntity(id = "net", name = "Internet", amount = 330_000, firstDueDate = today.plusDays(5), intervalMonths = 1, createdAt = t, updatedAt = t))
        c.bills.save(BillEntity(id = "pbb", name = "PBB", amount = 1_200_000, firstDueDate = today.plusDays(80), intervalMonths = 12, createdAt = t, updatedAt = t))
        c.assets.save(AssetEntity(id = "motor", name = "Motor Beat", type = AssetType.VEHICLE, plate = "B 1234 XYZ", lastServiceDate = today.minusMonths(3).plusDays(3), intervalMonths = 3, currentKm = 12_500, lastServiceKm = 10_400, intervalKm = 2_000, createdAt = t, updatedAt = t))
        c.assets.save(AssetEntity(id = "ac", name = "AC Kamar", type = AssetType.APPLIANCE, lastServiceDate = today.minusMonths(2), intervalMonths = 6, createdAt = t, updatedAt = t))
        c.stock.create(StockItemEntity(id = "gas", name = "Gas 3 kg", icon = "🔥", estimateDays = 10, lastRefillDate = today.minusDays(10), createdAt = t, updatedAt = t))
        c.stock.create(StockItemEntity(id = "galon", name = "Galon", icon = "💧", estimateDays = 6, lastRefillDate = today.minusDays(4), createdAt = t, updatedAt = t))
        c.stock.create(StockItemEntity(id = "beras", name = "Beras 10 kg", icon = "🍚", estimateDays = 30, lastRefillDate = today.minusDays(12), createdAt = t, updatedAt = t))
        c.bills.markPaid("pbb", today.minusDays(40), 1_200_000, "Lunas via m-banking", null)
    }

    private fun tour(prefix: String) {
        rule.onNodeWithText("Beranda").performClick(); rule.waitForText("perlu aksi"); shot("${prefix}01-beranda")
        rule.onNodeWithText("Aset").performClick(); rule.waitForText("Motor Beat"); shot("${prefix}02-aset")
        rule.onNodeWithText("Motor Beat").performClick(); rule.waitForText("Riwayat servis"); shot("${prefix}03-aset-detail")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Tagihan").performClick(); rule.waitForText("Internet"); shot("${prefix}04-tagihan")
        rule.onNodeWithText("PBB").performClick(); rule.waitForText("Riwayat pembayaran"); shot("${prefix}05-tagihan-detail")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Stok").performClick(); rule.waitForText("Galon"); shot("${prefix}06-stok")
        rule.onNodeWithText("Atur").performClick(); rule.waitForText("TAMPILAN"); shot("${prefix}07-atur")
    }

    @Test fun capture() {
        rule.waitUntil(10_000) { rule.onAllNodesWithTextCompat("Mulai") || rule.onAllNodesWithTextCompat("Beranda") }
        if (rule.onAllNodesWithTextCompat("Mulai")) shot("00-onboarding")
        rule.passOnboarding()
        seed()
        tour("light-")
        rule.onNodeWithText("Beranda").performClick()
        rule.onNodeWithText("✨ Analisis AI").performClick(); rule.waitForText("Isi API key"); shot("light-08-ai")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Tagihan").performClick(); rule.waitForText("Internet")
        rule.onNodeWithText("Beranda").performClick(); rule.waitForText("perlu aksi")
        rule.onAllNodesWithText("Lunas")[0].performClick(); rule.waitForText("Bayar"); shot("light-09-form-bayar")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        runBlocking { ApplicationProvider.getApplicationContext<android.content.Context>().famosContainer.settings.setThemeMode(ThemeMode.DARK) }
        tour("dark-")
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCompat(text: String) =
    onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()

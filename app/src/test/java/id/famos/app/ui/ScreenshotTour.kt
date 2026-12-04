package id.famos.app.ui

import androidx.compose.ui.test.performScrollToNode
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import id.famos.app.MainActivity
import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.domain.AssetType
import id.famos.app.core.settings.ThemeMode
import id.famos.app.famosContainer
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * Renders the main screens (light and dark) to PNG for design review. Skipped in normal test runs;
 * run with `./gradlew testDebugUnitTest --tests '*ScreenshotTour' -Pscreenshots` → app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTour {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val out = File(System.getProperty("famos.shots.dir") ?: "build/screenshots")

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
        val l = c.ledger
        l.saveWallet(id.famos.app.core.db.WalletEntity("bca", "BCA", id.famos.app.core.domain.WalletType.BANK, "🏦", 4_000_000, today.minusMonths(6), createdAt = t, updatedAt = t))
        l.saveWallet(id.famos.app.core.db.WalletEntity("gopay", "GoPay", id.famos.app.core.domain.WalletType.EWALLET, "📱", 250_000, today.minusMonths(6), createdAt = t, updatedAt = t))
        fun line(w: String, c: String?, a: Long) = id.famos.app.core.domain.LineDraft(w, c, a)
        (0L..5L).forEach { m ->
            val d = today.minusMonths(m).withDayOfMonth(minOf(25, today.minusMonths(m).lengthOfMonth()))
            if (!d.isAfter(today)) l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.INCOME, d, listOf(line("bca", "cat-salary", 12_500_000)), "Gaji"))
            l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, today.minusMonths(m).withDayOfMonth(3), listOf(line("bca", "cat-groceries", -(1_800_000 + m * 150_000))), "Belanja bulanan"))
        }
        l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, today, listOf(line("gopay", "cat-food", -45_000)), "Makan siang"))
        l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, today, listOf(line("bca", "cat-groceries", -200_000), line("bca", "cat-health", -85_000)), "Indomaret"))
        l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.TRANSFER, today.minusDays(1), listOf(line("bca", null, -500_000), line("wallet-main", null, 500_000)), "Tarik tunai"))
        l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, today.minusDays(1), listOf(line("wallet-main", "cat-transport", -25_000)), "Ojek"))
        val month = java.time.YearMonth.from(today)
        val last = month.minusMonths(1)
        (2L..4L).forEach { back -> l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, month.minusMonths(back).atDay(12), listOf(line("gopay", "cat-food", -400_000)), "Makan")) }
        l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, last.atDay(9), listOf(line("gopay", "cat-food", -520_000)), "Makan keluarga"))
        l.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, last.atDay(21), listOf(line("bca", "cat-food", -380_000)), "Ulang tahun"))
        c.reports.addNote(last.minusMonths(1), "Kurangi jajan kopi", "Rina")
        c.reports.addNote(last.minusMonths(1), "Nabung Rp2 jt", "Fadlan")
        c.db.reportDao().allNotes().first { it.text.startsWith("Kurangi") }.let { c.reports.setAchieved(it.id, true) }
        c.db.reportDao().allNotes().first { it.text.startsWith("Nabung") }.let { c.reports.setAchieved(it.id, false) }
        c.reports.addNote(last, "Masak di rumah 4× seminggu", "Rina")
        c.reports.saveAdvice(
            last,
            id.famos.app.core.data.SavedAdvice(
                "## Ringkasan\nPengeluaran turun, tapi **Makan** naik 125% karena dua acara keluarga.\n\n## Saran\n- Naikkan anggaran Makan sedikit agar realistis.\n- Sisihkan Rp2 jt di awal bulan.",
                listOf(id.famos.app.core.ai.BudgetAction("cat-food", 600_000, "rata-rata 3 bulan")),
                c.reports.numbers(last).fingerprint, "glm-5.3-flash", t.toString(),
            ),
        )
        c.budgets.setLimit("cat-groceries", month, 2_000_000, onlyThisMonth = false)
        c.budgets.setLimit("cat-food", month, 1_500_000, onlyThisMonth = false)
        c.budgets.setLimit("cat-transport", month, 600_000, onlyThisMonth = false)
    }

    private fun tour(prefix: String) {
        rule.openTab("Beranda"); rule.waitForText("Saldo semua dompet"); shot("${prefix}01-beranda")
        rule.openTab("Keuangan", "Transaksi"); rule.waitForText("Makan siang"); shot("${prefix}02-keuangan-transaksi")
        rule.onNodeWithText("Indomaret").performClick(); rule.waitForText("RINCIAN"); shot("${prefix}03-transaksi-detail")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.openTab("Keuangan", "Anggaran"); rule.waitForText("dari Rp600.000"); shot("${prefix}04a-keuangan-anggaran")
        rule.onNodeWithContentDescription("Ubah anggaran Transport").performClick(); rule.waitForText("Simpan anggaran"); shot("${prefix}04b-anggaran-atur")
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.Dismiss))[0]
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.Dismiss)
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size == 1 }
        rule.openTab("Keuangan", "Dompet"); rule.waitForText("Total saldo"); shot("${prefix}04-keuangan-dompet")
        rule.openTab("Keuangan", "Tagihan"); rule.waitForText("Internet"); shot("${prefix}05-keuangan-tagihan")
        rule.openTab("Rumah", "Aset"); rule.waitForText("Motor Beat"); shot("${prefix}06-rumah-aset")
        rule.onNodeWithText("Motor Beat").performClick(); rule.waitForText("Riwayat servis"); shot("${prefix}07-aset-detail")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.openTab("Rumah", "Stok"); rule.waitForText("Galon"); shot("${prefix}08-rumah-stok")
        rule.onNodeWithContentDescription("Catat transaksi").performClick(); rule.waitForText("Transfer"); shot("${prefix}09-catat-cepat")
        // The quick-add sheet has no drag/dismiss gesture; tapping the scrim above it closes it.
        rule.onAllNodes(androidx.compose.ui.test.isRoot())[rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size - 1]
            .performTouchInput { click(androidx.compose.ui.geometry.Offset(10f, 10f)) }
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size == 1 }
        rule.openTab("Atur"); rule.waitForText("TAMPILAN"); shot("${prefix}10-atur")
        rule.openTab("Beranda"); rule.onNodeWithText("Buka ›").performScrollTo().performClick(); rule.waitForText("YANG BERUBAH"); shot("${prefix}13-laporan")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollAction())[0].performScrollToNode(androidx.compose.ui.test.hasText("Masak di rumah 4× seminggu")); shot("${prefix}14-laporan-saran")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollAction())[0].performScrollToNode(androidx.compose.ui.test.hasText("+125%")); rule.onNodeWithText("+125%").performClick(); rule.waitForText("Makan keluarga"); shot("${prefix}15-kategori-detail")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForText("Saldo semua dompet")
    }

    @Test fun capture() {
        assumeTrue("run with -Pscreenshots", System.getProperty("famos.screenshots") == "true")
        rule.waitUntil(10_000) { rule.onAllNodesWithTextCompat("Mulai") || rule.onAllNodesWithTextCompat("Beranda") }
        if (rule.onAllNodesWithTextCompat("Mulai")) shot("00-onboarding")
        rule.passOnboarding()
        seed()
        tour("light-")
        rule.openTab("Beranda")
        rule.onNodeWithText("Analisis AI").performClick(); rule.waitForText("Isi API key"); shot("light-11-ai")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForText("Saldo semua dompet")
        rule.onNodeWithContentDescription("Tandai lunas IPL Cluster").performScrollTo().performClick(); rule.waitForText("✓ Tandai lunas"); shot("light-12-form-bayar")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        runBlocking { ApplicationProvider.getApplicationContext<android.content.Context>().famosContainer.settings.setThemeMode(ThemeMode.DARK) }
        rule.waitForText("Beranda")
        tour("dark-")
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCompat(text: String) =
    onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()

package id.famos.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import id.famos.app.MainActivity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.famosContainer
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * UI regression sweep on a narrow phone, with normal and large system fonts. Each step is isolated so one
 * broken screen does not hide the rest. Skipped unless `-Pscreenshots`; output in app/build/screenshots/regress.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RegressionTour {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val out = File(System.getProperty("famos.shots.dir") ?: "build/screenshots", "regress")
    private val failures = mutableListOf<String>()

    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        out.mkdirs()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun step(name: String, block: () -> Unit) {
        try { block() } catch (e: Throwable) { failures += "$name: ${e.message?.lineSequence()?.first()}" }
    }

    /** Scrolls the screen's list (lazy or not) until [text] is composed, then clicks it. */
    private fun scrollAndClick(text: String) {
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(text))
        rule.onNodeWithText(text).performClick()
    }

    private fun back() = rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private fun dismissSheet() {
        val roots = rule.onAllNodes(isRoot())
        val count = roots.fetchSemanticsNodes().size
        roots[count - 1].performTouchInput { click(androidx.compose.ui.geometry.Offset(10f, 10f)) }
        rule.waitUntil(10_000) { rule.onAllNodes(isRoot()).fetchSemanticsNodes().size == 1 }
    }

    private fun seed() = runBlocking {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>().famosContainer
        val t = Instant.now()
        val today = LocalDate.now()
        c.bills.save(id.famos.app.core.db.BillEntity(id = "r1", name = "Cicilan motor Honda Beat bulanan keluarga", amount = 1_250_000, firstDueDate = today.plusDays(3), intervalMonths = 1, createdAt = t, updatedAt = t))
        c.ledger.saveWallet(WalletEntity("w-long", "Tabungan Kontrakan Bersama Keluarga Besar", WalletType.BANK, "🏦", 125_000_000, today.minusMonths(6), createdAt = t, updatedAt = t))
        c.ledger.saveWallet(WalletEntity("w-neg", "GoPay", WalletType.EWALLET, "📱", -2_500_000, today.minusMonths(6), createdAt = t, updatedAt = t))
        repeat(3) { m ->
            c.ledger.save(id.famos.app.core.data.TxDraft(TxType.EXPENSE, today.minusMonths(m + 1L).withDayOfMonth(5), listOf(LineDraft("w-long", "cat-groceries", -2_000_000L)), "Belanja bulanan keluarga besar di pasar"))
        }
        c.ledger.save(id.famos.app.core.data.TxDraft(TxType.INCOME, today.withDayOfMonth(1), listOf(LineDraft("w-long", "cat-salary", 25_000_000)), "Gaji"))
        c.ledger.save(id.famos.app.core.data.TxDraft(TxType.EXPENSE, today, listOf(LineDraft("w-neg", "cat-groceries", -3_450_000)), "Belanja"))
        c.budgets.setLimit("cat-groceries", YearMonth.from(today), 3_000_000, false)
        c.budgets.setLimit("cat-food", YearMonth.from(today), 1_500_000, false)
    }

    private fun sweep(prefix: String) {
        rule.passOnboarding()
        seed()
        step("$prefix beranda") { rule.openTab("Beranda"); rule.waitForText("Saldo semua dompet"); shot("${prefix}01-beranda") }
        step("$prefix transaksi") { rule.openTab("Keuangan", "Transaksi"); rule.waitForText("Laporan"); shot("${prefix}02-transaksi") }
        step("$prefix anggaran") { rule.openTab("Keuangan", "Anggaran"); rule.waitForText("Atur anggaran"); shot("${prefix}03-anggaran") }
        step("$prefix editor anggaran") {
            scrollAndClick("+ Atur anggaran kategori"); rule.waitForText("Kategori pengeluaran")
            rule.onNodeWithText("🍜  Makan").performClick(); rule.waitForText("Simpan anggaran"); shot("${prefix}04-editor-anggaran"); dismissSheet()
        }
        step("$prefix tagihan") { rule.openTab("Keuangan", "Tagihan"); rule.waitForText("Cicilan motor"); shot("${prefix}05-tagihan") }
        step("$prefix form tagihan") {
            rule.onNodeWithContentDescription("Tambah tagihan").performClick(); rule.waitForText("Frekuensi"); shot("${prefix}06-form-tagihan"); back()
        }
        step("$prefix dompet") { rule.openTab("Keuangan", "Dompet"); rule.waitForText("Total saldo"); shot("${prefix}07-dompet") }
        step("$prefix form dompet") {
            scrollAndClick("+ Tambah dompet"); rule.waitForText("Saldo awal"); shot("${prefix}08-form-dompet"); back()
        }
        step("$prefix catat") {
            rule.onNodeWithContentDescription("Catat transaksi").performClick(); rule.waitForText("Transfer"); shot("${prefix}09-catat"); dismissSheet()
        }
        step("$prefix laporan") {
            rule.openTab("Keuangan", "Transaksi"); scrollAndClick("Laporan ›")
            rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("YANG BERUBAH"))
            rule.waitForText("YANG BERUBAH"); shot("${prefix}10-laporan")
            scrollAndClick("+ Tulis catatan"); rule.waitForText("Catatan baru"); shot("${prefix}11-catatan"); dismissSheet(); back()
        }
        step("$prefix atur") { rule.openTab("Atur"); rule.waitForText("TAMPILAN"); shot("${prefix}12-atur") }
        println("REGRESS_FAILURES ${failures.size}: ${failures.joinToString(" | ")}")
    }

    @Test fun narrowNormalFont() {
        assumeTrue("run with -Pscreenshots", System.getProperty("famos.screenshots") == "true")
        sweep("n-")
    }

    @Test fun narrowLargeFont() {
        assumeTrue("run with -Pscreenshots", System.getProperty("famos.screenshots") == "true")
        RuntimeEnvironment.setFontScale(1.4f)
        rule.activityRule.scenario.recreate()
        sweep("f-")
    }
}

package id.famos.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.famos.app.MainActivity
import id.famos.app.core.domain.Direction
import id.famos.app.core.domain.ImportCandidate
import id.famos.app.core.domain.TxSource
import id.famos.app.famosContainer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** Notification import: queued items show up, one is saved through the pre-filled sheet, one is discarded. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestFamosApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportReviewFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun reviewSaveAndDiscard() {
        rule.passOnboarding()
        val container = rule.activity.applicationContext.famosContainer
        val now = Instant.now()
        runBlocking {
            container.imports.add("id.dana", now, "t1", ImportCandidate(45_000, Direction.OUT, "Warung Test"), "wallet-main")
            container.imports.add("id.dana", now.minusSeconds(3_600), "t2", ImportCandidate(100_000, Direction.IN, "Budi Test"), "wallet-main")
        }

        rule.openTab("Keuangan", "Transaksi")
        rule.waitForText("2 transaksi menunggu")
        rule.onNodeWithText("Tinjau ›").performClick()
        rule.waitForText("Menunggu konfirmasi")
        rule.waitForText("Warung Test")
        rule.waitForText("Budi Test")
        rule.waitForText("−Rp45.000")

        // Opening a row shows the sheet pre-filled; choosing a category and saving creates one transaction.
        rule.onNodeWithText("Warung Test").performClick()
        rule.waitForText("Keluar")
        rule.waitForText("Rp45.000")
        rule.onNodeWithContentDescription("Kategori Makan").performScrollTo().performClick()
        rule.onNodeWithText("Simpan").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size == 1 }

        val saved = runBlocking { container.db.ledgerDao().allTransactions().filter { it.source == TxSource.IMPORT } }
        assertEquals(1, saved.size)
        assertEquals("Warung Test", saved.single().note)

        // The saved row left the queue; discarding the other one empties it.
        rule.waitUntil(10_000) { rule.onAllNodesWithTextCount("Warung Test") == 0 }
        rule.onNodeWithText("Buang").performClick()
        rule.waitForText("Tidak ada yang menunggu")
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}

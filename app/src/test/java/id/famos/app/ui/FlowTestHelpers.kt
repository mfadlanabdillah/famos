package id.famos.app.ui

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role

fun ComposeTestRule.waitForText(text: String, timeoutMs: Long = 10_000) = waitUntil(timeoutMs) {
    onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
}

private fun ComposeTestRule.has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

/**
 * Completes onboarding if shown. The settings DataStore is a process-wide singleton, so a previous
 * test in the same Robolectric sandbox may already have finished onboarding.
 */
fun ComposeTestRule.passOnboarding() {
    waitUntil(10_000) { has("Mulai") || has("Beranda") }
    if (has("Mulai")) onNodeWithText("Mulai").performScrollTo().performClick()
    waitForText("Beranda")
}

/** Opens a bottom tab and, for tabs with sections (Rumah, Keuangan), one of its sections. */
fun ComposeTestRule.openTab(tab: String, section: String? = null) {
    onNode(hasText(tab) and hasClickAction()).performClick()
    if (section != null) {
        waitForText(section)
        onNode(hasText(section) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
    }
}

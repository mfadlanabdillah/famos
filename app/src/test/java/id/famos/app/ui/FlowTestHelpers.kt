package id.famos.app.ui

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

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

package id.famos.app.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Limits the system font scale for navigation chrome (tabs, bottom bar, pills) whose labels are single
 * words in fixed-width slots: at large scales they would break mid-word. Body text keeps the full scale.
 */
@Composable
fun CappedFontScale(max: Float = CHROME_MAX_FONT_SCALE, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= max) {
        content()
    } else {
        CompositionLocalProvider(LocalDensity provides Density(density.density, max), content = content)
    }
}

const val CHROME_MAX_FONT_SCALE = 1.15f

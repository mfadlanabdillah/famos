package id.famos.app.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import id.famos.app.core.settings.ThemeMode

private fun FamosColors.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = Color(0xFF0F4A45), onPrimaryContainer = Color(0xFFBDF2EC),
        secondary = secondary, onSecondary = onSecondary,
        secondaryContainer = Color(0xFF334155), onSecondaryContainer = Color(0xFFE2E8F0),
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = Color(0xFF5C4300), onTertiaryContainer = Color(0xFFFFE29A),
        background = background, onBackground = onSurface,
        surface = background, onSurface = onSurface,
        surfaceVariant = surface, onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = background, surfaceContainerLow = surface,
        surfaceContainer = surface, surfaceContainerHigh = Color(0xFF1F3534), surfaceContainerHighest = Color(0xFF274240),
        outline = outline, outlineVariant = outline,
        error = statusOverdue, onError = Color(0xFF3D0012),
        errorContainer = Color(0xFF5C1426), onErrorContainer = Color(0xFFFFD9DF),
    )
} else {
    lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = Color(0xFFCCEBE7), onPrimaryContainer = Color(0xFF06403B),
        secondary = secondary, onSecondary = onSecondary,
        secondaryContainer = Color(0xFFE2E8F0), onSecondaryContainer = Color(0xFF1E293B),
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = Color(0xFFFFEFC7), onTertiaryContainer = Color(0xFF5C3B00),
        background = background, onBackground = onSurface,
        surface = background, onSurface = onSurface,
        surfaceVariant = surface, onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = Color.White, surfaceContainerLow = surface,
        surfaceContainer = surface, surfaceContainerHigh = Color(0xFFEBF1F0), surfaceContainerHighest = Color(0xFFE2EAE8),
        outline = outline, outlineVariant = outline,
        error = statusOverdue, onError = Color.White,
        errorContainer = Color(0xFFFFE0E5), onErrorContainer = Color(0xFF7A0A22),
    )
}

private val FamosShapes = Shapes(
    small = RoundedCornerShape(Radius.s),
    medium = RoundedCornerShape(Radius.m),
    large = RoundedCornerShape(Radius.l),
)

@Composable
fun FamosTheme(themeMode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkFamosColors else LightFamosColors
    CompositionLocalProvider(LocalFamosColors provides colors) {
        MaterialTheme(colorScheme = colors.toColorScheme(), typography = FamosTypography, shapes = FamosShapes, content = content)
    }
}

object FamosTheme {
    val colors: FamosColors
        @Composable @ReadOnlyComposable get() = LocalFamosColors.current
}

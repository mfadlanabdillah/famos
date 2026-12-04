package id.famos.app.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import id.famos.app.core.settings.ThemeMode

private fun FamosColors.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = Color(0xFF21473D), onPrimaryContainer = Color(0xFFC4EADB),
        secondary = secondary, onSecondary = onSecondary,
        secondaryContainer = Color(0xFF1B3A52), onSecondaryContainer = Color(0xFFD1E8F7),
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = Color(0xFF4A1812), onTertiaryContainer = Color(0xFFFFDAD4),
        background = background, onBackground = onSurface,
        surface = surface, onSurface = onSurface,
        surfaceVariant = usageTrack, onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = background, surfaceContainerLow = paper,
        surfaceContainer = paper, surfaceContainerHigh = Color(0xFF203029),
        surfaceContainerHighest = Color(0xFF293D34),
        outline = outline, outlineVariant = rule,
        error = statusOverdue, onError = Color(0xFF3B0A06),
        errorContainer = Color(0xFF4A1812), onErrorContainer = Color(0xFFFFDAD4),
    )
} else {
    lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = Color(0xFFD5E7DF), onPrimaryContainer = Color(0xFF17382E),
        secondary = secondary, onSecondary = onSecondary,
        secondaryContainer = Color(0xFFDCE7F0), onSecondaryContainer = Color(0xFF123A5B),
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = Color(0xFFF0DCD6), onTertiaryContainer = Color(0xFF7A1913),
        background = background, onBackground = onSurface,
        surface = surface, onSurface = onSurface,
        surfaceVariant = usageTrack, onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = paper, surfaceContainerLow = paper,
        surfaceContainer = paper, surfaceContainerHigh = Color(0xFFEFEADB),
        surfaceContainerHighest = Color(0xFFE7E0CF),
        outline = outline, outlineVariant = rule,
        error = statusOverdue, onError = Color(0xFFFFF8F2),
        errorContainer = Color(0xFFF0DCD6), onErrorContainer = Color(0xFF7A1913),
    )
}

private val FamosShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.s),
    small = RoundedCornerShape(Radius.s),
    medium = RoundedCornerShape(Radius.m),
    large = RoundedCornerShape(Radius.l),
    extraLarge = RoundedCornerShape(Radius.l),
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

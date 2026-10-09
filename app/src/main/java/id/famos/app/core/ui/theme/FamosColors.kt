package id.famos.app.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.UsageLevel

@Immutable
data class CategoryColors(val fg: Color, val container: Color, val onContainer: Color)

/** Brand, category and status colors that Material 3 has no slot for. */
@Immutable
data class FamosColors(
    val primary: Color,
    val onPrimary: Color,
    /** Neutral companion to [primary]: secondary buttons, selected chips, quiet icons. */
    val secondary: Color,
    val onSecondary: Color,
    /** Highlight for the main actions (centre "+", FABs) and badges; never used for status. */
    val accent: Color,
    val onAccent: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val background: Color,
    val surface: Color,
    val outline: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val bill: CategoryColors,
    val stock: CategoryColors,
    val service: CategoryColors,
    val statusOverdue: Color,
    val statusToday: Color,
    val statusOk: Color,
    val usageTrack: Color,
    val isDark: Boolean,
) {
    val gradient: Brush get() = Brush.linearGradient(listOf(gradientStart, gradientEnd))

    fun category(type: RefType): CategoryColors = when (type) {
        RefType.BILL -> bill
        RefType.STOCK -> stock
        RefType.ASSET -> service
    }

    fun usage(level: UsageLevel): Color = when (level) {
        UsageLevel.OK -> statusOk
        UsageLevel.LOW -> statusToday
        UsageLevel.EMPTY -> statusOverdue
    }

    /** Color for "days until due": negative is overdue, 0 is today. */
    fun due(days: Long): Color = when {
        days < 0 -> statusOverdue
        days == 0L -> statusToday
        else -> onSurfaceVariant
    }
}

val LightFamosColors = FamosColors(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF475569),
    onSecondary = Color(0xFFFFFFFF),
    accent = Color(0xFFF59E0B),
    onAccent = Color(0xFF2A1B00),
    gradientStart = Color(0xFF0A5A54),
    gradientEnd = Color(0xFF108078),
    background = Color(0xFFF4F7F6),
    surface = Color(0xFFFFFFFF),
    outline = Color(0xFFCFE0DD),
    onSurface = Color(0xFF10201E),
    onSurfaceVariant = Color(0xFF4A5F5C),
    bill = CategoryColors(Color(0xFFE5594F), Color(0xFFFFE4E0), Color(0xFFA32A22)),
    stock = CategoryColors(Color(0xFFF2B705), Color(0xFFFFF1CC), Color(0xFF7A5200)),
    service = CategoryColors(Color(0xFF1FA2E0), Color(0xFFDDF4FF), Color(0xFF0B5C85)),
    statusOverdue = Color(0xFFD92D4B),
    statusToday = Color(0xFFE89B00),
    statusOk = Color(0xFF16A34A),
    usageTrack = Color(0xFFE3ECEA),
    isDark = false,
)

val DarkFamosColors = FamosColors(
    primary = Color(0xFF4FD1C5),
    onPrimary = Color(0xFF00322E),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    accent = Color(0xFFFBBF24),
    onAccent = Color(0xFF2A1B00),
    gradientStart = Color(0xFF0D4F4A),
    gradientEnd = Color(0xFF11766D),
    background = Color(0xFF0F1A19),
    surface = Color(0xFF182827),
    outline = Color(0xFF2F4543),
    onSurface = Color(0xFFE4F0EE),
    onSurfaceVariant = Color(0xFFA3BAB6),
    bill = CategoryColors(Color(0xFFFF8A80), Color(0xFF4A1F1B), Color(0xFFFFC2BC)),
    stock = CategoryColors(Color(0xFFFFD24D), Color(0xFF3F3210), Color(0xFFFFE08A)),
    service = CategoryColors(Color(0xFF5CC4F5), Color(0xFF10324A), Color(0xFFA6E0FF)),
    statusOverdue = Color(0xFFFF6B81),
    statusToday = Color(0xFFFFB84D),
    statusOk = Color(0xFF4ADE80),
    usageTrack = Color(0xFF25403D),
    isDark = true,
)

val LocalFamosColors = staticCompositionLocalOf { LightFamosColors }

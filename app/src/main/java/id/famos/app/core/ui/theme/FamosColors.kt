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
    primary = Color(0xFF5B3FD9),
    onPrimary = Color(0xFFFFFFFF),
    gradientStart = Color(0xFF5B3FD9),
    gradientEnd = Color(0xFFE0487A),
    background = Color(0xFFF6F5FB),
    surface = Color(0xFFFFFFFF),
    outline = Color(0xFFD8D2F0),
    onSurface = Color(0xFF1B1636),
    onSurfaceVariant = Color(0xFF5E5880),
    bill = CategoryColors(Color(0xFFE0487A), Color(0xFFFFE3EC), Color(0xFFB0154A)),
    stock = CategoryColors(Color(0xFFF2B705), Color(0xFFFFF1CC), Color(0xFF7A5200)),
    service = CategoryColors(Color(0xFF1FA2E0), Color(0xFFDDF4FF), Color(0xFF0B5C85)),
    statusOverdue = Color(0xFFD92D4B),
    statusToday = Color(0xFFE89B00),
    statusOk = Color(0xFF22A36B),
    usageTrack = Color(0xFFEEEAF8),
    isDark = false,
)

val DarkFamosColors = FamosColors(
    primary = Color(0xFF9B87FF),
    onPrimary = Color(0xFF1B1147),
    gradientStart = Color(0xFF4A33B8),
    gradientEnd = Color(0xFFB8385F),
    background = Color(0xFF14112A),
    surface = Color(0xFF211C3D),
    outline = Color(0xFF3B3468),
    onSurface = Color(0xFFECE9FA),
    onSurfaceVariant = Color(0xFFB4ADD6),
    bill = CategoryColors(Color(0xFFFF7FA6), Color(0xFF4A1A2E), Color(0xFFFFB3CA)),
    stock = CategoryColors(Color(0xFFFFD24D), Color(0xFF3F3210), Color(0xFFFFE08A)),
    service = CategoryColors(Color(0xFF5CC4F5), Color(0xFF10324A), Color(0xFFA6E0FF)),
    statusOverdue = Color(0xFFFF6B81),
    statusToday = Color(0xFFFFB84D),
    statusOk = Color(0xFF4FD39A),
    usageTrack = Color(0xFF2F2956),
    isDark = true,
)

val LocalFamosColors = staticCompositionLocalOf { LightFamosColors }

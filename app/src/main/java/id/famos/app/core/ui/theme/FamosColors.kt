package id.famos.app.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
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
    /** Document blue: headers, links, secondary marks. */
    val secondary: Color,
    val onSecondary: Color,
    /** Stamp red: the one loud action and every late state. */
    val accent: Color,
    val onAccent: Color,
    /** Desk behind the file. */
    val background: Color,
    /** Paper the file is printed on. */
    val surface: Color,
    val paper: Color,
    val outline: Color,
    /** One-pixel rules and column separators. */
    val rule: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    /** Folder tab and primary document ink. */
    val folder: Color,
    val stamp: Color,
    val document: Color,
    val bill: CategoryColors,
    val stock: CategoryColors,
    val service: CategoryColors,
    val statusOverdue: Color,
    val statusToday: Color,
    val statusOk: Color,
    val usageTrack: Color,
    val isDark: Boolean,
) {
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
    primary = Color(0xFF2F5D50),
    onPrimary = Color(0xFFF7F5EE),
    secondary = Color(0xFF1F4E79),
    onSecondary = Color(0xFFF7F5EE),
    accent = Color(0xFFB3261E),
    onAccent = Color(0xFFFFF8F2),
    background = Color(0xFFE5DFD1),
    surface = Color(0xFFF7F5EE),
    paper = Color(0xFFF7F5EE),
    outline = Color(0xFFB9B2A1),
    rule = Color(0xFFCEC7B6),
    onSurface = Color(0xFF1C2420),
    onSurfaceVariant = Color(0xFF52605A),
    folder = Color(0xFF2F5D50),
    stamp = Color(0xFFB3261E),
    document = Color(0xFF1F4E79),
    bill = CategoryColors(Color(0xFFB3261E), Color(0xFFF0DCD6), Color(0xFF7A1913)),
    stock = CategoryColors(Color(0xFF8A6410), Color(0xFFF1E5C2), Color(0xFF5B4208)),
    service = CategoryColors(Color(0xFF1F4E79), Color(0xFFDCE7F0), Color(0xFF123A5B)),
    statusOverdue = Color(0xFFB3261E),
    statusToday = Color(0xFF8A6410),
    statusOk = Color(0xFF2F6B4F),
    usageTrack = Color(0xFFE4DDCC),
    isDark = false,
)

val DarkFamosColors = FamosColors(
    primary = Color(0xFF7FC9B2),
    onPrimary = Color(0xFF09241C),
    secondary = Color(0xFF9CC7E8),
    onSecondary = Color(0xFF0B2233),
    accent = Color(0xFFFF8A80),
    onAccent = Color(0xFF3B0A06),
    background = Color(0xFF0E1512),
    surface = Color(0xFF16211C),
    paper = Color(0xFF16211C),
    outline = Color(0xFF3B4F45),
    rule = Color(0xFF2E4037),
    onSurface = Color(0xFFE9EFE9),
    onSurfaceVariant = Color(0xFFB3C2B8),
    folder = Color(0xFF7FC9B2),
    stamp = Color(0xFFFF8A80),
    document = Color(0xFF9CC7E8),
    bill = CategoryColors(Color(0xFFFF8A80), Color(0xFF3A1F1B), Color(0xFFFFC9C2)),
    stock = CategoryColors(Color(0xFFE0B64D), Color(0xFF352C12), Color(0xFFFFE29A)),
    service = CategoryColors(Color(0xFF9CC7E8), Color(0xFF163246), Color(0xFFCBE7F7)),
    statusOverdue = Color(0xFFFF8A80),
    statusToday = Color(0xFFE0B64D),
    statusOk = Color(0xFF7FC9B2),
    usageTrack = Color(0xFF24352C),
    isDark = true,
)

val LocalFamosColors = staticCompositionLocalOf { LightFamosColors }

package id.famos.app.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.famos.app.core.ui.theme.FamosColors
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing

enum class IllustrationKind { ALL_CLEAR, NO_STOCK, NO_ITEMS, EMPTY_HISTORY }

/** Small Compose-drawn illustration in theme colours (no image assets). */
@Composable
fun Illustration(kind: IllustrationKind, modifier: Modifier = Modifier) {
    val c = FamosTheme.colors
    Canvas(modifier.size(120.dp)) {
        drawCircle(c.usageTrack, radius = size.minDimension * 0.46f)
        when (kind) {
            IllustrationKind.ALL_CLEAR -> allClear(c)
            IllustrationKind.NO_STOCK -> box(c)
            IllustrationKind.NO_ITEMS -> house(c)
            IllustrationKind.EMPTY_HISTORY -> clipboard(c)
        }
    }
}

/** Illustration with a message, used for empty screens. */
@Composable
fun IllustratedEmpty(kind: IllustrationKind, title: String, body: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Illustration(kind)
        Text(title, style = MaterialTheme.typography.titleMedium, color = FamosTheme.colors.onSurface, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.m))
        if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = FamosTheme.colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

private fun DrawScope.allClear(c: FamosColors) {
    val r = size.minDimension * 0.28f
    drawCircle(Brush.linearGradient(listOf(c.gradientStart, c.gradientEnd)), radius = r, center = center)
    val p = Path().apply {
        moveTo(center.x - r * 0.45f, center.y + r * 0.02f)
        lineTo(center.x - r * 0.1f, center.y + r * 0.36f)
        lineTo(center.x + r * 0.48f, center.y - r * 0.3f)
    }
    drawPath(p, androidx.compose.ui.graphics.Color.White, style = Stroke(width = r * 0.18f, cap = StrokeCap.Round))
    listOf(Offset(0.2f, 0.25f), Offset(0.82f, 0.3f), Offset(0.78f, 0.8f)).forEachIndexed { i, o ->
        drawCircle(if (i == 1) c.stock.fg else c.bill.fg, radius = size.minDimension * 0.03f, center = Offset(size.width * o.x, size.height * o.y))
    }
}

private fun DrawScope.box(c: FamosColors) {
    val w = size.width * 0.5f
    val h = size.height * 0.36f
    val left = (size.width - w) / 2
    val top = size.height * 0.36f
    drawRoundRect(c.stock.fg, Offset(left, top), Size(w, h), CornerRadius(12f))
    drawRoundRect(c.stock.container, Offset(left - w * 0.06f, top - h * 0.3f), Size(w * 1.12f, h * 0.34f), CornerRadius(10f))
    drawLine(c.stock.onContainer, Offset(size.width / 2, top - h * 0.3f), Offset(size.width / 2, top + h), strokeWidth = 6f)
}

private fun DrawScope.house(c: FamosColors) {
    val w = size.width * 0.5f
    val left = (size.width - w) / 2
    val baseTop = size.height * 0.46f
    val roof = Path().apply {
        moveTo(left - w * 0.1f, baseTop)
        lineTo(size.width / 2, size.height * 0.22f)
        lineTo(left + w * 1.1f, baseTop)
        close()
    }
    drawPath(roof, c.bill.fg)
    drawRoundRect(c.service.fg, Offset(left, baseTop), Size(w, size.height * 0.3f), CornerRadius(8f))
    drawRoundRect(c.surface, Offset(size.width / 2 - w * 0.12f, baseTop + size.height * 0.12f), Size(w * 0.24f, size.height * 0.18f), CornerRadius(6f))
}

private fun DrawScope.clipboard(c: FamosColors) {
    val w = size.width * 0.42f
    val h = size.height * 0.52f
    val left = (size.width - w) / 2
    val top = size.height * 0.26f
    drawRoundRect(c.primary, Offset(left, top), Size(w, h), CornerRadius(14f))
    drawRoundRect(c.surface, Offset(left + w * 0.1f, top + h * 0.12f), Size(w * 0.8f, h * 0.8f), CornerRadius(8f))
    drawRoundRect(c.gradientEnd, Offset(size.width / 2 - w * 0.2f, top - h * 0.06f), Size(w * 0.4f, h * 0.14f), CornerRadius(8f))
    repeat(3) { i ->
        val y = top + h * (0.35f + i * 0.18f)
        drawLine(c.usageTrack, Offset(left + w * 0.24f, y), Offset(left + w * 0.76f, y), strokeWidth = 7f, cap = StrokeCap.Round)
    }
}

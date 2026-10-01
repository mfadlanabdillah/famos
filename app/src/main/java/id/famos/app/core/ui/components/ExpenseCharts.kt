package id.famos.app.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.famos.app.core.domain.MonthExpense
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.rememberAnimationsEnabled
import id.famos.app.core.ui.theme.FamosTheme

private val MONTH_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

fun monthShort(m: java.time.YearMonth) = MONTH_SHORT[m.monthValue - 1]

@Composable
private fun rememberGrow(): Float {
    val animate = rememberAnimationsEnabled()
    val grow = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(if (animate) 600 else 0)) }
    return grow.value
}

/** Monochrome bars for the hero card; the last (current) month is emphasised. */
@Composable
fun ExpenseSparkline(values: List<Long>, modifier: Modifier = Modifier, height: Dp = 34.dp) {
    val grow = rememberGrow()
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = "Grafik pengeluaran ${values.size} bulan" }) {
        if (values.isEmpty()) return@Canvas
        val gap = 6.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val h = (size.height * (v.toFloat() / max) * grow).coerceAtLeast(3.dp.toPx())
            val last = i == values.lastIndex
            drawRoundRect(
                Color.White.copy(alpha = if (last) 1f else 0.45f),
                Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(4.dp.toPx()),
            )
        }
    }
}

/** Stacked bars per category (bills, stock, services); tap a bar to select its month. */
@Composable
fun ExpenseChart(months: List<MonthExpense>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = FamosTheme.colors
    val grow = rememberGrow()
    val max = (months.maxOfOrNull { it.total } ?: 0L).coerceAtLeast(1L)
    Canvas(
        modifier.fillMaxWidth().height(160.dp)
            .pointerInput(months.size) {
                detectTapGestures { pos -> onSelect((pos.x / (size.width / months.size)).toInt().coerceIn(0, months.lastIndex)) }
            }
            .semantics { contentDescription = "Grafik pengeluaran per bulan, bulan terpilih ${monthShort(months[selected].month)} ${formatRupiah(months[selected].total)}" },
    ) {
        val gap = 10.dp.toPx()
        val w = (size.width - gap * (months.size - 1)) / months.size
        months.forEachIndexed { i, m ->
            val x = i * (w + gap)
            val alpha = if (i == selected) 1f else 0.55f
            var bottom = size.height
            listOf(m.bills to colors.bill.fg, m.stock to colors.stock.fg, m.services to colors.service.fg).forEach { (value, color) ->
                if (value > 0) {
                    val h = size.height * (value.toFloat() / max) * grow
                    drawRect(color.copy(alpha = alpha), Offset(x, bottom - h), Size(w, h))
                    bottom -= h
                }
            }
            if (m.total == 0L) drawRoundRect(colors.usageTrack, Offset(x, size.height - 3.dp.toPx()), Size(w, 3.dp.toPx()), CornerRadius(2f))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        months.forEachIndexed { i, m ->
            Text(
                monthShort(m.month),
                style = MaterialTheme.typography.labelSmall,
                color = if (i == selected) colors.onSurface else colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

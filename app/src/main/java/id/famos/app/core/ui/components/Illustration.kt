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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing

enum class IllustrationKind { ALL_CLEAR, NO_STOCK, NO_ITEMS, EMPTY_HISTORY }

/** A drawn household file: folder, sheet, ruled lines, and a category-coloured tab. */
@Composable
fun Illustration(kind: IllustrationKind, modifier: Modifier = Modifier) {
    val c = FamosTheme.colors
    Canvas(modifier.size(132.dp)) {
        val w = size.width
        val h = size.height
        val left = w * 0.10f
        val top = h * 0.30f
        val folderW = w * 0.80f
        val folderH = h * 0.48f
        val paperLeft = w * 0.18f
        val paperTop = h * 0.36f
        val paperW = w * 0.64f
        val paperH = h * 0.34f

        val tabColor = when (kind) {
            IllustrationKind.ALL_CLEAR -> c.statusOk
            IllustrationKind.NO_STOCK -> c.stock.fg
            IllustrationKind.NO_ITEMS -> c.document
            IllustrationKind.EMPTY_HISTORY -> c.onSurfaceVariant
        }
        drawRoundRect(tabColor, Offset(left, h * 0.21f), Size(w * 0.36f, h * 0.14f), CornerRadius(3f))
        drawRoundRect(c.folder, Offset(left, top), Size(folderW, folderH), CornerRadius(4f))
        drawRoundRect(c.paper, Offset(paperLeft, paperTop), Size(paperW, paperH), CornerRadius(2f))
        drawRoundRect(c.rule, Offset(paperLeft, paperTop), Size(paperW, paperH), CornerRadius(2f), style = Stroke(1.5f))
        repeat(3) { i ->
            val y = paperTop + paperH * (0.28f + i * 0.18f)
            drawLine(c.rule, Offset(paperLeft + paperW * 0.12f, y), Offset(paperLeft + paperW * 0.88f, y), strokeWidth = 1.5f)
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

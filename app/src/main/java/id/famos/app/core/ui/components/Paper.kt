package id.famos.app.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.FileLabelStyle
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

/** A sheet of paper in the household file: flat, ruled, never shadowed. */
@Composable
fun PaperSheet(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FamosTheme.colors
    Surface(
        color = colors.paper,
        shape = RoundedCornerShape(Radius.m),
        border = BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** The tab that sticks out of a paper sheet or a folder divider. */
@Composable
fun FolderTab(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = FamosTheme.colors.folder,
    contentColor: Color = FamosTheme.colors.onPrimary,
) {
    Box(
        modifier
            .background(color, RoundedCornerShape(topStart = Radius.m, topEnd = Radius.m))
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
    ) {
        Text(text.uppercase(), style = FileLabelStyle, color = contentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Rotated rubber stamp: the status mark, never a coloured pill. */
@Composable
fun Stamp(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = FamosTheme.colors.stamp,
    angle: Float = -6f,
) {
    Box(
        modifier
            .rotate(angle)
            .border(1.5.dp, color, RoundedCornerShape(Radius.s))
            .padding(horizontal = Spacing.s, vertical = 2.dp),
    ) {
        Text(
            text.uppercase(),
            style = FileLabelStyle,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier, color: Color = FamosTheme.colors.rule) {
    HorizontalDivider(modifier, thickness = 1.dp, color = color)
}

/** Small typed section heading with its rule, like a printed file index. */
@Composable
fun FileSectionHeader(text: String, modifier: Modifier = Modifier, count: Int? = null) {
    Column(modifier.fillMaxWidth().padding(top = Spacing.m)) {
        Text(
            if (count == null) text.uppercase() else "${text.uppercase()} · $count",
            style = FileLabelStyle,
            color = FamosTheme.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
        )
        Rule(Modifier.padding(horizontal = Spacing.l))
    }
}


/** One-line ledger figure that shrinks instead of wrapping on narrow phones or large font scales. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LedgerAmount(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = FamosTheme.colors.onSurface,
    maxSize: TextUnit = 28.sp,
    minSize: TextUnit = 15.sp,
    textAlign: TextAlign = TextAlign.Start,
) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.titleLarge.copy(
            fontFamily = id.famos.app.core.ui.theme.Archivo,
            fontSize = maxSize,
            lineHeight = maxSize,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            fontFeatureSettings = "tnum",
        ),
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize, stepSize = 1.sp),
    )
}

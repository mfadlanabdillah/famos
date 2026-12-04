package id.famos.app.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.famos.app.core.ui.rememberAnimationsEnabled
import id.famos.app.core.ui.theme.CategoryColors
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.FileLabelStyle
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

/** Progress bar that grows from 0 on first show (instant when animations are off). */
@Composable
fun AnimatedBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val animate = rememberAnimationsEnabled()
    val value = remember { Animatable(if (animate) 0f else progress.coerceIn(0f, 1f)) }
    LaunchedEffect(progress) { value.animateTo(progress.coerceIn(0f, 1f), tween(if (animate) 600 else 0)) }
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(Radius.s)).background(FamosTheme.colors.usageTrack)) {
        Box(Modifier.fillMaxWidth(value.value).height(6.dp).clip(RoundedCornerShape(Radius.s)).background(color))
    }
}

/**
 * Top sheet of a detail screen: category stamp, caption, big status, sub text, optional progress
 * and the primary actions.
 */
@Composable
fun StatusHeader(
    category: CategoryColors,
    caption: String,
    status: String,
    statusColor: Color,
    sub: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    emoji: String? = null,
    progressLabel: String? = null,
    progress: Float? = null,
    progressColor: Color = category.fg,
    inset: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = FamosTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = if (inset) Spacing.m else 0.dp, vertical = Spacing.xs)) {
        FolderTab(caption)
        PaperSheet {
            Box(Modifier.fillMaxWidth().height(2.dp).background(category.fg.copy(alpha = 0.55f)))
            Column(Modifier.padding(Spacing.l)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(Radius.s))
                            .background(category.container),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            emoji != null -> Text(emoji, fontSize = 22.sp)
                            icon != null -> Icon(icon, contentDescription = null, tint = category.onContainer)
                        }
                    }
                    Spacer(Modifier.width(Spacing.m))
                    Column(Modifier.weight(1f)) {
                        Text("STATUS BERKAS", style = FileLabelStyle, color = colors.onSurfaceVariant)
                        Text(status, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = statusColor)
                        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                if (progress != null) {
                    if (progressLabel != null) {
                        Text(progressLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.m, bottom = Spacing.xs))
                    } else {
                        Spacer(Modifier.height(Spacing.m))
                    }
                    AnimatedBar(progress, progressColor)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = Spacing.m),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

/** Label/value pairs in two columns inside a sheet. */
@Composable
fun InfoGrid(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    InfoCard(modifier) {
        items.chunked(2).forEachIndexed { i, pair ->
            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else Spacing.m)) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label.uppercase(), style = FileLabelStyle, color = FamosTheme.colors.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.titleMedium, color = FamosTheme.colors.onSurface)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

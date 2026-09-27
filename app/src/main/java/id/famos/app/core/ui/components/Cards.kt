package id.famos.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.IntrinsicSize as FoundationIntrinsicSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.famos.app.core.ui.theme.CategoryColors
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

/** Gradient summary card at the top of the dashboard. */
@Composable
fun HeroCard(
    caption: String,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.l))
            .background(FamosTheme.colors.gradient)
            .padding(Spacing.l),
    ) {
        Text(caption, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
        Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) Text(subtitle, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall)
        content()
    }
}

/** Surface card with a colored stripe on the left (category or status). */
@Composable
fun StatusCard(
    stripe: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        color = FamosTheme.colors.surface,
        shape = RoundedCornerShape(Radius.m),
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs),
    ) {
        Row(Modifier.height(FoundationIntrinsicSize.Min).let { if (onClick != null) it.clickable(onClick = onClick) else it }) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(stripe))
            CompositionLocalProvider(LocalContentColor provides FamosTheme.colors.onSurface) {
                Row(
                    Modifier.weight(1f).padding(Spacing.m),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

/** Plain surface card for detail content. */
@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = FamosTheme.colors.surface,
        shape = RoundedCornerShape(Radius.m),
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs),
    ) {
        CompositionLocalProvider(LocalContentColor provides FamosTheme.colors.onSurface) {
            Column(Modifier.padding(Spacing.l), content = content)
        }
    }
}

/** Rounded square badge with an icon or emoji in category colors. */
@Composable
fun CategoryBadge(colors: CategoryColors, icon: ImageVector? = null, emoji: String? = null) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(Radius.s)).background(colors.container),
        contentAlignment = Alignment.Center,
    ) {
        when {
            emoji != null -> Text(emoji, fontSize = 20.sp)
            icon != null -> Icon(icon, contentDescription = null, tint = colors.onContainer)
        }
    }
}

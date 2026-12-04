package id.famos.app.core.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.famos.app.core.ui.theme.CategoryColors
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.FileLabelStyle
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

/** The top sheet of the file: folder tab, recorded balance, and a verification stamp. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroCard(
    caption: String,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    tab: String = "Berkas Keluarga",
    stamp: String? = "Tercatat",
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        FolderTab(tab)
        PaperSheet {
            Column(Modifier.padding(Spacing.l)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(caption, style = FileLabelStyle, color = FamosTheme.colors.onSurfaceVariant)
                        LedgerAmount(title)
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FamosTheme.colors.onSurfaceVariant)
                        }
                    }
                    if (stamp != null) Stamp(stamp)
                }
                content()
            }
        }
    }
}

/** A paper slip in a list: a classification rule on top, ruled content, no side bar. */
@Composable
fun StatusCard(
    stripe: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        color = FamosTheme.colors.paper,
        shape = RoundedCornerShape(Radius.m),
        border = androidx.compose.foundation.BorderStroke(1.dp, FamosTheme.colors.rule),
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 3.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(2.dp).background(stripe.copy(alpha = 0.55f)))
            Row(
                Modifier.let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(Spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides FamosTheme.colors.onSurface) {
                    content()
                }
            }
        }
    }
}

/** Plain paper sheet for detail content. */
@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    PaperSheet(modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs), padding = androidx.compose.foundation.layout.PaddingValues(Spacing.l), content = content)
}

/** Square document stamp with an icon or emoji in category ink. */
@Composable
fun CategoryBadge(colors: CategoryColors, icon: ImageVector? = null, emoji: String? = null) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(Radius.s))
            .background(colors.container)
            .border(1.dp, colors.fg.copy(alpha = 0.35f), RoundedCornerShape(Radius.s)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            emoji != null -> Text(emoji, fontSize = 20.sp)
            icon != null -> Icon(icon, contentDescription = null, tint = colors.onContainer)
        }
    }
}

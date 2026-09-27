package id.famos.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

/** A titled card holding [SettingsRow]s. */
@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionHeader(title)
    Surface(
        shape = RoundedCornerShape(Radius.m),
        color = FamosTheme.colors.surface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m),
    ) { Column(content = content) }
}

/** Icon tile, title, optional subtitle, and a trailing value / status dot / chevron. */
@Composable
fun SettingsRow(
    icon: String,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    statusDot: Color? = null,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = FamosTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = Spacing.m, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(colors.usageTrack),
            contentAlignment = Alignment.Center,
        ) { Text(icon, fontSize = 16.sp) }
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (value != null) {
            Text(
                value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp).padding(start = Spacing.s),
            )
        }
        if (statusDot != null) Box(Modifier.padding(start = Spacing.s).size(10.dp).clip(CircleShape).background(statusDot))
        if (onClick != null) Text("›", color = colors.outline, fontSize = 22.sp, modifier = Modifier.padding(start = Spacing.s))
    }
    if (divider) HorizontalDivider(color = colors.usageTrack, modifier = Modifier.padding(start = 58.dp))
}

package id.famos.app.core.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.famos.app.core.ui.theme.CategoryColors
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(Radius.s),
        colors = ButtonDefaults.buttonColors(containerColor = FamosTheme.colors.folder, contentColor = FamosTheme.colors.onPrimary),
        modifier = modifier,
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Outlined, low-emphasis action. Supports long-press for secondary choices. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val colors = FamosTheme.colors
    Box(
        modifier
            .clip(RoundedCornerShape(Radius.s))
            .border(1.dp, colors.outline, RoundedCornerShape(Radius.s))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, role = Role.Button)
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = colors.folder, style = MaterialTheme.typography.labelLarge) }
}

/** A tab-like filter: square edges, full border, inked when selected. */
@Composable
fun CategoryChip(label: String, colors: CategoryColors, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Radius.s)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) FamosTheme.colors.folder else FamosTheme.colors.paper)
            .border(1.dp, if (selected) FamosTheme.colors.folder else colors.fg.copy(alpha = 0.55f), shape)
            .combinedClickableCompat(onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.m, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) FamosTheme.colors.onPrimary else colors.fg,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = combinedClickable(onClick = onClick, role = Role.Button)

/** Horizontal progress bar showing how much of a stock cycle is used. */
@Composable
fun UsageBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val track = FamosTheme.colors.usageTrack
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(Radius.s)).background(track)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(Radius.s)).background(color))
    }
}

/** Floating action button in stamp red: the single loud action on the file. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccentFab(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier, label: String? = null) {
    Box(
        modifier
            .height(56.dp)
            .let { if (label == null) it.size(56.dp) else it }
            .shadow(4.dp, RoundedCornerShape(Radius.l))
            .clip(RoundedCornerShape(Radius.l))
            .background(FamosTheme.colors.stamp)
            .combinedClickable(onClick = onClick, role = Role.Button)
            .semantics { this.contentDescription = contentDescription; role = Role.Button }
            .padding(horizontal = if (label == null) 0.dp else Spacing.l),
        contentAlignment = Alignment.Center,
    ) {
        // A label tells item FABs apart from the centre "+" (new transaction) in the bottom bar.
        if (label == null) {
            Icon(Icons.Default.Add, contentDescription = null, tint = FamosTheme.colors.onAccent)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Add, contentDescription = null, tint = FamosTheme.colors.onAccent)
                Text(label, color = FamosTheme.colors.onAccent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = Spacing.xs))
            }
        }
    }
}


/** Single-choice filter with the archive palette instead of Material secondary blue. */
@Composable
fun FileFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable () -> Unit,
) {
    val colors = FamosTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        shape = RoundedCornerShape(Radius.s),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.paper,
            labelColor = colors.onSurface,
            selectedContainerColor = colors.folder,
            selectedLabelColor = colors.onPrimary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outline,
            selectedBorderColor = colors.folder,
        ),
        modifier = modifier,
    )
}

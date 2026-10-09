package id.famos.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing

/** Neutral single-choice control: the selected option is filled with the primary colour. */
@Composable
fun <T> SegmentedControl(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = FamosTheme.colors
    CappedFontScale {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.m)).background(colors.surface).padding(Spacing.xs),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.s))
                    .background(if (isSelected) colors.primary else Color.Transparent)
                    .clickable { onSelect(value) }
                    .semantics { role = Role.Tab; this.selected = isSelected }
                    .padding(vertical = Spacing.s),
                contentAlignment = Alignment.Center,
            ) {
                FitLabel(label, style = MaterialTheme.typography.labelLarge, color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
    }
}

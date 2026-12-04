package id.famos.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing

/** File tabs: a ruled strip, with the selected section inked and underlined. */
@Composable
fun <T> SegmentedControl(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = FamosTheme.colors
    CappedFontScale {
        Column(modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable { onSelect(value) }
                            .semantics { role = Role.Tab; this.selected = isSelected }
                            .padding(top = Spacing.s),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        FitLabel(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) colors.folder else colors.onSurfaceVariant,
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = Spacing.s)
                                .height(if (isSelected) 2.dp else 1.dp)
                                .background(if (isSelected) colors.folder else colors.rule),
                        )
                    }
                }
            }
        }
    }
}

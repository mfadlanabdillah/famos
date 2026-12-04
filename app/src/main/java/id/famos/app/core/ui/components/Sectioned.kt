package id.famos.app.core.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing

/** Title bar with file tabs, for sections that share one folder (Rumah, Keuangan). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionedTopBar(title: String, sections: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = FamosTheme.colors.background,
                titleContentColor = FamosTheme.colors.onSurface,
            ),
        )
        SegmentedControl(
            sections.mapIndexed { i, label -> i to label }, selected, onSelect,
            Modifier.padding(horizontal = Spacing.m),
        )
    }
}

/** Wallet picker as small file tabs; archived wallets are expected to be filtered out by the caller. */
@Composable
fun WalletChips(wallets: List<WalletEntity>, selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier, exclude: String? = null) {
    val colors = FamosTheme.colors
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        wallets.filter { it.id != exclude }.forEach { w ->
            CategoryChip(
                "${w.icon} ${w.name}",
                colors.service.copy(fg = colors.document, container = colors.usageTrack, onContainer = colors.onSurface),
                selected = w.id == selected,
                onClick = { onSelect(w.id) },
            )
        }
    }
}

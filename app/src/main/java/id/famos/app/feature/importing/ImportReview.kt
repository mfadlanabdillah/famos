package id.famos.app.feature.importing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.data.ImportRow
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.Direction
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

class ImportReviewViewModel(private val c: AppContainer) : ViewModel() {
    val rows: StateFlow<List<ImportRow>?> = c.imports.observeRows()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val wallets: StateFlow<Map<String, WalletEntity>> = c.ledger.observeActiveWallets().map { l -> l.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val categories: StateFlow<Map<String, CategoryEntity>> = c.ledger.observeCategories().map { l -> l.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun discard(id: String) { viewModelScope.launch { c.imports.discard(id) } }
    fun split(id: String) { viewModelScope.launch { c.imports.split(id) } }
    fun saveAll(onDone: (Int) -> Unit) { viewModelScope.launch { onDone(c.imports.saveAllReady()) } }
}

/** Card that leads to the review queue, shown on Beranda and on the Transaksi tab while items wait. */
@Composable
fun ImportPendingCard(count: Int, onOpen: () -> Unit) {
    val colors = FamosTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs).clip(RoundedCornerShape(Radius.m))
            .background(colors.surface).clickable(onClick = onOpen).padding(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("📥 $count transaksi menunggu", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text("Dari notifikasi bank dan e-wallet", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Text("Tinjau ›", style = MaterialTheme.typography.labelLarge, color = colors.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportReviewScreen(onBack: () -> Unit, onOpenRow: (String) -> Unit) {
    val vm = famosViewModel { ImportReviewViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val wallets by vm.wallets.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val colors = FamosTheme.colors
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Menunggu konfirmasi") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = rows
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding))
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding)) {
                IllustratedEmpty(IllustrationKind.ALL_CLEAR, "Tidak ada yang menunggu", "Notifikasi pembayaran dari aplikasi yang diaktifkan akan muncul di sini.")
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
                item(key = "save-all") {
                    PrimaryButton(
                        "Simpan semua yang sudah lengkap",
                        { vm.saveAll { n -> scope.launch { snackbar.showSnackbar(if (n == 0) "Belum ada yang lengkap" else "$n tersimpan") } } },
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.s),
                    )
                }
                items(list, key = { it.id }) { row ->
                    ImportRowView(row, wallets, categories, onOpen = { onOpenRow(row.id) }, onDiscard = { vm.discard(row.id) }, onSplit = { vm.split(row.id) })
                }
            }
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("d MMM HH:mm")

@Composable
private fun ImportRowView(
    row: ImportRow,
    wallets: Map<String, WalletEntity>,
    categories: Map<String, CategoryEntity>,
    onOpen: () -> Unit,
    onDiscard: () -> Unit,
    onSplit: () -> Unit,
) {
    val colors = FamosTheme.colors
    val from = wallets[row.walletId]?.name ?: "Pilih dompet"
    val subtitle = when {
        row.isTransfer -> "$from → ${wallets[row.toWalletId]?.name ?: "Pilih dompet"}"
        else -> "$from · ${categories[row.categoryId]?.name ?: "Pilih kategori"}"
    }
    val icon = if (row.isTransfer) "⇄" else if (row.direction == Direction.IN) "↓" else "↑"
    val amountColor = when {
        row.isTransfer -> colors.onSurface
        row.direction == Direction.IN -> colors.statusOk
        else -> colors.statusOverdue
    }
    val sign = if (row.isTransfer) "" else if (row.direction == Direction.IN) "+" else "−"
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 2.dp).clip(RoundedCornerShape(Radius.s)).background(colors.surface),
    ) {
        Row(Modifier.clickable(onClick = onOpen).padding(horizontal = Spacing.m, vertical = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack), contentAlignment = Alignment.Center) { Text(icon, fontSize = 17.sp) }
            Spacer(Modifier.width(Spacing.m))
            Column(Modifier.weight(1f)) {
                Text(row.counterparty ?: if (row.isTransfer) "Transfer" else "Tanpa keterangan", style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$subtitle · ${row.postedAt.atZone(java.time.ZoneId.systemDefault()).format(TIME)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("$sign${formatRupiah(row.amount)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = amountColor)
        }
        Row(Modifier.padding(horizontal = Spacing.s), horizontalArrangement = Arrangement.End) {
            if (row.isTransfer) TextButton(onClick = onSplit) { Text("Pisahkan") }
            TextButton(onClick = onDiscard) { Text("Buang") }
        }
    }
}

package id.famos.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import id.famos.app.core.data.LedgerException
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.TransactionEntity
import id.famos.app.core.db.TransactionLineEntity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.core.ui.ChangedBy
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.DateField
import id.famos.app.core.ui.AmountField
import id.famos.app.core.ui.FormTextField
import id.famos.app.core.ui.LabeledValue
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.components.EqualGrid
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.SegmentedControl
import id.famos.app.core.ui.components.SettingsGroup
import id.famos.app.core.ui.components.SettingsRow
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.formatThousands
import id.famos.app.core.ui.parseAmount
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

// ---------- Transaction detail ----------

class TransactionDetailViewModel(private val c: AppContainer, val id: String) : ViewModel() {
    val tx: StateFlow<TransactionEntity?> = c.ledger.observeTransaction(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val lines: StateFlow<List<TransactionLineEntity>> = c.ledger.observeLines(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    var record by mutableStateOf<RecordEntity?>(null)
        private set
    var sourceName by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            record = c.records.recordForTransaction(id)
            sourceName = record?.let { r ->
                when (r.refType) {
                    RefType.BILL -> c.bills.get(r.refId)?.name
                    RefType.ASSET -> c.assets.get(r.refId)?.name
                    RefType.STOCK -> c.stock.get(r.refId)?.name
                }
            }
        }
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        c.records.deleteTransaction(id)
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit, onOpenSource: (RefType, String) -> Unit) {
    val vm = famosViewModel(key = "tx-$id") { TransactionDetailViewModel(it, id) }
    val lookup = famosViewModel { LedgerLookupViewModel(it) }
    val tx by vm.tx.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val categories by lookup.categories.collectAsStateWithLifecycle()
    val wallets by lookup.wallets.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val colors = FamosTheme.colors

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transaksi") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    IconButton(onClick = { onEdit(id) }) { Icon(Icons.Default.Edit, contentDescription = "Ubah") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus") }
                },
            )
        },
    ) { padding ->
        val t = tx ?: return@Scaffold
        val total = when (t.type) {
            TxType.EXPENSE -> -lines.sumOf { it.amount }
            TxType.INCOME -> lines.sumOf { it.amount }
            else -> lines.filter { it.amount > 0 }.sumOf { it.amount }.takeIf { it > 0 } ?: -lines.sumOf { it.amount }
        }
        val (label, color) = when (t.type) {
            TxType.EXPENSE -> "Pengeluaran" to colors.statusOverdue
            TxType.INCOME -> "Pemasukan" to colors.statusOk
            TxType.TRANSFER -> "Transfer" to colors.onSurface
            TxType.ADJUSTMENT -> "Penyesuaian saldo" to colors.onSurfaceVariant
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            InfoCard {
                Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(formatRupiah(total), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = color)
                Text(formatDate(t.date) + (t.note?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                ChangedBy(t.updatedByName, t.updatedAt)
            }
            SectionHeader(if (lines.size > 1 && t.type != TxType.TRANSFER) "RINCIAN (${lines.size})" else "RINCIAN")
            InfoCard {
                lines.forEach { line ->
                    val cat = line.categoryId?.let { categories[it] }
                    val wallet = wallets[line.walletId]
                    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        Text(cat?.icon ?: wallet?.icon ?: "💳", fontSize = 18.sp)
                        Spacer(Modifier.width(Spacing.m))
                        Column(Modifier.weight(1f)) {
                            Text(cat?.name ?: if (line.amount < 0) "Dari ${wallet?.name}" else "Ke ${wallet?.name}", style = MaterialTheme.typography.titleMedium)
                            Text(wallet?.name ?: "-", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Text((if (line.amount < 0) "−" else "+") + formatThousands(kotlin.math.abs(line.amount)), fontWeight = FontWeight.Bold)
                    }
                }
            }
            vm.record?.let { r ->
                InfoCard(Modifier.clickable { onOpenSource(r.refType, r.refId) }) {
                    LabeledValue("Dicatat otomatis dari", "${vm.sourceName ?: "-"} · periode ${formatDate(r.periodDueDate)} ›")
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus transaksi?",
            text = if (vm.record != null) "Transaksi ini berasal dari riwayat ${vm.sourceName}. Riwayat itu ikut terhapus (tagihan akan kembali belum lunas)." else "Saldo dompet akan dihitung ulang.",
            confirm = "Hapus",
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

// ---------- Wallet detail ----------

class WalletDetailViewModel(private val c: AppContainer, val id: String) : ViewModel() {
    val wallet: StateFlow<Pair<WalletEntity, Long>?> = c.ledger.observeBalances()
        .map { l -> l.firstOrNull { it.wallet.id == id }?.let { it.wallet to it.balance } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val items = Pager(PagingConfig(pageSize = 40, enablePlaceholders = false)) { c.ledger.pagedRowsForWallet(id) }.flow
        .map { it.withDayHeaders() }.cachedIn(viewModelScope)

    suspend fun adjust(actual: Long): String {
        val diff = c.ledger.adjustBalance(id, actual)
        return if (diff == 0L) "Saldo sudah sesuai" else "Penyesuaian ${if (diff > 0) "+" else "−"}${formatRupiah(kotlin.math.abs(diff))} dicatat"
    }

    suspend fun remove(): String = try {
        if (c.ledger.removeWallet(id)) "Dompet diarsipkan. Riwayat tetap tersimpan." else "Dompet dihapus"
    } catch (e: LedgerException) {
        e.message ?: "Gagal"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletDetailScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit, onOpenTransaction: (String) -> Unit) {
    val vm = famosViewModel(key = "wallet-$id") { WalletDetailViewModel(it, id) }
    val lookup = famosViewModel { LedgerLookupViewModel(it) }
    val wallet by vm.wallet.collectAsStateWithLifecycle()
    val categories by lookup.categories.collectAsStateWithLifecycle()
    val wallets by lookup.wallets.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var adjustDialog by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val colors = FamosTheme.colors

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(wallet?.first?.name ?: "Dompet") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    IconButton(onClick = { onEdit(id) }) { Icon(Icons.Default.Edit, contentDescription = "Ubah") }
                    if (id != LedgerSeed.MAIN_WALLET) IconButton(onClick = { confirmRemove = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val (w, balance) = wallet ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item {
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.icon, fontSize = 28.sp)
                        Spacer(Modifier.width(Spacing.m))
                        Column(Modifier.weight(1f)) {
                            Text(w.type.label() + if (w.archived) " · diarsipkan" else "", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            Text(formatRupiah(balance), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = if (balance < 0) colors.statusOverdue else colors.onSurface)
                        }
                    }
                    Row(Modifier.padding(top = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        GhostButton("Sesuaikan saldo", { adjustDialog = true })
                    }
                }
            }
            item { SectionHeader("RIWAYAT") }
            rows(items, emptyMap(), categories, wallets, onOpenTransaction)
        }
    }
    if (adjustDialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustDialog = false },
            title = { Text("Saldo sebenarnya") },
            text = {
                Column {
                    Text("Masukkan saldo yang tertera di bank/e-wallet/dompet. Selisihnya dicatat sebagai penyesuaian (tidak dihitung pemasukan/pengeluaran).", style = MaterialTheme.typography.bodySmall)
                    AmountField(text, { text = it }, "Saldo (Rp)")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val actual = parseAmount(text) ?: 0L
                    adjustDialog = false
                    scope.launch { snackbar.showSnackbar(vm.adjust(actual)) }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { adjustDialog = false }) { Text("Batal") } },
        )
    }
    if (confirmRemove) {
        ConfirmDialog(
            title = "Hapus dompet?",
            text = "Dompet yang punya riwayat akan diarsipkan (disembunyikan dari pilihan, saldo dan riwayat tetap). Dompet kosong dihapus.",
            confirm = "Lanjut",
            onConfirm = {
                confirmRemove = false
                scope.launch {
                    val msg = vm.remove()
                    snackbar.showSnackbar(msg)
                    if (msg == "Dompet dihapus") onBack()
                }
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

// ---------- Wallet form ----------

class WalletFormViewModel(private val c: AppContainer, private val id: String?) : ViewModel() {
    private var original: WalletEntity? = null
    var name by mutableStateOf("")
    var type by mutableStateOf(WalletType.BANK)
    var icon by mutableStateOf(WalletType.BANK.defaultIcon())
    var opening by mutableStateOf("")
    var openingDate by mutableStateOf(c.ledger.today())
    var error by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(id == null)
        private set

    init {
        if (id != null) viewModelScope.launch {
            c.db.ledgerDao().wallet(id)?.let { w ->
                original = w
                name = w.name; type = w.type; icon = w.icon
                opening = formatThousands(w.openingBalance); openingDate = w.openingDate
            }
            loaded = true
        }
    }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        val now = Instant.now(c.clock)
        val base = original ?: WalletEntity(name = "", type = type, icon = icon, openingDate = openingDate, createdAt = now, updatedAt = now)
        try {
            c.ledger.saveWallet(base.copy(name = name, type = type, icon = icon, openingBalance = parseAmount(opening) ?: 0, openingDate = openingDate, archived = false))
            onDone()
        } catch (e: LedgerException) {
            error = e.message
        }
    }
}

private const val ICON_COLUMNS = 4
private val WALLET_ICONS = listOf("🏦", "💳", "📱", "💵", "👛", "🐷", "💰", "🏧")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WalletFormScreen(id: String?, onBack: () -> Unit) {
    val vm = famosViewModel(key = "wallet-form-$id") { WalletFormViewModel(it, id) }
    val colors = FamosTheme.colors
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == null) "Tambah dompet" else "Ubah dompet") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SegmentedControl(
                WalletType.entries.map { it to it.label() }, vm.type,
                { t -> if (vm.icon == vm.type.defaultIcon()) vm.icon = t.defaultIcon(); vm.type = t },
            )
            EqualGrid(WALLET_ICONS, ICON_COLUMNS, horizontalSpacing = 0.dp, verticalSpacing = Spacing.s) { ic, cellModifier ->
                IconChoice(ic, ic == vm.icon, cellModifier) { vm.icon = ic }
            }
            FormTextField(vm.name, { vm.name = it }, "Nama (mis. BCA, GoPay, Tunai)", vm.error)
            AmountField(vm.opening, { vm.opening = it }, "Saldo awal (Rp)")
            DateField("Per tanggal", vm.openingDate, { vm.openingDate = it })
            Text("Saldo awal = saldo dompet pada tanggal itu. Transaksi sesudahnya menambah/mengurangi saldo.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            PrimaryButton("Simpan", { vm.save(onBack) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun IconChoice(icon: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = FamosTheme.colors
    Box(modifier, contentAlignment = Alignment.Center) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(Radius.s))
            .background(if (selected) colors.service.container else colors.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outline, RoundedCornerShape(Radius.s))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(icon, fontSize = 20.sp) }
    }
}

// ---------- Categories ----------

class CategoriesViewModel(private val c: AppContainer) : ViewModel() {
    val categories: StateFlow<List<CategoryEntity>> = c.ledger.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    var error by mutableStateOf<String?>(null)
        private set

    fun save(category: CategoryEntity, onDone: () -> Unit = {}) = viewModelScope.launch {
        try {
            c.ledger.saveCategory(category)
            error = null
            onDone()
        } catch (e: LedgerException) {
            error = e.message
        }
    }

    fun move(category: CategoryEntity, up: Boolean) = viewModelScope.launch {
        val siblings = categories.value.filter { it.kind == category.kind }.sortedWith(compareBy({ it.sortOrder }, { it.name }))
        val i = siblings.indexOfFirst { it.id == category.id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in siblings.indices) return@launch
        val reordered = siblings.toMutableList().apply { add(j, removeAt(i)) }
        reordered.forEachIndexed { index, cat -> if (cat.sortOrder != index) c.ledger.saveCategory(cat.copy(sortOrder = index)) }
    }

    fun newCategory(kind: CategoryKind): CategoryEntity {
        val now = Instant.now(c.clock)
        return CategoryEntity(name = "", kind = kind, icon = "🏷️", sortOrder = 99, createdAt = now, updatedAt = now)
    }
}

private val CATEGORY_ICONS = listOf("🍜", "☕", "🛒", "🛵", "⛽", "🚗", "🧾", "🔧", "📦", "💊", "🎬", "🎁", "👕", "🏠", "📚", "👶", "🐾", "✈️", "💼", "💰", "📈", "🏷️", "🧩", "❤️")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val vm = famosViewModel { CategoriesViewModel(it) }
    val categories by vm.categories.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kategori") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl)) {
            listOf(CategoryKind.EXPENSE to "PENGELUARAN", CategoryKind.INCOME to "PEMASUKAN").forEach { (kind, title) ->
                val list = categories.filter { it.kind == kind }.sortedWith(compareBy({ it.sortOrder }, { it.name }))
                SettingsGroup(title) {
                    list.forEachIndexed { i, cat ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                SettingsRow(cat.icon, cat.name, if (cat.hidden) "Disembunyikan" else if (cat.systemKey != null) "Bawaan" else null, divider = false) { editing = cat }
                            }
                            TextButton(onClick = { vm.move(cat, up = true) }, enabled = i > 0) { Text("↑") }
                            TextButton(onClick = { vm.move(cat, up = false) }, enabled = i < list.lastIndex) { Text("↓") }
                        }
                    }
                    SettingsRow("➕", "Tambah kategori", divider = false) { editing = vm.newCategory(kind) }
                }
            }
        }
    }
    editing?.let { cat ->
        var name by remember(cat.id) { mutableStateOf(cat.name) }
        var icon by remember(cat.id) { mutableStateOf(cat.icon) }
        var hidden by remember(cat.id) { mutableStateOf(cat.hidden) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (cat.name.isBlank()) "Kategori baru" else "Ubah kategori") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    FormTextField(name, { name = it }, "Nama", vm.error)
                    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
                        Column(Modifier.weight(1f)) {
                            CATEGORY_ICONS.chunked(6).forEach { rowIcons ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rowIcons.forEach { ic ->
                                        Text(
                                            ic, fontSize = 22.sp,
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                                .background(if (ic == icon) FamosTheme.colors.usageTrack else androidx.compose.ui.graphics.Color.Transparent)
                                                .clickable { icon = ic }.padding(4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (cat.systemKey == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Sembunyikan", Modifier.weight(1f))
                            Switch(hidden, { hidden = it })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.save(cat.copy(name = name, icon = icon, hidden = hidden)) { editing = null } }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Batal") } },
        )
    }
}

package id.famos.app.feature.stock

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.IntervalSource
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.StockStatus
import id.famos.app.core.domain.UsageLevel
import id.famos.app.core.domain.Validation
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.ChangedBy
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.DateField
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.AmountField
import id.famos.app.core.ui.FormTextField
import id.famos.app.core.ui.LabeledValue
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.components.CategoryBadge
import id.famos.app.core.ui.components.EqualGrid
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.AccentFab
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.UsageBar
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatThousands
import id.famos.app.core.ui.parseAmount
import id.famos.app.core.ui.stockDueText
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.record.RecordRow
import id.famos.app.core.ui.components.WalletChips
import id.famos.app.feature.finance.WalletPickerViewModel
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.InfoGrid
import id.famos.app.core.ui.components.StatusHeader
import id.famos.app.core.ui.relativeDays
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

private const val STOCK_ICON_COLUMNS = 6
val STOCK_ICONS = listOf("🔥", "💧", "🍚", "🧴", "🧻", "🥚", "🛢️", "🧼", "☕", "🍼", "📦")

data class StockRow(val item: StockItemEntity, val status: StockStatus)

private fun rowsOf(items: List<StockItemEntity>, records: List<RecordEntity>, today: LocalDate): List<StockRow> {
    val dates = records.filter { it.refType == RefType.STOCK }.groupBy({ it.refId }, { it.doneAt })
    return items.map { StockRow(it, StockRepository.statusOf(it, dates[it.id].orEmpty(), today)) }.sortedBy { it.status.effectiveDue }
}

/** Refill and snooze actions shared by the Stok tab, stock detail and the dashboard. */
class StockActionsViewModel(private val c: AppContainer) : ViewModel() {
    suspend fun refill(id: String, date: LocalDate, amount: Long?, note: String?, walletId: String?): String {
        val name = c.stock.get(id)?.name ?: "Stok"
        val status = c.stock.refill(id, date, amount, note, walletId)
        NotificationManagerCompat.from(c.context).cancel(id.hashCode())
        return "$name diisi ulang · perkiraan berikutnya ${formatDate(status.effectiveDue)}"
    }

    suspend fun snooze(id: String, days: Int): String {
        c.stock.snooze(id, days)
        NotificationManagerCompat.from(c.context).cancel(id.hashCode())
        return "Diingatkan lagi $days hari lagi"
    }
}

class StockListViewModel(private val c: AppContainer) : ViewModel() {
    val rows: StateFlow<List<StockRow>?> = combine(c.stock.observeAll(), c.db.recordDao().observeActive()) { items, records ->
        rowsOf(items, records, c.stock.today())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun today(): LocalDate = c.stock.today()
}

data class StockTarget(val id: String, val name: String)

fun StockItemEntity.target() = StockTarget(id, name)

/** Holds which item's refill sheet or snooze dialog is open and runs the action. */
class StockActionState {
    var refillFor by mutableStateOf<StockTarget?>(null)
    var snoozeFor by mutableStateOf<StockTarget?>(null)
}

@Composable
fun StockActionHost(state: StockActionState, snackbar: SnackbarHostState) {
    val actions = famosViewModel { StockActionsViewModel(it) }
    val scope = rememberCoroutineScope()
    state.refillFor?.let { item ->
        RefillSheet(item.name, onDismiss = { state.refillFor = null }) { date, amount, note, walletId ->
            state.refillFor = null
            scope.launch { snackbar.showSnackbar(actions.refill(item.id, date, amount, note, walletId)) }
        }
    }
    state.snoozeFor?.let { item ->
        SnoozeDialog(item.name, onDismiss = { state.snoozeFor = null }) { days ->
            state.snoozeFor = null
            scope.launch { snackbar.showSnackbar(actions.snooze(item.id, days)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockListScreen(onOpen: (String) -> Unit, onAdd: () -> Unit, topBar: @Composable () -> Unit = { TopAppBar(title = { Text("Stok") }) }) {
    val vm = famosViewModel { StockListViewModel(it) }
    val actions = famosViewModel { StockActionsViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val actionState = remember { StockActionState() }
    val today = vm.today()

    Scaffold(
        topBar = topBar,
        floatingActionButton = { AccentFab(onClick = onAdd, contentDescription = "Tambah stok", label = "Stok") },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = rows
        when {
            list == null -> Unit
            list.isEmpty() -> IllustratedEmpty(IllustrationKind.NO_STOCK, "Belum ada stok.", "Tambahkan gas, galon, beras, atau sabun.", Modifier.padding(padding).padding(top = Spacing.xl))
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp)) {
                items(list, key = { it.item.id }) { row ->
                    StockCard(
                        row, today,
                        onOpen = { onOpen(row.item.id) },
                        onRefill = { actionState.refillFor = row.item.target() },
                        onSnooze = { scope.launch { snackbar.showSnackbar(actions.snooze(row.item.id, 3)) } },
                        onSnoozeChoose = { actionState.snoozeFor = row.item.target() },
                    )
                }
            }
        }
    }
    StockActionHost(actionState, snackbar)
}

@Composable
fun StockCard(
    row: StockRow,
    today: LocalDate,
    onOpen: () -> Unit,
    onRefill: () -> Unit,
    onSnooze: () -> Unit,
    onSnoozeChoose: () -> Unit,
) {
    val colors = FamosTheme.colors
    val days = daysBetween(today, row.status.effectiveDue)
    InfoCard(Modifier.clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(colors.stock, emoji = row.item.icon)
            Spacer(Modifier.width(Spacing.m))
            Column(Modifier.weight(1f)) {
                Text(row.item.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${stockDueText(days)} · isi tiap ±${row.status.intervalDays} hr",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.due(days),
                )
            }
            PrimaryButton("Isi ulang", onRefill)
        }
        UsageBar(row.status.usage, colors.usage(row.status.level), Modifier.padding(top = Spacing.m))
        if (row.status.level == UsageLevel.EMPTY) {
            Row(Modifier.fillMaxWidth().padding(top = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                Text("Masih ada?", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                GhostButton("Tunda 3 hr", onClick = onSnooze, onLongClick = onSnoozeChoose)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefillSheet(name: String, onDismiss: () -> Unit, onSave: (LocalDate, Long?, String?, String?) -> Unit) {
    val picker = famosViewModel(key = "refill-wallet") { WalletPickerViewModel(it) }
    val wallets by picker.wallets.collectAsStateWithLifecycle()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var date by remember { mutableStateOf(LocalDate.now()) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, shape = RoundedCornerShape(topStart = Radius.l, topEnd = Radius.l), containerColor = FamosTheme.colors.surface, contentColor = FamosTheme.colors.onSurface) {
        Column(Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text("Isi ulang $name", style = MaterialTheme.typography.titleLarge)
            DateField("Tanggal isi ulang", date, { date = it })
            AmountField(amount, { amount = it }, "Harga (Rp, opsional)")
            if ((parseAmount(amount) ?: 0L) > 0) {
                Text("Dibayar dari", style = MaterialTheme.typography.labelLarge)
                WalletChips(wallets, picker.selected, { picker.selected = it })
            }
            FormTextField(note, { note = it }, "Catatan (opsional)")
            PrimaryButton("Simpan", { onSave(date, parseAmount(amount), note.trim().ifBlank { null }, picker.selected) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun SnoozeDialog(name: String, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$name masih ada?") },
        text = { Text("Ingatkan lagi dalam:") },
        confirmButton = {
            Row {
                listOf(1, 3, 7).forEach { d -> TextButton(onClick = { onPick(d) }) { Text("$d hari") } }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

class StockDetailViewModel(private val c: AppContainer, val id: String) : ViewModel() {
    val item: StateFlow<StockItemEntity?> = c.stock.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val records: StateFlow<List<RecordEntity>> = c.records.observeFor(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun status(item: StockItemEntity, records: List<RecordEntity>) = StockRepository.statusOf(item, records.map { it.doneAt }, today())
    fun today(): LocalDate = c.stock.today()
    fun delete(onDone: () -> Unit) = viewModelScope.launch { c.stock.softDelete(id); onDone() }
    fun deleteRecord(r: RecordEntity) = viewModelScope.launch { c.records.softDelete(r.id) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDetailScreen(id: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val vm = famosViewModel(key = "stock-$id") { StockDetailViewModel(it, id) }
    val item by vm.item.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val actionState = remember { StockActionState() }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item?.name ?: "Stok") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Ubah") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val it = item ?: return@Scaffold
        val status = vm.status(it, records)
        val days = daysBetween(vm.today(), status.effectiveDue)
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                StatusHeader(
                    category = FamosTheme.colors.stock,
                    emoji = it.icon,
                    caption = "Perkiraan habis",
                    status = stockDueText(days),
                    statusColor = FamosTheme.colors.due(days).takeIf { days <= 0 } ?: FamosTheme.colors.onSurface,
                    sub = formatDate(status.effectiveDue),
                    progressLabel = "Terpakai ${(status.usage * 100).toInt()}% dari siklus",
                    progress = status.usage,
                    progressColor = FamosTheme.colors.usage(status.level),
                ) {
                    PrimaryButton("✓ Isi ulang", { actionState.refillFor = it.target() }, Modifier.weight(1f))
                    if (status.level == UsageLevel.EMPTY) GhostButton("Masih ada", { actionState.snoozeFor = it.target() })
                }
            }
            item {
                InfoGrid(
                    listOfNotNull(
                        "Terakhir diisi" to formatDate(it.lastRefillDate),
                        "Interval" to "±${status.intervalDays} hari",
                        "Sumber" to if (status.source == IntervalSource.HISTORY) "${minOf(status.historyCount, 3)} isi ulang" else "Tebakan awal",
                        it.snoozedUntil?.takeIf { s -> s > status.estimatedEmpty }?.let { s -> "Ditunda sampai" to formatDate(s) },
                    ),
                )
            }
            if (!it.note.isNullOrBlank() || it.updatedByName != null) item {
                InfoCard {
                    it.note?.let { n -> LabeledValue("Catatan", n) }
                    ChangedBy(it.updatedByName, it.updatedAt)
                }
            }
            item { SectionHeader("Riwayat isi ulang", records.size) }
            items(records, key = { r -> r.id }) { r -> RecordRow(r, "Diisi", vm::deleteRecord) }
        }
    }
    StockActionHost(actionState, snackbar)
    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus stok?",
            text = "${item?.name} dan pengingatnya akan dihapus. Riwayat tetap tersimpan di backup.",
            confirm = "Hapus",
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

data class StockForm(
    val icon: String = STOCK_ICONS.first(),
    val name: String = "",
    val estimateDays: String = "14",
    val lastRefillDate: LocalDate = LocalDate.now(),
    val note: String = "",
    val errors: Map<String, String> = emptyMap(),
)

class StockFormViewModel(private val c: AppContainer, private val id: String?) : ViewModel() {
    private var original: StockItemEntity? = null
    var form by mutableStateOf(StockForm(lastRefillDate = c.stock.today()))
        private set
    var loaded by mutableStateOf(id == null)
        private set
    val isNew get() = id == null

    init {
        if (id != null) viewModelScope.launch {
            c.stock.get(id)?.let { s ->
                original = s
                form = StockForm(s.icon, s.name, s.estimateDays.toString(), s.lastRefillDate, s.note.orEmpty())
            }
            loaded = true
        }
    }

    fun update(f: StockForm) { form = f.copy(errors = emptyMap()) }

    fun save(onDone: () -> Unit) {
        val f = form
        val days = f.estimateDays.toIntOrNull()
        val errors = buildMap {
            Validation.name(f.name)?.let { put("name", it) }
            if (days == null || days < 1) put("days", "Minimal 1 hari")
        }
        if (errors.isNotEmpty()) { form = f.copy(errors = errors); return }
        val now = Instant.now(c.clock)
        viewModelScope.launch {
            val base = original
            if (base == null) {
                c.stock.create(
                    StockItemEntity(
                        name = f.name.trim(), icon = f.icon, estimateDays = days!!, lastRefillDate = f.lastRefillDate,
                        note = f.note.trim().ifBlank { null }, createdAt = now, updatedAt = now,
                    ),
                )
            } else {
                c.stock.update(base.copy(name = f.name.trim(), icon = f.icon, estimateDays = days!!, note = f.note.trim().ifBlank { null }))
            }
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StockFormScreen(id: String?, onBack: () -> Unit) {
    val vm = famosViewModel(key = "stock-form-$id") { StockFormViewModel(it, id) }
    val f = vm.form
    val colors = FamosTheme.colors
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == null) "Tambah stok" else "Ubah stok") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text("Ikon", style = MaterialTheme.typography.labelLarge)
            EqualGrid(STOCK_ICONS, STOCK_ICON_COLUMNS, horizontalSpacing = 0.dp, verticalSpacing = Spacing.s) { icon, cellModifier ->
                val selected = icon == f.icon
                Box(cellModifier, contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(Radius.s))
                            .background(if (selected) colors.stock.container else colors.surface)
                            .border(if (selected) 2.dp else 1.dp, if (selected) colors.stock.fg else colors.outline, RoundedCornerShape(Radius.s))
                            .clickable { vm.update(f.copy(icon = icon)) },
                        contentAlignment = Alignment.Center,
                    ) { Text(icon, fontSize = 22.sp) }
                }
            }
            FormTextField(f.name, { vm.update(f.copy(name = it)) }, "Nama (mis. Gas 3 kg, Galon)", f.errors["name"])
            FormTextField(f.estimateDays, { vm.update(f.copy(estimateDays = it)) }, "Biasanya habis dalam (hari)", f.errors["days"], number = true)
            if (vm.isNew) DateField("Terakhir diisi", f.lastRefillDate, { vm.update(f.copy(lastRefillDate = it)) })
            FormTextField(f.note, { vm.update(f.copy(note = it)) }, "Catatan (opsional)", singleLine = false)
            Text(
                "Perkiraan habis akan makin akurat setelah beberapa kali isi ulang.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.s))
            PrimaryButton("Simpan", { vm.save(onBack) }, Modifier.fillMaxWidth())
        }
    }
}

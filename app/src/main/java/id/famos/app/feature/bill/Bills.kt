package id.famos.app.feature.bill

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.DueCalculator
import id.famos.app.core.domain.Validation
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.ChangedBy
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.DateField
import id.famos.app.core.ui.DueBadge
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.AmountField
import id.famos.app.core.ui.FormTextField
import id.famos.app.core.ui.LabeledValue
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.formatThousands
import id.famos.app.core.ui.parseAmount
import id.famos.app.feature.record.RecordRow
import id.famos.app.core.ui.components.EqualGrid
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.InfoGrid
import id.famos.app.core.ui.components.StatusHeader
import id.famos.app.core.ui.relativeDays
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import id.famos.app.core.ui.components.CategoryBadge
import id.famos.app.core.ui.components.FileFilterChip
import id.famos.app.core.ui.components.AccentFab
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.StatusCard
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

fun intervalLabel(months: Int) = when (months) {
    1 -> "Bulanan"
    3 -> "Tiap 3 bulan"
    6 -> "Tiap 6 bulan"
    12 -> "Tahunan"
    else -> "Tiap $months bulan"
}

private fun activeDue(bill: BillEntity, records: List<RecordEntity>): LocalDate =
    DueCalculator.billActiveDue(bill.firstDueDate, bill.intervalMonths, records.filter { it.refId == bill.id }.map { it.periodDueDate }.toSet())

data class BillRow(val bill: BillEntity, val due: LocalDate)

class BillListViewModel(private val c: AppContainer) : ViewModel() {
    val rows: StateFlow<List<BillRow>?> = combine(c.bills.observeAll(), c.db.recordDao().observeActive()) { bills, records ->
        bills.map { BillRow(it, activeDue(it, records)) }.sortedBy { it.due }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun today(): LocalDate = LocalDate.now(c.clock)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillListScreen(onOpen: (String) -> Unit, onAdd: () -> Unit, topBar: @Composable () -> Unit = { TopAppBar(title = { Text("Tagihan") }) }) {
    val vm = famosViewModel { BillListViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val today = vm.today()
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    Scaffold(
        topBar = topBar,
        floatingActionButton = { AccentFab(onClick = onAdd, contentDescription = "Tambah tagihan", label = "Tagihan") },
    ) { padding ->
        val list = rows
        when {
            list == null -> Unit
            list.isEmpty() -> IllustratedEmpty(IllustrationKind.NO_ITEMS, "Belum ada tagihan.", "Tambahkan IPL, listrik, cicilan, atau pajak.", Modifier.padding(padding).padding(top = Spacing.xl))
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(top = Spacing.xs, bottom = 88.dp)) {
                items(list, key = { it.bill.id }) { row ->
                    val colors = FamosTheme.colors
                    StatusCard(stripe = colors.bill.fg, onClick = { onOpen(row.bill.id) }) {
                        CategoryBadge(colors.bill, icon = Icons.AutoMirrored.Filled.ReceiptLong)
                        Spacer(Modifier.width(Spacing.m))
                        Column(Modifier.weight(1f)) {
                            Text(row.bill.name, style = MaterialTheme.typography.titleMedium, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis)
                            if (large) {
                                Text(formatRupiah(row.bill.amount), style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 14.sp), color = colors.onSurface)
                                Text("${intervalLabel(row.bill.intervalMonths)} · ${formatDate(row.due)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                DueBadge(daysBetween(today, row.due))
                            } else {
                                Text(
                                    "${formatRupiah(row.bill.amount)} · ${intervalLabel(row.bill.intervalMonths)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                Text(formatDate(row.due), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                        if (!large) DueBadge(daysBetween(today, row.due))
                    }
                }
            }
        }
    }
}

class BillDetailViewModel(private val c: AppContainer, val id: String) : ViewModel() {
    val bill: StateFlow<BillEntity?> = c.bills.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val records: StateFlow<List<RecordEntity>> = c.records.observeFor(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun due(b: BillEntity, records: List<RecordEntity>) = activeDue(b, records)
    fun today(): LocalDate = LocalDate.now(c.clock)
    fun delete(onDone: () -> Unit) = viewModelScope.launch { c.bills.softDelete(id); onDone() }
    fun deleteRecord(r: RecordEntity) = viewModelScope.launch { c.records.softDelete(r.id) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillDetailScreen(id: String, onBack: () -> Unit, onEdit: () -> Unit, onPay: () -> Unit) {
    val vm = famosViewModel(key = "bill-$id") { BillDetailViewModel(it, id) }
    val bill by vm.bill.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(bill?.name ?: "Tagihan") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Ubah") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus") }
                },
            )
        },
    ) { padding ->
        val b = bill ?: return@Scaffold
        val due = vm.due(b, records)
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                val days = daysBetween(vm.today(), due)
                StatusHeader(
                    category = FamosTheme.colors.bill,
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    caption = "Jatuh tempo berikutnya",
                    status = relativeDays(days),
                    statusColor = FamosTheme.colors.due(days).takeIf { days <= 0 } ?: FamosTheme.colors.onSurface,
                    sub = "${formatDate(due)} · ${formatRupiah(b.amount)}",
                ) {
                    PrimaryButton("✓ Tandai lunas", onPay, Modifier.weight(1f))
                }
            }
            item {
                InfoGrid(
                    listOfNotNull(
                        "Nominal" to formatRupiah(b.amount),
                        "Frekuensi" to intervalLabel(b.intervalMonths),
                        b.accountRef?.let { "Rekening / ID" to it },
                        b.penaltyNote?.let { "Denda" to it },
                    ),
                )
            }
            if (!b.note.isNullOrBlank() || b.updatedByName != null) item {
                InfoCard {
                    b.note?.let { LabeledValue("Catatan", it) }
                    ChangedBy(b.updatedByName, b.updatedAt)
                }
            }
            item { SectionHeader("Riwayat pembayaran", records.size) }
            if (records.isEmpty()) item {
                IllustratedEmpty(IllustrationKind.EMPTY_HISTORY, "Belum ada pembayaran", "Tandai lunas setelah membayar tagihan ini.")
            }
            val duplicatePeriods = records.groupBy { it.periodDueDate }.filterValues { it.size > 1 }.keys
            items(records, key = { it.id }) { RecordRow(it, "Dibayar", vm::deleteRecord, duplicate = it.periodDueDate in duplicatePeriods) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus tagihan?",
            text = "${bill?.name} dan pengingatnya akan dihapus. Riwayat tetap tersimpan di backup.",
            confirm = "Hapus",
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

data class BillForm(
    val name: String = "",
    val amount: String = "",
    val firstDueDate: LocalDate = LocalDate.now(),
    val intervalMonths: String = "1",
    val accountRef: String = "",
    val penaltyNote: String = "",
    val note: String = "",
    val errors: Map<String, String> = emptyMap(),
)

class BillFormViewModel(private val c: AppContainer, private val id: String?) : ViewModel() {
    private var original: BillEntity? = null
    var form by mutableStateOf(BillForm(firstDueDate = LocalDate.now(c.clock)))
        private set
    var loaded by mutableStateOf(id == null)
        private set

    init {
        if (id != null) viewModelScope.launch {
            c.bills.get(id)?.let { b ->
                original = b
                form = BillForm(b.name, formatThousands(b.amount), b.firstDueDate, b.intervalMonths.toString(), b.accountRef.orEmpty(), b.penaltyNote.orEmpty(), b.note.orEmpty())
            }
            loaded = true
        }
    }

    fun update(f: BillForm) { form = f.copy(errors = emptyMap()) }

    fun save(onDone: () -> Unit) {
        val f = form
        val amount = parseAmount(f.amount)
        val interval = f.intervalMonths.toIntOrNull()
        val errors = buildMap {
            Validation.name(f.name)?.let { put("name", it) }
            Validation.amount(amount)?.let { put("amount", it) }
            Validation.intervalMonths(interval)?.let { put("interval", it) }
        }
        if (errors.isNotEmpty()) { form = f.copy(errors = errors); return }
        val now = Instant.now(c.clock)
        val base = original ?: BillEntity(name = "", amount = 1, firstDueDate = f.firstDueDate, intervalMonths = 1, createdAt = now, updatedAt = now)
        val entity = base.copy(
            name = f.name.trim(), amount = amount!!, firstDueDate = f.firstDueDate, intervalMonths = interval!!,
            accountRef = f.accountRef.trim().ifBlank { null }, penaltyNote = f.penaltyNote.trim().ifBlank { null }, note = f.note.trim().ifBlank { null },
        )
        viewModelScope.launch { c.bills.save(entity); onDone() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillFormScreen(id: String?, onBack: () -> Unit) {
    val vm = famosViewModel(key = "bill-form-$id") { BillFormViewModel(it, id) }
    val f = vm.form
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == null) "Tambah tagihan" else "Ubah tagihan") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FormTextField(f.name, { vm.update(f.copy(name = it)) }, "Nama tagihan", f.errors["name"], placeholder = "mis. Listrik, IPL, Cicilan motor")
            AmountField(f.amount, { vm.update(f.copy(amount = it)) }, "Nominal (Rp)", f.errors["amount"])
            DateField("Jatuh tempo pertama", f.firstDueDate, { vm.update(f.copy(firstDueDate = it)) })
            Text("Frekuensi", style = MaterialTheme.typography.labelLarge)
            EqualGrid(listOf(1, 3, 6, 12), 2, horizontalSpacing = 8.dp, verticalSpacing = 0.dp) { m, cellModifier ->
                FileFilterChip(
                    selected = f.intervalMonths == m.toString(),
                    onClick = { vm.update(f.copy(intervalMonths = m.toString())) },
                    modifier = cellModifier,
                ) { Text(intervalLabel(m), Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
            }
            FormTextField(f.intervalMonths, { vm.update(f.copy(intervalMonths = it)) }, "Interval (bulan)", f.errors["interval"], number = true)
            FormTextField(f.accountRef, { vm.update(f.copy(accountRef = it)) }, "Rekening / ID pelanggan (opsional)")
            FormTextField(f.penaltyNote, { vm.update(f.copy(penaltyNote = it)) }, "Catatan denda (opsional)")
            FormTextField(f.note, { vm.update(f.copy(note = it)) }, "Catatan (opsional)", singleLine = false)
            PrimaryButton("Simpan", { vm.save(onBack) }, Modifier.fillMaxWidth())
        }
    }
}

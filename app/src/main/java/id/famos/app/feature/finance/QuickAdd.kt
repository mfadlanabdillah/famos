package id.famos.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.data.ImportRow
import id.famos.app.core.data.LedgerException
import id.famos.app.core.data.TxDraft
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.Direction
import id.famos.app.core.domain.Keypad
import id.famos.app.core.domain.LineDraft
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.EqualGrid
import id.famos.app.core.ui.components.SegmentedControl
import id.famos.app.core.ui.components.WalletChips
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import androidx.compose.runtime.snapshotFlow
import id.famos.app.core.domain.BudgetCalculator
import id.famos.app.core.domain.BudgetLevel
import id.famos.app.core.domain.BudgetStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

data class SplitRow(val categoryId: String?, val amount: String)

/** State of the quick-add sheet. [editId] null creates a new transaction. */
class QuickAddViewModel(private val c: AppContainer, private val editId: String?, private val importId: String? = null) : ViewModel() {
    /** The review-queue row this sheet was opened from; saving marks its notifications as saved. */
    private var importRow: ImportRow? = null

    val wallets: StateFlow<List<WalletEntity>> = c.ledger.observeActiveWallets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<CategoryEntity>> = c.ledger.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var type by mutableStateOf(TxType.EXPENSE)
        private set
    var amount by mutableStateOf("")
        private set
    var categoryId by mutableStateOf<String?>(null)
    var walletId by mutableStateOf<String?>(null)
    var toWalletId by mutableStateOf<String?>(null)
    var date by mutableStateOf(c.ledger.today())
    var note by mutableStateOf("")
    var split by mutableStateOf(false)
        private set
    var rows by mutableStateOf(listOf<SplitRow>())
        private set
    /** -1 = the total amount, otherwise the split row the keypad and category grid edit. */
    var activeRow by mutableStateOf(-1)
    var byUse by mutableStateOf(mapOf<CategoryKind, List<String>>())
        private set
    var linked by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(editId == null && importId == null)
        private set

    /** Budget statuses for the month of [date], keyed by category. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val budgets: StateFlow<Map<String, BudgetStatus>> = snapshotFlow { YearMonth.from(date) }.distinctUntilChanged()
        .flatMapLatest { c.budgets.observeMonth(it) }
        .map { l -> l.associate { it.category.id to it.status } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Expense amounts per category of the transaction being edited; already part of its month's spending. */
    private var original: Pair<YearMonth, Map<String, Long>>? = null

    init {
        viewModelScope.launch {
            byUse = mapOf(
                CategoryKind.EXPENSE to c.ledger.categoryIdsByUse(CategoryKind.EXPENSE),
                CategoryKind.INCOME to c.ledger.categoryIdsByUse(CategoryKind.INCOME),
            )
            if (importId != null) {
                val row = c.imports.row(importId)
                importRow = row
                if (row != null) {
                    type = when {
                        row.isTransfer -> TxType.TRANSFER
                        row.direction == Direction.IN -> TxType.INCOME
                        else -> TxType.EXPENSE
                    }
                    amount = row.amount.toString()
                    note = row.counterparty.orEmpty()
                    date = row.postedAt.atZone(c.clock.zone).toLocalDate()
                    walletId = row.walletId ?: c.ledger.lastUsedWalletId()
                    toWalletId = row.toWalletId
                    categoryId = row.categoryId
                } else {
                    walletId = c.ledger.lastUsedWalletId()
                }
            } else if (editId == null) {
                walletId = c.ledger.lastUsedWalletId()
            } else {
                val tx = c.ledger.transaction(editId) ?: return@launch
                val lines = c.ledger.lines(editId)
                if (tx.type == TxType.EXPENSE) {
                    original = YearMonth.from(tx.date) to lines.filter { it.categoryId != null }
                        .groupBy { it.categoryId!! }.mapValues { (_, l) -> -l.sumOf { it.amount } }
                }
                type = tx.type
                date = tx.date
                note = tx.note.orEmpty()
                linked = tx.source != TxSource.MANUAL
                when (tx.type) {
                    TxType.TRANSFER -> {
                        walletId = lines.firstOrNull { it.amount < 0 }?.walletId
                        toWalletId = lines.firstOrNull { it.amount > 0 }?.walletId
                        amount = lines.filter { it.amount > 0 }.sumOf { it.amount }.toString()
                    }
                    else -> {
                        walletId = lines.firstOrNull()?.walletId
                        amount = lines.sumOf { kotlin.math.abs(it.amount) }.toString()
                        if (lines.size > 1) {
                            split = true
                            rows = lines.map { SplitRow(it.categoryId, kotlin.math.abs(it.amount).toString()) }
                        } else {
                            categoryId = lines.firstOrNull()?.categoryId
                        }
                    }
                }
            }
            loaded = true
        }
    }

    /** Status of the selected category's budget if this transaction is saved as entered; null without a budget. */
    fun budgetHint(statuses: Map<String, BudgetStatus>): BudgetStatus? {
        if (type != TxType.EXPENSE || split) return null
        val id = categoryId ?: return null
        val current = statuses[id] ?: return null
        val month = YearMonth.from(date)
        val already = original?.takeIf { it.first == month }?.second?.get(id) ?: 0L
        return BudgetCalculator.status(current.limit, (current.spent - already + total).coerceAtLeast(0), month, c.ledger.today())
    }

    val kind: CategoryKind get() = if (type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE

    fun selectType(t: TxType) {
        if (linked || t == type) return
        type = t
        categoryId = null
        split = false
        rows = emptyList()
        activeRow = -1
        error = null
    }

    fun press(key: String) {
        error = null
        if (activeRow < 0) {
            amount = Keypad.press(amount, key)
        } else {
            rows = rows.mapIndexed { i, r -> if (i == activeRow) r.copy(amount = Keypad.press(r.amount, key)) else r }
        }
    }

    fun pickCategory(id: String) {
        error = null
        if (split && activeRow >= 0) {
            rows = rows.mapIndexed { i, r -> if (i == activeRow) r.copy(categoryId = id) else r }
        } else {
            categoryId = id
        }
    }

    fun toggleSplit() {
        if (linked || type == TxType.TRANSFER) return
        split = !split
        if (split) {
            rows = listOf(SplitRow(categoryId, amount), SplitRow(null, ""))
            activeRow = 1
        } else {
            categoryId = rows.firstOrNull()?.categoryId ?: categoryId
            rows = emptyList()
            activeRow = -1
        }
    }

    fun addRow() {
        rows = rows + SplitRow(null, "")
        activeRow = rows.lastIndex
    }

    fun removeRow(index: Int) {
        rows = rows.filterIndexed { i, _ -> i != index }
        activeRow = -1
    }

    val total: Long get() = Keypad.value(amount)

    /** Positive = still to assign, negative = over-assigned. */
    val remaining: Long get() = total - rows.sumOf { Keypad.value(it.amount) }

    fun save(onDone: (String) -> Unit) {
        if (saving) return
        val wallet = walletId ?: run { error = "Pilih dompet"; return }
        if (total <= 0) { error = "Isi nominal"; return }
        val sign = if (type == TxType.INCOME) 1 else -1
        val lines = when {
            type == TxType.TRANSFER -> {
                val to = toWalletId ?: run { error = "Pilih dompet tujuan"; return }
                listOf(LineDraft(wallet, null, -total), LineDraft(to, null, total))
            }
            split -> {
                if (remaining != 0L) { error = if (remaining > 0) "Kurang ${formatRupiah(remaining)}" else "Lebih ${formatRupiah(-remaining)}"; return }
                rows.filter { Keypad.value(it.amount) > 0 }.map { LineDraft(wallet, it.categoryId, sign * Keypad.value(it.amount)) }
            }
            else -> listOf(LineDraft(wallet, categoryId, sign * total))
        }
        saving = true
        viewModelScope.launch {
            try {
                val id = c.ledger.save(TxDraft(type, date, lines, note, if (importRow != null) TxSource.IMPORT else TxSource.MANUAL, editId))
                importRow?.let { c.imports.markSaved(it.ids, id) }
                onDone(id)
            } catch (e: LedgerException) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }
}

private const val CATEGORY_COLUMNS = 4
private val KEYS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", Keypad.THOUSAND, "0", Keypad.DELETE)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddSheet(session: String, editId: String?, onDismiss: () -> Unit, onSaved: (String) -> Unit, importId: String? = null) {
    val vm = famosViewModel(key = "quick-add-$session") { QuickAddViewModel(it, editId, importId) }
    // collectAsState (not ...WithLifecycle): the sheet lives in its own window whose lifecycle may lag.
    val wallets by vm.wallets.collectAsState()
    val categories by vm.categories.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    val colors = FamosTheme.colors
    var allCategories by remember { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf(false) }

    // No stretch overscroll in the sheet: at the top of an expanded sheet it fights the sheet's own drag and loops.
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        // Dragging is off: on some phones an upward swipe lifts the whole sheet and bounces it in a loop. Back or the scrim closes it.
        ModalBottomSheet(
            onDismissRequest = onDismiss, sheetState = sheet, sheetGesturesEnabled = false,
            shape = RoundedCornerShape(topStart = Radius.l, topEnd = Radius.l),
            containerColor = colors.surface, contentColor = colors.onSurface,
        ) {
            if (!vm.loaded) return@ModalBottomSheet
            // The save button stays visible below the scrolling form, also on small phones.
            Column(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    if (!vm.linked) {
                        SegmentedControl(
                            listOf(TxType.EXPENSE to "Keluar", TxType.INCOME to "Masuk", TxType.TRANSFER to "Transfer"),
                            vm.type, vm::selectType,
                        )
                    } else {
                        Text("Transaksi otomatis dari riwayat tagihan/servis/stok", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    id.famos.app.core.ui.components.LedgerAmount(
                        formatRupiah(vm.total),
                        color = if (vm.activeRow < 0) colors.onSurface else colors.onSurfaceVariant,
                        maxSize = 32.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable { vm.activeRow = -1 }.semantics { contentDescription = "Nominal ${formatRupiah(vm.total)}" },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                        Pill(if (vm.date == LocalDate.now()) "Hari ini" else formatDate(vm.date)) { datePicker = true }
                        OutlinedTextField(
                            vm.note, { vm.note = it }, placeholder = { Text("Catatan") }, singleLine = true,
                            modifier = Modifier.weight(1f), shape = RoundedCornerShape(Radius.s),
                        )
                    }

                    if (vm.type == TxType.TRANSFER) {
                        Text("Dari", style = MaterialTheme.typography.labelLarge)
                        WalletChips(wallets, vm.walletId, { vm.walletId = it; if (vm.toWalletId == it) vm.toWalletId = null })
                        Text("Ke", style = MaterialTheme.typography.labelLarge)
                        WalletChips(wallets, vm.toWalletId, { vm.toWalletId = it }, exclude = vm.walletId)
                    } else {
                        val ofKind = categories.filter { it.kind == vm.kind && !it.hidden }
                        val order = vm.byUse[vm.kind].orEmpty()
                        val top = ofKind.sortedBy { order.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }.take(7)
                        val selectedId = if (vm.split && vm.activeRow >= 0) vm.rows.getOrNull(vm.activeRow)?.categoryId else vm.categoryId
                        val shown = (top + listOfNotNull(ofKind.firstOrNull { it.id == selectedId && it !in top })).distinct()
                        val tiles = shown.map { cat -> Triple(cat.icon, cat.name, cat.id == selectedId) to { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); vm.pickCategory(cat.id) } } +
                            (Triple("⋯", "Semua", false) to { allCategories = true })
                        EqualGrid(tiles, CATEGORY_COLUMNS, horizontalSpacing = 0.dp, verticalSpacing = Spacing.s) { (tile, onClick), cellModifier ->
                            CategoryTile(tile.first, tile.second, tile.third, cellModifier, onClick)
                        }
                        if (vm.split) {
                            vm.rows.forEachIndexed { i, row ->
                                val cat = categories.firstOrNull { it.id == row.categoryId }
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.s))
                                        .border(if (vm.activeRow == i) 2.dp else 1.dp, if (vm.activeRow == i) colors.primary else colors.outline, RoundedCornerShape(Radius.s))
                                        .clickable { vm.activeRow = i }.padding(Spacing.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${cat?.icon ?: "❔"} ${cat?.name ?: "Pilih kategori"}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatRupiah(Keypad.value(row.amount)), fontWeight = FontWeight.Bold)
                                    if (vm.rows.size > 2) TextButton(onClick = { vm.removeRow(i) }) { Text("Hapus") }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val r = vm.remaining
                                Text(
                                    when {
                                        r > 0 -> "Kurang ${formatRupiah(r)}"
                                        r < 0 -> "Lebih ${formatRupiah(-r)}"
                                        else -> "Pas ✓"
                                    },
                                    color = if (r == 0L) colors.statusOk else colors.statusOverdue,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = vm::addRow) { Text("+ Baris") }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Dompet", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            if (!vm.linked) TextButton(onClick = vm::toggleSplit) { Text(if (vm.split) "Batal split" else "Split") }
                        }
                        vm.budgetHint(budgets)?.let { hint ->
                            val name = categories.firstOrNull { it.id == vm.categoryId }?.name.orEmpty()
                            Text(
                                if (hint.remaining >= 0) "$name: sisa ${formatRupiah(hint.remaining)}" else "$name: lewat ${formatRupiah(-hint.remaining)}",
                                color = if (hint.level == BudgetLevel.OK) colors.onSurfaceVariant else budgetColor(hint.copy(ahead = false), colors),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        WalletChips(wallets, vm.walletId, { vm.walletId = it })
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        KEYS.chunked(3).forEach { rowKeys ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowKeys.forEach { key ->
                                    Box(
                                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack)
                                            .clickable { haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap); vm.press(key) }
                                            .semantics { contentDescription = if (key == Keypad.DELETE) "Hapus angka" else "Tombol $key" },
                                        contentAlignment = Alignment.Center,
                                    ) { Text(if (key == Keypad.DELETE) "⌫" else key, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface) }
                                }
                            }
                        }
                    }
                }
                Column(Modifier.padding(horizontal = Spacing.l).padding(top = Spacing.s, bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    vm.error?.let { Text(it, color = colors.statusOverdue, style = MaterialTheme.typography.bodySmall) }
                    PrimaryButton("Simpan", { vm.save(onSaved) }, Modifier.fillMaxWidth(), enabled = !vm.saving)
                }
            }
        }
    }

    if (allCategories) {
        AlertDialog(
            onDismissRequest = { allCategories = false },
            title = { Text("Pilih kategori") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    categories.filter { it.kind == vm.kind && !it.hidden }.forEach { cat ->
                        Text(
                            "${cat.icon}  ${cat.name}",
                            modifier = Modifier.fillMaxWidth().clickable { vm.pickCategory(cat.id); allCategories = false }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { allCategories = false }) { Text("Tutup") } },
        )
    }
    if (datePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = vm.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { datePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { vm.date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    datePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { datePicker = false }) { Text("Batal") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun CategoryTile(icon: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = FamosTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(Radius.s)).clickable(onClick = onClick).semantics { contentDescription = "Kategori $label" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(Radius.s))
                .background(if (selected) colors.bill.container else colors.usageTrack)
                .border(if (selected) 2.dp else 0.dp, if (selected) colors.bill.fg else colors.usageTrack, RoundedCornerShape(Radius.s)),
            contentAlignment = Alignment.Center,
        ) { Text(icon, fontSize = 20.sp) }
        Spacer(Modifier.height(2.dp))
        id.famos.app.core.ui.components.CappedFontScale(1f) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(Radius.s)).background(FamosTheme.colors.usageTrack).clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.m),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = FamosTheme.colors.onSurface) }
}

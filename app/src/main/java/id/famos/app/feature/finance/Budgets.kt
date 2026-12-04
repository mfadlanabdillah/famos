package id.famos.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import id.famos.app.core.data.BudgetRow
import id.famos.app.core.data.LedgerException
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.BudgetLevel
import id.famos.app.core.domain.BudgetStatus
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.Keypad
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.SegmentedControl
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.theme.FamosColors
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Text under a budget row: over, pace warning, or fine. */
fun budgetStatusText(s: BudgetStatus): String = when {
    s.level == BudgetLevel.OVER -> overText(s)
    s.runOutDay != null && s.ahead -> "Lebih cepat · habis ±tgl ${s.runOutDay}"
    s.ahead -> "Lebih cepat dari jadwal"
    s.level == BudgetLevel.WARN -> "Hampir habis · sisa ${formatRupiah(s.remaining)}"
    else -> "Aman · sisa ${formatRupiah(s.remaining)}"
}

/** "Habis" at exactly the limit, "Lewat RpX" beyond it. */
fun overText(s: BudgetStatus): String = if (s.remaining == 0L) "Habis" else "Lewat ${formatRupiah(-s.remaining)}"

fun budgetColor(s: BudgetStatus, c: FamosColors): Color = when {
    s.level == BudgetLevel.OVER -> c.statusOverdue
    s.level == BudgetLevel.WARN || s.ahead -> c.statusToday
    else -> c.statusOk
}

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(private val c: AppContainer) : ViewModel() {
    val month = MutableStateFlow(YearMonth.from(c.budgets.today()))
    val rows: StateFlow<List<BudgetRow>?> = month.flatMapLatest { c.budgets.observeMonth(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun shift(by: Long) {
        month.value = month.value.plusMonths(by)
    }
    fun isCurrent(m: YearMonth) = m == YearMonth.from(c.budgets.today())
}

@Composable
fun BudgetsTab(header: @Composable () -> Unit, onOpenCategory: (String, YearMonth) -> Unit) {
    val vm = famosViewModel { BudgetsViewModel(it) }
    val month by vm.month.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    var editor by remember { mutableStateOf<String?>(null) }
    val colors = FamosTheme.colors
    Scaffold(topBar = header) { padding ->
        val list = rows ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item { BudgetMonthCard(month, list, vm.isCurrent(month), { vm.shift(-1) }, { vm.shift(1) }) }
            if (list.isEmpty()) {
                item { IllustratedEmpty(IllustrationKind.ALL_CLEAR, "Belum ada anggaran", "Atur batas bulanan untuk kategori seperti Makan atau Hiburan, lalu FamOS memberi tahu sebelum habis.") }
            }
            items(list, key = { it.category.id }) { row ->
                BudgetRowView(row, vm.isCurrent(month), onClick = { onOpenCategory(row.category.id, month) }, onEdit = { editor = row.category.id })
            }
            item {
                Text(
                    "+ Atur anggaran kategori", color = colors.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs)
                        .clip(RoundedCornerShape(Radius.m)).background(colors.surface).clickable { editor = "" }.padding(Spacing.l),
                )
            }
        }
    }
    editor?.let { cat -> BudgetEditorSheet(initialCategoryId = cat.ifBlank { null }, month = month, onDone = { editor = null }) }
}

@Composable
private fun BudgetMonthCard(month: YearMonth, rows: List<BudgetRow>, current: Boolean, onPrev: () -> Unit, onNext: () -> Unit) {
    val limit = rows.sumOf { it.status.limit }
    val spent = rows.sumOf { it.status.spent }
    val pct = if (limit > 0) (spent * 100 / limit).toInt() else 0
    val today = java.time.LocalDate.now()
    val todayFraction = if (current) today.dayOfMonth.toFloat() / month.lengthOfMonth() else null
    val colors = FamosTheme.colors
    Column(Modifier.fillMaxWidth().padding(Spacing.m)) {
        id.famos.app.core.ui.components.FolderTab("Anggaran")
        id.famos.app.core.ui.components.PaperSheet {
            Column(Modifier.padding(Spacing.l)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", color = colors.document, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onPrev).padding(end = Spacing.m))
                    Text(monthLabel(month).uppercase(), style = id.famos.app.core.ui.theme.FileLabelStyle, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("›", color = colors.document, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onNext).padding(start = Spacing.m))
                }
                id.famos.app.core.ui.components.LedgerAmount(
                    if (limit - spent == 0L && limit > 0) "Anggaran habis" else if (limit - spent >= 0) "Sisa ${formatRupiah(limit - spent)}" else "Lewat ${formatRupiah(spent - limit)}",
                    maxSize = 24.sp,
                )
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Text("dari ${formatRupiah(limit)}", color = colors.onSurfaceVariant, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal))
                    Text("terpakai $pct%", color = colors.onSurfaceVariant, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal))
                }
                PaceBar((pct / 100f).coerceIn(0f, 1f), colors.folder, colors.usageTrack, todayFraction, colors.stamp, Modifier.padding(top = Spacing.s))
            }
        }
    }
}

/** Progress bar with an optional thin marker at "allowance until today". */
@Composable
fun PaceBar(progress: Float, fill: Color, track: Color, marker: Float?, markerColor: Color, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(12.dp)) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(6.dp).background(track)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(fill))
        }
        if (marker != null) {
            Box(Modifier.offset(x = maxWidth * marker.coerceIn(0f, 1f) - 1.dp).width(2.dp).fillMaxHeight().background(markerColor.copy(alpha = 0.7f)))
        }
    }
}

@Composable
private fun BudgetRowView(row: BudgetRow, current: Boolean, onClick: () -> Unit, onEdit: () -> Unit) {
    val colors = FamosTheme.colors
    val s = row.status
    val color = budgetColor(s, colors)
    val marker = if (current) java.time.LocalDate.now().let { it.dayOfMonth.toFloat() / it.lengthOfMonth() } else null
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 3.dp).clip(RoundedCornerShape(Radius.m)).background(colors.paper)
            .border(1.dp, colors.rule, RoundedCornerShape(Radius.m)).clickable(onClick = onClick).padding(Spacing.m)
            .semantics { contentDescription = "Anggaran ${row.category.name} ${s.percent} persen" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack), contentAlignment = Alignment.Center) { Text(row.category.icon, fontSize = 15.sp) }
            Spacer(Modifier.width(Spacing.m))
            Text(row.category.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.clickable(onClick = onEdit).semantics { contentDescription = "Ubah anggaran ${row.category.name}" },
            ) {
                Text(formatRupiah(s.spent), style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 15.sp), color = if (s.level == BudgetLevel.OVER) colors.statusOverdue else colors.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("dari ${formatRupiah(s.limit)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Icon(Icons.Default.Edit, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp).size(12.dp))
                }
            }
        }
        Text(
            if (current) budgetStatusText(s) else if (s.level == BudgetLevel.OVER) overText(s) else "Sisa ${formatRupiah(s.remaining)}",
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 44.dp, top = Spacing.xs),
        )
        PaceBar(s.spent.toFloat() / s.limit, color, colors.usageTrack, marker, colors.onSurface, Modifier.padding(top = Spacing.s))
    }
}

class BudgetEditorViewModel(private val c: AppContainer, initialCategoryId: String?, val month: YearMonth) : ViewModel() {
    val categories: StateFlow<List<CategoryEntity>> = c.ledger.observeCategories()
        .map { l -> l.filter { it.kind == CategoryKind.EXPENSE } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    var categoryId by mutableStateOf(initialCategoryId)
        private set
    var amount by mutableStateOf("")
    var onlyThisMonth by mutableStateOf(false)
    var current by mutableStateOf(0L)
        private set
    var suggestion by mutableStateOf<Long?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        initialCategoryId?.let(::select)
    }

    fun select(id: String) {
        categoryId = id
        error = null
        viewModelScope.launch {
            current = c.budgets.limitFor(id, month)
            amount = if (current > 0) current.toString() else ""
            suggestion = c.budgets.suggestion(id, month)
        }
    }

    fun press(key: String) {
        amount = Keypad.press(amount, key)
    }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        val id = categoryId ?: run { error = "Pilih kategori"; return@launch }
        val value = Keypad.value(amount)
        if (value <= 0) { error = "Isi nominal anggaran"; return@launch }
        try {
            c.budgets.setLimit(id, month, value, onlyThisMonth)
            onDone()
        } catch (e: LedgerException) {
            error = e.message
        }
    }

    fun remove(onDone: () -> Unit) = viewModelScope.launch {
        val id = categoryId ?: return@launch
        c.budgets.removeLimit(id, month)
        onDone()
    }
}

private val KEYS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", Keypad.THOUSAND, "0", Keypad.DELETE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetEditorSheet(initialCategoryId: String?, month: YearMonth, onDone: () -> Unit) {
    val vm = famosViewModel(key = "budget-editor-$initialCategoryId-$month-${remember { System.nanoTime() }}") { BudgetEditorViewModel(it, initialCategoryId, month) }
    // collectAsState: the sheet has its own window whose lifecycle may lag (see QuickAddSheet).
    val categories by vm.categories.collectAsState()
    val colors = FamosTheme.colors
    var pickCategory by remember { mutableStateOf(initialCategoryId == null) }
    // Same as the quick-add sheet: no stretch overscroll that fights the sheet drag.
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = Radius.l, topEnd = Radius.l), containerColor = colors.surface, contentColor = colors.onSurface) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l).padding(bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                val cat = categories.firstOrNull { it.id == vm.categoryId }
                Text("Anggaran ${monthLabel(month)}", style = MaterialTheme.typography.titleLarge)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack).clickable { pickCategory = true }.padding(Spacing.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(cat?.let { "${it.icon}  ${it.name}" } ?: "Pilih kategori", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("Ganti ›", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                }
                Text(formatRupiah(Keypad.value(vm.amount)), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                vm.suggestion?.let { sug ->
                    Text(
                        "Rata-rata 3 bulan terakhir ${formatRupiah(sug)} · pakai",
                        color = colors.primary, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(Radius.s)).clickable { vm.amount = sug.toString() }.padding(Spacing.s),
                    )
                }
                SegmentedControl(listOf(false to "Mulai bulan ini", true to "Hanya bulan ini"), vm.onlyThisMonth, { vm.onlyThisMonth = it })
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KEYS.chunked(3).forEach { rowKeys ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowKeys.forEach { key ->
                                Box(
                                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack).clickable { vm.press(key) }
                                        .semantics { contentDescription = if (key == Keypad.DELETE) "Hapus angka" else "Tombol $key" },
                                    contentAlignment = Alignment.Center,
                                ) { Text(if (key == Keypad.DELETE) "⌫" else key, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface) }
                            }
                        }
                    }
                }
                vm.error?.let { Text(it, color = colors.statusOverdue, style = MaterialTheme.typography.bodySmall) }
                PrimaryButton("Simpan anggaran", { vm.save(onDone) }, Modifier.fillMaxWidth())
                if (vm.current > 0) {
                    TextButton(onClick = { vm.remove(onDone) }, modifier = Modifier.fillMaxWidth()) { Text("Hapus anggaran mulai bulan ini", color = colors.statusOverdue) }
                }
            }
        }
    }
    if (pickCategory) {
        AlertDialog(
            onDismissRequest = { pickCategory = false; if (vm.categoryId == null) onDone() },
            title = { Text("Kategori pengeluaran") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    categories.forEach { c ->
                        Text("${c.icon}  ${c.name}", modifier = Modifier.fillMaxWidth().clickable { vm.select(c.id); pickCategory = false }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickCategory = false; if (vm.categoryId == null) onDone() }) { Text("Tutup") } },
        )
    }
}

class CategoryTransactionsViewModel(c: AppContainer, categoryId: String, month: YearMonth) : ViewModel() {
    val items = Pager(PagingConfig(pageSize = 40, enablePlaceholders = false)) { c.ledger.pagedRowsForCategory(categoryId, month) }.flow
        .map { it.withDayHeaders() }.cachedIn(viewModelScope)
    val category: StateFlow<CategoryEntity?> = c.ledger.observeCategories().map { l -> l.firstOrNull { it.id == categoryId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryTransactionsScreen(categoryId: String, month: YearMonth, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val vm = famosViewModel(key = "cat-tx-$categoryId-$month") { CategoryTransactionsViewModel(it, categoryId, month) }
    val lookup = famosViewModel { LedgerLookupViewModel(it) }
    val category by vm.category.collectAsStateWithLifecycle()
    val categories by lookup.categories.collectAsStateWithLifecycle()
    val wallets by lookup.wallets.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    val header = famosViewModel(key = "cat-month-$categoryId-$month") { id.famos.app.feature.report.CategoryMonthViewModel(it, categoryId, month) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${category?.icon ?: ""} ${category?.name ?: ""} · ${monthLabel(month)}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item(key = "header") { id.famos.app.feature.report.CategoryMonthHeader(category?.icon ?: "", category?.name ?: "", header.change) }
            if (header.top.isNotEmpty()) {
                item(key = "top-h") { id.famos.app.core.ui.SectionHeader("PENYUMBANG TERBESAR", modifier = Modifier.padding(start = Spacing.l, top = Spacing.s, bottom = Spacing.xs)) }
                items(header.top, key = { "top-" + it.tx.id }) { row -> TransactionRowView(row, categories, wallets) { onOpen(row.tx.id) } }
                item(key = "all-h") { id.famos.app.core.ui.SectionHeader("SEMUA TRANSAKSI", modifier = Modifier.padding(start = Spacing.l, top = Spacing.m, bottom = Spacing.xs)) }
            }
            rows(items, emptyMap(), categories, wallets, onOpen)
        }
    }
}

package id.famos.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.insertSeparators
import androidx.paging.map
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.WalletBalance
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.MonthSummary
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.components.CategoryBadge
import id.famos.app.core.ui.components.AccentFab
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.formatSigned
import id.famos.app.core.ui.rememberCountUp
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.bill.BillListScreen
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

private val MONTHS = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
private val DAYS = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

fun monthLabel(m: YearMonth) = "${MONTHS[m.monthValue - 1]} ${m.year}"

/** Shared lookups for rendering rows. */
class LedgerLookupViewModel(c: AppContainer) : ViewModel() {
    val categories: StateFlow<Map<String, CategoryEntity>> = c.ledger.observeCategories().map { l -> l.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val wallets: StateFlow<Map<String, WalletEntity>> = c.ledger.observeBalances().map { l -> l.associate { it.wallet.id to it.wallet } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(private val c: AppContainer) : ViewModel() {
    val month = MutableStateFlow(YearMonth.from(c.ledger.today()))
    val summary: StateFlow<MonthSummary?> = month.flatMapLatest { c.ledger.observeMonth(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val dayNets: StateFlow<Map<LocalDate, Long>> = month.flatMapLatest { m -> c.ledger.observeDayNets(m).map { l -> l.associate { it.date to it.net } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val importPending: StateFlow<Int> = c.imports.observePendingCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val items: Flow<PagingData<TxListItem>> = month.flatMapLatest { m ->
        Pager(PagingConfig(pageSize = 40, enablePlaceholders = false)) { c.ledger.pagedRows(m) }.flow
    }.map { it.withDayHeaders() }.cachedIn(viewModelScope)

    fun shift(by: Long) {
        month.value = month.value.plusMonths(by)
    }
}

fun PagingData<id.famos.app.core.db.TransactionRow>.withDayHeaders(): PagingData<TxListItem> =
    map<id.famos.app.core.db.TransactionRow, TxListItem> { TxListItem.Tx(it) }.insertSeparators { before, after ->
        val a = (after as? TxListItem.Tx)?.row?.tx?.date ?: return@insertSeparators null
        val b = (before as? TxListItem.Tx)?.row?.tx?.date
        if (b != a) TxListItem.Day(a) else null
    }

/** Keuangan sections; the index is hoisted so Beranda and notifications can open a section. */
object FinanceSection {
    const val TRANSACTIONS = 0
    const val BUDGETS = 1
    const val BILLS = 2
    const val WALLETS = 3
}

@Composable
fun FinanceScreen(
    section: Int,
    onSection: (Int) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenBill: (String) -> Unit,
    onAddBill: () -> Unit,
    onOpenWallet: (String) -> Unit,
    onAddWallet: () -> Unit,
    onOpenCategoryMonth: (String, YearMonth) -> Unit,
    onOpenReport: (YearMonth) -> Unit,
    onOpenImport: () -> Unit = {},
) {
    val header: @Composable () -> Unit = {
        id.famos.app.core.ui.components.SectionedTopBar("Keuangan", listOf("Transaksi", "Anggaran", "Tagihan", "Dompet"), section, onSection)
    }
    when (section) {
        FinanceSection.TRANSACTIONS -> TransactionsTab(header, onOpenTransaction, onOpenReport, onOpenImport)
        FinanceSection.BUDGETS -> BudgetsTab(header, onOpenCategoryMonth)
        FinanceSection.BILLS -> BillListScreen(onOpen = onOpenBill, onAdd = onAddBill, topBar = header)
        else -> WalletsTab(header, onOpenWallet, onAddWallet)
    }
}

@Composable
private fun TransactionsTab(header: @Composable () -> Unit, onOpen: (String) -> Unit, onOpenReport: (YearMonth) -> Unit, onOpenImport: () -> Unit) {
    val vm = famosViewModel { TransactionsViewModel(it) }
    val lookup = famosViewModel { LedgerLookupViewModel(it) }
    val month by vm.month.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val dayNets by vm.dayNets.collectAsStateWithLifecycle()
    val categories by lookup.categories.collectAsStateWithLifecycle()
    val wallets by lookup.wallets.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    val importPending by vm.importPending.collectAsStateWithLifecycle()

    Scaffold(topBar = header) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            if (importPending > 0) item(key = "import-pending") { id.famos.app.feature.importing.ImportPendingCard(importPending, onOpenImport) }
            item { MonthCard(month, summary, onPrev = { vm.shift(-1) }, onNext = { vm.shift(1) }, onReport = { onOpenReport(month) }) }
            if (items.itemCount == 0 && items.loadState.refresh !is androidx.paging.LoadState.Loading) {
                item {
                    IllustratedEmpty(IllustrationKind.EMPTY_HISTORY, "Belum ada transaksi di ${monthLabel(month)}", "Tekan + untuk mencatat pemasukan atau pengeluaran.")
                }
            }
            rows(items, dayNets, categories, wallets, onOpen)
        }
    }
}

fun LazyListScope.rows(
    items: LazyPagingItems<TxListItem>,
    dayNets: Map<LocalDate, Long>,
    categories: Map<String, CategoryEntity>,
    wallets: Map<String, WalletEntity>,
    onOpen: (String) -> Unit,
) {
    items(
        count = items.itemCount,
        key = { i -> when (val it = items.peek(i)) { is TxListItem.Day -> "d-${it.date}"; is TxListItem.Tx -> it.row.tx.id; null -> "p-$i" } },
    ) { i ->
        when (val item = items[i]) {
            is TxListItem.Day -> DayHeader(item.date, dayNets[item.date])
            is TxListItem.Tx -> TransactionRowView(item.row, categories, wallets) { onOpen(item.row.tx.id) }
            null -> Spacer(Modifier.size(56.dp))
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate, net: Long?) {
    val colors = FamosTheme.colors
    val today = LocalDate.now()
    val label = when (date) {
        today -> "HARI INI · ${DAYS[date.dayOfWeek.value - 1].uppercase()} ${date.dayOfMonth}"
        today.minusDays(1) -> "KEMARIN · ${DAYS[date.dayOfWeek.value - 1].uppercase()} ${date.dayOfMonth}"
        else -> "${DAYS[date.dayOfWeek.value - 1].uppercase()}, ${formatDate(date).uppercase()}"
    }
    Row(Modifier.fillMaxWidth().padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.weight(1f))
        if (net != null && net != 0L) {
            Text(
                (if (net > 0) "+" else "−") + formatRupiah(kotlin.math.abs(net)),
                style = MaterialTheme.typography.labelLarge,
                color = if (net > 0) colors.statusOk else colors.statusOverdue,
            )
        }
    }
}

@Composable
fun TransactionRowView(row: id.famos.app.core.db.TransactionRow, categories: Map<String, CategoryEntity>, wallets: Map<String, WalletEntity>, onClick: () -> Unit) {
    val colors = FamosTheme.colors
    val text = describe(row, categories, wallets, colors)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 2.dp)
            .clip(RoundedCornerShape(Radius.s)).background(colors.paper)
            .border(1.dp, colors.rule, RoundedCornerShape(Radius.s)).clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack), contentAlignment = Alignment.Center) { Text(text.icon, fontSize = 17.sp) }
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f)) {
            Text(text.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(text.amount, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 15.sp), color = text.color)
    }
}

@Composable
private fun MonthCard(month: YearMonth, summary: MonthSummary?, onPrev: () -> Unit, onNext: () -> Unit, onReport: () -> Unit) {
    val s = summary ?: MonthSummary(0, 0)
    val colors = FamosTheme.colors
    Column(Modifier.fillMaxWidth().padding(Spacing.m)) {
        id.famos.app.core.ui.components.FolderTab("Ringkasan")
        id.famos.app.core.ui.components.PaperSheet {
            Column(Modifier.padding(Spacing.l)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", color = colors.document, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onPrev).padding(end = Spacing.m))
                    Text(monthLabel(month).uppercase(), style = id.famos.app.core.ui.theme.FileLabelStyle, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("›", color = colors.document, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onNext).padding(start = Spacing.m))
                }
                Text("SISA BULAN INI", style = id.famos.app.core.ui.theme.FileLabelStyle, color = colors.onSurfaceVariant)
                id.famos.app.core.ui.components.LedgerAmount(formatSigned(rememberCountUp(s.remainder)))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                FlowRow(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Text("▲ Masuk ${formatRupiah(s.income)}", color = colors.statusOk, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp), softWrap = false)
                    Text("▼ Keluar ${formatRupiah(s.expense)}", color = colors.statusOverdue, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp), softWrap = false)
                }
                s.spentPercent?.let { pct ->
                    Box(Modifier.padding(top = Spacing.s).fillMaxWidth().height(6.dp).background(colors.usageTrack)) {
                        Box(Modifier.fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).height(6.dp).background(colors.folder))
                    }
                    Text("$pct% pemasukan terpakai", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
                }
                Text(
                    "Laporan ›", color = colors.document, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = Spacing.s).clickable(onClick = onReport).padding(vertical = Spacing.xs),
                )
            }
        }
    }
}

class WalletsViewModel(c: AppContainer) : ViewModel() {
    val balances: StateFlow<List<WalletBalance>?> = c.ledger.observeBalances().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
private fun WalletsTab(header: @Composable () -> Unit, onOpen: (String) -> Unit, onAdd: () -> Unit) {
    val vm = famosViewModel { WalletsViewModel(it) }
    val balances by vm.balances.collectAsStateWithLifecycle()
    val colors = FamosTheme.colors
    var showArchived by remember { mutableStateOf(false) }
    Scaffold(topBar = header) { padding ->
        val list = balances ?: return@Scaffold
        val active = list.filter { !it.wallet.archived }
        val archived = list.filter { it.wallet.archived }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(Spacing.m)) {
                    id.famos.app.core.ui.components.FolderTab("Dompet Aktif")
                    id.famos.app.core.ui.components.PaperSheet {
                        Column(Modifier.padding(Spacing.l)) {
                            Text("Total saldo", style = id.famos.app.core.ui.theme.FileLabelStyle, color = colors.onSurfaceVariant)
                            id.famos.app.core.ui.components.LedgerAmount(formatRupiah(rememberCountUp(active.sumOf { it.balance })))
                            Text("${active.size} dompet aktif", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { WalletGroup(active, onOpen) }
            item {
                Text(
                    "+ Tambah dompet", color = colors.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs)
                        .clip(RoundedCornerShape(Radius.m)).background(colors.surface).clickable(onClick = onAdd)
                        .padding(Spacing.l),
                )
            }
            if (archived.isNotEmpty()) {
                item {
                    Text(
                        if (showArchived) "Sembunyikan diarsipkan (${archived.size})" else "Lihat diarsipkan (${archived.size})",
                        color = colors.primary, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable { showArchived = !showArchived }.padding(Spacing.l),
                    )
                }
                if (showArchived) item { WalletGroup(archived, onOpen) }
            }
        }
    }
}

@Composable
private fun WalletGroup(list: List<WalletBalance>, onOpen: (String) -> Unit) {
    val colors = FamosTheme.colors
    InfoCard(Modifier) {
        list.forEachIndexed { i, wb ->
            BoxWithConstraints(
                Modifier.fillMaxWidth().clickable { onOpen(wb.wallet.id) }.padding(vertical = Spacing.s),
            ) {
                val stacked = maxWidth < 330.dp || LocalDensity.current.fontScale > 1.2f
                if (stacked) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryBadge(colors.service.copy(container = colors.usageTrack), emoji = wb.wallet.icon)
                            Spacer(Modifier.width(Spacing.m))
                            Column(Modifier.weight(1f)) {
                                Text(wb.wallet.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(wb.wallet.type.label(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                        Text(
                            formatRupiah(wb.balance), modifier = Modifier.fillMaxWidth().padding(start = 52.dp, top = Spacing.xs),
                            style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 15.sp), textAlign = TextAlign.End,
                            color = if (wb.balance < 0) colors.statusOverdue else colors.onSurface,
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(colors.service.copy(container = colors.usageTrack), emoji = wb.wallet.icon)
                        Spacer(Modifier.width(Spacing.m))
                        Column(Modifier.weight(1f)) {
                            Text(wb.wallet.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(wb.wallet.type.label(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Text(
                            formatRupiah(wb.balance), style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 15.sp),
                            color = if (wb.balance < 0) colors.statusOverdue else colors.onSurface,
                        )
                    }
                }
            }
            if (i < list.lastIndex) HorizontalDivider(color = colors.rule, modifier = Modifier.padding(start = 52.dp))
        }
        if (list.isEmpty()) Text("Belum ada dompet", color = colors.onSurfaceVariant)
    }
}

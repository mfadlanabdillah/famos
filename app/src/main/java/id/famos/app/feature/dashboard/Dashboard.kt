package id.famos.app.feature.dashboard

import id.famos.app.core.data.BudgetRow
import androidx.compose.ui.text.style.TextOverflow
import id.famos.app.core.domain.BudgetCalculator
import id.famos.app.core.domain.BudgetLevel
import id.famos.app.feature.finance.budgetColor
import id.famos.app.feature.finance.overText
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.MonthSummary
import id.famos.app.core.domain.RefType
import id.famos.app.core.reminder.DashboardBuckets
import id.famos.app.core.reminder.DueItem
import id.famos.app.core.reminder.bucket
import id.famos.app.core.reminder.filter
import id.famos.app.core.reminder.summarize
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.InfoBanner
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.WarningBanner
import id.famos.app.core.ui.components.CategoryBadge
import id.famos.app.core.ui.components.CategoryChip
import id.famos.app.core.ui.components.CheckButton
import id.famos.app.core.ui.components.ExpenseSparkline
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.HeroCard
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.StatusCard
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.greeting
import id.famos.app.core.ui.relativeDays
import id.famos.app.core.ui.rememberCountUp
import id.famos.app.core.ui.stockDueText
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.stock.StockActionHost
import id.famos.app.feature.stock.StockActionState
import id.famos.app.feature.stock.StockTarget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.LocalTime

private val DAY_NAMES = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
private val MONTH_NAMES = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")

data class DashboardState(
    val today: LocalDate,
    val buckets: DashboardBuckets,
    val backupError: String?,
    val loading: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(private val c: AppContainer) : ViewModel() {
    private val refresh = MutableStateFlow(0)

    val state: StateFlow<DashboardState> = combine(
        combine(c.assets.observeAll(), c.bills.observeAll(), c.stock.observeAll()) { _, _, _ -> Unit },
        c.db.recordDao().observeActive(), c.settings.settings, refresh,
    ) { _, _, settings, _ -> settings.lastAutoBackupError }
        .mapLatest { backupError ->
            val today = LocalDate.now(c.clock)
            DashboardState(today, bucket(c.reminderRunner.dashboardItems(), today), backupError)
        }
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            DashboardState(LocalDate.now(c.clock), DashboardBuckets(emptyList(), emptyList(), emptyList()), null, loading = true),
        )

    val months: StateFlow<List<Pair<java.time.YearMonth, MonthSummary>>> = c.ledger.observeMonths(6)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalBalance: StateFlow<Long?> = c.ledger.observeBalances()
        .map { l -> l.filter { !it.wallet.archived }.sumOf { it.balance } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Budgets of the current month that are close to, over, or running ahead of their limit. */
    val budgetAlerts: StateFlow<List<BudgetRow>> = c.budgets.observeMonth(java.time.YearMonth.now(c.clock))
        .map { l -> l.filter { BudgetCalculator.needsAttention(it.status) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Last month's report is waiting to be discussed. */
    val lastMonth: java.time.YearMonth = java.time.YearMonth.now(c.clock).minusMonths(1)
    val importPending: StateFlow<Int> = c.imports.observePendingCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val reportPending: StateFlow<Boolean> = c.reports.observeUndiscussed(lastMonth)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val sync = c.sync.status

    fun refresh() {
        refresh.value++
    }

    fun greetingText(): String {
        val name = c.auth.user.value?.displayName ?: c.sync.identity()?.name
        return greeting(LocalTime.now(c.clock).hour, name)
    }

    fun canExact() = c.alarmScheduler.canExact()
    fun canNotify() = c.notifier.canPost()
}

private fun RefType.label() = when (this) {
    RefType.BILL -> "Tagihan"
    RefType.STOCK -> "Stok"
    RefType.ASSET -> "Servis"
}

private fun RefType.actionLabel() = when (this) {
    RefType.BILL -> "Tandai lunas"
    RefType.STOCK -> "Isi ulang"
    RefType.ASSET -> "Servis selesai"
}

/** A missing permission with how to fix it. */
private data class PermissionFix(val title: String, val body: String, val intent: Intent)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpen: (DueItem) -> Unit,
    onComplete: (DueItem) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenExpense: () -> Unit = {},
    onOpenBudgets: () -> Unit = {},
    onOpenReport: (java.time.YearMonth) -> Unit = {},
    onOpenImport: () -> Unit = {},
) {
    val vm = famosViewModel { DashboardViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val months by vm.months.collectAsStateWithLifecycle()
    val totalBalance by vm.totalBalance.collectAsStateWithLifecycle()
    val budgetAlerts by vm.budgetAlerts.collectAsStateWithLifecycle()
    val reportPending by vm.reportPending.collectAsStateWithLifecycle()
    val importPending by vm.importPending.collectAsStateWithLifecycle()
    val syncStatus by vm.sync.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val stockActions = remember { StockActionState() }
    var filter by rememberSaveable { mutableStateOf<RefType?>(null) }
    var permissionSheet by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumeTick++
        vm.refresh()
    }
    val fixes = remember(resumeTick) {
        buildList {
            if (!vm.canNotify()) add(
                PermissionFix(
                    "Notifikasi", "Tanpa izin ini pengingat tidak muncul sama sekali.",
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                ),
            )
            if (!vm.canExact() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(
                PermissionFix(
                    "Alarm tepat waktu", "Tanpa izin ini pengingat bisa telat beberapa menit.",
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                ),
            )
        }
    }
    val summary = summarize(state.buckets)
    val shown = state.buckets.filter(filter)
    val complete: (DueItem) -> Unit = { item ->
        if (item.refType == RefType.STOCK) stockActions.refillFor = StockTarget(item.refId, item.title) else onComplete(item)
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).statusBarsPadding(),
            contentPadding = PaddingValues(bottom = Spacing.l),
        ) {
            item {
                val t = state.today
                Column(Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.m)) {
                    Text(
                        "${DAY_NAMES[t.dayOfWeek.value - 1]}, ${formatDate(t)}",
                        style = MaterialTheme.typography.bodySmall, color = FamosTheme.colors.onSurfaceVariant,
                    )
                    Text(
                        remember(resumeTick) { vm.greetingText() },
                        fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = FamosTheme.colors.onSurface,
                    )
                }
            }
            item { Hero(summary.needsAction, totalBalance, months, onOpenExpense, onOpenAi) }
            if (importPending > 0) item(key = "import-pending") { id.famos.app.feature.importing.ImportPendingCard(importPending, onOpenImport) }
            if (reportPending) item(key = "report") { ReportReadyCard(vm.lastMonth) { onOpenReport(vm.lastMonth) } }
            if (budgetAlerts.isNotEmpty()) item(key = "budget-alerts") { BudgetAttentionCard(budgetAlerts, onOpenBudgets) }
            if (summary.categoryCounts.isNotEmpty()) item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    listOf(RefType.BILL, RefType.STOCK, RefType.ASSET).forEach { type ->
                        val count = summary.categoryCounts[type] ?: return@forEach
                        CategoryChip(
                            "${type.label()} $count",
                            FamosTheme.colors.category(type),
                            selected = filter == type,
                            onClick = { filter = if (filter == type) null else type },
                        )
                    }
                }
            }
            if (fixes.isNotEmpty()) item { PermissionRow(fixes.size) { permissionSheet = true } }
            if (syncStatus.active && syncStatus.pendingWrites) item {
                InfoBanner("Offline · perubahan akan dikirim ke pasangan saat online")
            }
            state.backupError?.let { error ->
                item { WarningBanner("Backup otomatis gagal: $error", "Atur", onOpenSettings) }
            }
            if (!state.loading && shown.count == 0) {
                item {
                    IllustratedEmpty(
                        IllustrationKind.ALL_CLEAR,
                        "Semua aman",
                        "Tidak ada yang mendesak untuk 7 hari ke depan.",
                    )
                }
            }
            section("Telat", shown.overdue, state.today, onOpen, complete)
            section("Hari ini", shown.today, state.today, onOpen, complete)
            section("7 hari ke depan", shown.next7, state.today, onOpen, complete)
        }
    }
    StockActionHost(stockActions, snackbar)

    if (permissionSheet) {
        ModalBottomSheet(onDismissRequest = { permissionSheet = false }, containerColor = FamosTheme.colors.surface, contentColor = FamosTheme.colors.onSurface) {
            Column(Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text("Izin yang perlu diaktifkan", style = MaterialTheme.typography.titleLarge)
                fixes.forEach { fix ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(fix.title, style = MaterialTheme.typography.titleMedium)
                            Text(fix.body, style = MaterialTheme.typography.bodySmall, color = FamosTheme.colors.onSurfaceVariant)
                        }
                        GhostButton("Aktifkan", {
                            permissionSheet = false
                            context.startActivity(fix.intent)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(
    needsAction: Int,
    balance: Long?,
    months: List<Pair<java.time.YearMonth, MonthSummary>>,
    onOpenFinance: () -> Unit,
    onOpenAi: () -> Unit,
) {
    val thisMonth = months.lastOrNull()?.second ?: MonthSummary(0, 0)
    HeroCard(
        caption = "Saldo semua dompet",
        title = formatRupiah(rememberCountUp(balance ?: 0L)),
        subtitle = if (needsAction > 0) "${rememberCountUp(needsAction.toLong())} perlu aksi hari ini" else "Semua tagihan & servis aman",
        modifier = Modifier.padding(Spacing.m).clickable(onClick = onOpenFinance),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = Spacing.m), verticalAlignment = Alignment.Bottom) {
            ExpenseSparkline(months.map { it.second.expense }, Modifier.weight(1f))
            Spacer(Modifier.width(Spacing.l))
            Column(horizontalAlignment = Alignment.End) {
                Text(MONTH_NAMES[(months.lastOrNull()?.first?.monthValue ?: 1) - 1], color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                Text("▲ ${formatRupiah(thisMonth.income)}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                Text("▼ ${formatRupiah(thisMonth.expense)}", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        id.famos.app.core.ui.components.CappedFontScale {
            Row(Modifier.padding(top = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                HeroPill("✨ Analisis AI", onOpenAi)
                HeroPill("Keuangan ›", onOpenFinance)
            }
        }
    }
}

@Composable
private fun HeroPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(Radius.s))
            .background(Color.White.copy(alpha = 0.22f))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
    ) { Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false) }
}

@Composable
private fun PermissionRow(count: Int, onClick: () -> Unit) {
    val colors = FamosTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs)
            .clip(RoundedCornerShape(Radius.s))
            .background(colors.stock.container)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⚠ $count izin perlu diaktifkan", color = colors.stock.onContainer, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text("›", color = colors.stock.onContainer, fontSize = 20.sp)
    }
}

private fun LazyListScope.section(
    title: String,
    items: List<DueItem>,
    today: LocalDate,
    onOpen: (DueItem) -> Unit,
    onComplete: (DueItem) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "h-$title") { SectionHeader(title.uppercase(), items.size, Modifier.animateItem()) }
    items(items, key = { "row-${it.refId}" }) { item -> DueRow(item, today, onOpen, onComplete, Modifier.animateItem()) }
}

@Composable
private fun DueRow(item: DueItem, today: LocalDate, onOpen: (DueItem) -> Unit, onComplete: (DueItem) -> Unit, modifier: Modifier) {
    val colors = FamosTheme.colors
    val category = colors.category(item.refType)
    val days = daysBetween(today, item.dueDate)
    val status = if (item.refType == RefType.STOCK) stockDueText(days) else relativeDays(days)
    StatusCard(stripe = category.fg, onClick = { onOpen(item) }, modifier = modifier) {
        CategoryBadge(
            category,
            icon = when (item.refType) {
                RefType.ASSET -> Icons.Default.Build
                RefType.BILL -> Icons.AutoMirrored.Filled.ReceiptLong
                RefType.STOCK -> null
            },
            emoji = if (item.refType == RefType.STOCK) item.icon ?: "📦" else null,
        )
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status, style = MaterialTheme.typography.labelLarge, color = colors.due(days))
                val extra = listOfNotNull(if (days !in -1..1) formatDate(item.dueDate) else null, item.amount?.let(::formatRupiah))
                if (extra.isNotEmpty()) {
                    Text(" · ${extra.joinToString(" · ")}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        CheckButton("${item.refType.actionLabel()} ${item.title}", { onComplete(item) })
    }
}

@Composable
private fun BudgetAttentionCard(rows: List<BudgetRow>, onOpen: () -> Unit) {
    val colors = FamosTheme.colors
    val worst = rows.first().status
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs).clip(RoundedCornerShape(Radius.m))
            .background(colors.surface).clickable(onClick = onOpen).padding(Spacing.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "⚠ ${rows.size} anggaran perlu perhatian", style = MaterialTheme.typography.titleMedium,
                color = budgetColor(worst, colors), modifier = Modifier.weight(1f),
            )
            Text("Lihat ›", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        Text(
            rows.take(3).joinToString(" · ") { r ->
                if (r.status.level == BudgetLevel.OVER) "${r.category.name} ${overText(r.status).lowercase()}"
                else "${r.category.name} ${r.status.percent}%" + (r.status.runOutDay?.let { ", habis ±tgl $it" } ?: "")
            },
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReportReadyCard(month: java.time.YearMonth, onOpen: () -> Unit) {
    val colors = FamosTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs).clip(RoundedCornerShape(Radius.m))
            .background(colors.surface).clickable(onClick = onOpen).padding(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("📊 Laporan ${id.famos.app.feature.finance.monthLabel(month)} siap", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text("Waktunya ngobrol bulanan berdua", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Text("Buka ›", style = MaterialTheme.typography.labelLarge, color = colors.primary)
    }
}

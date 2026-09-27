package id.famos.app.feature.dashboard

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import id.famos.app.core.ui.theme.Radius
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.RefType
import id.famos.app.core.reminder.DashboardBuckets
import id.famos.app.core.reminder.DueItem
import id.famos.app.core.reminder.bucket
import id.famos.app.core.reminder.filter
import id.famos.app.core.reminder.summarize
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.DueBadge
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.InfoBanner
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.WarningBanner
import id.famos.app.core.ui.components.CategoryBadge
import id.famos.app.core.ui.components.CategoryChip
import id.famos.app.core.ui.components.HeroCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.StatusCard
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.stock.StockActionHost
import id.famos.app.feature.stock.StockActionState
import id.famos.app.feature.stock.StockTarget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

private val DAY_NAMES = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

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

    fun refresh() {
        refresh.value++
    }

    val sync = c.sync.status

    fun canExact() = c.alarmScheduler.canExact()
    fun canNotify() = c.notifier.canPost()
}

private fun RefType.label() = when (this) {
    RefType.BILL -> "Tagihan"
    RefType.STOCK -> "Stok"
    RefType.ASSET -> "Servis"
}

private fun RefType.actionLabel() = when (this) {
    RefType.BILL -> "Lunas"
    RefType.STOCK -> "Isi"
    RefType.ASSET -> "Selesai"
}

@Composable
fun DashboardScreen(
    onOpen: (DueItem) -> Unit,
    onComplete: (DueItem) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAi: () -> Unit,
) {
    val vm = famosViewModel { DashboardViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val stockActions = remember { StockActionState() }
    var filter by rememberSaveable { mutableStateOf<RefType?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumeTick++
        vm.refresh()
    }
    val canNotify = remember(resumeTick) { vm.canNotify() }
    val canExact = remember(resumeTick) { vm.canExact() }
    val syncStatus by vm.sync.collectAsStateWithLifecycle()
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
                HeroCard(
                    caption = "Status rumah · ${DAY_NAMES[t.dayOfWeek.value - 1]}, ${formatDate(t)}",
                    title = if (summary.needsAction > 0) "${summary.needsAction} perlu aksi" else "Semua aman",
                    subtitle = if (summary.billTotal > 0) "${formatRupiah(summary.billTotal)} tagihan 7 hari ke depan" else "Tidak ada tagihan 7 hari ke depan",
                    modifier = Modifier.padding(Spacing.m),
                ) {
                    Spacer(Modifier.height(Spacing.m))
                    Box(
                        Modifier.clip(RoundedCornerShape(Radius.s))
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable(onClick = onOpenAi)
                            .padding(horizontal = Spacing.m, vertical = Spacing.s),
                    ) { Text("✨ Analisis AI", color = Color.White, style = MaterialTheme.typography.labelLarge) }
                }
            }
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
            if (!canNotify) item {
                WarningBanner("Notifikasi mati. Pengingat tidak akan muncul.", "Aktifkan") {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
            }
            if (!canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) item {
                WarningBanner("Izin alarm tepat waktu mati. Pengingat bisa telat.", "Aktifkan") {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                    )
                }
            }
            if (syncStatus.active && syncStatus.pendingWrites) item {
                InfoBanner("Offline · perubahan akan dikirim ke pasangan saat online")
            }
            state.backupError?.let { error ->
                item { WarningBanner("Backup otomatis gagal: $error", "Atur", onOpenSettings) }
            }
            if (!state.loading && shown.count == 0) {
                item { EmptyState("Tidak ada yang mendesak.\nSemua aman untuk 7 hari ke depan.", Modifier.padding(top = Spacing.xl)) }
            }
            section("Telat", shown.overdue, state.today, onOpen, complete)
            section("Hari ini", shown.today, state.today, onOpen, complete)
            section("7 hari ke depan", shown.next7, state.today, onOpen, complete)
        }
    }
    StockActionHost(stockActions, snackbar)
}

private fun LazyListScope.section(
    title: String,
    items: List<DueItem>,
    today: LocalDate,
    onOpen: (DueItem) -> Unit,
    onComplete: (DueItem) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "h-$title") { SectionHeader(title.uppercase(), items.size) }
    items(items, key = { "$title-${it.refId}" }) { item -> DueRow(item, today, onOpen, onComplete) }
}

@Composable
private fun DueRow(item: DueItem, today: LocalDate, onOpen: (DueItem) -> Unit, onComplete: (DueItem) -> Unit) {
    val category = FamosTheme.colors.category(item.refType)
    StatusCard(stripe = category.fg, onClick = { onOpen(item) }) {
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
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            Text(
                formatDate(item.dueDate) + (item.amount?.let { " · ${formatRupiah(it)}" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = FamosTheme.colors.onSurfaceVariant,
            )
            DueBadge(daysBetween(today, item.dueDate))
        }
        PrimaryButton(item.refType.actionLabel(), { onComplete(item) })
    }
}

package id.famos.app.feature.dashboard

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.DueBadge
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.WarningBanner
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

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
        c.assets.observeAll(), c.bills.observeAll(), c.db.recordDao().observeActive(), c.settings.settings, refresh,
    ) { _, _, _, settings, _ -> settings.lastAutoBackupError }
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

    fun canExact() = c.alarmScheduler.canExact()
    fun canNotify() = c.notifier.canPost()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpen: (DueItem) -> Unit,
    onComplete: (DueItem) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val vm = famosViewModel { DashboardViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumeTick++
        vm.refresh()
    }
    val canNotify = remember(resumeTick) { vm.canNotify() }
    val canExact = remember(resumeTick) { vm.canExact() }

    Scaffold(topBar = { TopAppBar(title = { Text("Beranda") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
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
            state.backupError?.let { error ->
                item { WarningBanner("Backup otomatis gagal: $error", "Pengaturan", onOpenSettings) }
            }
            val b = state.buckets
            if (!state.loading && b.count == 0) {
                item { EmptyState("Tidak ada yang mendesak.\nSemua aman untuk 7 hari ke depan.") }
            }
            section("Telat", b.overdue, state.today, onOpen, onComplete)
            section("Hari ini", b.today, state.today, onOpen, onComplete)
            section("7 hari ke depan", b.next7, state.today, onOpen, onComplete)
        }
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
    item(key = "h-$title") { SectionHeader(title, items.size) }
    items(items, key = { "$title-${it.refId}" }) { item ->
        DueRow(item, today, onOpen, onComplete)
        HorizontalDivider()
    }
}

@Composable
private fun DueRow(item: DueItem, today: LocalDate, onOpen: (DueItem) -> Unit, onComplete: (DueItem) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(item) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (item.refType == RefType.ASSET) Icons.Default.Build else Icons.Default.ReceiptLong,
            contentDescription = if (item.refType == RefType.ASSET) "Aset" else "Tagihan",
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            Text(
                formatDate(item.dueDate) + (item.amount?.let { " · ${formatRupiah(it)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DueBadge(daysBetween(today, item.dueDate))
        }
        FilledTonalButton(onClick = { onComplete(item) }) { Text("Selesai") }
    }
}

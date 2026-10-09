package id.famos.app.feature.importing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.db.UnparsedSampleEntity
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.ImportApps
import id.famos.app.core.importing.ImportAccess
import id.famos.app.core.settings.ImportAppSetting
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.SettingsGroup
import id.famos.app.core.ui.components.SettingsRow
import id.famos.app.core.ui.components.WalletChips
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ImportSettingsViewModel(private val c: AppContainer) : ViewModel() {
    val apps: StateFlow<Map<String, ImportAppSetting>> = c.importSettings.apps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val wallets: StateFlow<List<WalletEntity>> = c.ledger.observeActiveWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val sampleCount: StateFlow<Int> = c.imports.observeSamples().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun set(packageName: String, enabled: Boolean, walletId: String?) {
        viewModelScope.launch { c.importSettings.set(packageName, enabled, walletId) }
    }
}

class ImportSamplesViewModel(private val c: AppContainer) : ViewModel() {
    val samples: StateFlow<List<UnparsedSampleEntity>> = c.imports.observeSamples()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clear() { viewModelScope.launch { c.imports.clearSamples() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSettingsScreen(onBack: () -> Unit, onOpenSamples: () -> Unit) {
    val vm = famosViewModel { ImportSettingsViewModel(it) }
    val apps by vm.apps.collectAsStateWithLifecycle()
    val wallets by vm.wallets.collectAsStateWithLifecycle()
    val sampleCount by vm.sampleCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = FamosTheme.colors
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    val granted = remember(resumeTick) { ImportAccess.isGranted(context) }
    val installed = remember(resumeTick) { ImportAccess.installedApps(context.packageManager) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impor notifikasi") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Text(
                "FamOS membaca notifikasi pembayaran dari aplikasi yang kamu aktifkan di bawah, lalu menaruhnya di daftar \"Menunggu konfirmasi\". Teks notifikasi hanya diproses di HP ini dan tidak dikirim ke mana pun.",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
            when {
                !granted -> {
                    Text("Izin akses notifikasi belum aktif", style = MaterialTheme.typography.titleMedium, color = colors.statusOverdue)
                    PrimaryButton("Buka pengaturan izin", { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, Modifier.fillMaxWidth())
                }
                !ImportAccess.connected -> {
                    Text("Layanan notifikasi terputus", style = MaterialTheme.typography.titleMedium, color = colors.statusToday)
                    Text("Beberapa HP menghentikan layanan di latar belakang. Notifikasi yang masuk saat terputus tidak bisa dipulihkan.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    PrimaryButton("Sambungkan ulang", { ImportAccess.requestReconnect(context) }, Modifier.fillMaxWidth())
                }
                else -> Text("Izin aktif ✓", style = MaterialTheme.typography.titleMedium, color = colors.statusOk)
            }

            if (installed.isEmpty()) {
                Text("Belum ada aplikasi bank atau e-wallet yang dikenal terpasang di HP ini.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            installed.forEach { item ->
                val setting = apps[item.packageName] ?: ImportAppSetting(false, null)
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.app.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = setting.enabled,
                            onCheckedChange = { vm.set(item.packageName, it, setting.walletId) },
                            modifier = Modifier.semantics { contentDescription = "Aktifkan ${item.app.label}" },
                        )
                    }
                    if (setting.enabled) {
                        Text("Dompet untuk transaksi dari aplikasi ini", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        WalletChips(wallets, setting.walletId, { vm.set(item.packageName, true, it) })
                    }
                }
            }

            SettingsGroup("DIAGNOSA") {
                SettingsRow("🧾", "Contoh notifikasi", if (sampleCount == 0) "Belum ada yang gagal dibaca" else "$sampleCount notifikasi gagal dibaca", divider = false, onClick = onOpenSamples)
            }
        }
    }
}

private val SAMPLE_TIME = DateTimeFormatter.ofPattern("d MMM HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSamplesScreen(onBack: () -> Unit) {
    val vm = famosViewModel { ImportSamplesViewModel(it) }
    val samples by vm.samples.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = FamosTheme.colors
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Contoh notifikasi") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = { if (samples.isNotEmpty()) TextButton(onClick = vm::clear) { Text("Hapus semua") } },
            )
        },
    ) { padding ->
        if (samples.isEmpty()) {
            Text("Tidak ada contoh. Notifikasi yang tidak bisa dibaca akan tersimpan di sini agar aturan bisa diperbaiki.", Modifier.padding(padding).padding(Spacing.l), color = colors.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                items(samples, key = { it.id }) { s ->
                    Column(Modifier.fillMaxWidth()) {
                        Text("${ImportApps.forPackage(s.packageName)?.label ?: s.packageName} · ${s.postedAt.atZone(ZoneId.systemDefault()).format(SAMPLE_TIME)} · ${s.reason}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        Text(s.rawText, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { copy(context, s.rawText) }) { Text("Salin") }
                    }
                }
            }
        }
    }
}

private fun copy(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Notifikasi", text))
}

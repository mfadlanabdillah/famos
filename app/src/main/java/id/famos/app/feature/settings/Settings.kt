package id.famos.app.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.BuildConfig
import id.famos.app.core.backup.AutoBackupWorker
import id.famos.app.core.backup.BackupManifest
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.RefType
import id.famos.app.core.reminder.DueItem
import id.famos.app.core.settings.Settings as AppSettings
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.feature.account.AccountSection
import id.famos.app.core.settings.ThemeMode
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME = DateTimeFormatter.ofPattern("HH:mm")

fun formatInstant(instant: Instant?): String = instant?.atZone(ZoneId.systemDefault())?.let {
    "${formatDate(it.toLocalDate())} ${it.toLocalTime().format(TIME)}"
} ?: "-"

class SettingsViewModel(val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { c.settings.setThemeMode(mode) }

    fun setNotifyTime(time: LocalTime) = viewModelScope.launch {
        c.settings.setNotifyTime(time)
        c.alarmScheduler.scheduleNext()
    }

    suspend fun export(uri: Uri): String = runCatching {
        c.context.contentResolver.openOutputStream(uri)!!.use { c.backup.export(it) }
    }.fold({ "Backup tersimpan" }, { "Ekspor gagal: ${it.message}" })

    suspend fun inspect(uri: Uri): Result<BackupManifest> =
        runCatching { c.context.contentResolver.openInputStream(uri)!! }.mapCatching { input -> input.use { c.backup.inspect(it).getOrThrow() } }

    suspend fun import(uri: Uri): String = runCatching {
        c.context.contentResolver.openInputStream(uri)!!.use { c.backup.import(it).getOrThrow() }
        c.alarmScheduler.scheduleNext()
    }.fold({ "Impor berhasil" }, { it.message ?: "Impor gagal" })

    fun setBackupFolder(uri: Uri?) = viewModelScope.launch {
        if (uri != null) {
            c.context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            c.settings.setAutoBackupUri(uri.toString())
            AutoBackupWorker.schedule(c.context)
            AutoBackupWorker.runNow(c.context)
        } else {
            c.settings.setAutoBackupUri(null)
            AutoBackupWorker.cancel(c.context)
        }
    }

    fun backupNow() = AutoBackupWorker.runNow(c.context)

    fun testNotification() {
        c.notifier.post(
            listOf(DueItem(RefType.BILL, "test-notification", "Uji notifikasi FamOS", LocalDate.now(c.clock), null)),
            LocalDate.now(c.clock),
        )
    }

    fun crash(): String? = c.crashLog.read()
    fun clearCrash() = c.crashLog.clear()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onSignIn: () -> Unit = {}, onJoin: () -> Unit = {}, onInvite: () -> Unit = {}) {
    val vm = famosViewModel { SettingsViewModel(it) }
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var timeDialog by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Pair<Uri, BackupManifest>?>(null) }
    var crashDialog by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    val canNotify = remember(resumeTick) { vm.c.notifier.canPost() }
    val canExact = remember(resumeTick) { vm.c.alarmScheduler.canExact() }
    val crash = remember(resumeTick, crashDialog) { vm.crash() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch { snackbar.showSnackbar(vm.export(uri)) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            vm.inspect(uri).fold(
                onSuccess = { pendingImport = uri to it },
                onFailure = { snackbar.showSnackbar(it.message ?: "File backup tidak valid") },
            )
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.setBackupFolder(uri)
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Pengaturan") }) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            AccountSection(onSignIn, onJoin, onInvite, onMessage = { snackbar.showSnackbar(it) })
            HorizontalDivider()

            SectionHeader("TAMPILAN")
            Row(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                listOf(ThemeMode.SYSTEM to "Ikuti sistem", ThemeMode.LIGHT to "Terang", ThemeMode.DARK to "Gelap").forEach { (mode, label) ->
                    FilterChip(
                        selected = s.themeMode == mode,
                        onClick = { vm.setThemeMode(mode) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FamosTheme.colors.primary,
                            selectedLabelColor = FamosTheme.colors.onPrimary,
                        ),
                    )
                }
            }
            HorizontalDivider()

            AiSettingsSection()
            HorizontalDivider()

            SectionHeader("PENGINGAT")
            Item("Jam notifikasi", s.notifyTime.format(TIME)) { timeDialog = true }
            Item("Uji notifikasi", "Kirim notifikasi contoh sekarang") { vm.testNotification() }
            Item("Optimasi baterai", "Buka pengaturan baterai agar pengingat tidak dimatikan sistem (penting di Xiaomi, Oppo, Vivo)") {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            HorizontalDivider()

            SectionHeader("BACKUP")
            Item("Ekspor backup", "Simpan semua data dan foto ke file .zip") {
                exportLauncher.launch("famos-backup-${LocalDate.now()}.zip")
            }
            Item("Impor backup", "Ganti semua data dengan isi file backup") {
                importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
            }
            Item(
                "Folder backup otomatis",
                s.autoBackupTreeUri?.let { "Aktif, mingguan: ${Uri.parse(it).lastPathSegment}" } ?: "Belum dipilih. Ketuk untuk memilih folder (mis. Google Drive).",
            ) { folderLauncher.launch(null) }
            if (s.autoBackupTreeUri != null) {
                Item("Backup sekarang", "Terakhir: ${formatInstant(s.lastAutoBackupAt)}" + (s.lastAutoBackupError?.let { "\nGagal: $it" } ?: "")) { vm.backupNow() }
                Item("Matikan backup otomatis", "Berhenti menulis backup mingguan") { vm.setBackupFolder(null) }
            }
            HorizontalDivider()

            SectionHeader("DIAGNOSTIK")
            Info("Run terakhir", formatInstant(s.lastRunAt))
            Info("Run berikutnya", formatInstant(s.nextRunAt))
            Info("Izin notifikasi", if (canNotify) "Aktif" else "Mati")
            Info("Alarm tepat waktu", if (canExact) "Aktif" else "Mati (pengingat bisa telat)")
            if (!canNotify) {
                Item("Aktifkan notifikasi", "Buka pengaturan notifikasi aplikasi") {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
            if (!canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Item("Aktifkan alarm tepat waktu", "Buka pengaturan alarm") {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }
            Item("Crash terakhir", if (crash == null) "Tidak ada" else "Ada. Ketuk untuk melihat.") { if (crash != null) crashDialog = true }
            Info("Versi", BuildConfig.VERSION_NAME)
        }
    }

    if (timeDialog) {
        val state = rememberTimePickerState(s.notifyTime.hour, s.notifyTime.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { timeDialog = false },
            title = { Text("Jam notifikasi") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setNotifyTime(LocalTime.of(state.hour, state.minute))
                    timeDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { timeDialog = false }) { Text("Batal") } },
        )
    }
    pendingImport?.let { (uri, manifest) ->
        ConfirmDialog(
            title = "Ganti semua data?",
            text = "Semua data di HP ini akan diganti dengan backup ${manifest.exportedAt.take(10)}: " +
                "${manifest.assets} aset, ${manifest.bills} tagihan, ${manifest.stockItems} stok, ${manifest.records} riwayat. " +
                "Data saat ini disimpan dulu sebagai snapshot internal.",
            confirm = "Ganti",
            onConfirm = {
                pendingImport = null
                scope.launch { snackbar.showSnackbar(vm.import(uri)) }
            },
            onDismiss = { pendingImport = null },
        )
    }
    if (crashDialog && crash != null) {
        AlertDialog(
            onDismissRequest = { crashDialog = false },
            title = { Text("Crash terakhir") },
            text = {
                Text(crash.take(4000), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = { TextButton(onClick = { crashDialog = false }) { Text("Tutup") } },
            dismissButton = { TextButton(onClick = { vm.clearCrash(); crashDialog = false }) { Text("Hapus") } },
        )
    }
}

@Composable
private fun Item(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

@Composable
private fun Info(title: String, value: String) {
    ListItem(headlineContent = { Text(title) }, trailingContent = { Text(value) }, modifier = Modifier.padding(0.dp))
}

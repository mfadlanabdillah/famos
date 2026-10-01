package id.famos.app.feature.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.auth.AuthUser
import id.famos.app.core.di.AppContainer
import id.famos.app.core.sync.HouseholdInfo
import id.famos.app.core.sync.JoinMode
import id.famos.app.core.sync.LocalCounts
import id.famos.app.core.sync.SyncConfig
import id.famos.app.core.sync.SyncStatus
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.components.SettingsGroup
import id.famos.app.core.ui.components.SettingsRow
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.settings.formatInstant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel(val c: AppContainer) : ViewModel() {
    val available get() = c.firebaseAvailable
    val user: StateFlow<AuthUser?> = c.auth.user
    val config: StateFlow<SyncConfig> = c.syncConfig.config.stateIn(viewModelScope, SharingStarted.Eagerly, SyncConfig())
    val status: StateFlow<SyncStatus> = c.sync.status
    val household: StateFlow<HouseholdInfo?> = c.syncConfig.config.map { it.householdId }
        .flatMapLatest { hid -> if (hid == null) flowOf(null) else c.householdRemote?.observeHousehold(hid) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var busy by mutableStateOf(false)
        private set
    var existing by mutableStateOf<HouseholdInfo?>(null)
        private set
    var counts by mutableStateOf(LocalCounts(0, 0, 0))
        private set
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private fun action(block: suspend () -> Unit) = viewModelScope.launch {
        if (busy) return@launch
        busy = true
        try {
            block()
        } catch (e: Exception) {
            _messages.tryEmit(e.message ?: "Terjadi kesalahan")
        } finally {
            busy = false
        }
    }

    /** After sign-in on a new phone: is this user already in a household? */
    fun checkExisting() = action {
        val u = user.value ?: return@action
        if (config.value.householdId != null) return@action
        existing = c.household?.findExisting(u)
        counts = c.household?.localCounts() ?: counts
    }

    fun create(name: String) = action {
        val u = user.value ?: return@action
        c.household!!.create(u, name)
        c.sync.start(c.appScope)
        _messages.tryEmit("Household dibuat. Data HP ini sudah diunggah.")
    }

    fun reconnect(mode: JoinMode) = action {
        val u = user.value ?: return@action
        val h = existing ?: return@action
        c.household!!.reconnect(u, h, mode)
        existing = null
        c.sync.start(c.appScope)
        _messages.tryEmit("Tersambung ke ${h.name}")
    }

    fun leave() = action {
        c.household?.leave(user.value)
        _messages.tryEmit("Keluar dari household. Data tetap ada di HP ini.")
    }

    fun signOut() = action { c.auth.signOut() }
    fun resendVerification() = action {
        c.auth.resendVerification()
        _messages.tryEmit("Email verifikasi dikirim ulang")
    }
    fun reload() = action {
        c.auth.reload()
        if (user.value?.verified == true) _messages.tryEmit("Email sudah terverifikasi")
    }

    fun syncNow() = action {
        c.sync.syncOnce()
        _messages.tryEmit("Sinkron selesai")
    }
}

/** Top section of Atur: account, household and sync status. */
@Composable
fun AccountSection(onSignIn: () -> Unit, onJoin: () -> Unit, onInvite: () -> Unit, onMessage: suspend (String) -> Unit) {
    val vm = famosViewModel { AccountViewModel(it) }
    val user by vm.user.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val household by vm.household.collectAsStateWithLifecycle()
    var createDialog by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var reconnectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.messages.collect { onMessage(it) } }
    LaunchedEffect(user?.uid, config.householdId) { if (user != null && config.householdId == null && vm.available) vm.checkExisting() }

    val u = user
    SettingsGroup("AKUN & HOUSEHOLD") {
        when {
            !vm.available -> SettingsRow("💾", "Sinkronisasi belum dikonfigurasi", "Data hanya tersimpan di HP ini.", divider = false)
            u == null -> SettingsRow("👤", "Mode lokal · Data hanya di HP ini", "Masuk untuk berbagi data dengan pasangan", divider = false, onClick = onSignIn)
            config.householdId == null -> {
                SettingsRow("👤", u.displayName, u.email ?: "Akun Google")
                if (!u.verified) {
                    Text(
                        "Cek email untuk verifikasi, lalu ketuk \"Sudah verifikasi\".",
                        color = FamosTheme.colors.statusToday,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
                    )
                    Row(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        GhostButton("Kirim ulang", vm::resendVerification)
                        GhostButton("Sudah verifikasi", vm::reload)
                    }
                }
                vm.existing?.let { h ->
                    SettingsRow("🏠", "Kamu anggota \"${h.name}\"", "Ketuk untuk menyambungkan HP ini") { reconnectDialog = true }
                }
                Row(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    PrimaryButton("Buat household", { createDialog = true }, enabled = u.verified && !vm.busy)
                    GhostButton("Gabung", { if (u.verified) onJoin() })
                }
                SettingsRow("🚪", "Keluar akun", "Kembali ke mode lokal", divider = false, onClick = vm::signOut)
            }
            else -> {
                val h = household
                SettingsRow("🏠", h?.name ?: config.householdName ?: "Household", h?.members?.joinToString(", ") { it.name } ?: "Memuat anggota…")
                val (statusText, dot) = when {
                    status.error != null -> "Gangguan: ${status.error}" to FamosTheme.colors.statusOverdue
                    status.pendingWrites -> "Menunggu koneksi" to FamosTheme.colors.statusToday
                    status.lastSyncAt != null -> "Tersinkron · ${formatInstant(status.lastSyncAt)}" to FamosTheme.colors.statusOk
                    else -> "Menyambungkan…" to FamosTheme.colors.statusToday
                }
                SettingsRow("🔄", "Sinkron", statusText, statusDot = dot, onClick = vm::syncNow)
                if ((h?.members?.size ?: 1) < 2) SettingsRow("💌", "Undang pasangan", "Tampilkan QR dan kode undangan", onClick = onInvite)
                SettingsRow("🚪", "Keluar household", "Berhenti sinkron. Data tetap ada di HP ini.", divider = false) { confirmLeave = true }
            }
        }
    }

    if (createDialog) {
        var name by remember { mutableStateOf("Rumah ${u?.displayName.orEmpty()}".trim()) }
        AlertDialog(
            onDismissRequest = { createDialog = false },
            title = { Text("Buat household") },
            text = {
                Column {
                    Text("Semua data di HP ini akan diunggah sebagai isi awal household.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(name, { name = it }, label = { Text("Nama household") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { createDialog = false; vm.create(name) }) { Text("Buat") } },
            dismissButton = { TextButton(onClick = { createDialog = false }) { Text("Batal") } },
        )
    }
    if (confirmLeave) {
        ConfirmDialog(
            title = "Keluar household?",
            text = "Sinkron dengan pasangan berhenti. Data yang sudah ada tetap tersimpan di HP ini sebagai salinan lokal.",
            confirm = "Keluar",
            onConfirm = { confirmLeave = false; vm.leave() },
            onDismiss = { confirmLeave = false },
        )
    }
    if (reconnectDialog) {
        val h = vm.existing
        MergeChoiceDialog(
            title = "Sambungkan ke ${h?.name}?",
            counts = vm.counts,
            onChoose = { mode -> reconnectDialog = false; vm.reconnect(mode) },
            onDismiss = { reconnectDialog = false },
        )
    }
}

/** Asks what to do with this phone's own data. Without local data it just confirms. */
@Composable
fun MergeChoiceDialog(title: String, counts: LocalCounts, onChoose: (JoinMode) -> Unit, onDismiss: () -> Unit) {
    if (counts.isEmpty) {
        ConfirmDialog(title, "Data household akan diunduh ke HP ini.", "Sambungkan", { onChoose(JoinMode.REPLACE) }, onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                "Di HP ini ada ${counts.bills} tagihan, ${counts.assets} aset, ${counts.stock} stok, dan ${counts.transactions} transaksi.\n\n" +
                    "Gabungkan: data ini ikut diunggah ke household (item bernama sama bisa dobel).\n" +
                    "Pakai data household: data HP ini diganti.\n\n" +
                    "Backup otomatis dibuat lebih dulu.",
            )
        },
        confirmButton = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                TextButton(onClick = { onChoose(JoinMode.MERGE) }) { Text("Gabungkan") }
                TextButton(onClick = { onChoose(JoinMode.REPLACE) }) { Text("Pakai data household") }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        },
    )
}

@Composable
private fun Item(title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
    )
}

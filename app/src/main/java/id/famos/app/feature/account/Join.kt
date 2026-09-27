package id.famos.app.feature.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import id.famos.app.core.di.AppContainer
import id.famos.app.core.sync.InviteInfo
import id.famos.app.core.sync.JoinMode
import id.famos.app.core.sync.LocalCounts
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class JoinViewModel(private val c: AppContainer) : ViewModel() {
    var code by mutableStateOf("")
    var preview by mutableStateOf<InviteInfo?>(null)
        private set
    var counts by mutableStateOf(LocalCounts(0, 0, 0))
        private set
    var busy by mutableStateOf(false)
        private set
    var joined by mutableStateOf(false)
        private set
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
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

    fun check(input: String = code) = run {
        code = input
        preview = c.household!!.preview(input)
        counts = c.household!!.localCounts()
    }

    fun scanFailed(message: String?) {
        _messages.tryEmit("Pemindai QR tidak tersedia${message?.let { ": $it" } ?: ""}. Ketik kodenya saja.")
    }

    fun reset() {
        preview = null
        code = ""
    }

    fun join(mode: JoinMode) = run {
        val user = c.auth.user.value ?: throw IllegalStateException("Masuk dulu")
        val backup = c.household!!.join(user, code, mode)
        c.sync.start(c.appScope)
        joined = true
        _messages.tryEmit("Bergabung ke ${preview?.householdName}" + if (backup != null) " · backup dibuat" else "")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinScreen(onDone: () -> Unit) {
    val vm = famosViewModel { JoinViewModel(it) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var choose by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm.joined) { if (vm.joined) onDone() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gabung household") },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            val preview = vm.preview
            if (preview == null) {
                Text("Pindai QR dari HP pasangan (Atur → Undang pasangan), atau ketik kodenya.", style = MaterialTheme.typography.bodyMedium)
                PrimaryButton("Pindai QR", {
                    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    GmsBarcodeScanning.getClient(context, options).startScan()
                        .addOnSuccessListener { barcode -> barcode.rawValue?.let(vm::check) }
                        .addOnFailureListener { snackbarMessage -> vm.scanFailed(snackbarMessage.message) }
                }, Modifier.fillMaxWidth(), enabled = !vm.busy)
                OutlinedTextField(vm.code, { vm.code = it }, label = { Text("Kode undangan (6 karakter)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                GhostButton("Cek kode", { vm.check() })
            } else {
                InfoCard {
                    Text("Gabung ke \"${preview.householdName}\"?", style = MaterialTheme.typography.titleMedium)
                    Text("${preview.memberCount} anggota saat ini", color = FamosTheme.colors.onSurfaceVariant)
                }
                PrimaryButton("Gabung", { choose = true }, Modifier.fillMaxWidth(), enabled = !vm.busy)
                GhostButton("Kode lain", vm::reset)
            }
        }
    }

    if (choose) {
        MergeChoiceDialog(
            title = "Gabung ke ${vm.preview?.householdName}?",
            counts = vm.counts,
            onChoose = { mode -> choose = false; vm.join(mode) },
            onDismiss = { choose = false },
        )
    }
}

package id.famos.app.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.ai.AiConfig
import id.famos.app.core.ai.AiMessage
import id.famos.app.core.ai.AiValidation
import id.famos.app.core.di.AppContainer
import id.famos.app.core.ui.components.SettingsGroup
import id.famos.app.core.ui.components.SettingsRow
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.theme.FamosTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AiSettingsViewModel(private val c: AppContainer) : ViewModel() {
    val config = c.aiSettings.config.stateIn(viewModelScope, SharingStarted.Eagerly, AiConfig())
    var maskedKey by mutableStateOf<String?>(null)
        private set
    var testResult by mutableStateOf<String?>(null)
        private set
    var testing by mutableStateOf(false)
        private set
    var models by mutableStateOf<List<String>?>(null)
        private set
    var modelsError by mutableStateOf<String?>(null)
        private set

    init {
        loadKey()
    }

    private fun loadKey() = viewModelScope.launch { maskedKey = c.aiSecret.get()?.let(AiValidation::maskKey) }

    fun setKey(value: String) = viewModelScope.launch {
        c.aiSecret.set(value.trim())
        testResult = null
        loadKey()
    }

    fun clearKey() = viewModelScope.launch {
        c.aiSecret.clear()
        loadKey()
    }

    /** Returns an error message or null when saved. */
    suspend fun setBaseUrl(url: String): String? {
        AiValidation.baseUrlError(url)?.let { return it }
        c.aiSettings.setBaseUrl(url)
        models = null
        return null
    }

    fun setModel(model: String) = viewModelScope.launch { c.aiSettings.setModel(model); testResult = null }

    fun revokeConsent() = viewModelScope.launch { c.aiSettings.setConsent(false) }

    fun loadModels() = viewModelScope.launch {
        models = null
        modelsError = null
        val key = c.aiSecret.get() ?: run { modelsError = "Isi API key dulu"; return@launch }
        runCatching { c.aiClient.listModels(c.aiSettings.current().baseUrl, key) }
            .onSuccess { models = it }
            .onFailure { modelsError = it.message }
    }

    fun testConnection() = viewModelScope.launch {
        val key = c.aiSecret.get() ?: run { testResult = "Isi API key dulu"; return@launch }
        testing = true
        testResult = null
        val cfg = c.aiSettings.current()
        testResult = runCatching {
            c.aiClient.chatStream(cfg.baseUrl, key, cfg.model, listOf(AiMessage("user", "Balas dengan satu kata: OK"))).first()
            "Terhubung · ${cfg.model}"
        }.getOrElse { it.message ?: "Gagal terhubung" }
        testing = false
    }
}

@Composable
fun AiSettingsSection() {
    val vm = famosViewModel { AiSettingsViewModel(it) }
    val config by vm.config.collectAsStateWithLifecycle()
    var keyDialog by remember { mutableStateOf(false) }
    var urlDialog by remember { mutableStateOf(false) }
    var modelDialog by remember { mutableStateOf(false) }

    SettingsGroup("AI") {
        SettingsRow("🔑", "API key", if (vm.maskedKey == null) "Belum diisi. Ketuk untuk mengisi." else null, value = vm.maskedKey) { keyDialog = true }
        SettingsRow("🌐", "Base URL", config.baseUrl) { urlDialog = true }
        SettingsRow("🤖", "Model", config.model) { modelDialog = true; vm.loadModels() }
        SettingsRow(
            "🧪", "Tes koneksi",
            when {
                vm.testing -> "Menguji…"
                vm.testResult != null -> vm.testResult!!
                else -> "Pastikan key dan model valid"
            },
            divider = config.consent,
        ) { if (!vm.testing) vm.testConnection() }
        if (config.consent) SettingsRow("🚫", "Cabut persetujuan kirim data", "Analisis AI akan meminta persetujuan lagi", divider = false) { vm.revokeConsent() }
    }

    if (keyDialog) {
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { keyDialog = false },
            title = { Text("API key") },
            text = {
                Column {
                    Text("Key disimpan terenkripsi di HP ini dan hanya dikirim ke ${config.baseUrl}.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("sk-…") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.setKey(value); keyDialog = false }, enabled = value.isNotBlank()) { Text("Simpan") } },
            dismissButton = {
                if (vm.maskedKey != null) TextButton(onClick = { vm.clearKey(); keyDialog = false }) { Text("Hapus key") }
                else TextButton(onClick = { keyDialog = false }) { Text("Batal") }
            },
        )
    }
    if (urlDialog) {
        var value by remember { mutableStateOf(config.baseUrl) }
        var error by remember { mutableStateOf<String?>(null) }
        var save by remember { mutableStateOf(false) }
        LaunchedEffect(save) {
            if (save) {
                error = vm.setBaseUrl(value)
                if (error == null) urlDialog = false
                save = false
            }
        }
        AlertDialog(
            onDismissRequest = { urlDialog = false },
            title = { Text("Base URL") },
            text = {
                OutlinedTextField(
                    value = value, onValueChange = { value = it; error = null },
                    isError = error != null, supportingText = { Text(error ?: "API kompatibel OpenAI, mis. ${AiConfig.DEFAULT_BASE_URL}") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = { TextButton(onClick = { save = true }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { value = AiConfig.DEFAULT_BASE_URL }) { Text("Default") } },
        )
    }
    if (modelDialog) {
        var manual by remember { mutableStateOf(config.model) }
        AlertDialog(
            onDismissRequest = { modelDialog = false },
            title = { Text("Model") },
            text = {
                Column {
                    OutlinedTextField(manual, { manual = it }, label = { Text("Nama model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val list = vm.models
                    when {
                        vm.modelsError != null -> Text(vm.modelsError!!, color = FamosTheme.colors.statusOverdue, style = MaterialTheme.typography.bodySmall)
                        list == null -> CircularProgressIndicator(Modifier.padding(8.dp))
                        else -> LazyColumn(Modifier.heightIn(max = 280.dp)) {
                            items(list) { m ->
                                Text(
                                    m + if (m == config.model) "  ✓" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.fillMaxWidth().clickable { manual = m }.padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.setModel(manual); modelDialog = false }, enabled = manual.isNotBlank()) { Text("Pakai") } },
            dismissButton = { TextButton(onClick = { manual = AiConfig.DEFAULT_MODEL }) { Text("Default") } },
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

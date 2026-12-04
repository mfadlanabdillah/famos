package id.famos.app.feature.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.ai.AiException
import id.famos.app.core.ai.ChatMessage
import id.famos.app.core.ai.ConsentRequiredException
import id.famos.app.core.di.AppContainer
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.Markdown
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.components.CategoryChip
import id.famos.app.core.ui.components.FolderTab
import id.famos.app.core.ui.components.PaperSheet
import id.famos.app.core.ui.components.Stamp
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.settings.formatInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

val SUGGESTIONS = listOf(
    "Berapa total pengeluaran bulan ini?",
    "Tagihan mana yang paling sering telat?",
    "Stok apa yang paling boros?",
)

class AiViewModel(private val c: AppContainer) : ViewModel() {
    val insight = c.ai.insight
    val chat = c.ai.chat
    val config = c.aiSettings.config.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var hasKey by mutableStateOf<Boolean?>(null)
        private set
    var insightDraft by mutableStateOf<String?>(null)
        private set
    var answerDraft by mutableStateOf<String?>(null)
        private set
    var pendingQuestion by mutableStateOf<String?>(null)
        private set
    var needConsent by mutableStateOf(false)
        private set
    private var pendingAction: (() -> Unit)? = null
    private var job: Job? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val busy get() = job?.isActive == true

    fun refreshKey() = viewModelScope.launch { hasKey = c.ai.hasKey() }

    fun generateInsight() = run(onStart = { insightDraft = "" }, onEnd = { insightDraft = null }) { c.ai.generateInsight() to { t: String -> insightDraft = t } }

    fun ask(question: String) {
        if (question.isBlank()) return
        run(onStart = { pendingQuestion = question.trim(); answerDraft = "" }, onEnd = { pendingQuestion = null; answerDraft = null }) {
            c.ai.ask(question) to { t: String -> answerDraft = t }
        }
    }

    private fun run(onStart: () -> Unit, onEnd: () -> Unit, start: () -> Pair<Flow<String>, (String) -> Unit>) {
        if (busy) return
        job = viewModelScope.launch {
            onStart()
            try {
                val (flow, sink) = start()
                flow.collect { sink(it) }
            } catch (e: ConsentRequiredException) {
                pendingAction = { run(onStart, onEnd, start) }
                needConsent = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                _messages.tryEmit(e.message ?: "Permintaan AI gagal")
            } catch (e: Exception) {
                _messages.tryEmit("Permintaan AI gagal: ${e.message}")
            } finally {
                onEnd()
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun consent(accept: Boolean) = viewModelScope.launch {
        needConsent = false
        if (accept) {
            c.aiSettings.setConsent(true)
            pendingAction?.invoke()
        }
        pendingAction = null
    }

    fun clearChat() = viewModelScope.launch { c.ai.clearChat() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiScreen(onBack: () -> Unit, onOpenSettings: () -> Unit) {
    val vm = famosViewModel { AiViewModel(it) }
    val insight by vm.insight.collectAsStateWithLifecycle()
    val chat by vm.chat.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { vm.refreshKey() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(chat.size, vm.answerDraft?.length) {
        if (chat.isNotEmpty() || vm.answerDraft != null) listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analisis AI") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    if (chat.isNotEmpty()) IconButton(onClick = vm::clearChat, enabled = !vm.busy) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Hapus chat")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (vm.hasKey) {
            null -> Unit
            false -> Column(
                Modifier.fillMaxSize().padding(padding).padding(Spacing.m),
                verticalArrangement = Arrangement.Center,
            ) {
                FolderTab("Analisis AI")
                PaperSheet {
                    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Text(
                                "API key belum diisi",
                                style = MaterialTheme.typography.titleLarge,
                                color = FamosTheme.colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Stamp("Belum aktif")
                        }
                        Text(
                            "Isi API key di Atur → AI untuk memakai analisis dan chat. Data hanya dikirim setelah kamu menyetujui.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FamosTheme.colors.onSurfaceVariant,
                        )
                        PrimaryButton("Buka Atur → AI", onOpenSettings, Modifier.fillMaxWidth())
                    }
                }
            }
            true -> Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(vertical = Spacing.s)) {
                    item { InsightCard(insight?.text, vm.insightDraft, insight?.let { "Dibuat ${formatInstant(Instant.parse(it.createdAt))} · ${it.model}" }, vm) }
                    item { SectionHeader("TANYA AI") }
                    if (chat.isEmpty() && vm.pendingQuestion == null) item {
                        Column(Modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                            SUGGESTIONS.forEach { s ->
                                CategoryChip(s, FamosTheme.colors.service, selected = false, onClick = { vm.ask(s) })
                            }
                        }
                    }
                    items(chat, key = { it.at + it.role + it.text.hashCode() }) { Bubble(it.role == ChatMessage.Role.USER, it.text) }
                    vm.pendingQuestion?.let { q -> if (chat.lastOrNull()?.text != q) item { Bubble(true, q) } }
                    vm.answerDraft?.let { a -> item { Bubble(false, a.ifEmpty { "Sedang berpikir…" }) } }
                }
                Row(Modifier.fillMaxWidth().padding(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Tanya tentang tagihan, servis, stok…") },
                        modifier = Modifier.weight(1f),
                        maxLines = 4,
                        shape = RoundedCornerShape(Radius.m),
                    )
                    if (vm.answerDraft != null) {
                        TextButton(onClick = vm::stop) { Text("Stop") }
                    } else {
                        IconButton(onClick = { vm.ask(input); input = "" }, enabled = input.isNotBlank() && !vm.busy) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim", tint = FamosTheme.colors.primary)
                        }
                    }
                }
            }
        }
    }

    if (vm.needConsent) {
        AlertDialog(
            onDismissRequest = { vm.consent(false) },
            title = { Text("Kirim data ke AI?") },
            text = {
                Text(
                    "Untuk analisis, FamOS mengirim ke ${config?.baseUrl ?: "server AI"}: nama tagihan, aset, dan stok; nominal; " +
                        "tanggal jatuh tempo; serta riwayat bayar, servis, dan isi ulang 12 bulan terakhir.\n\n" +
                        "Tidak dikirim: foto, rekening/ID pelanggan, plat nomor, dan catatan.\n\n" +
                        "Persetujuan bisa dicabut di Atur → AI.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.consent(true) }) { Text("Setuju") } },
            dismissButton = { TextButton(onClick = { vm.consent(false) }) { Text("Batal") } },
        )
    }
}

@Composable
private fun InsightCard(saved: String?, draft: String?, caption: String?, vm: AiViewModel) {
    InfoCard {
        Text("✨ Insight rumah tangga", style = MaterialTheme.typography.titleMedium)
        val text = draft ?: saved
        when {
            draft != null && draft.isEmpty() -> Text("Menganalisis data…", color = FamosTheme.colors.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.s))
            text != null -> Markdown(text, Modifier.padding(vertical = Spacing.s))
            else -> Text(
                "Dapatkan ringkasan pengeluaran, tren, stok, ketepatan bayar, dan saran dari data 12 bulan terakhir.",
                style = MaterialTheme.typography.bodyMedium,
                color = FamosTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(vertical = Spacing.s),
            )
        }
        if (draft == null && caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = FamosTheme.colors.onSurfaceVariant)
        Spacer(Modifier.padding(top = Spacing.s))
        when {
            draft != null -> GhostButton("Stop", vm::stop)
            saved == null -> PrimaryButton("Buat insight", vm::generateInsight, Modifier.fillMaxWidth(), enabled = !vm.busy)
            else -> GhostButton("Perbarui", { if (!vm.busy) vm.generateInsight() })
        }
    }
}

@Composable
private fun Bubble(fromUser: Boolean, text: String) {
    val colors = FamosTheme.colors
    Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs), contentAlignment = if (fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier.widthIn(max = 320.dp)
                .clip(RoundedCornerShape(Radius.m))
                .background(if (fromUser) colors.primary else colors.surface)
                .padding(Spacing.m),
        ) {
            if (fromUser) Text(text, color = colors.onPrimary, style = MaterialTheme.typography.bodyMedium)
            else Markdown(text, color = colors.onSurface)
        }
    }
}

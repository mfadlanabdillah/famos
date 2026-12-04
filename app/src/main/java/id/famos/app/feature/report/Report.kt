package id.famos.app.feature.report

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.ai.AiException
import id.famos.app.core.ai.BudgetAction
import id.famos.app.core.ai.ConsentRequiredException
import id.famos.app.core.data.LedgerException
import id.famos.app.core.data.MonthReport
import id.famos.app.core.db.MonthNoteEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.BudgetLevel
import id.famos.app.core.domain.CategoryChange
import id.famos.app.core.ui.Markdown
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.formatSigned
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import id.famos.app.feature.finance.budgetColor
import id.famos.app.feature.finance.monthLabel
import id.famos.app.feature.finance.overText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModel(private val c: AppContainer, initial: YearMonth) : ViewModel() {
    val month = MutableStateFlow(initial)
    val report: StateFlow<MonthReport?> = month.flatMapLatest { c.reports.observe(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var aiDraft by mutableStateOf<String?>(null)
        private set
    var needConsent by mutableStateOf(false)
        private set
    private var job: Job? = null
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val busy get() = job?.isActive == true
    val currentMonth: YearMonth get() = YearMonth.from(c.reports.today())
    val today: LocalDate get() = c.reports.today()
    private val me: String? get() = c.auth.user.value?.displayName ?: c.sync.identity()?.name

    fun shift(by: Long) {
        stop()
        month.value = month.value.plusMonths(by)
    }

    fun advise() {
        if (busy) return
        val m = month.value
        job = viewModelScope.launch {
            aiDraft = ""
            try {
                c.monthAdvisor.advise(m).collect { aiDraft = it }
            } catch (e: ConsentRequiredException) {
                needConsent = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                _messages.tryEmit(e.message ?: "Permintaan AI gagal")
            } catch (e: Exception) {
                _messages.tryEmit("Permintaan AI gagal: ${e.message}")
            } finally {
                aiDraft = null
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
            advise()
        }
    }

    fun apply(action: BudgetAction) = viewModelScope.launch {
        runCatching { c.reports.applyAction(month.value, action) }
            .onSuccess { _messages.tryEmit("Anggaran ${monthLabel(month.value.plusMonths(1))} diperbarui") }
            .onFailure { _messages.tryEmit(it.message ?: "Gagal menerapkan") }
    }

    fun setDiscussed(done: Boolean) = viewModelScope.launch { c.reports.setDiscussed(month.value, if (done) me ?: "Kamu" else null) }

    fun cycleAchieved(note: MonthNoteEntity) = viewModelScope.launch {
        c.reports.setAchieved(note.id, when (note.achieved) { null -> true; true -> false; false -> null })
    }

    fun deleteNote(id: String) = viewModelScope.launch { c.reports.deleteNote(id) }

    /** Saves a new note (or edits [editId]); returns an error message or null via [onDone]. */
    fun saveNote(editId: String?, text: String, onDone: (String?) -> Unit) = viewModelScope.launch {
        try {
            if (editId == null) c.reports.addNote(month.value, text, me) else c.reports.editNote(editId, text)
            onDone(null)
        } catch (e: LedgerException) {
            onDone(e.message)
        }
    }
}

private data class NoteEdit(val id: String?, val text: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(month: YearMonth, onBack: () -> Unit, onOpenCategory: (String, YearMonth) -> Unit) {
    val vm = famosViewModel(key = "report-$month") { ReportViewModel(it, month) }
    val shown by vm.month.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var noteEdit by remember { mutableStateOf<NoteEdit?>(null) }
    var noteMenu by remember { mutableStateOf<MonthNoteEntity?>(null) }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Laporan ${monthLabel(shown)}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    if (report?.discussed == true) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu laporan") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Batalkan tanda dibahas") }, onClick = { menu = false; vm.setDiscussed(false) })
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val r = report ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item(key = "hero") { ReportHero(r, shown, vm.currentMonth, vm.today, { vm.shift(-1) }, { vm.shift(1) }) }
            if (!r.hasData) item(key = "empty") { IllustratedEmpty(IllustrationKind.EMPTY_HISTORY, "Belum ada transaksi di ${monthLabel(shown)}") }
            if (r.lastNotes.isNotEmpty()) {
                header("CATATAN ${monthLabel(shown.minusMonths(1)).uppercase()}")
                items(r.lastNotes, key = { "last-" + it.id }) { note -> LastNoteRow(note) { vm.cycleAchieved(note) } }
            }
            if (r.hasData) {
                header("YANG BERUBAH")
                if (r.numbers.changes.isEmpty()) {
                    item(key = "stable") { Card { Text("Pola belanja stabil 👍", style = MaterialTheme.typography.bodyMedium) } }
                } else {
                    items(r.numbers.changes, key = { "chg-" + it.categoryId }) { ch -> ChangeRow(r, ch) { onOpenCategory(ch.categoryId, shown) } }
                }
            }
            if (r.budgets.isNotEmpty()) {
                header("ANGGARAN")
                items(r.budgets, key = { "bud-" + it.category.id }) { row -> BudgetLine(row) { onOpenCategory(row.category.id, shown) } }
            }
            if (r.hasData) {
                header("SARAN AI")
                item(key = "ai") { AdviceCard(r, shown, vm) }
            }
            header("KEPUTUSAN ${monthLabel(shown.plusMonths(1)).uppercase()}")
            items(r.notes, key = { "note-" + it.id }) { note -> NoteRow(note) { noteMenu = note } }
            item(key = "add-note") {
                Text(
                    "+ Tulis catatan", color = FamosTheme.colors.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 3.dp).clip(RoundedCornerShape(Radius.m))
                        .background(FamosTheme.colors.surface).clickable { noteEdit = NoteEdit(null, "") }.padding(Spacing.l),
                )
            }
            item(key = "discussed") { DiscussedFooter(r) { vm.setDiscussed(true) } }
        }
    }

    noteEdit?.let { edit -> NoteSheet(edit, onDismiss = { noteEdit = null }) { text, done -> vm.saveNote(edit.id, text, done) } }
    noteMenu?.let { note ->
        AlertDialog(
            onDismissRequest = { noteMenu = null },
            title = { Text("Catatan") },
            text = { Text(note.text) },
            confirmButton = { TextButton(onClick = { noteMenu = null; noteEdit = NoteEdit(note.id, note.text) }) { Text("Ubah") } },
            dismissButton = {
                TextButton(onClick = { noteMenu = null; vm.deleteNote(note.id) }) { Text("Hapus", color = FamosTheme.colors.statusOverdue) }
            },
        )
    }
    if (vm.needConsent) {
        AlertDialog(
            onDismissRequest = { vm.consent(false) },
            title = { Text("Kirim data ke AI?") },
            text = {
                Text(
                    "Untuk saran bulanan, FamOS mengirim ringkasan bulan ini: total masuk/keluar, total per kategori, " +
                        "rata-rata 3 bulan, dan anggaran.\n\nTidak dikirim: rincian transaksi, nama dompet/rekening, " +
                        "catatan transaksi, dan isi catatan keputusan.\n\nPersetujuan bisa dicabut di Atur → AI.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.consent(true) }) { Text("Setuju") } },
            dismissButton = { TextButton(onClick = { vm.consent(false) }) { Text("Batal") } },
        )
    }
}

private fun LazyListScope.header(title: String) = item(key = "h-$title") {
    SectionHeader(title, modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs))
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    id.famos.app.core.ui.components.PaperSheet(modifier.padding(horizontal = Spacing.m, vertical = 3.dp)) {
        Column(Modifier.padding(Spacing.m)) { content() }
    }
}

@Composable
private fun ReportHero(r: MonthReport, month: YearMonth, current: YearMonth, today: LocalDate, onPrev: () -> Unit, onNext: () -> Unit) {
    val s = r.numbers.summary
    val colors = FamosTheme.colors
    Column(Modifier.fillMaxWidth().padding(Spacing.m)) {
        id.famos.app.core.ui.components.FolderTab("Laporan")
        id.famos.app.core.ui.components.PaperSheet {
            Column(Modifier.padding(Spacing.l)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", color = colors.document, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onPrev).padding(end = Spacing.m).semantics { contentDescription = "Bulan sebelumnya" })
                    Text(
                        if (month == current) "Sampai ${formatDate(today)}" else monthLabel(month),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                    if (month < current) Text("›", color = colors.document, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onNext).padding(start = Spacing.m).semantics { contentDescription = "Bulan berikutnya" })
                }
                Text("SISA BULAN INI", style = id.famos.app.core.ui.theme.FileLabelStyle, color = colors.onSurfaceVariant)
                id.famos.app.core.ui.components.LedgerAmount(formatSigned(s.remainder))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Text("▲ Masuk ${formatRupiah(s.income)}", color = colors.statusOk, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp), softWrap = false)
                    Text("▼ Keluar ${formatRupiah(s.expense)}", color = colors.statusOverdue, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp), softWrap = false)
                }
                val change = s.expenseChangePercent?.let { pct ->
                    "vs ${monthLabel(month.minusMonths(1)).substringBefore(' ')}: keluar " + when {
                        pct < 0 -> "−${-pct}%"
                        pct == 0 -> "sama"
                        else -> "+$pct%"
                    }
                }
                val line = listOfNotNull(s.spentPercent?.let { "$it% terpakai" }, change).joinToString(" · ")
                if (line.isNotEmpty()) {
                    Text(line, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun LastNoteRow(note: MonthNoteEntity, onToggle: () -> Unit) {
    val colors = FamosTheme.colors
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (icon, color, label) = when (note.achieved) {
                true -> Triple(Icons.Default.Check, colors.statusOk, "tercapai")
                false -> Triple(Icons.Default.Close, colors.statusOverdue, "tidak tercapai")
                null -> Triple(Icons.Default.Remove, colors.onSurfaceVariant, "belum dicek")
            }
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack).clickable(onClick = onToggle)
                    .semantics { contentDescription = "${note.text} $label" },
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(Spacing.m))
            Text(note.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            note.authorName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
    }
}

@Composable
private fun ChangeRow(r: MonthReport, ch: CategoryChange, onClick: () -> Unit) {
    val colors = FamosTheme.colors
    val cat = r.categories[ch.categoryId]
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 3.dp).clip(RoundedCornerShape(Radius.m))
            .background(colors.paper).border(1.dp, colors.rule, RoundedCornerShape(Radius.m))
            .clickable(onClick = onClick).padding(Spacing.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${cat?.icon ?: "❔"}  ${cat?.name ?: "Kategori terhapus"}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    ch.isNew -> "Baru"
                    ch.diff > 0 -> "+${ch.changePercent}%"
                    else -> "${ch.changePercent}%".replace("-", "−")
                },
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = if (ch.diff > 0) colors.statusOverdue else colors.statusOk,
            )
        }
        Text(
            "${formatRupiah(ch.spent)} · rata-rata 3 bln ${formatRupiah(ch.avg3)} ›",
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun BudgetLine(row: id.famos.app.core.data.BudgetRow, onClick: () -> Unit) {
    val colors = FamosTheme.colors
    val s = row.status
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 3.dp).clip(RoundedCornerShape(Radius.m))
            .background(colors.paper).border(1.dp, colors.rule, RoundedCornerShape(Radius.m))
            .clickable(onClick = onClick).padding(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${row.category.icon}  ${row.category.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(
            if (s.level == BudgetLevel.OVER) overText(s) else "Sisa ${formatRupiah(s.remaining)}",
            color = budgetColor(s.copy(ahead = false), colors), style = MaterialTheme.typography.labelLarge,
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AdviceCard(r: MonthReport, month: YearMonth, vm: ReportViewModel) {
    val colors = FamosTheme.colors
    val draft = vm.aiDraft
    Card {
        when {
            draft != null -> {
                if (draft.isEmpty()) Text("Menyusun saran…", color = colors.onSurfaceVariant) else Markdown(draft)
                TextButton(onClick = vm::stop) { Text("Stop") }
            }
            r.advice != null -> {
                if (r.adviceStale) {
                    Text(
                        "Data berubah sejak saran dibuat · Minta ulang", color = colors.statusToday, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable { vm.advise() }.padding(bottom = Spacing.s),
                    )
                }
                Markdown(r.advice.prose)
                if (r.advice.actions.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = Spacing.s), horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        r.advice.actions.forEach { action ->
                            val name = r.categories[action.categoryId]?.name ?: return@forEach
                            val applied = r.nextLimits[action.categoryId] == action.amount
                            Text(
                                if (applied) "✓ Diterapkan: $name ${formatRupiah(action.amount)}" else "Terapkan: $name ${formatRupiah(action.amount)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (applied) colors.statusOk else colors.primary,
                                modifier = Modifier.clip(RoundedCornerShape(Radius.s)).background(colors.usageTrack)
                                    .then(if (applied) Modifier else Modifier.clickable { vm.apply(action) })
                                    .padding(horizontal = Spacing.m, vertical = Spacing.xs),
                            )
                        }
                    }
                    Text(
                        "Anggaran berlaku mulai ${monthLabel(month.plusMonths(1))}.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs),
                    )
                }
                TextButton(onClick = vm::advise) { Text("Minta ulang") }
            }
            else -> {
                Text(
                    "Ringkasan, hal yang perlu diperhatikan, dan usulan anggaran bulan depan dari AI.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
                PrimaryButton("✨ Minta saran AI", vm::advise, Modifier.fillMaxWidth().padding(top = Spacing.s))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(note: MonthNoteEntity, onLongPress: () -> Unit) {
    val colors = FamosTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = 3.dp).clip(RoundedCornerShape(Radius.m))
            .background(colors.surface).combinedClickable(onClick = onLongPress, onLongClick = onLongPress).padding(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("•", color = colors.primary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(Spacing.s))
        Text(note.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        note.authorName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
    }
}

@Composable
private fun DiscussedFooter(r: MonthReport, onDone: () -> Unit) {
    val review = r.review
    Box(Modifier.fillMaxWidth().padding(Spacing.m)) {
        if (review?.discussedAt != null) {
            val date = review.discussedAt.atZone(ZoneId.systemDefault()).toLocalDate()
            Text(
                "✓ Dibahas oleh ${review.discussedBy ?: "-"} · ${formatDate(date)}",
                color = FamosTheme.colors.statusOk, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            PrimaryButton("✓ Sudah dibahas", onDone, Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteSheet(edit: NoteEdit, onDismiss: () -> Unit, onSave: (String, (String?) -> Unit) -> Unit) {
    var text by remember { mutableStateOf(edit.text) }
    var error by remember { mutableStateOf<String?>(null) }
    val colors = FamosTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = Radius.l, topEnd = Radius.l), containerColor = colors.surface, contentColor = colors.onSurface) {
        Column(Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(if (edit.id == null) "Catatan baru" else "Ubah catatan", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 200) text = it; error = null },
                placeholder = { Text("Mis. Kurangi jajan, nabung 2 jt") },
                supportingText = { Text(error ?: "${text.length}/200", color = if (error != null) colors.statusOverdue else colors.onSurfaceVariant) },
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton("Simpan", { onSave(text) { err -> if (err == null) onDismiss() else error = err } }, Modifier.fillMaxWidth())
        }
    }
}

/** Header numbers for the category detail screen. */
class CategoryMonthViewModel(c: AppContainer, val categoryId: String, val month: YearMonth) : ViewModel() {
    private companion object {
        const val TOP = 5
    }

    var change by mutableStateOf<CategoryChange?>(null)
        private set
    var top by mutableStateOf<List<id.famos.app.core.db.TransactionRow>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            val n = c.reports.numbers(month)
            change = CategoryChange(categoryId, n.spentByCategory[categoryId] ?: 0, n.lastMonthByCategory[categoryId] ?: 0, n.avg3ByCategory[categoryId] ?: 0, isNew = (n.avg3ByCategory[categoryId] ?: 0) == 0L)
            // Only worth showing when it is a real subset of the list below.
            val rows = c.db.ledgerDao().topRowsForCategory(categoryId, month.atDay(1), month.atEndOfMonth(), TOP + 1)
            top = if (rows.size > TOP) rows.take(TOP) else emptyList()
        }
    }
}

@Composable
fun CategoryMonthHeader(icon: String, name: String, change: CategoryChange?) {
    val ch = change ?: return
    val colors = FamosTheme.colors
    val headline = when {
        ch.spent == 0L -> "Tidak ada pengeluaran"
        ch.isNew -> "Pengeluaran baru"
        (ch.changePercent ?: 0) >= 0 -> "naik ${ch.changePercent}%"
        else -> "turun ${-(ch.changePercent ?: 0)}%"
    }
    Column(Modifier.fillMaxWidth().padding(Spacing.m)) {
        id.famos.app.core.ui.components.FolderTab("Kategori")
        id.famos.app.core.ui.components.PaperSheet {
            Column(Modifier.padding(Spacing.l)) {
                Text(icon, fontSize = 26.sp)
                Text("$name $headline", color = colors.onSurface, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${formatRupiah(ch.spent)} bulan ini",
                    color = colors.onSurfaceVariant, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal),
                )
                Text(
                    "bulan lalu ${formatRupiah(ch.lastMonth)} · rata-rata 3 bln ${formatRupiah(ch.avg3)}",
                    color = colors.onSurfaceVariant, style = id.famos.app.core.ui.theme.MoneyTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal),
                )
            }
        }
    }
}

package id.famos.app.feature.asset

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.DueCalculator
import id.famos.app.core.domain.Validation
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.ChangedBy
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.DateField
import id.famos.app.core.ui.DueBadge
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.FormTextField
import id.famos.app.core.ui.LabeledValue
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatThousands
import id.famos.app.feature.record.RecordRow
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.InfoGrid
import id.famos.app.core.ui.components.StatusHeader
import id.famos.app.core.ui.relativeDays
import androidx.compose.foundation.layout.PaddingValues
import id.famos.app.core.ui.components.CategoryBadge
import id.famos.app.core.ui.components.FileFilterChip
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.AccentFab
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.components.StatusCard
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

fun AssetType.label() = when (this) {
    AssetType.VEHICLE -> "Kendaraan"
    AssetType.APPLIANCE -> "Alat rumah"
    AssetType.OTHER -> "Lainnya"
}

fun AssetType.icon(): ImageVector = when (this) {
    AssetType.VEHICLE -> Icons.Default.DirectionsCar
    AssetType.APPLIANCE -> Icons.Default.Home
    AssetType.OTHER -> Icons.Default.Inventory2
}

data class AssetRow(val asset: AssetEntity, val due: LocalDate)

class AssetListViewModel(private val c: AppContainer) : ViewModel() {
    val rows: StateFlow<List<AssetRow>?> = c.assets.observeAll()
        .map { list -> list.map { AssetRow(it, c.assets.dueDate(it)) }.sortedBy { it.due } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun today(): LocalDate = LocalDate.now(c.clock)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetListScreen(onOpen: (String) -> Unit, onAdd: () -> Unit, topBar: @Composable () -> Unit = { TopAppBar(title = { Text("Aset") }) }) {
    val vm = famosViewModel { AssetListViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val today = vm.today()
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    Scaffold(
        topBar = topBar,
        floatingActionButton = { AccentFab(onClick = onAdd, contentDescription = "Tambah aset", label = "Aset") },
    ) { padding ->
        val list = rows
        when {
            list == null -> Unit
            list.isEmpty() -> IllustratedEmpty(IllustrationKind.NO_ITEMS, "Belum ada aset.", "Tambahkan motor, mobil, AC, atau mesin cuci.", Modifier.padding(padding).padding(top = Spacing.xl))
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(top = Spacing.xs, bottom = 88.dp)) {
                items(list, key = { it.asset.id }) { row ->
                    val colors = FamosTheme.colors
                    StatusCard(stripe = colors.service.fg, onClick = { onOpen(row.asset.id) }) {
                        CategoryBadge(colors.service, icon = row.asset.type.icon())
                        Spacer(Modifier.width(Spacing.m))
                        Column(Modifier.weight(1f)) {
                            Text(row.asset.name, style = MaterialTheme.typography.titleMedium, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis)
                            Text("Servis berikutnya ${formatDate(row.due)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            if (large) DueBadge(daysBetween(today, row.due))
                        }
                        if (!large) DueBadge(daysBetween(today, row.due))
                    }
                }
            }
        }
    }
}

class AssetDetailViewModel(private val c: AppContainer, val id: String) : ViewModel() {
    val asset: StateFlow<AssetEntity?> = c.assets.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val records: StateFlow<List<RecordEntity>> = c.records.observeFor(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun due(a: AssetEntity) = c.assets.dueDate(a)
    fun today(): LocalDate = LocalDate.now(c.clock)

    fun delete(onDone: () -> Unit) = viewModelScope.launch { c.assets.softDelete(id); onDone() }
    fun deleteRecord(r: RecordEntity) = viewModelScope.launch { c.records.softDelete(r.id) }

    /** Returns an error message, or null on success. */
    suspend fun updateKm(km: Int): String? {
        val current = c.assets.get(id)?.currentKm
        Validation.km(km, current)?.let { return it }
        return runCatching { c.assets.updateKm(id, km) }.exceptionOrNull()?.message
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(id: String, onBack: () -> Unit, onEdit: () -> Unit, onComplete: () -> Unit) {
    val vm = famosViewModel(key = "asset-$id") { AssetDetailViewModel(it, id) }
    val asset by vm.asset.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var kmDialog by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(asset?.name ?: "Aset") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Ubah") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val a = asset ?: return@Scaffold
        val due = vm.due(a)
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                val days = daysBetween(vm.today(), due)
                val kmDue = DueCalculator.kmDue(a.currentKm, a.lastServiceKm, a.intervalKm)
                val kmUsed = if (a.currentKm != null && a.lastServiceKm != null) a.currentKm - a.lastServiceKm else null
                StatusHeader(
                    category = FamosTheme.colors.service,
                    icon = a.type.icon(),
                    caption = "Servis berikutnya",
                    status = relativeDays(days),
                    statusColor = FamosTheme.colors.due(days).takeIf { days <= 0 } ?: FamosTheme.colors.onSurface,
                    sub = formatDate(due) + if (kmDue) " · batas km tercapai" else "",
                    progressLabel = if (kmUsed != null && a.intervalKm != null) "Km sejak servis: ${formatThousands(kmUsed.toLong())} / ${formatThousands(a.intervalKm.toLong())} km" else null,
                    progress = if (kmUsed != null && a.intervalKm != null) kmUsed.toFloat() / a.intervalKm else null,
                    progressColor = if (kmDue) FamosTheme.colors.statusOverdue else FamosTheme.colors.service.fg,
                ) {
                    PrimaryButton("✓ Servis selesai", onComplete, Modifier.weight(1f))
                    if (a.type == AssetType.VEHICLE) GhostButton("Update km", { kmDialog = true })
                }
            }
            item {
                InfoGrid(
                    listOfNotNull(
                        "Tipe" to a.type.label(),
                        a.plate?.takeIf { it.isNotBlank() }?.let { "Plat" to it },
                        "Servis terakhir" to formatDate(a.lastServiceDate),
                        "Interval" to "${a.intervalMonths} bln" + (a.intervalKm?.let { " / ${formatThousands(it.toLong())} km" } ?: ""),
                        a.currentKm?.let { "Km sekarang" to formatThousands(it.toLong()) },
                        a.lastServiceKm?.let { "Km servis terakhir" to formatThousands(it.toLong()) },
                    ),
                )
            }
            if (!a.note.isNullOrBlank() || a.updatedByName != null) item {
                InfoCard {
                    a.note?.takeIf { it.isNotBlank() }?.let { LabeledValue("Catatan", it) }
                    ChangedBy(a.updatedByName, a.updatedAt)
                }
            }
            item { SectionHeader("Riwayat servis", records.size) }
            if (records.isEmpty()) item {
                IllustratedEmpty(IllustrationKind.EMPTY_HISTORY, "Belum ada riwayat", "Tandai \"Servis selesai\" setelah servis.")
            }
            items(records, key = { it.id }) { RecordRow(it, "Servis", vm::deleteRecord) }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus aset?",
            text = "${asset?.name} dan pengingatnya akan dihapus. Riwayat tetap tersimpan di backup.",
            confirm = "Hapus",
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
    if (kmDialog) {
        var text by remember { mutableStateOf(asset?.currentKm?.toString() ?: "") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { kmDialog = false },
            title = { Text("Update km") },
            text = { FormTextField(text, { text = it; error = null }, "Km saat ini", error, number = true) },
            confirmButton = {
                TextButton(onClick = {
                    val km = text.toIntOrNull()
                    if (km == null) { error = "Km wajib diisi"; return@TextButton }
                    scope.launch {
                        val result = vm.updateKm(km)
                        if (result == null) {
                            kmDialog = false
                            snackbar.showSnackbar("Km diperbarui")
                        } else error = result
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { kmDialog = false }) { Text("Batal") } },
        )
    }
}

data class AssetForm(
    val type: AssetType = AssetType.VEHICLE,
    val name: String = "",
    val plate: String = "",
    val lastServiceDate: LocalDate = LocalDate.now(),
    val intervalMonths: String = "6",
    val currentKm: String = "",
    val lastServiceKm: String = "",
    val intervalKm: String = "",
    val note: String = "",
    val errors: Map<String, String> = emptyMap(),
)

class AssetFormViewModel(private val c: AppContainer, private val id: String?) : ViewModel() {
    private var original: AssetEntity? = null
    var form by mutableStateOf(AssetForm(lastServiceDate = LocalDate.now(c.clock)))
        private set
    var loaded by mutableStateOf(id == null)
        private set

    init {
        if (id != null) viewModelScope.launch {
            c.assets.get(id)?.let { a ->
                original = a
                form = AssetForm(
                    a.type, a.name, a.plate.orEmpty(), a.lastServiceDate, a.intervalMonths.toString(),
                    a.currentKm?.toString().orEmpty(), a.lastServiceKm?.toString().orEmpty(), a.intervalKm?.toString().orEmpty(), a.note.orEmpty(),
                )
            }
            loaded = true
        }
    }

    fun update(f: AssetForm) { form = f.copy(errors = emptyMap()) }

    fun save(onDone: () -> Unit) {
        val f = form
        val vehicle = f.type == AssetType.VEHICLE
        val interval = f.intervalMonths.toIntOrNull()
        val currentKm = if (vehicle) f.currentKm.toIntOrNull() else null
        val lastKm = if (vehicle) f.lastServiceKm.toIntOrNull() else null
        val intervalKm = if (vehicle) f.intervalKm.toIntOrNull() else null
        val errors = buildMap {
            Validation.name(f.name)?.let { put("name", it) }
            Validation.intervalMonths(interval)?.let { put("interval", it) }
            Validation.optionalIntervalKm(intervalKm)?.let { put("intervalKm", it) }
            if (currentKm != null && lastKm != null && currentKm < lastKm) put("currentKm", "Km saat ini tidak boleh lebih kecil dari km servis terakhir")
            val previousKm = original?.currentKm
            if (currentKm != null && previousKm != null) Validation.km(currentKm, previousKm)?.let { put("currentKm", it) }
        }
        if (errors.isNotEmpty()) { form = f.copy(errors = errors); return }
        val now = java.time.Instant.now(c.clock)
        val base = original ?: AssetEntity(name = "", type = f.type, lastServiceDate = f.lastServiceDate, intervalMonths = 1, createdAt = now, updatedAt = now)
        val entity = base.copy(
            name = f.name.trim(), type = f.type, plate = f.plate.trim().ifBlank { null }.takeIf { vehicle },
            lastServiceDate = f.lastServiceDate, intervalMonths = interval!!,
            currentKm = currentKm, lastServiceKm = lastKm ?: currentKm, intervalKm = intervalKm, note = f.note.trim().ifBlank { null },
        )
        viewModelScope.launch { c.assets.save(entity); onDone() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetFormScreen(id: String?, onBack: () -> Unit) {
    val vm = famosViewModel(key = "asset-form-$id") { AssetFormViewModel(it, id) }
    val f = vm.form
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == null) "Tambah aset" else "Ubah aset") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Tipe", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssetType.entries.forEach { t ->
                    FileFilterChip(selected = f.type == t, onClick = { vm.update(f.copy(type = t)) }) { Text(t.label()) }
                }
            }
            FormTextField(f.name, { vm.update(f.copy(name = it)) }, "Nama (mis. Motor Beat, AC Kamar)", f.errors["name"])
            if (f.type == AssetType.VEHICLE) FormTextField(f.plate, { vm.update(f.copy(plate = it)) }, "Plat nomor (opsional)")
            DateField("Tanggal servis terakhir", f.lastServiceDate, { vm.update(f.copy(lastServiceDate = it)) })
            FormTextField(f.intervalMonths, { vm.update(f.copy(intervalMonths = it)) }, "Interval servis (bulan)", f.errors["interval"], number = true)
            if (f.type == AssetType.VEHICLE) {
                FormTextField(f.currentKm, { vm.update(f.copy(currentKm = it)) }, "Km saat ini (opsional)", f.errors["currentKm"], number = true)
                FormTextField(f.lastServiceKm, { vm.update(f.copy(lastServiceKm = it)) }, "Km saat servis terakhir (opsional)", number = true)
                FormTextField(f.intervalKm, { vm.update(f.copy(intervalKm = it)) }, "Interval servis km (opsional)", f.errors["intervalKm"], number = true)
            }
            FormTextField(f.note, { vm.update(f.copy(note = it)) }, "Catatan (opsional)", singleLine = false)
            PrimaryButton("Simpan", { vm.save(onBack) }, Modifier.fillMaxWidth())
        }
    }
}

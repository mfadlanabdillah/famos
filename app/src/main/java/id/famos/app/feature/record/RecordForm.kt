package id.famos.app.feature.record

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.famos.app.core.di.AppContainer
import id.famos.app.famosContainer
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.Validation
import id.famos.app.core.ui.DateField
import id.famos.app.core.ui.FormTextField
import id.famos.app.core.ui.LabeledValue
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatThousands
import id.famos.app.core.ui.parseAmount
import id.famos.app.core.ui.components.PrimaryButton
import kotlinx.coroutines.launch
import java.time.LocalDate

class RecordFormViewModel(private val c: AppContainer, val refType: RefType, val refId: String) : ViewModel() {
    var title by mutableStateOf("")
        private set
    var dueLabel by mutableStateOf("")
        private set
    var isVehicle by mutableStateOf(false)
        private set
    var currentKm by mutableStateOf<Int?>(null)
        private set
    var doneAt by mutableStateOf(LocalDate.now(c.clock))
    var amount by mutableStateOf("")
    var km by mutableStateOf("")
    var note by mutableStateOf("")
    var photoPath by mutableStateOf<String?>(null)
        private set
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            when (refType) {
                RefType.BILL -> c.bills.get(refId)?.let { b ->
                    title = "Bayar ${b.name}"
                    dueLabel = formatDate(c.bills.activeDue(b))
                    amount = formatThousands(b.amount)
                }
                RefType.ASSET -> c.assets.get(refId)?.let { a ->
                    title = "Servis ${a.name}"
                    dueLabel = formatDate(c.assets.dueDate(a))
                    isVehicle = a.type == AssetType.VEHICLE
                    currentKm = a.currentKm
                    km = a.currentKm?.toString().orEmpty()
                }
                RefType.STOCK -> error("Stok memakai lembar isi ulang, bukan form record")
            }
        }
    }

    /** Returns an error message to show, or null on success. */
    suspend fun attachPhoto(uri: Uri): String? {
        val result = c.photos.import(uri)
        return result.fold(
            onSuccess = { path -> photoPath?.let(c.photos::delete); photoPath = path; null },
            onFailure = { it.message ?: "Foto gagal disimpan" },
        )
    }

    fun removePhoto() {
        photoPath?.let(c.photos::delete)
        photoPath = null
    }

    fun discard() = removePhoto()

    fun save(onDone: () -> Unit) {
        val kmValue = km.toIntOrNull()
        val amountValue = parseAmount(amount)
        val newErrors = buildMap {
            if (kmValue != null) Validation.km(kmValue, currentKm)?.let { put("km", it) }
            if (refType == RefType.BILL) Validation.amount(amountValue)?.let { put("amount", it) }
        }
        errors = newErrors
        if (newErrors.isNotEmpty()) return
        saving = true
        viewModelScope.launch {
            val noteValue = note.trim().ifBlank { null }
            when (refType) {
                RefType.BILL -> c.bills.markPaid(refId, doneAt, amountValue, noteValue, photoPath)
                RefType.ASSET -> c.assets.completeService(refId, doneAt, kmValue, amountValue, noteValue, photoPath)
                RefType.STOCK -> error("Stok memakai lembar isi ulang, bukan form record")
            }
            NotificationManagerCompat.from(c.context).cancel(refId.hashCode())
            photoPath = null
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordFormScreen(refType: RefType, refId: String, onBack: () -> Unit) {
    val vm = famosViewModel(key = "record-$refId") { RecordFormViewModel(it, refType, refId) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var captureUri by rememberSaveable { mutableStateOf<String?>(null) }

    fun handle(uri: Uri?) {
        if (uri == null) return
        scope.launch { vm.attachPhoto(uri)?.let { snackbar.showSnackbar(it) } }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { handle(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) handle(captureUri?.let(Uri::parse))
    }
    val cancel = { vm.discard(); onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.title.ifBlank { "Tandai selesai" }) },
                navigationIcon = { IconButton(onClick = cancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LabeledValue(if (refType == RefType.BILL) "Periode jatuh tempo" else "Jadwal servis", vm.dueLabel)
            DateField(if (refType == RefType.BILL) "Tanggal bayar" else "Tanggal servis", vm.doneAt, { vm.doneAt = it })
            FormTextField(
                vm.amount,
                { vm.amount = parseAmount(it)?.let(::formatThousands).orEmpty() },
                if (refType == RefType.BILL) "Nominal dibayar (Rp)" else "Biaya servis (Rp, opsional)",
                vm.errors["amount"], numericKeyboard = true,
            )
            if (vm.isVehicle) FormTextField(vm.km, { vm.km = it }, "Km saat servis", vm.errors["km"], number = true)
            FormTextField(vm.note, { vm.note = it }, "Catatan (opsional)", singleLine = false)

            Text("Foto bukti (opsional, maks 5 MB)", style = MaterialTheme.typography.labelLarge)
            if (vm.photoPath != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Foto terlampir", Modifier.weight(1f))
                    var preview by remember { mutableStateOf(false) }
                    TextButton(onClick = { preview = true }) { Text("Lihat") }
                    IconButton(onClick = vm::removePhoto) { Icon(Icons.Default.Close, contentDescription = "Hapus foto") }
                    if (preview) PhotoDialog(vm.photoPath!!) { preview = false }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val target = context.famosContainer.photos.newCaptureFile()
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                        captureUri = uri.toString()
                        camera.launch(uri)
                    }) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Kamera")
                    }
                    OutlinedButton(onClick = {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Galeri")
                    }
                }
            }
            PrimaryButton("Simpan", { vm.save(onBack) }, Modifier.fillMaxWidth(), enabled = !vm.saving)
        }
    }
}

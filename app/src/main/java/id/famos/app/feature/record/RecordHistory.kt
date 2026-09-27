package id.famos.app.feature.record

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.ui.ConfirmDialog
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.formatRupiah
import id.famos.app.famosContainer

@Composable
fun RecordRow(record: RecordEntity, doneLabel: String, onDelete: (RecordEntity) -> Unit, duplicate: Boolean = false) {
    var showPhoto by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$doneLabel ${formatDate(record.doneAt)}", style = MaterialTheme.typography.bodyLarge)
            val details = listOfNotNull(
                "Periode ${formatDate(record.periodDueDate)}",
                record.amount?.let(::formatRupiah),
                record.km?.let { "$it km" },
            ).joinToString(" · ")
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            record.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            record.updatedByName?.let {
                Text("oleh $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (record.hasPhoto && record.photoPath == null) {
                Text(
                    "📷 Foto bukti ada di HP ${record.photoOwnerName ?: "anggota lain"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (duplicate) {
                Text("⚠ Dicatat dua kali untuk periode ini", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        if (record.photoPath != null) {
            IconButton(onClick = { showPhoto = true }) { Icon(Icons.Default.Image, contentDescription = "Lihat foto bukti") }
        }
        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus riwayat") }
    }
    HorizontalDivider()
    if (showPhoto && record.photoPath != null) PhotoDialog(record.photoPath) { showPhoto = false }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus riwayat?",
            text = "Riwayat ${formatDate(record.doneAt)} akan dihapus. Untuk tagihan, periode ini akan kembali belum lunas.",
            confirm = "Hapus",
            onConfirm = { confirmDelete = false; onDelete(record) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
fun PhotoDialog(path: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(path) {
        val file = context.famosContainer.photos.file(path)
        runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        title = { Text("Foto bukti") },
        text = {
            if (bitmap != null) {
                Image(bitmap, contentDescription = "Foto bukti", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp))
            } else {
                Text("Foto tidak ditemukan.")
            }
        },
    )
}

package id.famos.app.feature.account

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import id.famos.app.core.di.AppContainer
import id.famos.app.core.sync.InviteCode
import id.famos.app.core.sync.InviteInfo
import id.famos.app.core.ui.EmptyState
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatDate
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

fun qrBitmap(content: String, size: Int = 640): Bitmap {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

class InviteViewModel(private val c: AppContainer) : ViewModel() {
    var invite by mutableStateOf<InviteInfo?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            try {
                val user = c.auth.user.value ?: throw IllegalStateException("Masuk dulu")
                val hid = c.sync.householdId() ?: throw IllegalStateException("Belum ada household")
                val household = c.householdRemote!!.observeHousehold(hid).filterNotNull().first()
                invite = c.household!!.createInvite(user, household)
            } catch (e: Exception) {
                error = e.message ?: "Gagal membuat undangan"
            }
        }
    }

    fun cancel(onDone: () -> Unit) = viewModelScope.launch {
        invite?.let { runCatching { c.household?.cancelInvite(it.code) } }
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteScreen(onBack: () -> Unit) {
    val vm = famosViewModel { InviteViewModel(it) }
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Undang pasangan") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        val invite = vm.invite
        when {
            vm.error != null -> EmptyState(vm.error!!, Modifier.padding(padding))
            invite == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Text("Minta pasangan membuka FamOS → Atur → Gabung, lalu pindai QR ini.", textAlign = TextAlign.Center)
                val bitmap = remember(invite.code) { qrBitmap(InviteCode.qrPayload(invite.code)).asImageBitmap() }
                Box(Modifier.clip(RoundedCornerShape(Radius.m)).background(androidx.compose.ui.graphics.Color.White).padding(Spacing.m)) {
                    Image(bitmap, contentDescription = "QR undangan", modifier = Modifier.size(240.dp))
                }
                Text("atau ketik kode", style = MaterialTheme.typography.bodySmall, color = FamosTheme.colors.onSurfaceVariant)
                Text(invite.code, fontFamily = FontFamily.Monospace, fontSize = 32.sp, letterSpacing = 6.sp)
                Text(
                    "Berlaku sampai ${formatDate(invite.expiresAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate())} · sekali pakai",
                    style = MaterialTheme.typography.bodySmall,
                    color = FamosTheme.colors.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    PrimaryButton("Bagikan kode", {
                        val text = "Gabung household \"${invite.householdName}\" di FamOS: buka Atur → Gabung, ketik kode ${invite.code}"
                        context.startActivity(
                            Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Bagikan kode"),
                        )
                    })
                    GhostButton("Batalkan undangan", { vm.cancel(onBack) })
                }
            }
        }
    }
}

package id.famos.app.feature.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.famos.app.famosContainer

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var notifGranted by remember { mutableStateOf(context.famosContainer.notifier.canPost()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Selamat datang di FamOS", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Catat servis kendaraan dan alat rumah, serta tagihan rutin. " +
                    "FamOS mengingatkan H-7, H-3, H-1, dan pada hari jatuh tempo pukul 08:00. " +
                    "Semua data tersimpan di HP ini, tanpa internet.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text("1. Izinkan notifikasi", style = MaterialTheme.typography.titleMedium)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                Button(onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Izinkan notifikasi") }
            } else {
                Text("Notifikasi sudah aktif.", color = MaterialTheme.colorScheme.primary)
            }
            Text("2. Matikan optimasi baterai", style = MaterialTheme.typography.titleMedium)
            Text(
                "Di beberapa HP (Xiaomi, Oppo, Vivo, Realme), sistem mematikan aplikasi di latar belakang. " +
                    "Pilih FamOS lalu set ke \"Tidak dibatasi\" dan aktifkan \"Mulai otomatis\" jika ada.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                Text("Buka pengaturan baterai")
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Mulai") }
        }
    }
}

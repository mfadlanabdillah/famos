package id.famos.app.feature.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.di.AppContainer
import id.famos.app.core.ui.components.GhostButton
import id.famos.app.core.ui.components.FileFilterChip
import id.famos.app.core.ui.components.PrimaryButton
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class SignInViewModel(private val c: AppContainer) : ViewModel() {
    val user = c.auth.user
    var busy by mutableStateOf(false)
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

    fun google(activity: Activity) = run { c.auth.signInWithGoogle(activity) }
    fun signIn(email: String, password: String) = run { c.auth.signInWithEmail(email, password) }
    fun register(name: String, email: String, password: String) = run {
        c.auth.register(name, email, password)
        _messages.tryEmit("Akun dibuat. Cek email untuk verifikasi.")
    }
    fun reset(email: String) = run {
        if (email.isBlank()) throw IllegalArgumentException("Isi email dulu")
        c.auth.sendPasswordReset(email)
        _messages.tryEmit("Link reset password dikirim ke $email")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(onDone: () -> Unit) {
    val vm = famosViewModel { SignInViewModel(it) }
    val user by vm.user.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(user) { if (user != null && !register) onDone() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Masuk") },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                "Masuk untuk berbagi tagihan, servis, dan stok dengan pasangan. Data tetap tersimpan di HP dan disinkron saat online.",
                style = MaterialTheme.typography.bodyMedium,
                color = FamosTheme.colors.onSurfaceVariant,
            )
            PrimaryButton("Lanjut dengan Google", { context.findActivity()?.let(vm::google) }, Modifier.fillMaxWidth(), enabled = !vm.busy)
            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                FileFilterChip(!register, { register = false }) { Text("Masuk dengan email") }
                FileFilterChip(register, { register = true }) { Text("Daftar") }
            }
            if (register) {
                OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(
                email, { email = it }, label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                password, { password = it }, label = { Text("Password (min. 6 karakter)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
            )
            if (register) {
                PrimaryButton("Daftar", { vm.register(name, email, password) }, Modifier.fillMaxWidth(), enabled = !vm.busy)
                if (user != null) GhostButton("Selesai", onDone)
            } else {
                PrimaryButton("Masuk", { vm.signIn(email, password) }, Modifier.fillMaxWidth(), enabled = !vm.busy)
                TextButton(onClick = { vm.reset(email) }) { Text("Lupa password?") }
            }
        }
    }
}

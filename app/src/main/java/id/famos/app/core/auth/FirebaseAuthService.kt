package id.famos.app.core.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class FirebaseAuthService(private val context: Context, private val auth: FirebaseAuth) : AuthService {
    override val available = true
    private val _user = MutableStateFlow(auth.currentUser?.toAuthUser())
    override val user: StateFlow<AuthUser?> = _user.asStateFlow()

    init {
        auth.addAuthStateListener { _user.value = it.currentUser?.toAuthUser() }
    }

    override suspend fun signInWithGoogle(activity: Activity) = mapped {
        val clientId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (clientId == 0) throw AuthException("Login Google belum dikonfigurasi di Firebase")
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(context.getString(clientId))
            .setFilterByAuthorizedAccounts(false)
            .build()
        val result = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option)))
        val credential = result.credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AuthException("Akun Google tidak dikenali")
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        refresh()
    }

    override suspend fun signInWithEmail(email: String, password: String) = mapped {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        refresh()
    }

    override suspend fun register(name: String, email: String, password: String) = mapped {
        if (name.isBlank()) throw AuthException("Nama wajib diisi")
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: throw AuthException("Pendaftaran gagal")
        user.updateProfile(userProfileChangeRequest { displayName = name.trim() }).await()
        user.sendEmailVerification().await()
        refresh()
    }

    override suspend fun sendPasswordReset(email: String) = mapped {
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    override suspend fun resendVerification() = mapped {
        auth.currentUser?.sendEmailVerification()?.await()
        Unit
    }

    override suspend fun reload() = mapped {
        auth.currentUser?.reload()?.await()
        refresh()
    }

    override fun signOut() {
        auth.signOut()
        _user.value = null
    }

    private fun refresh() {
        _user.value = auth.currentUser?.toAuthUser()
    }

    private suspend fun <T> mapped(block: suspend () -> T): T = try {
        block()
    } catch (e: AuthException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        throw AuthException("Login dibatalkan")
    } catch (e: NoCredentialException) {
        throw AuthException("Tidak ada akun Google di HP ini")
    } catch (e: GetCredentialException) {
        throw AuthException("Login Google gagal: ${e.message}")
    } catch (e: FirebaseAuthWeakPasswordException) {
        throw AuthException("Password minimal 6 karakter")
    } catch (e: FirebaseAuthUserCollisionException) {
        throw AuthException("Email sudah terdaftar. Silakan masuk.")
    } catch (e: FirebaseAuthInvalidUserException) {
        throw AuthException("Akun tidak ditemukan")
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        throw AuthException("Email atau password salah")
    } catch (e: FirebaseNetworkException) {
        throw AuthException("Tidak ada koneksi internet")
    } catch (e: Exception) {
        throw AuthException(e.message ?: "Terjadi kesalahan")
    }

    private fun FirebaseUser.toAuthUser() = AuthUser(
        uid = uid,
        displayName = displayName?.takeIf { it.isNotBlank() } ?: email?.substringBefore('@') ?: "Anggota",
        email = email,
        verified = isEmailVerified || providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID },
    )
}

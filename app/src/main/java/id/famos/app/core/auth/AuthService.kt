package id.famos.app.core.auth

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AuthException(message: String) : Exception(message)

interface AuthService {
    /** False when Firebase is not configured (no google-services.json). */
    val available: Boolean
    val user: StateFlow<AuthUser?>

    suspend fun signInWithGoogle(activity: Activity)
    suspend fun signInWithEmail(email: String, password: String)
    suspend fun register(name: String, email: String, password: String)
    suspend fun sendPasswordReset(email: String)
    suspend fun resendVerification()

    /** Refreshes the verification state after the user clicked the email link. */
    suspend fun reload()
    fun signOut()
}

object UnavailableAuthService : AuthService {
    override val available = false
    override val user: StateFlow<AuthUser?> = MutableStateFlow(null)
    private fun fail(): Nothing = throw AuthException("Sinkronisasi belum dikonfigurasi")
    override suspend fun signInWithGoogle(activity: Activity) = fail()
    override suspend fun signInWithEmail(email: String, password: String) = fail()
    override suspend fun register(name: String, email: String, password: String) = fail()
    override suspend fun sendPasswordReset(email: String) = fail()
    override suspend fun resendVerification() = fail()
    override suspend fun reload() = Unit
    override fun signOut() = Unit
}

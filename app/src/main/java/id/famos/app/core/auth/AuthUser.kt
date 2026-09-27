package id.famos.app.core.auth

data class AuthUser(
    val uid: String,
    val displayName: String,
    val email: String?,
    /** Email verified, or signed in with Google. */
    val verified: Boolean,
)

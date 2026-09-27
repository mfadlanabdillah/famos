package id.famos.app.core.domain

/** Each function returns an Indonesian error message, or null when the value is valid. */
object Validation {
    fun name(value: String): String? = if (value.isBlank()) "Nama wajib diisi" else null

    fun amount(value: Long?): String? = if (value == null || value <= 0) "Nominal harus lebih dari 0" else null

    fun intervalMonths(value: Int?): String? = if (value == null || value < 1) "Interval minimal 1 bulan" else null

    fun optionalIntervalKm(value: Int?): String? = if (value != null && value <= 0) "Interval km harus lebih dari 0" else null

    fun km(value: Int, current: Int?): String? = when {
        value < 0 -> "Km tidak valid"
        current != null && value < current -> "Km tidak boleh turun"
        else -> null
    }
}

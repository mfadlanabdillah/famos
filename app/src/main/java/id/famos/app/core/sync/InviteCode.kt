package id.famos.app.core.sync

import kotlin.random.Random

object InviteCode {
    /** No 0/O/1/I/L to avoid misreading. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6
    private const val QR_PREFIX = "famos:join:"

    fun generate(random: Random = Random.Default): String = (1..LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    fun qrPayload(code: String) = QR_PREFIX + code

    /** Accepts a typed code (any case, spaces or dashes) or a scanned QR payload. Returns null if invalid. */
    fun parse(input: String): String? {
        val raw = input.trim().removePrefix(QR_PREFIX).uppercase().filter { it.isLetterOrDigit() }
        return raw.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }
}

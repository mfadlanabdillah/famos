package id.famos.app.core.domain

enum class Direction { IN, OUT }

data class ImportCandidate(val amount: Long, val direction: Direction, val counterparty: String?)

sealed interface ParseResult {
    data class Ok(val candidate: ImportCandidate) : ParseResult
    /** Not a transaction (one-time password, promotion): dropped without being stored. */
    data class Ignored(val reason: String) : ParseResult
    /** Looks like a transaction but cannot be read: kept as a sample so the rules can be fixed. */
    data class Unreadable(val reason: String) : ParseResult
}

/** Rule-based reader for payment notifications. Pure: no Android types, nothing leaves the device. */
object NotificationParser {
    const val PARTY_MAX = 40

    private val amountRegex = Regex("""Rp\s?(\d{1,3}(?:\.\d{3})+|\d+)(?:,\d{1,2})?""", RegexOption.IGNORE_CASE)
    private val ignoreWords = listOf("otp", "kode verifikasi", "jangan berikan", "jangan bagikan", "promo", "voucher", "diskon", "cashback hingga")
    private val inWords = listOf(
        "diterima", "menerima", "uang masuk", "transfer masuk", "masuk", "top up berhasil", "topup berhasil",
        "transfer dari", "refund", "pengembalian",
    )
    private val outWords = listOf(
        "pembayaran", "dibayar", "transfer ke", "transfer keluar", "keluar", "belanja", "pembelian", "tarik tunai",
        "berhasil dikirim", "kirim uang", "debit",
    )
    private val partyRegex = Regex(
        """\b(?:ke|dari|di|kepada|oleh)\s+(.+?)(?=[.,;]|\s+(?:sebesar|senilai|dengan|pada|tanggal|berhasil|Rp)\b|$)""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(packageName: String, title: String, text: String): ParseResult {
        val full = listOf(title, text).filter { it.isNotBlank() }.joinToString(". ")
        val lower = full.lowercase()
        if (ignoreWords.any { lower.contains(it) }) return ParseResult.Ignored("otp-or-promo")
        val amount = firstAmount(full) ?: return ParseResult.Unreadable("no-amount")
        val isIn = (inWords + PackageRules.extraIn[packageName].orEmpty()).any { lower.contains(it) }
        val isOut = (outWords + PackageRules.extraOut[packageName].orEmpty()).any { lower.contains(it) }
        val direction = when {
            isIn && isOut -> return ParseResult.Unreadable("ambiguous")
            isIn -> Direction.IN
            isOut -> Direction.OUT
            else -> return ParseResult.Unreadable("no-direction")
        }
        return ParseResult.Ok(ImportCandidate(amount, direction, party(full)))
    }

    /** The first amount that is not a balance ("Saldo Rp …"). */
    private fun firstAmount(text: String): Long? {
        for (m in amountRegex.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - 14), m.range.first).lowercase()
            if (before.contains("saldo")) continue
            return m.groupValues[1].replace(".", "").toLongOrNull()?.takeIf { it > 0 }
        }
        return null
    }

    private fun party(text: String): String? =
        partyRegex.find(text)?.groupValues?.get(1)?.trim()
            ?.takeUnless { it.startsWith("Rp", ignoreCase = true) || it.all(Char::isDigit) }
            ?.take(PARTY_MAX)?.trim()?.ifBlank { null }
}

/** Extra direction keywords per package; starts empty and grows from real samples. */
object PackageRules {
    val extraIn: Map<String, List<String>> = emptyMap()
    val extraOut: Map<String, List<String>> = emptyMap()
}

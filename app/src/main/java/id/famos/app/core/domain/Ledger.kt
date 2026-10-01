package id.famos.app.core.domain

import kotlin.math.roundToInt

enum class TxType { EXPENSE, INCOME, TRANSFER, ADJUSTMENT }

enum class CategoryKind { EXPENSE, INCOME, ADJUSTMENT }

enum class TxSource { MANUAL, BILL, SERVICE, STOCK, IMPORT }

enum class WalletType { BANK, EWALLET, CASH, OTHER }

/** One journal line before it is saved: signed amount in rupiah (negative = money out). */
data class LineDraft(val walletId: String, val categoryId: String?, val amount: Long, val memo: String? = null)

/** Invariants every saved transaction must satisfy. Returns an Indonesian error, or null when valid. */
object LedgerRules {
    fun validate(type: TxType, lines: List<LineDraft>, categoryKinds: Map<String, CategoryKind>): String? {
        if (lines.isEmpty()) return "Transaksi kosong"
        if (lines.any { it.amount == 0L }) return "Nominal tidak boleh 0"
        return when (type) {
            TxType.EXPENSE -> categorized(lines, categoryKinds, CategoryKind.EXPENSE)
                ?: if (lines.any { it.amount > 0 }) "Pengeluaran harus bernilai negatif" else null
            TxType.INCOME -> categorized(lines, categoryKinds, CategoryKind.INCOME)
                ?: if (lines.any { it.amount < 0 }) "Pemasukan harus bernilai positif" else null
            TxType.ADJUSTMENT -> if (lines.size != 1) "Penyesuaian hanya satu baris" else categorized(lines, categoryKinds, CategoryKind.ADJUSTMENT)
            TxType.TRANSFER -> when {
                lines.size != 2 -> "Transfer harus punya dompet asal dan tujuan"
                lines.any { it.categoryId != null } -> "Transfer tidak memakai kategori"
                lines[0].walletId == lines[1].walletId -> "Dompet asal dan tujuan harus berbeda"
                lines.sumOf { it.amount } != 0L -> "Transfer harus seimbang"
                else -> null
            }
        }
    }

    private fun categorized(lines: List<LineDraft>, kinds: Map<String, CategoryKind>, expected: CategoryKind): String? {
        lines.forEach { line ->
            val id = line.categoryId ?: return "Pilih kategori"
            val kind = kinds[id] ?: return "Kategori tidak ditemukan"
            if (kind != expected) return "Kategori tidak cocok dengan jenis transaksi"
        }
        return null
    }
}

/** In-sheet number pad: digits, "000" and delete; no leading zeros, at most [MAX_DIGITS]. */
object Keypad {
    const val THOUSAND = "000"
    const val DELETE = "DEL"
    const val MAX_DIGITS = 13

    fun press(current: String, key: String): String = when (key) {
        DELETE -> current.dropLast(1)
        else -> {
            val next = (current + key).trimStart('0')
            if (next.length > MAX_DIGITS) current else next
        }
    }

    fun value(text: String): Long = text.toLongOrNull() ?: 0L
}

data class MonthSummary(val income: Long, val expense: Long) {
    val remainder: Long get() = income - expense

    /** Share of income already spent, or null without income. */
    val spentPercent: Int? get() = if (income <= 0) null else (expense * 100.0 / income).roundToInt()
}

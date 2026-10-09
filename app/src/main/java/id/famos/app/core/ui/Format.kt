package id.famos.app.core.ui

import java.time.LocalDate

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

fun formatRupiah(amount: Long): String {
    val digits = kotlin.math.abs(amount).toString().reversed().chunked(3).joinToString(".").reversed()
    return (if (amount < 0) "-Rp" else "Rp") + digits
}

/** "+Rp1.000" / "−Rp1.000" / "Rp0": the sign replaces words like "Sisa" or "Minus". */
fun formatSigned(amount: Long): String = when {
    amount > 0 -> "+" + formatRupiah(amount)
    amount < 0 -> "−" + formatRupiah(-amount)
    else -> formatRupiah(0)
}

fun formatDate(date: LocalDate): String = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]} ${date.year}"

fun relativeDays(days: Long): String = when {
    days == 0L -> "Hari ini"
    days == 1L -> "Besok"
    days > 1 -> "$days hari lagi"
    else -> "Telat ${-days} hari"
}

/** Keeps digits only: "Rp350.000" -> 350000. Returns null when there are no digits. */
fun parseAmount(text: String): Long? = text.filter(Char::isDigit).takeIf { it.isNotEmpty() }?.toLongOrNull()

fun formatThousands(value: Long): String = formatRupiah(value).removePrefix("Rp")

fun stockDueText(days: Long): String = when {
    days == 0L -> "Habis hari ini"
    days > 0 -> "±$days hari lagi"
    else -> "Telat ${-days} hari"
}

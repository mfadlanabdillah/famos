package id.famos.app.core.ui

/** "Selamat pagi, Fadlan" by hour of day; without a name just the greeting. */
fun greeting(hour: Int, name: String?): String {
    val part = when (hour) {
        in 4..10 -> "pagi"
        in 11..14 -> "siang"
        in 15..17 -> "sore"
        else -> "malam"
    }
    val who = name?.trim()?.takeIf { it.isNotEmpty() }
    return "Selamat $part" + (who?.let { ", $it" } ?: "")
}

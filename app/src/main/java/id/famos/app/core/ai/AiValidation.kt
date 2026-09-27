package id.famos.app.core.ai

import java.net.URI

object AiValidation {
    fun normalizeBaseUrl(url: String): String = url.trim().trimEnd('/')

    fun baseUrlError(url: String): String? {
        val u = normalizeBaseUrl(url)
        if (u.isEmpty()) return "URL wajib diisi"
        if (!url.trim().startsWith("https://")) return "URL harus diawali https://"
        val host = runCatching { URI(u).host }.getOrNull()
        return if (host.isNullOrBlank()) "URL tidak valid" else null
    }

    fun maskKey(key: String): String = if (key.length <= 8) "••••" else key.take(5) + "••••" + key.takeLast(2)
}

package id.famos.app.core.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

sealed interface SseEvent {
    data class Content(val text: String) : SseEvent
    data class Error(val message: String) : SseEvent
    data object Done : SseEvent
}

private val SseJson = Json { ignoreUnknownKeys = true }

/**
 * Parses one line of an OpenAI-compatible chat completion stream. Returns null for lines that
 * carry no answer text (comments, reasoning, empty deltas, malformed data).
 */
fun parseSseLine(line: String): SseEvent? {
    if (!line.startsWith("data:")) return null
    val payload = line.removePrefix("data:").trim()
    if (payload == "[DONE]") return SseEvent.Done
    val obj = runCatching { SseJson.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
    (obj["error"] as? JsonObject)?.let { err ->
        return SseEvent.Error((err["message"] as? JsonPrimitive)?.contentOrNull ?: "Terjadi kesalahan pada server AI")
    }
    val choice = runCatching { obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject }.getOrNull() ?: return null
    val delta = (choice["delta"] as? JsonObject) ?: (choice["message"] as? JsonObject) ?: return null
    val content = (delta["content"] as? JsonPrimitive)?.contentOrNull
    return if (content.isNullOrEmpty()) null else SseEvent.Content(content)
}

package id.famos.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Clock
import java.time.Instant

@Serializable
data class Insight(val text: String, val createdAt: String, val model: String)

@Serializable
data class ChatMessage(val role: Role, val text: String, val at: String) {
    enum class Role { USER, ASSISTANT }
}

class ConsentRequiredException : Exception("Persetujuan pengiriman data dibutuhkan")

/**
 * Orchestrates AI requests: checks key and consent, builds the data snapshot, streams the answer,
 * and stores the latest insight and the chat history in [dir].
 */
class AiRepository(
    private val config: suspend () -> AiConfig,
    private val secret: SecretStore,
    private val client: AiClient,
    private val snapshot: suspend () -> String,
    private val dir: File,
    private val clock: Clock,
) {
    private val insightFile get() = File(dir, "insight.json")
    private val chatFile get() = File(dir, "chat.json")

    private val _insight = MutableStateFlow(read(insightFile) { Json.decodeFromString(Insight.serializer(), it) })
    val insight: StateFlow<Insight?> = _insight.asStateFlow()

    private val _chat = MutableStateFlow(read(chatFile) { Json.decodeFromString(ListSerializer(ChatMessage.serializer()), it) } ?: emptyList())
    val chat: StateFlow<List<ChatMessage>> = _chat.asStateFlow()

    suspend fun hasKey(): Boolean = !secret.get().isNullOrBlank()

    /** Streams the accumulated insight text and saves it when complete. */
    fun generateInsight(): Flow<String> = flow {
        val (key, cfg) = ready()
        val messages = listOf(
            AiMessage("system", AiPrompts.SYSTEM),
            AiMessage("user", AiPrompts.dataMessage(snapshot()) + "\n\n" + AiPrompts.INSIGHT_REQUEST),
        )
        val text = StringBuilder()
        client.chatStream(cfg.baseUrl, key, cfg.model, messages).collect {
            text.append(it)
            emit(text.toString())
        }
        if (text.isBlank()) throw AiException(EMPTY_ANSWER)
        val saved = Insight(text.toString().trim(), Instant.now(clock).toString(), cfg.model)
        _insight.value = saved
        write(insightFile, Json.encodeToString(Insight.serializer(), saved))
    }

    /** Streams the accumulated answer to a one-off request; nothing is stored here. */
    fun stream(system: String, user: String): Flow<String> = flow {
        val (key, cfg) = ready()
        val text = StringBuilder()
        client.chatStream(cfg.baseUrl, key, cfg.model, listOf(AiMessage("system", system), AiMessage("user", user))).collect {
            text.append(it)
            emit(text.toString())
        }
        if (text.isBlank()) throw AiException(EMPTY_ANSWER)
    }

    suspend fun currentModel(): String = config().model

    /** Streams the accumulated answer; the question and answer (or the partial answer) are kept in history. */
    fun ask(question: String): Flow<String> = flow {
        val (key, cfg) = ready()
        val history = _chat.value.takeLast(HISTORY_SENT)
        appendChat(ChatMessage(ChatMessage.Role.USER, question.trim(), Instant.now(clock).toString()))
        val messages = buildList {
            add(AiMessage("system", AiPrompts.SYSTEM))
            add(AiMessage("user", AiPrompts.dataMessage(snapshot())))
            add(AiMessage("assistant", "Data diterima. Silakan bertanya."))
            history.forEach { add(AiMessage(if (it.role == ChatMessage.Role.USER) "user" else "assistant", it.text)) }
            add(AiMessage("user", question.trim()))
        }
        val text = StringBuilder()
        var completed = false
        try {
            client.chatStream(cfg.baseUrl, key, cfg.model, messages).collect {
                text.append(it)
                emit(text.toString())
            }
            if (text.isBlank()) throw AiException(EMPTY_ANSWER)
            completed = true
        } finally {
            val answer = if (completed) text.toString().trim() else text.toString().trim().takeIf { it.isNotEmpty() }?.plus(" …(terputus)")
            if (answer != null) appendChat(ChatMessage(ChatMessage.Role.ASSISTANT, answer, Instant.now(clock).toString()))
        }
    }

    suspend fun clearChat() {
        _chat.value = emptyList()
        withContext(Dispatchers.IO) { chatFile.delete() }
    }

    private suspend fun ready(): Pair<String, AiConfig> {
        val key = secret.get()
        if (key.isNullOrBlank()) throw AiException(NO_KEY)
        val current = config()
        if (!current.consent) throw ConsentRequiredException()
        return key to current
    }

    private suspend fun appendChat(message: ChatMessage) {
        val updated = (_chat.value + message).takeLast(MAX_CHAT)
        _chat.value = updated
        write(chatFile, Json.encodeToString(ListSerializer(ChatMessage.serializer()), updated))
    }

    private suspend fun write(file: File, text: String) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        file.writeText(text)
    }

    private fun <T> read(file: File, parse: (String) -> T): T? =
        file.takeIf { it.exists() }?.let { f -> runCatching { parse(f.readText()) }.getOrNull() }

    companion object {
        const val MAX_CHAT = 50
        const val HISTORY_SENT = 20
        const val NO_KEY = "Isi API key di Atur → AI"
        const val EMPTY_ANSWER = "AI tidak mengembalikan jawaban. Coba lagi atau ganti model."
    }
}


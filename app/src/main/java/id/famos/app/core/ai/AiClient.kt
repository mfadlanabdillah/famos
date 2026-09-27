package id.famos.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

@Serializable
data class AiMessage(val role: String, val content: String)

class AiException(message: String) : Exception(message)

@Serializable
private data class ChatRequest(
    val model: String,
    val messages: List<AiMessage>,
    val stream: Boolean,
    val max_tokens: Int,
    val temperature: Double,
)

/** Minimal OpenAI-compatible client: model list and streaming chat completions. */
class AiClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun listModels(baseUrl: String, key: String): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$baseUrl/models").header("Authorization", "Bearer $key").get().build()
        execute(request).use { response ->
            val body = response.body.string()
            val data = runCatching { Json.parseToJsonElement(body).jsonObject["data"]!!.jsonArray }
                .getOrElse { throw AiException("Jawaban daftar model tidak dikenali") }
            data.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val mode = (obj["mode"] as? JsonPrimitive)?.contentOrNull
                id.takeIf { (mode == null || mode == "chat") && !it.contains("embedding") }
            }.sorted()
        }
    }

    fun chatStream(baseUrl: String, key: String, model: String, messages: List<AiMessage>): Flow<String> = flow {
        val payload = RequestJson.encodeToString(ChatRequest.serializer(), ChatRequest(model, messages, true, MAX_TOKENS, TEMPERATURE))
        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val call = http.newCall(request)
        try {
            val response = try {
                call.execute()
            } catch (e: IOException) {
                throw networkError(e)
            }
            response.use { resp ->
                if (!resp.isSuccessful) throw httpError(resp.code)
                val isStream = resp.header("Content-Type")?.contains("event-stream") == true
                val source = resp.body.source()
                if (!isStream) {
                    val text = source.readUtf8()
                    parseSseLine("data: $text")?.let { if (it is SseEvent.Content) emit(it.text) }
                    return@use
                }
                while (true) {
                    val line = try {
                        source.readUtf8Line()
                    } catch (e: IOException) {
                        throw networkError(e)
                    } ?: break
                    when (val event = parseSseLine(line)) {
                        is SseEvent.Content -> emit(event.text)
                        is SseEvent.Error -> throw AiException("Server AI: ${event.message}")
                        SseEvent.Done -> break
                        null -> Unit
                    }
                }
            }
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun execute(request: Request): Response {
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw networkError(e)
        }
        if (!response.isSuccessful) {
            response.close()
            throw httpError(response.code)
        }
        return response
    }

    companion object {
        const val MAX_TOKENS = 4000
        const val TEMPERATURE = 0.3
        private val RequestJson = Json { encodeDefaults = true }

        fun httpError(code: Int) = AiException(
            when (code) {
                401, 403 -> "API key salah atau tidak berlaku"
                404 -> "Model atau endpoint tidak ditemukan"
                429 -> "Terlalu banyak permintaan, coba lagi nanti"
                in 500..599 -> "Server AI sedang bermasalah"
                else -> "Permintaan AI gagal (kode $code)"
            },
        )

        fun networkError(e: IOException) = AiException(
            when (e) {
                is UnknownHostException, is ConnectException -> "Tidak ada koneksi internet"
                is SocketTimeoutException -> "Waktu habis menunggu jawaban AI"
                is InterruptedIOException -> "Permintaan dibatalkan"
                else -> "Koneksi ke server AI gagal"
            },
        )
    }
}

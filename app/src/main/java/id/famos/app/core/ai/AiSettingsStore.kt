package id.famos.app.core.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AiConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val consent: Boolean = false,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://ai.sumopod.com/v1"
        const val DEFAULT_MODEL = "glm-5.3-flash"
    }
}

class AiSettingsStore(private val store: DataStore<Preferences>) {
    private val baseUrl = stringPreferencesKey("ai_base_url")
    private val model = stringPreferencesKey("ai_model")
    private val consent = booleanPreferencesKey("ai_consent")

    val config: Flow<AiConfig> = store.data.map {
        AiConfig(it[baseUrl] ?: AiConfig.DEFAULT_BASE_URL, it[model] ?: AiConfig.DEFAULT_MODEL, it[consent] ?: false)
    }

    suspend fun current(): AiConfig = config.first()

    suspend fun setBaseUrl(url: String) {
        require(AiValidation.baseUrlError(url) == null) { AiValidation.baseUrlError(url)!! }
        store.edit { it[baseUrl] = AiValidation.normalizeBaseUrl(url) }
    }

    suspend fun setModel(value: String) {
        require(value.isNotBlank()) { "Model wajib diisi" }
        store.edit { it[model] = value.trim() }
    }

    suspend fun setConsent(value: Boolean) = store.edit { it[consent] = value }
}

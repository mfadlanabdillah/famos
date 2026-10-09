package id.famos.app.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Per payment app: whether its notifications are read, and the wallet its transactions belong to. */
data class ImportAppSetting(val enabled: Boolean, val walletId: String?)

/** Device-local import settings, keyed by Android package name. */
class ImportSettingsStore(private val store: DataStore<Preferences>) {
    private val key = stringPreferencesKey("apps")

    val apps: Flow<Map<String, ImportAppSetting>> = store.data.map { decode(it[key]) }

    suspend fun current(): Map<String, ImportAppSetting> = apps.first()

    suspend fun enabledPackages(): Set<String> = current().filterValues { it.enabled }.keys

    suspend fun set(packageName: String, enabled: Boolean, walletId: String?) {
        store.edit { prefs ->
            val all = decode(prefs[key]).toMutableMap()
            all[packageName] = ImportAppSetting(enabled, walletId)
            prefs[key] = encode(all)
        }
    }

    // One line per app: package|enabled|walletId (package names and wallet ids never contain '|' or newlines).
    private fun encode(all: Map<String, ImportAppSetting>) =
        all.entries.joinToString("\n") { (pkg, s) -> "$pkg|${s.enabled}|${s.walletId.orEmpty()}" }

    private fun decode(raw: String?): Map<String, ImportAppSetting> =
        raw.orEmpty().lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 3 || parts[0].isBlank()) null
            else parts[0] to ImportAppSetting(parts[1].toBoolean(), parts[2].ifBlank { null })
        }.toMap()
}

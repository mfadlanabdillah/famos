package id.famos.app.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val notifyTime: LocalTime = DEFAULT_NOTIFY_TIME,
    val lastRunDate: LocalDate? = null,
    val lastRunAt: Instant? = null,
    val nextRunAt: Instant? = null,
    val autoBackupTreeUri: String? = null,
    val lastAutoBackupAt: Instant? = null,
    val lastAutoBackupError: String? = null,
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
) {
    companion object {
        val DEFAULT_NOTIFY_TIME: LocalTime = LocalTime.of(8, 0)
    }
}

class SettingsStore(private val store: DataStore<Preferences>) {
    private object K {
        val notifyMinutes = intPreferencesKey("notify_minutes")
        val lastRunDate = stringPreferencesKey("last_run_date")
        val lastRunAt = longPreferencesKey("last_run_at")
        val nextRunAt = longPreferencesKey("next_run_at")
        val backupUri = stringPreferencesKey("auto_backup_uri")
        val lastBackupAt = longPreferencesKey("last_auto_backup_at")
        val lastBackupError = stringPreferencesKey("last_auto_backup_error")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val themeMode = stringPreferencesKey("theme_mode")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            notifyTime = p[K.notifyMinutes]?.let { LocalTime.of(it / 60, it % 60) } ?: Settings.DEFAULT_NOTIFY_TIME,
            lastRunDate = p[K.lastRunDate]?.let(LocalDate::parse),
            lastRunAt = p[K.lastRunAt]?.let(Instant::ofEpochMilli),
            nextRunAt = p[K.nextRunAt]?.let(Instant::ofEpochMilli),
            autoBackupTreeUri = p[K.backupUri],
            lastAutoBackupAt = p[K.lastBackupAt]?.let(Instant::ofEpochMilli),
            lastAutoBackupError = p[K.lastBackupError],
            onboardingDone = p[K.onboardingDone] ?: false,
            themeMode = p[K.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setNotifyTime(time: LocalTime) = store.edit { it[K.notifyMinutes] = time.hour * 60 + time.minute }

    suspend fun markRun(date: LocalDate, at: Instant) = store.edit {
        it[K.lastRunDate] = date.toString()
        it[K.lastRunAt] = at.toEpochMilli()
    }

    suspend fun setNextRun(at: Instant) = store.edit { it[K.nextRunAt] = at.toEpochMilli() }

    suspend fun setAutoBackupUri(uri: String?) = store.edit {
        if (uri == null) it.remove(K.backupUri) else it[K.backupUri] = uri
        it.remove(K.lastBackupError)
    }

    suspend fun recordAutoBackup(at: Instant?, error: String?) = store.edit {
        if (at != null) it[K.lastBackupAt] = at.toEpochMilli()
        if (error == null) it.remove(K.lastBackupError) else it[K.lastBackupError] = error
    }

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[K.themeMode] = mode.name }

    suspend fun setOnboardingDone() = store.edit { it[K.onboardingDone] = true }
}

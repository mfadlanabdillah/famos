package id.famos.app.core.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant

data class SyncConfig(
    val householdId: String? = null,
    val householdName: String? = null,
    val uid: String? = null,
    val displayName: String? = null,
    val lastSyncAt: Instant? = null,
) {
    val identity: SyncIdentity? get() = if (householdId != null && uid != null) SyncIdentity(uid, displayName ?: "Anggota") else null
}

class SyncConfigStore(private val store: DataStore<Preferences>) {
    private val hid = stringPreferencesKey("sync_household_id")
    private val hname = stringPreferencesKey("sync_household_name")
    private val uid = stringPreferencesKey("sync_uid")
    private val name = stringPreferencesKey("sync_display_name")
    private val last = longPreferencesKey("sync_last_at")

    val config: Flow<SyncConfig> = store.data.map {
        SyncConfig(it[hid], it[hname], it[uid], it[name], it[last]?.let(Instant::ofEpochMilli))
    }

    suspend fun current(): SyncConfig = config.first()

    suspend fun setHousehold(householdId: String, householdName: String, userId: String, displayName: String) = store.edit {
        it[hid] = householdId
        it[hname] = householdName
        it[uid] = userId
        it[name] = displayName
    }

    suspend fun clearHousehold() = store.edit {
        it.remove(hid)
        it.remove(hname)
        it.remove(last)
    }

    suspend fun setLastSync(at: Instant) = store.edit { it[last] = at.toEpochMilli() }
}

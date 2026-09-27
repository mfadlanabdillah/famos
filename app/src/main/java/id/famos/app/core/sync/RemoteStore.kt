package id.famos.app.core.sync

import kotlinx.coroutines.flow.Flow

data class RemoteDoc(val id: String, val data: Map<String, Any?>)

data class RemoteSnapshot(val docs: List<RemoteDoc>, val fromCache: Boolean, val hasPendingWrites: Boolean)

/** Household data store (Firestore in production, an in-memory fake in tests). */
interface RemoteStore {
    val available: Boolean

    /**
     * Fire-and-forget write; the store queues and retries while offline.
     * [fields] null writes the whole document, otherwise only those fields are merged.
     */
    fun write(householdId: String, collection: SyncCollection, id: String, data: Map<String, Any?>, fields: Set<String>?)

    fun listen(householdId: String, collection: SyncCollection): Flow<RemoteSnapshot>

    suspend fun fetchAll(householdId: String, collection: SyncCollection): List<RemoteDoc>
}

object UnavailableRemoteStore : RemoteStore {
    override val available = false
    override fun write(householdId: String, collection: SyncCollection, id: String, data: Map<String, Any?>, fields: Set<String>?) = Unit
    override fun listen(householdId: String, collection: SyncCollection): Flow<RemoteSnapshot> = kotlinx.coroutines.flow.emptyFlow()
    override suspend fun fetchAll(householdId: String, collection: SyncCollection): List<RemoteDoc> = emptyList()
}

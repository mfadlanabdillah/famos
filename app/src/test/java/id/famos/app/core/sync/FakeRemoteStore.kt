package id.famos.app.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.io.IOException

/** In-memory stand-in for the Firestore server shared by several fake clients. */
class FakeServer {
    val docs = mutableMapOf<String, MutableMap<String, Any?>>()

    /** Collections the security rules reject: writes are dropped (like the SDK), reads fail. */
    val denied = mutableSetOf<SyncCollection>()

    fun deny(c: SyncCollection) {
        denied += c
        version.value++
    }

    fun allowAll() {
        denied.clear()
        version.value++
    }
    val version = MutableStateFlow(0)

    fun key(hid: String, c: SyncCollection, id: String) = "$hid/${c.path}/$id"

    fun apply(w: FakeRemoteStore.Write) {
        if (w.collection in denied) return
        val k = key(w.householdId, w.collection, w.id)
        if (w.fields == null) {
            docs[k] = w.data.toMutableMap()
        } else {
            val doc = docs.getOrPut(k) { mutableMapOf() }
            w.fields.forEach { f -> doc[f] = w.data[f] }
        }
        version.value++
    }

    fun collection(hid: String, c: SyncCollection): List<RemoteDoc> {
        val prefix = "$hid/${c.path}/"
        return docs.filterKeys { it.startsWith(prefix) }.map { (k, v) -> RemoteDoc(k.removePrefix(prefix), v.toMap()) }
    }
}

/** A device's connection: writes are queued while offline, like the Firestore SDK. */
class FakeRemoteStore(private val server: FakeServer) : RemoteStore {
    data class Write(val householdId: String, val collection: SyncCollection, val id: String, val data: Map<String, Any?>, val fields: Set<String>?)

    override val available = true
    val log = mutableListOf<Write>()
    private val pending = mutableListOf<Write>()
    private val pendingCount = MutableStateFlow(0)
    var online = true
        set(value) {
            field = value
            if (value) flush()
        }

    override fun write(householdId: String, collection: SyncCollection, id: String, data: Map<String, Any?>, fields: Set<String>?) {
        val w = Write(householdId, collection, id, data, fields)
        log += w
        if (online) server.apply(w) else {
            pending += w
            pendingCount.value = pending.size
        }
    }

    private fun flush() {
        pending.forEach(server::apply)
        pending.clear()
        pendingCount.value = 0
    }

    override fun listen(householdId: String, collection: SyncCollection): Flow<RemoteSnapshot> =
        combine(server.version, pendingCount) { _, p ->
            if (online && collection in server.denied) throw IOException(DENIED)
            RemoteSnapshot(server.collection(householdId, collection), !online, p > 0)
        }

    override suspend fun fetchAll(householdId: String, collection: SyncCollection): List<RemoteDoc> {
        if (!online) throw IOException("offline")
        if (collection in server.denied) throw IOException(DENIED)
        return server.collection(householdId, collection)
    }

    companion object {
        const val DENIED = "PERMISSION_DENIED: Missing or insufficient permissions."
    }
}

package id.famos.app.core.sync

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Firestore adapter. Writes are not awaited: the SDK persists and retries them while offline. */
class FirestoreRemoteStore(private val fs: FirebaseFirestore) : RemoteStore {
    override val available = true

    private fun col(hid: String, c: SyncCollection): CollectionReference =
        fs.collection("households").document(hid).collection(c.path)

    override fun write(householdId: String, collection: SyncCollection, id: String, data: Map<String, Any?>, fields: Set<String>?) {
        val ref = col(householdId, collection).document(id)
        if (fields == null) ref.set(data) else ref.set(data, SetOptions.mergeFields(fields.toList()))
    }

    override fun listen(householdId: String, collection: SyncCollection): Flow<RemoteSnapshot> = callbackFlow {
        val registration = col(householdId, collection).addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snap != null) {
                trySend(
                    RemoteSnapshot(
                        docs = snap.documents.map { RemoteDoc(it.id, it.data.orEmpty()) },
                        fromCache = snap.metadata.isFromCache,
                        hasPendingWrites = snap.metadata.hasPendingWrites(),
                    ),
                )
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun fetchAll(householdId: String, collection: SyncCollection): List<RemoteDoc> =
        col(householdId, collection).get(Source.SERVER).await().documents.map { RemoteDoc(it.id, it.data.orEmpty()) }
}

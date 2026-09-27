package id.famos.app.core.sync

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.Date

/** Household and invite operations on Firestore. They need a connection (awaited with a timeout). */
class FirestoreHouseholdRemote(private val fs: FirebaseFirestore) : HouseholdRemote {
    private val households get() = fs.collection("households")
    private val invites get() = fs.collection("invites")

    override suspend fun createHousehold(name: String, uid: String, displayName: String): String = online {
        val ref = households.document()
        ref.set(
            mapOf(
                "name" to name,
                "ownerUid" to uid,
                "members" to listOf(uid),
                "memberNames" to mapOf(uid to displayName),
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        ref.id
    }

    override suspend fun createInvite(invite: InviteInfo) = online {
        invites.document(invite.code).set(
            mapOf(
                "householdId" to invite.householdId,
                "householdName" to invite.householdName,
                "memberCount" to invite.memberCount,
                "createdBy" to invite.createdBy,
                "expiresAt" to Timestamp(Date.from(invite.expiresAt)),
            ),
        ).await()
        Unit
    }

    override suspend fun getInvite(code: String): InviteInfo? = online {
        val snap = invites.document(code).get(Source.SERVER).await()
        if (!snap.exists()) return@online null
        InviteInfo(
            code = code,
            householdId = snap.getString("householdId") ?: return@online null,
            householdName = snap.getString("householdName") ?: "Household",
            memberCount = snap.getLong("memberCount")?.toInt() ?: 1,
            createdBy = snap.getString("createdBy") ?: "",
            expiresAt = snap.getTimestamp("expiresAt")?.toDate()?.toInstant() ?: return@online null,
            usedBy = snap.getString("usedBy"),
        )
    }

    override suspend fun cancelInvite(code: String) = online {
        invites.document(code).delete().await()
        Unit
    }

    override suspend fun join(invite: InviteInfo, uid: String, displayName: String) = online {
        fs.batch()
            .update(invites.document(invite.code), "usedBy", uid)
            .update(
                households.document(invite.householdId),
                mapOf(
                    "members" to FieldValue.arrayUnion(uid),
                    "memberNames.$uid" to displayName,
                    "joinCode" to invite.code,
                ),
            )
            .commit().await()
        Unit
    }

    override suspend fun leave(householdId: String, uid: String) = online {
        households.document(householdId).update(
            mapOf("members" to FieldValue.arrayRemove(uid), "memberNames.$uid" to FieldValue.delete()),
        ).await()
        Unit
    }

    override fun observeHousehold(householdId: String): Flow<HouseholdInfo?> = callbackFlow {
        val reg = households.document(householdId).addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(null)
                return@addSnapshotListener
            }
            if (snap == null || !snap.exists()) {
                trySend(null)
                return@addSnapshotListener
            }
            @Suppress("UNCHECKED_CAST")
            val names = snap.get("memberNames") as? Map<String, String> ?: emptyMap()
            @Suppress("UNCHECKED_CAST")
            val members = (snap.get("members") as? List<String>).orEmpty()
            trySend(
                HouseholdInfo(
                    id = snap.id,
                    name = snap.getString("name") ?: "Household",
                    ownerUid = snap.getString("ownerUid") ?: "",
                    members = members.map { Member(it, names[it] ?: "Anggota") },
                ),
            )
        }
        awaitClose { reg.remove() }
    }

    override suspend fun findHousehold(uid: String): HouseholdInfo? = online {
        val snap = households.whereArrayContains("members", uid).limit(1).get(Source.SERVER).await()
        snap.documents.firstOrNull()?.let { d ->
            @Suppress("UNCHECKED_CAST")
            val names = d.get("memberNames") as? Map<String, String> ?: emptyMap()
            @Suppress("UNCHECKED_CAST")
            val members = (d.get("members") as? List<String>).orEmpty()
            HouseholdInfo(d.id, d.getString("name") ?: "Household", d.getString("ownerUid") ?: "", members.map { Member(it, names[it] ?: "Anggota") })
        }
    }

    private suspend fun <T> online(block: suspend () -> T): T = try {
        withTimeout(TIMEOUT_MS) { block() }
    } catch (e: TimeoutCancellationException) {
        throw HouseholdException("Butuh koneksi internet. Coba lagi saat online.")
    } catch (e: FirebaseFirestoreException) {
        throw HouseholdException(
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Tidak diizinkan. Kode mungkin tidak berlaku atau household sudah penuh."
                FirebaseFirestoreException.Code.UNAVAILABLE -> "Butuh koneksi internet. Coba lagi saat online."
                FirebaseFirestoreException.Code.NOT_FOUND -> "Data tidak ditemukan"
                else -> "Gagal menghubungi server (${e.code.name})"
            },
        )
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}

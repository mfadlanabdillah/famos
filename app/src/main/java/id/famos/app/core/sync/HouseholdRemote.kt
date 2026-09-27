package id.famos.app.core.sync

import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class Member(val uid: String, val name: String)

data class HouseholdInfo(val id: String, val name: String, val ownerUid: String, val members: List<Member>)

data class InviteInfo(
    val code: String,
    val householdId: String,
    val householdName: String,
    val memberCount: Int,
    val createdBy: String,
    val expiresAt: Instant,
    val usedBy: String?,
)

/** Household and invite operations. These need a connection; they are not queued offline. */
interface HouseholdRemote {
    suspend fun createHousehold(name: String, uid: String, displayName: String): String
    suspend fun createInvite(invite: InviteInfo)
    suspend fun getInvite(code: String): InviteInfo?
    suspend fun cancelInvite(code: String)
    suspend fun join(invite: InviteInfo, uid: String, displayName: String)
    suspend fun leave(householdId: String, uid: String)
    fun observeHousehold(householdId: String): Flow<HouseholdInfo?>

    /** The household this user already belongs to (new phone or reinstall), if any. */
    suspend fun findHousehold(uid: String): HouseholdInfo?
}

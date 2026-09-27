package id.famos.app.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeHouseholdRemote : HouseholdRemote {
    val households = MutableStateFlow<Map<String, HouseholdInfo>>(emptyMap())
    val invites = mutableMapOf<String, InviteInfo>()
    private var next = 1

    override suspend fun createHousehold(name: String, uid: String, displayName: String): String {
        val id = "h${next++}"
        households.value += id to HouseholdInfo(id, name, uid, listOf(Member(uid, displayName)))
        return id
    }

    override suspend fun createInvite(invite: InviteInfo) {
        invites[invite.code] = invite
    }

    override suspend fun getInvite(code: String) = invites[code]

    override suspend fun cancelInvite(code: String) {
        invites.remove(code)
    }

    override suspend fun join(invite: InviteInfo, uid: String, displayName: String) {
        val h = households.value.getValue(invite.householdId)
        households.value += h.id to h.copy(members = h.members + Member(uid, displayName))
        invites[invite.code] = invite.copy(usedBy = uid)
    }

    override suspend fun leave(householdId: String, uid: String) {
        val h = households.value.getValue(householdId)
        households.value += h.id to h.copy(members = h.members.filterNot { it.uid == uid })
    }

    override suspend fun findHousehold(uid: String) = households.value.values.firstOrNull { h -> h.members.any { it.uid == uid } }

    override fun observeHousehold(householdId: String): Flow<HouseholdInfo?> = households.map { it[householdId] }
}

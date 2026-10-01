package id.famos.app.core.sync

import androidx.room.withTransaction
import id.famos.app.core.auth.AuthUser
import id.famos.app.core.backup.BackupManager
import id.famos.app.core.db.FamosDatabase
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant

class HouseholdException(message: String) : Exception(message)

enum class JoinMode { MERGE, REPLACE }

data class LocalCounts(val assets: Int, val bills: Int, val stock: Int, val transactions: Int = 0) {
    val isEmpty get() = assets + bills + stock + transactions == 0
}

/** Create, invite, join and leave a household. Sync itself is done by [SyncManager]. */
class HouseholdService(
    private val remote: HouseholdRemote,
    private val sync: SyncManager,
    private val db: FamosDatabase,
    private val backup: BackupManager,
    private val backupDir: File,
    private val clock: Clock,
) {
    suspend fun create(user: AuthUser, name: String): String {
        requireVerified(user)
        if (sync.householdId() != null) throw HouseholdException("HP ini sudah tergabung di household")
        val cleanName = name.trim().ifBlank { "Rumah ${user.displayName}" }
        val hid = remote.createHousehold(cleanName, user.uid, user.displayName)
        sync.joinHousehold(hid, cleanName, user.uid, user.displayName)
        sync.uploadAll()
        return hid
    }

    suspend fun createInvite(user: AuthUser, household: HouseholdInfo): InviteInfo {
        if (household.members.size >= MAX_MEMBERS) throw HouseholdException("Household sudah penuh (maksimal $MAX_MEMBERS orang)")
        val invite = InviteInfo(
            code = InviteCode.generate(),
            householdId = household.id,
            householdName = household.name,
            memberCount = household.members.size,
            createdBy = user.uid,
            expiresAt = Instant.now(clock).plus(INVITE_VALIDITY),
            usedBy = null,
        )
        remote.createInvite(invite)
        return invite
    }

    suspend fun cancelInvite(code: String) = remote.cancelInvite(code)

    /** Validates a typed or scanned code and returns what the user is about to join. */
    suspend fun preview(input: String): InviteInfo {
        val code = InviteCode.parse(input) ?: throw HouseholdException("Kode tidak valid")
        val invite = remote.getInvite(code) ?: throw HouseholdException("Kode tidak ditemukan")
        when {
            invite.usedBy != null -> throw HouseholdException("Kode sudah dipakai")
            invite.expiresAt <= Instant.now(clock) -> throw HouseholdException("Kode sudah kedaluwarsa")
            invite.memberCount >= MAX_MEMBERS -> throw HouseholdException("Household sudah penuh")
        }
        return invite
    }

    suspend fun localCounts() = LocalCounts(
        db.assetDao().active().size, db.billDao().active().size, db.stockDao().active().size,
        db.ledgerDao().allTransactions().count { it.deletedAt == null },
    )

    /**
     * Joins the household. A backup of this phone's data is always written first. [JoinMode.MERGE]
     * uploads local data to the household; [JoinMode.REPLACE] clears it and uses the household's data.
     * Returns the backup file, if one was made.
     */
    suspend fun join(user: AuthUser, input: String, mode: JoinMode): File? {
        requireVerified(user)
        if (sync.householdId() != null) throw HouseholdException("HP ini sudah tergabung di household")
        val invite = preview(input)
        val backupFile = if (localCounts().isEmpty) null else writeBackup()
        remote.join(invite, user.uid, user.displayName)
        connect(user, invite.householdId, invite.householdName, mode)
        return backupFile
    }

    /** Household this user already belongs to, e.g. after signing in on a new phone. */
    suspend fun findExisting(user: AuthUser): HouseholdInfo? = remote.findHousehold(user.uid)

    /** Connects this phone to a household the user is already a member of. */
    suspend fun reconnect(user: AuthUser, household: HouseholdInfo, mode: JoinMode): File? {
        if (household.members.none { it.uid == user.uid }) throw HouseholdException("Kamu bukan anggota household ini")
        if (sync.householdId() != null) throw HouseholdException("HP ini sudah tergabung di household")
        val backupFile = if (localCounts().isEmpty) null else writeBackup()
        connect(user, household.id, household.name, mode)
        return backupFile
    }

    private suspend fun connect(user: AuthUser, householdId: String, householdName: String, mode: JoinMode) {
        if (mode == JoinMode.REPLACE) {
            db.withTransaction {
                db.recordDao().clear()
                db.billDao().clear()
                db.assetDao().clear()
                db.stockDao().clear()
                // Finance data too, or the sync repair would upload it into the household.
                db.ledgerDao().clearLines()
                db.ledgerDao().clearTransactions()
                db.ledgerDao().clearCategories()
                db.ledgerDao().clearWallets()
                db.budgetDao().clear()
                db.reportDao().clearReviews()
                db.reportDao().clearNotes()
                // Default wallet and categories have fixed ids, identical on every phone.
                id.famos.app.core.db.LedgerSeed.apply(db.openHelper.writableDatabase)
            }
        }
        sync.joinHousehold(householdId, householdName, user.uid, user.displayName)
        if (mode == JoinMode.MERGE) sync.uploadAll()
        runCatching { sync.syncOnce() }
    }

    /** Stops syncing; the data stays on this phone as a local copy. */
    suspend fun leave(user: AuthUser?) {
        val hid = sync.householdId() ?: return
        if (user != null) runCatching { remote.leave(hid, user.uid) }
        sync.leaveHousehold()
    }

    private suspend fun writeBackup(): File {
        backupDir.mkdirs()
        val file = File(backupDir, "sebelum-gabung-${Instant.now(clock).toEpochMilli()}.zip")
        file.outputStream().use { backup.export(it) }
        return file
    }

    private fun requireVerified(user: AuthUser) {
        if (!user.verified) throw HouseholdException("Verifikasi email dulu sebelum membuat atau bergabung ke household")
    }

    companion object {
        const val MAX_MEMBERS = 2
        val INVITE_VALIDITY: Duration = Duration.ofDays(7)
    }
}

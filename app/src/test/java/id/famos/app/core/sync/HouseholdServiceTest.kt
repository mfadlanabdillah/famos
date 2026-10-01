package id.famos.app.core.sync

import androidx.test.core.app.ApplicationProvider
import id.famos.app.core.auth.AuthUser
import id.famos.app.core.backup.BackupManager
import id.famos.app.core.photo.PhotoStore
import id.famos.app.testutil.asset
import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.stockItem
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class HouseholdServiceTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = FakeServer()
    private val households = FakeHouseholdRemote()
    private val today = LocalDate.of(2026, 9, 27)
    private val fadlan = AuthUser("u1", "Fadlan", "f@x.id", verified = true)
    private val rina = AuthUser("u2", "Rina", "r@x.id", verified = true)

    private fun TestScope.device(): Pair<SyncTestDevice, HouseholdService> {
        val d = SyncTestDevice(server, backgroundScope, tmp.root, fixedClock(today))
        val backup = BackupManager(d.db, PhotoStore(ApplicationProvider.getApplicationContext()), d.clock, "test", File(tmp.root, "snap"))
        return d to HouseholdService(households, d.sync, d.db, backup, tmp.newFolder(), d.clock)
    }

    @Test fun createUploadsLocalData() = runTest {
        val (d, service) = device()
        d.sync.load()
        d.bills.save(bill(name = "Listrik"))
        val hid = service.create(fadlan, "")
        assertEquals("Rumah Fadlan", households.households.value.getValue(hid).name)
        assertEquals(listOf("Listrik"), server.collection(hid, SyncCollection.BILLS).map { it.data["name"] })
        assertEquals(hid, d.sync.householdId())
        d.close()
    }

    @Test fun inviteAndPreviewErrors() = runTest {
        val (d, service) = device()
        d.sync.load()
        val hid = service.create(fadlan, "Rumah Kita")
        val invite = service.createInvite(fadlan, households.households.value.getValue(hid))
        assertEquals(today.plusDays(7), invite.expiresAt.atZone(d.clock.zone).toLocalDate())
        assertEquals("Rumah Kita", service.preview(invite.code.lowercase()).householdName)

        fun msg(block: suspend () -> Unit) = runCatching { kotlinx.coroutines.runBlocking { block() } }.exceptionOrNull()?.message
        assertEquals("Kode tidak valid", msg { service.preview("abc") })
        assertEquals("Kode tidak ditemukan", msg { service.preview("AAAAAA") })
        households.invites["BBBBBB"] = invite.copy(code = "BBBBBB", usedBy = "x")
        assertEquals("Kode sudah dipakai", msg { service.preview("BBBBBB") })
        households.invites["CCCCCC"] = invite.copy(code = "CCCCCC", expiresAt = invite.expiresAt.minusSeconds(8 * 86_400))
        assertEquals("Kode sudah kedaluwarsa", msg { service.preview("CCCCCC") })
        households.invites["DDDDDD"] = invite.copy(code = "DDDDDD", memberCount = 2)
        assertEquals("Household sudah penuh", msg { service.preview("DDDDDD") })
        d.close()
    }

    @Test fun joinReplaceBacksUpThenUsesHouseholdData() = runTest {
        val (a, owner) = device()
        a.sync.load()
        a.bills.save(bill(name = "IPL"))
        val hid = owner.create(fadlan, "Rumah")
        val invite = owner.createInvite(fadlan, households.households.value.getValue(hid))

        val (b, joiner) = device()
        b.sync.load()
        b.assets.save(asset(name = "Motor Rina"))
        val ledgerB = id.famos.app.core.data.LedgerRepository(b.db, b.clock, b.sync)
        ledgerB.saveWallet(id.famos.app.core.db.WalletEntity("jago", "Jago", id.famos.app.core.domain.WalletType.BANK, "🏦", 0, java.time.LocalDate.of(2026, 9, 1), createdAt = java.time.Instant.EPOCH, updatedAt = java.time.Instant.EPOCH))
        ledgerB.save(id.famos.app.core.data.TxDraft(id.famos.app.core.domain.TxType.EXPENSE, java.time.LocalDate.of(2026, 9, 2), listOf(id.famos.app.core.domain.LineDraft("jago", "cat-food", -10_000))))
        assertEquals(LocalCounts(1, 0, 0, 1), joiner.localCounts())
        val backupFile = joiner.join(rina, invite.code, JoinMode.REPLACE)

        assertNotNull(backupFile)
        assertTrue(backupFile!!.length() > 0)
        assertEquals(listOf("IPL"), b.db.billDao().all().map { it.name })
        assertTrue(b.db.assetDao().all().isEmpty())
        // Finance data is replaced too, so the sync repair never uploads it into the household.
        assertTrue(b.db.ledgerDao().allTransactions().isEmpty())
        assertEquals(null, b.db.ledgerDao().wallet("jago"))
        assertTrue(b.db.ledgerDao().wallet(id.famos.app.core.db.LedgerSeed.MAIN_WALLET) != null)
        assertTrue(server.collection(hid, SyncCollection.WALLETS).none { it.id == "jago" })
        assertEquals(2, households.households.value.getValue(hid).members.size)
        assertEquals("u2", households.invites.getValue(invite.code).usedBy)
        a.close(); b.close()
    }

    @Test fun joinMergeUploadsLocalData() = runTest {
        val (a, owner) = device()
        a.sync.load()
        a.bills.save(bill(name = "IPL"))
        val hid = owner.create(fadlan, "Rumah")
        val invite = owner.createInvite(fadlan, households.households.value.getValue(hid))

        val (b, joiner) = device()
        b.sync.load()
        b.stock.create(stockItem(name = "Gas"))
        joiner.join(rina, invite.code, JoinMode.MERGE)
        a.sync.syncOnce()

        assertEquals(listOf("Gas"), a.db.stockDao().all().map { it.name })
        assertEquals(listOf("IPL"), b.db.billDao().all().map { it.name })
        assertEquals("Rina", a.db.stockDao().all().single().updatedByName)
        a.close(); b.close()
    }

    @Test fun unverifiedBlockedAndEmptyJoinHasNoBackup() = runTest {
        val (a, owner) = device()
        a.sync.load()
        val error = runCatching { owner.create(fadlan.copy(verified = false), "x") }.exceptionOrNull()
        assertTrue(error is HouseholdException)
        val hid = owner.create(fadlan, "Rumah")
        val invite = owner.createInvite(fadlan, households.households.value.getValue(hid))
        val (b, joiner) = device()
        b.sync.load()
        assertNull(joiner.join(rina, invite.code, JoinMode.REPLACE))
        a.close(); b.close()
    }

    @Test fun newPhoneReconnectsWithoutInvite() = runTest {
        val (a, owner) = device()
        a.sync.load()
        a.bills.save(bill(name = "IPL"))
        owner.create(fadlan, "Rumah")

        val (phone2, service2) = device()
        phone2.sync.load()
        val found = service2.findExisting(fadlan)!!
        assertEquals("Rumah", found.name)
        assertNull(service2.reconnect(fadlan, found, JoinMode.REPLACE))
        assertEquals(listOf("IPL"), phone2.db.billDao().all().map { it.name })
        assertNull(service2.findExisting(AuthUser("x", "X", null, true)))
        a.close(); phone2.close()
    }

    @Test fun leaveKeepsLocalCopy() = runTest {
        val (a, owner) = device()
        a.sync.load()
        a.bills.save(bill(name = "IPL"))
        owner.create(fadlan, "Rumah")
        owner.leave(fadlan)
        assertNull(a.sync.householdId())
        assertEquals(1, a.db.billDao().all().size)
        val before = a.remote.log.size
        a.bills.save(bill(name = "Baru"))
        assertEquals(before, a.remote.log.size)
        a.close()
    }
}

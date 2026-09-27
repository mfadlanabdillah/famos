package id.famos.app.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.data.RecordRepository
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.time.Clock
import java.time.LocalDate

/** One phone: its own database, repositories and connection to the shared [FakeServer]. */
class SyncTestDevice(
    server: FakeServer,
    scope: CoroutineScope,
    dir: File,
    var clock: Clock = fixedClock(LocalDate.of(2026, 9, 27)),
) {
    val db: FamosDatabase = inMemoryDb()
    val remote = FakeRemoteStore(server)
    val config = SyncConfigStore(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "sync-${System.nanoTime()}.preferences_pb") })
    val sync = SyncManager(db, remote, config, clock)
    val bills = BillRepository(db, clock, sync)
    val assets = AssetRepository(db, clock, sync)
    val stock = StockRepository(db, clock, sync)
    val records = RecordRepository(db, clock, stock, sync)

    suspend fun join(uid: String, name: String, hid: String = "h1") = sync.joinHousehold(hid, "Rumah", uid, name)

    fun close() = db.close()
}

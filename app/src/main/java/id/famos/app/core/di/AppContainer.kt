package id.famos.app.core.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import id.famos.app.BuildConfig
import id.famos.app.core.ai.AiClient
import id.famos.app.core.ai.AiRepository
import id.famos.app.core.ai.AiSettingsStore
import id.famos.app.core.ai.AiSnapshotBuilder
import id.famos.app.core.ai.KeystoreSecretStore
import id.famos.app.core.backup.BackupManager
import id.famos.app.core.data.AssetRepository
import id.famos.app.core.data.BillRepository
import id.famos.app.core.data.RecordRepository
import id.famos.app.core.data.StockRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.diag.CrashLog
import id.famos.app.core.photo.PhotoStore
import id.famos.app.core.reminder.AndroidNotifier
import id.famos.app.core.reminder.AssetReminderSource
import id.famos.app.core.reminder.BillReminderSource
import id.famos.app.core.reminder.DailyAlarmScheduler
import id.famos.app.core.reminder.ReminderRunner
import id.famos.app.core.reminder.StockReminderSource
import id.famos.app.core.settings.SettingsStore
import id.famos.app.core.sync.RemoteStore
import id.famos.app.core.sync.SyncConfigStore
import id.famos.app.core.sync.SyncManager
import id.famos.app.core.sync.UnavailableRemoteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.Clock

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
private val Context.aiDataStore by preferencesDataStore(name = "ai")
private val Context.syncDataStore by preferencesDataStore(name = "sync")

class AppContainer(val context: Context) {
    val clock: Clock = Clock.systemDefaultZone()
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db: FamosDatabase by lazy { FamosDatabase.build(context) }
    val settings: SettingsStore by lazy { SettingsStore(context.settingsDataStore) }

    val syncConfig by lazy { SyncConfigStore(context.syncDataStore) }
    val remoteStore: RemoteStore by lazy { UnavailableRemoteStore }
    val sync by lazy { SyncManager(db, remoteStore, syncConfig, clock) }

    val assets by lazy { AssetRepository(db, clock, sync) }
    val bills by lazy { BillRepository(db, clock, sync) }
    val stock by lazy { StockRepository(db, clock, sync) }
    val records by lazy { RecordRepository(db, clock, stock, sync) }

    val photos by lazy { PhotoStore(context) }
    val crashLog by lazy { CrashLog(context.filesDir) }
    val backup by lazy { BackupManager(db, photos, clock, BuildConfig.VERSION_NAME, File(context.filesDir, "snapshots")) }

    val notifier by lazy { AndroidNotifier(context) }
    val reminderRunner by lazy {
        ReminderRunner(
            sources = listOf(AssetReminderSource(db, assets), BillReminderSource(db, bills), StockReminderSource(db, stock)),
            db = db,
            notifier = notifier,
            settings = settings,
            clock = clock,
        )
    }
    val aiSettings by lazy { AiSettingsStore(context.aiDataStore) }
    val aiSecret by lazy { KeystoreSecretStore(context.aiDataStore) }
    val aiClient by lazy { AiClient() }
    val aiSnapshot by lazy { AiSnapshotBuilder(db, assets, bills, stock, clock) }
    val ai by lazy {
        AiRepository(
            config = { aiSettings.current() },
            secret = aiSecret,
            client = aiClient,
            snapshot = { aiSnapshot.buildJson() },
            dir = File(context.filesDir, "ai"),
            clock = clock,
        )
    }

    val alarmScheduler by lazy { DailyAlarmScheduler(context, settings, clock) }
}

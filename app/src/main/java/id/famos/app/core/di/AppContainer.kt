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
import id.famos.app.core.data.BudgetRepository
import id.famos.app.core.data.LedgerRepository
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
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import id.famos.app.core.auth.AuthService
import id.famos.app.core.auth.FirebaseAuthService
import id.famos.app.core.auth.UnavailableAuthService
import id.famos.app.core.sync.FirestoreHouseholdRemote
import id.famos.app.core.sync.FirestoreRemoteStore
import id.famos.app.core.sync.HouseholdRemote
import id.famos.app.core.sync.HouseholdService
import id.famos.app.core.sync.RemoteStore
import id.famos.app.core.sync.SyncConfigStore
import id.famos.app.core.sync.SyncManager
import id.famos.app.core.sync.UnavailableRemoteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.File
import java.time.Clock

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
private val Context.aiDataStore by preferencesDataStore(name = "ai")
private val Context.syncDataStore by preferencesDataStore(name = "sync")
private val Context.importDataStore by preferencesDataStore(name = "import")

class AppContainer(val context: Context) {
    val clock: Clock = Clock.systemDefaultZone()
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db: FamosDatabase by lazy { FamosDatabase.build(context) }
    val settings: SettingsStore by lazy { SettingsStore(context.settingsDataStore) }

    val importSettings by lazy { id.famos.app.core.settings.ImportSettingsStore(context.importDataStore) }

    /** Packages whose notification text the listener may read; cached so the service never blocks. */
    val enabledImportPackages: kotlinx.coroutines.flow.StateFlow<Set<String>> by lazy {
        importSettings.apps
            .map { all -> all.filterValues { it.enabled }.keys.toSet() }
            .stateIn(appScope, SharingStarted.Eagerly, emptySet())
    }

    val syncConfig by lazy { SyncConfigStore(context.syncDataStore) }
    /** Firebase is configured only when the app was built with google-services.json. */
    val firebaseAvailable: Boolean by lazy { FirebaseApp.getApps(context).isNotEmpty() }
    val remoteStore: RemoteStore by lazy {
        if (firebaseAvailable) FirestoreRemoteStore(FirebaseFirestore.getInstance()) else UnavailableRemoteStore
    }
    val householdRemote: HouseholdRemote? by lazy {
        if (firebaseAvailable) FirestoreHouseholdRemote(FirebaseFirestore.getInstance()) else null
    }
    val auth: AuthService by lazy {
        if (firebaseAvailable) FirebaseAuthService(context, FirebaseAuth.getInstance()) else UnavailableAuthService
    }
    val household: HouseholdService? by lazy {
        householdRemote?.let { HouseholdService(it, sync, db, backup, File(context.filesDir, "snapshots"), clock) }
    }
    val sync by lazy { SyncManager(db, remoteStore, syncConfig, clock) }

    val assets by lazy { AssetRepository(db, clock, sync) }
    val bills by lazy { BillRepository(db, clock, sync) }
    val stock by lazy { StockRepository(db, clock, sync) }
    val ledger by lazy { LedgerRepository(db, clock, sync) }
    val budgets by lazy { BudgetRepository(db, clock, sync) }
    val imports by lazy { id.famos.app.core.data.ImportRepository(db, ledger, clock) }
    val importProcessor by lazy { id.famos.app.core.importing.ImportProcessor(importSettings, imports) }
    val reports by lazy { id.famos.app.core.data.ReportRepository(db, clock, budgets, sync) }
    val budgetMonitor by lazy {
        id.famos.app.core.budget.BudgetAlertMonitor(db, budgets, { row, threshold, daysLeft -> notifier.postBudget(row, threshold, daysLeft) }, clock)
    }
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
            tasks = listOf(id.famos.app.core.reminder.MonthlyReportReminder(db, reports) { notifier.postReport(it) }),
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

    val monthAdvisor by lazy { id.famos.app.core.ai.MonthAdvisor(ai, reports, clock) }

    val alarmScheduler by lazy { DailyAlarmScheduler(context, settings, clock) }
}

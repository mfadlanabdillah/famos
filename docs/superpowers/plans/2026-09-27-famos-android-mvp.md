# FamOS Android MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A sideloadable Android app that tracks asset servicing and recurring bills locally and fires daily reminders at 08:00 without any server.

**Architecture:** Single Gradle module `:app`, package-by-feature. Pure-Kotlin domain (`DueCalculator`, `ReminderPlanner`) is unit tested on the JVM; Room + repositories are tested with Robolectric. One daily exact alarm drives all reminders; a WorkManager job is the safety net. Backup is a zip (manifest + JSON + photos) via SAF.

**Tech Stack:** Kotlin, AGP 9.x (built-in Kotlin), Compose Material 3, Room (KSP), DataStore, WorkManager, AlarmManager, kotlinx.serialization, Navigation Compose, JUnit4 + Robolectric + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-09-27-famos-android-mvp-design.md`

## Global Constraints

- minSdk 28, targetSdk 36, compileSdk 37 (AndroidX requires 37), applicationId `id.famos.app`.
- Single user, local only. No network permission, no backend, no FCM.
- UI copy in Indonesian. Rupiah formatting (`Rp350.000`), dates like `27 Sep 2026`.
- IDs are UUID strings; every entity has `createdAt`, `updatedAt`, `deletedAt?`.
- Time only through injected `java.time.Clock`; dates are `LocalDate` in the device zone.
- Reminder leads fixed at 7/3/1/0 days; overdue items remind every day; default time 08:00.
- Never `fallbackToDestructiveMigration`; Room schema exported to `app/schemas`.
- Photos: max 1 per record, original > 5 MB rejected with "Foto maksimal 5 MB".
- Manual DI via `AppContainer`; no Hilt.

## Review Focus

1. Bill anchored on the 29th–31st across short months must not drift (31 Jan → 29 Feb 2028 → 31 Mar 2028) — covered in Task 2 tests.
2. Alarm fires twice the same day (boot catch-up + alarm) must not duplicate notifications — `NotificationLog` dedupe, Task 4 tests.
3. Paying a bill twice for the same cycle / deleting a record must reopen the cycle — Task 3 repository test.
4. Import of a corrupt zip or a newer `schemaVersion` must leave existing data untouched — Task 10 tests.
5. Km entered lower than the current km, or amount 0 / empty name, must be rejected with a message — Task 7 validation tests.

---

### Task 1: Project scaffold that builds

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `gradlew`
- Create: `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/id/famos/app/FamosApp.kt`, `MainActivity.kt`, `core/di/AppContainer.kt`
- Create: `app/src/main/res/values/strings.xml`, `themes.xml`, launcher icon (adaptive vector)
- Test: `app/src/test/java/id/famos/app/SanityTest.kt`

- [ ] Generate Gradle wrapper (Gradle 9.x), version catalog with AGP 9.4.1, Kotlin 2.4.x compose + serialization plugins, KSP, Room 2.8.x.
- [ ] `./gradlew :app:testDebugUnitTest :app:assembleDebug` → BUILD SUCCESSFUL.
- [ ] Commit `chore: scaffold Android project`.

### Task 2: DueCalculator (pure domain)

**Files:**
- Create: `core/time/DateMath.kt` (`fun LocalDate.plusMonthsClamped(anchor: LocalDate, months: Int)` → use `addMonthsClamped(anchor, n)`)
- Create: `core/domain/DueCalculator.kt`
- Test: `core/domain/DueCalculatorTest.kt`

**Interfaces (produced):**
```kotlin
fun addMonthsClamped(anchor: LocalDate, months: Int): LocalDate
object DueCalculator {
    fun assetDue(lastServiceDate: LocalDate, intervalMonths: Int, currentKm: Int?, lastServiceKm: Int?, intervalKm: Int?, today: LocalDate): LocalDate
    fun kmDue(currentKm: Int?, lastServiceKm: Int?, intervalKm: Int?): Boolean
    fun billCycle(firstDueDate: LocalDate, intervalMonths: Int, k: Int): LocalDate
    fun billActiveDue(firstDueDate: LocalDate, intervalMonths: Int, paidPeriods: Set<LocalDate>): LocalDate
}
```

- [ ] Write failing tests:
```kotlin
@Test fun clampNoDrift() {
    val a = LocalDate.of(2028, 1, 31)
    assertEquals(LocalDate.of(2028, 2, 29), addMonthsClamped(a, 1))
    assertEquals(LocalDate.of(2028, 3, 31), addMonthsClamped(a, 2))
    assertEquals(LocalDate.of(2027, 2, 28), addMonthsClamped(LocalDate.of(2027, 1, 31), 1))
}
@Test fun billActiveDueIsEarliestUnpaid() {
    val first = LocalDate.of(2026, 1, 10)
    val paid = setOf(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 3, 10))
    assertEquals(LocalDate.of(2026, 2, 10), DueCalculator.billActiveDue(first, 1, paid))
}
@Test fun yearlyBill() = assertEquals(LocalDate.of(2027, 4, 1), DueCalculator.billActiveDue(LocalDate.of(2026, 4, 1), 12, setOf(LocalDate.of(2026, 4, 1))))
@Test fun assetDueByDate() = assertEquals(LocalDate.of(2026, 9, 1), DueCalculator.assetDue(LocalDate.of(2026, 3, 1), 6, null, null, null, LocalDate.of(2026, 5, 1)))
@Test fun assetKmThresholdMakesDueToday() {
    val today = LocalDate.of(2026, 5, 1)
    assertEquals(today, DueCalculator.assetDue(LocalDate.of(2026, 3, 1), 6, 15000, 10000, 5000, today))
    assertEquals(LocalDate.of(2026, 9, 1), DueCalculator.assetDue(LocalDate.of(2026, 3, 1), 6, 14999, 10000, 5000, today))
}
```
- [ ] Run `./gradlew :app:testDebugUnitTest --tests '*DueCalculatorTest'` → FAIL (unresolved).
- [ ] Implement: `addMonthsClamped` = `anchor.plusMonths(months)` (java.time already clamps to month end from the original anchor). `billActiveDue` iterates k from 0 until cycle not in `paidPeriods` (bounded to 1200 iterations).
- [ ] Run → PASS. Commit `feat: due date calculator`.

### Task 3: Room database + repositories

**Files:**
- Create: `core/db/Entities.kt` (AssetEntity, BillEntity, RecordEntity, NotificationLogEntity, enums), `Converters.kt`, `Daos.kt`, `FamosDatabase.kt`
- Create: `core/data/AssetRepository.kt`, `BillRepository.kt`, `RecordRepository.kt`
- Test: `core/data/RepositoryTest.kt` (Robolectric, in-memory DB, fixed Clock)

**Interfaces (produced):**
```kotlin
class AssetRepository(db, clock) {
  fun observeAll(): Flow<List<AssetEntity>>; fun observe(id: String): Flow<AssetEntity?>
  suspend fun upsert(a: AssetEntity); suspend fun softDelete(id: String)
  suspend fun updateKm(id: String, km: Int)          // throws IllegalArgumentException if km < currentKm
  suspend fun completeService(id: String, doneAt: LocalDate, km: Int?, amount: Long?, note: String?, photoPath: String?)
}
class BillRepository(db, clock) {
  fun observeAll(): Flow<List<BillEntity>>; fun observe(id: String): Flow<BillEntity?>
  suspend fun upsert(b: BillEntity); suspend fun softDelete(id: String)
  suspend fun activeDue(bill: BillEntity): LocalDate
  suspend fun markPaid(id: String, doneAt: LocalDate, amount: Long?, note: String?, photoPath: String?)
}
class RecordRepository(db, clock) { fun observeFor(refId: String): Flow<List<RecordEntity>>; suspend fun softDelete(id: String) }
```

- [ ] Failing tests: markPaid twice closes cycle 1 then cycle 2; soft-deleting the cycle-2 record makes cycle 2 active again; completeService updates `lastServiceDate`/`lastServiceKm`; `updateKm` lower than current throws; soft-deleted assets excluded from `observeAll`.
- [ ] Implement entities with `exportSchema = true`, KSP arg `room.schemaLocation`.
- [ ] PASS. Commit `feat: room database and repositories`.

### Task 4: Reminder planning

**Files:**
- Create: `core/reminder/DueItem.kt`, `ReminderSource.kt`, `AssetReminderSource.kt`, `BillReminderSource.kt`, `ReminderPlanner.kt`, `DashboardBuckets.kt`
- Test: `core/reminder/ReminderPlannerTest.kt`, `DashboardBucketsTest.kt`

**Interfaces:**
```kotlin
enum class RefType { ASSET, BILL }
data class DueItem(val refType: RefType, val refId: String, val title: String, val dueDate: LocalDate, val amount: Long?)
interface ReminderSource { suspend fun dueItems(): List<DueItem> }
object ReminderPlanner {
  val LEADS = setOf(7L, 3L, 1L, 0L)
  fun select(items: List<DueItem>, today: LocalDate, alreadyFired: Set<Pair<String, LocalDate>>): List<DueItem>
}
data class DashboardBuckets(val overdue: List<DueItem>, val today: List<DueItem>, val next7: List<DueItem>)
fun bucket(items: List<DueItem>, today: LocalDate): DashboardBuckets
```

- [ ] Failing tests: leads 7/3/1/0 selected, 2/4/5/6/8 not; overdue −1 and −30 selected; dedupe removes items in `alreadyFired`; buckets sort by due date.
- [ ] Implement, PASS, commit `feat: reminder planner`.

### Task 5: Alarm, notifications, receivers, safety net

**Files:**
- Create: `core/reminder/Notifier.kt`, `DailyAlarmScheduler.kt`, `ReminderRunner.kt`, `ReminderReceiver.kt`, `SystemEventsReceiver.kt`, `ReminderSafetyWorker.kt`
- Create: `core/settings/SettingsStore.kt` (DataStore)
- Modify: `AndroidManifest.xml` (permissions, receivers), `AppContainer.kt`, `FamosApp.kt`
- Test: `core/reminder/ReminderRunnerTest.kt` (Robolectric)

**Interfaces:**
```kotlin
class ReminderRunner(sources: List<ReminderSource>, db, notifier: Notifier, settings: SettingsStore, clock) {
  suspend fun runIfDue(force: Boolean = false): Int   // returns notifications posted
  fun nextTrigger(now: ZonedDateTime, notifyTime: LocalTime): ZonedDateTime
}
class DailyAlarmScheduler(context, settings) { suspend fun scheduleNext(); fun canExact(): Boolean }
```

- [ ] Failing tests: `runIfDue` before notifyTime with lastRunDate = yesterday posts nothing; after notifyTime posts and sets lastRunDate; second call same day posts nothing; `nextTrigger` rolls to tomorrow after 08:00.
- [ ] Implement; manifest permissions `POST_NOTIFICATIONS`, `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM maxSdk=32`, `RECEIVE_BOOT_COMPLETED`; receivers for BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED, exact-alarm permission change.
- [ ] PASS, commit `feat: daily reminder alarm and notifications`.

### Task 6: App shell, theme, dashboard

**Files:**
- Create: `core/ui/Theme.kt`, `Format.kt` (rupiah, date, "3 hari lagi"), `Components.kt`
- Create: `MainNav.kt`, `feature/dashboard/DashboardViewModel.kt`, `DashboardScreen.kt`
- Test: `core/ui/FormatTest.kt`

- [ ] Failing tests: `formatRupiah(350000) == "Rp350.000"`, `formatDate(2026-09-27) == "27 Sep 2026"`, `relativeDays(0)=="Hari ini"`, `(3)=="3 hari lagi"`, `(-2)=="Telat 2 hari"`.
- [ ] Implement bottom nav (Beranda, Aset, Tagihan, Pengaturan), dashboard sections with counts, Selesai button, empty state, permission banners.
- [ ] PASS + assembleDebug, commit `feat: dashboard and navigation`.

### Task 7: Assets and bills screens + validation

**Files:**
- Create: `feature/asset/AssetListScreen.kt`, `AssetDetailScreen.kt`, `AssetFormScreen.kt`, `AssetViewModels.kt`
- Create: `feature/bill/BillListScreen.kt`, `BillDetailScreen.kt`, `BillFormScreen.kt`, `BillViewModels.kt`
- Create: `core/domain/Validation.kt`
- Test: `core/domain/ValidationTest.kt`

- [ ] Failing tests: empty name → "Nama wajib diisi"; amount ≤ 0 → "Nominal harus lebih dari 0"; interval < 1 → "Interval minimal 1 bulan"; km lower than current → "Km tidak boleh turun".
- [ ] Implement screens (list → detail with history → form; delete confirm; Update km dialog).
- [ ] PASS + assembleDebug, commit `feat: asset and bill screens`.

### Task 8: Record form + photo store

**Files:**
- Create: `core/photo/PhotoStore.kt`, `feature/record/RecordFormScreen.kt`, `RecordViewModel.kt`
- Test: `core/photo/PhotoStoreTest.kt` (Robolectric)

**Interfaces:** `class PhotoStore(context) { suspend fun import(uri: Uri): Result<String>  /* relative path */; fun file(path: String): File; companion { const val MAX_BYTES = 5L*1024*1024 } }`

- [ ] Failing tests: file of 5 MB + 1 byte → failure with message "Foto maksimal 5 MB"; small image → stored under `filesDir/photos`.
- [ ] Implement (decode with inSampleSize to ≤ 1600 px, JPEG 80). Record form with date picker, prefilled amount, km for vehicles, camera (TakePicture into FileProvider) or gallery (PickVisualMedia).
- [ ] PASS, commit `feat: record form with photo proof`.

### Task 9: Settings, onboarding, diagnostics, crash log

**Files:**
- Create: `feature/settings/SettingsScreen.kt`, `SettingsViewModel.kt`, `feature/onboarding/OnboardingScreen.kt`, `core/diag/CrashLog.kt`
- Test: `core/diag/CrashLogTest.kt`

- [ ] Failing test: CrashLog writes and reads back last stack trace.
- [ ] Implement notify-time picker (reschedules alarm), permission status, last/next run, battery-optimization guidance button, last crash.
- [ ] PASS, commit `feat: settings, onboarding, diagnostics`.

### Task 10: Backup export/import + weekly auto backup

**Files:**
- Create: `core/backup/BackupModels.kt`, `BackupManager.kt`, `AutoBackupWorker.kt`
- Modify: `SettingsScreen.kt` (export, import, choose folder)
- Test: `core/backup/BackupManagerTest.kt` (Robolectric)

**Interfaces:** `class BackupManager(db, photoStore, clock, appVersion) { suspend fun export(out: OutputStream); suspend fun inspect(input: InputStream): Result<BackupManifest>; suspend fun import(input: InputStream): Result<Unit> }` with `SCHEMA_VERSION = 1`.

- [ ] Failing tests: export → import into a fresh DB yields identical rows and photo bytes; corrupt zip → failure and existing rows unchanged; manifest `schemaVersion = 2` → failure "Backup dari versi aplikasi lebih baru".
- [ ] Implement; import snapshots current data to `filesDir/snapshots/` before replacing; weekly `PeriodicWorkRequest` writes to persisted tree URI and keeps latest 4.
- [ ] PASS, commit `feat: backup export, import, and weekly auto backup`.

### Task 11: Release build + docs

**Files:**
- Modify: `app/build.gradle.kts` (release signing from `keystore.properties`, R8 on)
- Create: `README.md` (install, build, manual test checklist)

- [ ] Generate local release keystore (gitignored), `./gradlew testDebugUnitTest assembleRelease` → signed APK.
- [ ] Install on emulator if available and smoke-test launch.
- [ ] Commit `chore: release build and README`.

# FamOS Android MVP — Design Spec

Date: 2026-09-27
Status: Approved (brainstorming session)
Supersedes scope of `PRD.md` v0.1 for the MVP.

## 1. Scope

A personal Android app that tracks periodic asset servicing (vehicles, home
appliances) and recurring bills, and reminds the user before each due date.

Decisions that change PRD v0.1:

| Topic | PRD v0.1 | MVP decision |
|-------|----------|--------------|
| Users | Household, 2-6 members, roles | **Single user.** No auth, household, members, invites |
| Storage | Room + Ktor backend + sync | **Local only (Room).** Backup via zip export/import |
| Sync conflicts | LWW vs server-wins (contradictory) | Not applicable (no sync) |
| Push | FCM + local alarm | **Local alarm only** |
| Km interval | Schedule by km or months | Schedule by **date**; km checked only when user updates km |
| Bill frequency | Monthly `dueDay` | **Every N months** (`intervalMonths`), anchored on `firstDueDate` |
| Penalty | Optional (field undefined) | Optional free-text `penaltyNote`, never computed |
| Reminder storage | `Reminder` table | **No table.** Reminders are derived; only a `NotificationLog` for dedupe |

Future modules (shopping list, consumable stock, multi-user sync) must be
addable without changing the reminder engine or existing features.

Non-goals: iOS, backend, sync, FCM, auth, payments, OCR, analytics, i18n
(UI is Indonesian only).

## 2. Platform and stack

- Android 9+ (minSdk 28), targetSdk 36, compileSdk 37. Distributed by **sideload** (APK).
- Kotlin, Jetpack Compose (Material 3), single Gradle module `:app`.
- Package-by-feature: `core/*` (db, time, reminder, backup, ui) and
  `feature/*` (dashboard, asset, bill, record, settings).
- MVVM: `ViewModel` + `StateFlow`, Room DAO → repository → ViewModel.
- Dependency injection: a manual `AppContainer` held by the `Application`
  (no Hilt; fewer build moving parts for a single-module app).
- Room (KSP), DataStore Preferences, WorkManager, AlarmManager,
  kotlinx.serialization (backup JSON), Navigation Compose.
- Time is always read through an injected `java.time.Clock`.

## 3. Data model (Room)

Every table has: `id: String` (UUID), `createdAt: Instant`, `updatedAt: Instant`,
`deletedAt: Instant?` (soft delete). Queries exclude soft-deleted rows.

**Asset**
- `name`, `type` (VEHICLE / APPLIANCE / OTHER), `plate?`
- `lastServiceDate: LocalDate`, `intervalMonths: Int` (≥1)
- `currentKm: Int?`, `lastServiceKm: Int?`, `intervalKm: Int?` (vehicles only, optional)
- `note?`

**Bill**
- `name`, `amount: Long` (rupiah, > 0)
- `firstDueDate: LocalDate`, `intervalMonths: Int` (≥1)
- `accountRef?`, `penaltyNote?`, `note?`

**Record** (history)
- `refType` (ASSET / BILL), `refId`
- `periodDueDate: LocalDate` — the cycle this record closes
- `doneAt: LocalDate`, `amount: Long?`, `km: Int?`, `note?`, `photoPath?`

**NotificationLog**
- `refId`, `dueDate`, `firedOn: LocalDate`; unique on (`refId`, `dueDate`, `firedOn`).

**Settings** (DataStore): `notifyTime` (default 08:00), `lastRunDate`,
`autoBackupTreeUri?`, `lastAutoBackupAt?`, `lastAutoBackupError?`,
`onboardingDone`.

## 4. Due-date rules (`DueCalculator`, pure Kotlin)

- `addMonthsClamped(anchor, n)`: add n months to the anchor; if the anchor's
  day does not exist in the target month, use the month's last day. Always
  computed from the original anchor, so 31 Jan → 28/29 Feb → 31 Mar (no drift).
- **Asset**: `nextDue = addMonthsClamped(lastServiceDate, intervalMonths)`.
  Km rule: if `currentKm`, `lastServiceKm`, `intervalKm` are all set and
  `currentKm - lastServiceKm >= intervalKm`, the asset is due **today**
  (effective due = min(date due, today)).
- Completing an asset service creates a Record with
  `periodDueDate = current due date`, then sets `lastServiceDate = doneAt` and
  `lastServiceKm = km` (and `currentKm = max(currentKm, km)`).
- **Bill**: cycle k is due on `addMonthsClamped(firstDueDate, k * intervalMonths)`.
  The active due date is the earliest cycle with no non-deleted Record whose
  `periodDueDate` equals it. Unpaid past cycles stay overdue.
- **Km update** changes `currentKm` only (no Record); km may not decrease.

## 5. Reminder engine

- `ReminderSource` interface: `suspend fun dueItems(): List<DueItem>`
  (`DueItem`: refType, refId, title, dueDate, amount?). Implementations:
  `AssetReminderSource`, `BillReminderSource`. Future modules add sources.
- `ReminderPlanner` (pure): for today, select items with
  `daysUntil ∈ {7, 3, 1, 0}` or `daysUntil < 0` (overdue, every day), minus
  items already in `NotificationLog` for (refId, dueDate, today).
- `DailyAlarmScheduler`: one alarm at the next `notifyTime` via
  `setExactAndAllowWhileIdle`; falls back to `setAndAllowWhileIdle` if exact
  alarms are not permitted. A 24h periodic WorkManager job is a safety net
  that runs the same catch-up logic.
- `ReminderReceiver` (goAsync): run planner → post notifications → write log →
  set `lastRunDate` → schedule tomorrow.
- Reschedule on: app start, `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`,
  `TIME_SET`, `TIMEZONE_CHANGED`, notify-time change,
  `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
- Catch-up: on boot / app start / safety-net work, if `lastRunDate < today`
  and now ≥ notifyTime, run immediately.
- Permissions: `POST_NOTIFICATIONS` (13+, asked in onboarding),
  `USE_EXACT_ALARM` (33+), `SCHEDULE_EXACT_ALARM` with `maxSdkVersion=32`,
  `RECEIVE_BOOT_COMPLETED`.
- Notifications: channel "Pengingat", one per item plus a group summary.
  Text e.g. "Listrik jatuh tempo 3 hari lagi — Rp350.000". Tap opens the item.

## 6. UI (Compose, bottom navigation: Beranda, Aset, Tagihan, Pengaturan)

- **Onboarding** (once): notification permission, battery-optimization guidance.
- **Beranda**: sections *Telat*, *Hari ini*, *7 hari ke depan* with counts;
  each row shows name, type icon, due date, days left, amount, and a
  **Selesai** button opening the record form. Empty state "Tidak ada yang mendesak".
  Red banner when notification / exact-alarm permission is missing or auto
  backup failed.
- **Aset**: list (name, next service due) → detail (info, service history,
  *Update km* for vehicles, edit, delete) → form.
- **Tagihan**: list (name, amount, next due) → detail (info, payment history,
  edit, delete) → form.
- **Record form**: date (default today), amount (prefilled from bill), km
  (vehicles), note, photo (camera or gallery; original > 5 MB rejected with
  "Foto maksimal 5 MB"; accepted photos are compressed to JPEG into app storage).
- **Pengaturan**: notify time, export/import, auto-backup folder, diagnostics
  (last run, next run, permission status, last crash).
- Delete always confirms; it is a soft delete.
- Validation: name required, amount > 0, interval ≥ 1, km never decreases.
- Rupiah formatting; Indonesian dates (27 Sep 2026).

## 7. Backup

- **Export** (SAF `ACTION_CREATE_DOCUMENT`): `famos-backup-YYYY-MM-DD.zip`
  containing `manifest.json` (schemaVersion, appVersion, exportedAt, counts),
  `data.json` (all assets, bills, records including soft-deleted), `photos/`.
- **Auto backup weekly**: user picks a folder once (`OpenDocumentTree`,
  persisted permission); WorkManager writes a zip weekly and keeps the latest 4.
  Failure is recorded and shown as a banner.
- **Import**: validate manifest and JSON first; reject a newer
  `schemaVersion`. Confirm dialog states how many items will be replaced.
  Before replacing, snapshot current data to internal storage. Replace all
  data in one Room transaction; then reschedule alarms.

## 8. Error handling

- Explicit Room `Migration`s; never `fallbackToDestructiveMigration`. Schema
  JSON exported.
- Photo copy failure → save record without photo + snackbar.
- Corrupt/newer backup → rejected, existing data untouched.
- Missing permissions / failed auto backup → banner on Beranda.
- Uncaught exceptions → last stack trace stored locally, shown in diagnostics.

## 9. Testing

- JVM unit tests (with fixed `Clock`): `DueCalculator` (month-end clamp,
  no drift, leap year, intervals 1/3/12, earliest unpaid cycle, record closes
  cycle, km threshold), `ReminderPlanner` (leads 7/3/1/0 only, overdue daily,
  dedupe, soft-deleted ignored), form validation.
- Robolectric tests: Room DAOs and repositories, backup export → import
  round trip, corrupt and newer-schema rejection.
- Manual release checklist on a real device: airplane mode, reboot, time/
  timezone change, `adb shell dumpsys deviceidle force-idle`, phone off at
  08:00 then catch-up, revoked permissions banners, weekly backup to Drive.

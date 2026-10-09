# Notification Import Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Read enabled bank/e-wallet payment notifications on the phone, queue them for review, and save confirmed items as ordinary ledger transactions.

**Architecture:** A `NotificationListenerService` only extracts strings and calls `ImportProcessor`, which holds all logic (pure `NotificationParser`, pure `TransferMatcher`, `ImportRepository` over two local Room tables). The review screen reuses the quick-add sheet pre-filled, so ledger, budgets, report and sync are untouched. Nothing leaves the phone.

**Tech Stack:** Kotlin, Room v7 (KSP), DataStore, Compose M3, Robolectric + Compose tests, existing `AppContainer` manual DI.

**Spec:** `docs/superpowers/specs/2026-10-09-famos-notification-import-design.md`

## Global Constraints

- UI text is Indonesian; code, comments, commits and docs are English.
- Queue and samples are device-local: never in `SyncCollection`, never in backup (`SCHEMA_VERSION` stays 5), never in logs.
- Notification text is read only for packages the user enabled; all other notifications are ignored untouched.
- No notification text goes to any server or to the AI.
- Saved items are normal transactions with `TxSource.IMPORT`; `LedgerRepository.save` is the only ledger writer.
- Room: add an explicit `MIGRATION_6_7`; never destructive migration.
- Amounts are whole rupiah `Long`.
- Release: `assembleRelease`, `apksigner verify`, copy to `dist/famos-0.10.0.apk` (versionCode 16, versionName 0.10.0).
- Commits end with `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`; never commit `firebase/package-lock.json`, `.agents/`, `.claude/`, `.pi/`, `.commandcode/`, `skills-lock.json`.

## Review Focus

- Notification text with two amounts (amount and "Saldo Rp…"): the transaction amount is used, not the balance.
- Same notification posted twice (app updates it): one queue row only.
- Both incoming and outgoing words in one text: unreadable, kept as sample, never guessed.
- Amount `Rp1.234.567,00` and `Rp 250.000`: parsed to whole rupiah.
- OTP and promo notifications from an enabled app: dropped, not stored anywhere.
- Notification from a package that is not enabled: no text read, nothing stored.
- Transfer pair where wallets are equal or amounts differ by a fee: not paired.
- Saving a pre-filled item twice (double tap): only one transaction is created.

---

### Task 1: Parser and package rules (pure)

**Files:**
- Create: `app/src/main/java/id/famos/app/core/domain/NotificationParser.kt`
- Create: `app/src/main/java/id/famos/app/core/domain/ImportApps.kt`
- Test: `app/src/test/java/id/famos/app/core/domain/NotificationParserTest.kt`

**Interfaces:**
- Produces:
  - `enum class Direction { IN, OUT }`
  - `data class ImportCandidate(val amount: Long, val direction: Direction, val counterparty: String?)`
  - `sealed interface ParseResult { data class Ok(val candidate: ImportCandidate); data class Ignored(val reason: String); data class Unreadable(val reason: String) }`
  - `object NotificationParser { fun parse(packageName: String, title: String, text: String): ParseResult }`
  - `data class ImportApp(val label: String, val packages: List<String>, val walletType: WalletType)` and `object ImportApps { val all: List<ImportApp>; fun forPackage(pkg: String): ImportApp? }`

- [ ] **Step 1: Write the failing tests** covering: outgoing payment (`Pembayaran Rp 250.000 ke Indomaret berhasil`) → OUT 250000 "Indomaret"; incoming (`Anda menerima Rp1.500.000,00 dari Budi`) → IN 1500000 "Budi"; text with `Saldo Rp 5.000.000` after the amount keeps the first amount; amount only after the word saldo → Unreadable; both `masuk` and `pembayaran` → Unreadable("ambiguous"); OTP (`Kode OTP 123456 jangan berikan`) → Ignored; promo (`Promo cashback 50%`) → Ignored; no amount → Unreadable; counterparty longer than 40 chars is cut to 40; `Top up berhasil Rp100.000` → IN, counterparty null.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*NotificationParserTest*" -q` → fails to compile.
- [ ] **Step 3: Implement.**

```kotlin
package id.famos.app.core.domain

enum class Direction { IN, OUT }
data class ImportCandidate(val amount: Long, val direction: Direction, val counterparty: String?)
sealed interface ParseResult {
    data class Ok(val candidate: ImportCandidate) : ParseResult
    data class Ignored(val reason: String) : ParseResult
    data class Unreadable(val reason: String) : ParseResult
}

object NotificationParser {
    private val amountRegex = Regex("""Rp\s?(\d{1,3}(?:\.\d{3})+|\d+)(?:,\d{1,2})?""", RegexOption.IGNORE_CASE)
    private val ignoreWords = listOf("otp", "kode verifikasi", "jangan berikan", "jangan bagikan", "promo", "voucher", "diskon", "cashback hingga")
    private val inWords = listOf("diterima", "menerima", "uang masuk", "transfer masuk", "masuk", "top up berhasil", "topup berhasil", "transfer dari", "refund", "pengembalian")
    private val outWords = listOf("pembayaran", "dibayar", "transfer ke", "transfer keluar", "keluar", "belanja", "pembelian", "tarik tunai", "berhasil dikirim", "kirim uang", "debit")
    private val partyRegex = Regex("""\b(?:ke|dari|di|kepada|oleh)\s+(.+?)(?=[.,;]|\s+(?:sebesar|senilai|dengan|pada|tanggal|berhasil|Rp)\b|$)""", RegexOption.IGNORE_CASE)
    const val PARTY_MAX = 40

    fun parse(packageName: String, title: String, text: String): ParseResult {
        val full = listOf(title, text).filter { it.isNotBlank() }.joinToString(". ")
        val lower = full.lowercase()
        if (ignoreWords.any { lower.contains(it) }) return ParseResult.Ignored("otp-or-promo")
        val amount = firstAmount(full) ?: return ParseResult.Unreadable("no-amount")
        val extraIn = PackageRules.extraIn[packageName].orEmpty()
        val extraOut = PackageRules.extraOut[packageName].orEmpty()
        val isIn = (inWords + extraIn).any { lower.contains(it) }
        val isOut = (outWords + extraOut).any { lower.contains(it) }
        val direction = when {
            isIn && isOut -> return ParseResult.Unreadable("ambiguous")
            isIn -> Direction.IN
            isOut -> Direction.OUT
            else -> return ParseResult.Unreadable("no-direction")
        }
        return ParseResult.Ok(ImportCandidate(amount, direction, party(full)))
    }

    private fun firstAmount(text: String): Long? {
        for (m in amountRegex.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - 14), m.range.first).lowercase()
            if (before.contains("saldo")) continue
            return m.groupValues[1].replace(".", "").toLongOrNull()?.takeIf { it > 0 }
        }
        return null
    }

    private fun party(text: String): String? =
        partyRegex.find(text)?.groupValues?.get(1)?.trim()
            ?.takeUnless { it.startsWith("Rp", ignoreCase = true) || it.all(Char::isDigit) }
            ?.take(PARTY_MAX)?.trim()?.ifBlank { null }
}

/** Extra direction keywords per package; start empty and grow from real samples. */
object PackageRules {
    val extraIn: Map<String, List<String>> = emptyMap()
    val extraOut: Map<String, List<String>> = emptyMap()
}
```

`ImportApps.all`: BRImo `id.co.bri.brimo` (BANK), GoPay/Gojek `com.gojek.app` (EWALLET), Livin' `id.bmri.livin` (BANK), DANA `id.dana` (EWALLET), OVO `ovo.id` (EWALLET), ShopeePay/Shopee `com.shopee.id` (EWALLET), Jenius `com.btpn.dc` (BANK).
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** `feat(import): notification parser and known payment apps`.

### Task 2: Transfer matcher (pure)

**Files:**
- Create: `app/src/main/java/id/famos/app/core/domain/TransferMatcher.kt`
- Test: `app/src/test/java/id/famos/app/core/domain/TransferMatcherTest.kt`

**Interfaces:**
- Consumes: `Direction` (Task 1).
- Produces: `data class MatchItem(val id: String, val direction: Direction, val amount: Long, val postedAt: java.time.Instant, val walletId: String?)`; `object TransferMatcher { const val WINDOW_MINUTES = 5L; fun pairs(items: List<MatchItem>): List<Pair<MatchItem, MatchItem>> }` (first = OUT, second = IN).

- [ ] **Step 1: Failing tests:** valid pair (OUT 100000 wallet A at 10:00, IN 100000 wallet B at 10:03) → one pair; gap 6 min → none; amounts 100000 vs 99000 → none; same non-null wallet → none; two OUT and one IN → the closest OUT pairs, the other stays; an item is never used in two pairs; null wallets count as different.
- [ ] **Step 2: Run** → fails to compile.
- [ ] **Step 3: Implement.**

```kotlin
package id.famos.app.core.domain

import java.time.Duration
import java.time.Instant

data class MatchItem(val id: String, val direction: Direction, val amount: Long, val postedAt: Instant, val walletId: String?)

object TransferMatcher {
    const val WINDOW_MINUTES = 5L

    fun pairs(items: List<MatchItem>): List<Pair<MatchItem, MatchItem>> {
        val ins = items.filter { it.direction == Direction.IN }.toMutableList()
        val result = mutableListOf<Pair<MatchItem, MatchItem>>()
        for (out in items.filter { it.direction == Direction.OUT }.sortedBy { it.postedAt }) {
            val match = ins.filter {
                it.amount == out.amount &&
                    (it.walletId == null || out.walletId == null || it.walletId != out.walletId) &&
                    Duration.between(out.postedAt, it.postedAt).abs().toMinutes() <= WINDOW_MINUTES
            }.minByOrNull { Duration.between(out.postedAt, it.postedAt).abs() } ?: continue
            ins.remove(match)
            result += out to match
        }
        return result
    }
}
```
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** `feat(import): transfer matcher`.

### Task 3: Room tables, DAO and migration 6→7

**Files:**
- Create: `app/src/main/java/id/famos/app/core/db/ImportEntities.kt`
- Modify: `app/src/main/java/id/famos/app/core/db/FamosDatabase.kt` (entities list, version 7, `importDao()`, `MIGRATION_6_7`, `MIGRATIONS`)
- Modify: `app/src/main/java/id/famos/app/core/db/LedgerDao.kt` (add `lastCategoryForNote`)
- Test: `app/src/test/java/id/famos/app/core/db/MigrationTest.kt` (add 6→7 case)
- Test: `app/src/test/java/id/famos/app/core/data/ImportDaoTest.kt`

**Interfaces:**
- Consumes: `Direction` (Task 1).
- Produces:
  - `enum class ImportStatus { PENDING, SAVED, DISCARDED, EXPIRED }`
  - `@Entity("import_queue") data class ImportItemEntity(id: String, fingerprint: String, packageName: String, postedAt: Instant, amount: Long, direction: Direction, counterparty: String?, walletId: String?, categoryId: String?, pairId: String?, status: ImportStatus, rawText: String?, transactionId: String?, createdAt: Instant, updatedAt: Instant)` with unique index on `fingerprint`, index on `status`.
  - `@Entity("unparsed_samples") data class UnparsedSampleEntity(id: String, packageName: String, postedAt: Instant, rawText: String, reason: String)`
  - `ImportDao`: `insert(item): Long` (IGNORE, -1 = duplicate), `observePending(): Flow<List<ImportItemEntity>>`, `observePendingCount(): Flow<Int>`, `pending(): List<ImportItemEntity>`, `item(id)`, `byPair(pairId)`, `update(item)`, `finish(ids, status, txId, now)` (clears rawText), `insertSample`, `trimSamples(keep: Int)`, `observeSamples()`, `clearSamples()`, `deleteFinishedBefore(cutoff)`, `expirePendingBefore(cutoff, now)`.
  - `LedgerDao.lastCategoryForNote(note: String, kind: String): String?` newest line category of a non-deleted transaction whose note equals `note` ignoring case and whose category kind matches.

- [ ] **Step 1: Failing tests.** `ImportDaoTest` (Robolectric in-memory db like other DAO tests): duplicate fingerprint insert returns -1; `finish` sets status and clears `rawText`; `trimSamples(50)` keeps the 50 newest; `deleteFinishedBefore` removes SAVED/DISCARDED/EXPIRED only; `expirePendingBefore` turns old PENDING into EXPIRED; `lastCategoryForNote` finds the newest matching category case-insensitively. `MigrationTest`: a v6 database migrates to v7 with both tables present (follow the existing 5→6 case).
- [ ] **Step 2: Run** the two test classes → fail.
- [ ] **Step 3: Implement** entities and DAO (Room annotations in the same style as `ReportEntities.kt`; `Direction`/`ImportStatus` stored by name via existing enum handling or add converters in `Converters.kt` if enums are not yet converted), bump `version = 7`, and add:

```kotlin
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `import_queue` (`id` TEXT NOT NULL, `fingerprint` TEXT NOT NULL, `packageName` TEXT NOT NULL, " +
                "`postedAt` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `direction` TEXT NOT NULL, `counterparty` TEXT, `walletId` TEXT, " +
                "`categoryId` TEXT, `pairId` TEXT, `status` TEXT NOT NULL, `rawText` TEXT, `transactionId` TEXT, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_queue_fingerprint` ON `import_queue` (`fingerprint`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_queue_status` ON `import_queue` (`status`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `unparsed_samples` (`id` TEXT NOT NULL, `packageName` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, " +
                "`rawText` TEXT NOT NULL, `reason` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}
```
Add it to `MIGRATIONS`. The generated schema JSON for v7 must be committed (`app/schemas/...`).
- [ ] **Step 4: Run** the tests → PASS; confirm `app/schemas/id.famos.app.core.db.FamosDatabase/7.json` exists.
- [ ] **Step 5: Commit** `feat(import): import queue and samples tables (db v7)`.

### Task 4: Import settings store

**Files:**
- Create: `app/src/main/java/id/famos/app/core/settings/ImportSettingsStore.kt`
- Modify: `app/src/main/java/id/famos/app/core/di/AppContainer.kt` (datastore `import`, `importSettings`)
- Test: `app/src/test/java/id/famos/app/core/settings/ImportSettingsStoreTest.kt`

**Interfaces:**
- Produces: `data class ImportAppSetting(val enabled: Boolean, val walletId: String?)`; `class ImportSettingsStore(store: DataStore<Preferences>)` with `val apps: Flow<Map<String, ImportAppSetting>>` (key = package name), `suspend fun set(packageName: String, enabled: Boolean, walletId: String?)`, `suspend fun enabledPackages(): Set<String>`.
- Storage: one string preference `apps` = `pkg|enabled|walletId` lines joined by `\n` (no JSON library needed).

- [ ] **Step 1: Failing test:** default empty; `set` then read back; disabling keeps the wallet mapping; `enabledPackages` returns only enabled.
- [ ] **Step 2: Run** → fail. **Step 3: Implement**, wire `val importSettings by lazy { ImportSettingsStore(context.importDataStore) }`. **Step 4: Run** → PASS. **Step 5: Commit** `feat(import): per-app import settings`.

### Task 5: ImportRepository and ImportProcessor

**Files:**
- Create: `app/src/main/java/id/famos/app/core/data/ImportRepository.kt`
- Create: `app/src/main/java/id/famos/app/core/import/ImportProcessor.kt` (package `id.famos.app.core.importing`; `import` is a keyword so use `importing`)
- Modify: `app/src/main/java/id/famos/app/core/di/AppContainer.kt` (`imports`, `importProcessor`)
- Test: `app/src/test/java/id/famos/app/core/data/ImportRepositoryTest.kt`, `app/src/test/java/id/famos/app/core/importing/ImportProcessorTest.kt`

**Interfaces:**
- Consumes: Tasks 1–4; `LedgerRepository.save(TxDraft)`, `LineDraft`, `TxSource.IMPORT`.
- Produces:
  - `data class ImportRow(val id: String, val ids: List<String>, val direction: Direction, val amount: Long, val counterparty: String?, val walletId: String?, val toWalletId: String?, val categoryId: String?, val postedAt: Instant, val isTransfer: Boolean)`
  - `class ImportRepository(db, ledger: LedgerRepository, clock)`: `fun observeRows(): Flow<List<ImportRow>>`, `fun observePendingCount(): Flow<Int>`, `suspend fun row(id: String): ImportRow?`, `suspend fun add(pkg: String, postedAt: Instant, rawText: String, c: ImportCandidate, walletId: String?): Boolean` (false when duplicate; guesses category by `lastCategoryForNote`; runs matcher over pending and writes `pairId`), `suspend fun addSample(pkg, postedAt, rawText, reason)`, `suspend fun markSaved(ids: List<String>, transactionId: String)`, `suspend fun discard(id: String)`, `suspend fun split(id: String)`, `suspend fun saveAllReady(): Int` (saves every row that has wallet and, unless transfer, a category, through the ledger, returns count), `suspend fun cleanup()`, `fun observeSamples()`, `suspend fun clearSamples()`.
  - `class ImportProcessor(settings: ImportSettingsStore, repo: ImportRepository)`: `suspend fun process(packageName: String, title: String, text: String, postedAt: Instant)` — returns Unit; unknown/disabled package → no-op; `Ignored` → no-op; `Unreadable` → `addSample`; `Ok` → `repo.add` with the package's mapped wallet. Any exception is caught and recorded as a sample with reason `error`.
- Fingerprint: SHA-256 hex of `pkg|amount|direction|text|postedAt minute`.

- [ ] **Step 1: Failing tests.** Repository: add stores PENDING and returns true, same fingerprint again returns false and leaves one row; category guessed from an earlier transaction with the same note; opposite OUT/IN 100000 within 5 minutes on different wallets get one shared `pairId` and `observeRows` shows one transfer row; `split` clears the pair; `discard` sets DISCARDED and clears rawText; `saveAllReady` saves rows with a category as ledger transactions with `source == IMPORT`, skips rows without, and a transfer row saves as one TRANSFER with two lines, then marks all its ids SAVED; `markSaved` called twice does not create a second transaction (the second call is a no-op because status is no longer PENDING); `cleanup` deletes old finished rows and expires PENDING older than 60 days. Processor: enabled package with a readable text creates a row on the mapped wallet; disabled package creates nothing and stores no sample; OTP text creates nothing; unreadable text creates a sample; a parser-crashing input (inject a throwing repo) becomes a sample, not an exception.
- [ ] **Step 2: Run** → fail. **Step 3: Implement.** `add` runs in `db.withTransaction`; pairing: after inserting, load `pending()` rows without `pairId`, map to `MatchItem`, call `TransferMatcher.pairs`, and for every pair set the same fresh UUID `pairId` on both. Transfer row direction/wallets: from = OUT item, to = IN item. `saveAllReady` builds `TxDraft(TxType.EXPENSE|INCOME|TRANSFER, date = postedAt in system zone, lines, note = counterparty, source = TxSource.IMPORT)`; EXPENSE amount negative, INCOME positive, TRANSFER `LineDraft(from,null,-amt)` + `LineDraft(to,null,amt)`.
- [ ] **Step 4: Run** → PASS. **Step 5: Commit** `feat(import): import repository and processor`.

### Task 6: Notification listener service and status

**Files:**
- Create: `app/src/main/java/id/famos/app/core/importing/PaymentNotificationService.kt`
- Create: `app/src/main/java/id/famos/app/core/importing/ImportAccess.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/id/famos/app/core/di/AppContainer.kt` (cached enabled set)
- Test: `app/src/test/java/id/famos/app/core/importing/ImportAccessTest.kt`

**Interfaces:**
- Consumes: `ImportProcessor.process` (Task 5), `ImportSettingsStore.apps` (Task 4).
- Produces:
  - `object ImportAccess { fun isGranted(context: Context): Boolean; @Volatile var connected: Boolean; fun requestReconnect(context: Context); fun installedApps(pm: PackageManager): List<InstalledImportApp> }` and `data class InstalledImportApp(val app: ImportApp, val packageName: String)` (an `ImportApp` appears once per installed matching package).
  - `PaymentNotificationService : NotificationListenerService` with `onListenerConnected/Disconnected` setting `ImportAccess.connected`, `onNotificationPosted(sbn)` checking the package against the container's cached enabled set before reading extras, skipping group summaries and its own package, then launching `container.importProcessor.process(...)` on `appScope`.

- [ ] **Step 1: Failing test** for `ImportAccess.installedApps` using Robolectric's `shadowOf(packageManager).installPackage` for `id.co.bri.brimo` and `ovo.id` only: returns exactly those two with correct labels; none installed returns empty.
- [ ] **Step 2: Run** → fail. **Step 3: Implement.** Manifest additions:

```xml
<service
    android:name=".core.importing.PaymentNotificationService"
    android:exported="true"
    android:label="@string/app_name"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService" />
    </intent-filter>
</service>
<queries>
    <package android:name="id.co.bri.brimo" />
    <package android:name="com.gojek.app" />
    <package android:name="id.bmri.livin" />
    <package android:name="id.dana" />
    <package android:name="ovo.id" />
    <package android:name="com.shopee.id" />
    <package android:name="com.btpn.dc" />
</queries>
```
In `onNotificationPosted`: `val pkg = sbn.packageName; if (pkg !in container.enabledImportPackages.value) return`; then read `Notification.EXTRA_TITLE` and `EXTRA_BIG_TEXT ?: EXTRA_TEXT` as strings; skip when `sbn.notification.flags and FLAG_GROUP_SUMMARY != 0`. `container.enabledImportPackages` is a `StateFlow<Set<String>>` from `importSettings.apps` mapped to enabled packages, started in `appScope` with `SharingStarted.Eagerly`.
- [ ] **Step 4: Run** → PASS; `./gradlew :app:assembleDebug -q` compiles. **Step 5: Commit** `feat(import): notification listener service and access helpers`.

### Task 7: Pre-filled quick-add and the review screen

**Files:**
- Modify: `app/src/main/java/id/famos/app/feature/finance/QuickAdd.kt` (`importId` param on VM and sheet)
- Create: `app/src/main/java/id/famos/app/feature/importing/ImportReview.kt`
- Modify: `app/src/main/java/id/famos/app/MainNav.kt` (route `import/review`, `quickAdd` target `import:<id>`, pending badge on the Keuangan tab)
- Modify: `app/src/main/java/id/famos/app/feature/finance/Finance.kt` (card "N transaksi menunggu ›" on top of the Transaksi tab when count > 0)
- Modify: `app/src/main/java/id/famos/app/feature/dashboard/Dashboard.kt` (same card on Beranda, callback `onOpenImport`)
- Test: `app/src/test/java/id/famos/app/ui/ImportReviewFlowTest.kt`

**Interfaces:**
- Consumes: `ImportRepository` (Task 5) via `AppContainer.imports`.
- Produces: `QuickAddViewModel(c, editId, importId: String? = null)` — when `importId` is set it loads `c.imports.row(importId)` and fills type (EXPENSE/INCOME/TRANSFER from `direction`/`isTransfer`), amount, note = counterparty, wallet(s), category, date = `postedAt` local date, and `save` passes `source = TxSource.IMPORT` then calls `c.imports.markSaved(row.ids, txId)`. `QuickAddSheet(session, editId, importId, onDismiss, onSaved)`. `ImportReviewScreen(onBack: () -> Unit, onOpenRow: (String) -> Unit)` with rows, per-row Buang, Pisahkan on transfer rows, and a "Simpan semua yang sudah lengkap" button calling `saveAllReady()` and showing a snackbar "N tersimpan".

- [ ] **Step 1: Failing Compose test** (`ImportReviewFlowTest`, patterned on `FinanceFlowTest`): insert two pending items through `container.imports.add(...)`; open Keuangan → card "2 transaksi menunggu" is shown; open it → both rows listed with signed amounts; tap a row → sheet shows the amount pre-filled, tap "Simpan" once → transaction appears in the Transaksi list and the row disappears from the queue; tap Buang on the other → queue empty state "Tidak ada yang menunggu". Plus: double-tapping Simpan creates one transaction.
- [ ] **Step 2: Run** → fail. **Step 3: Implement** the pieces above (empty state uses `IllustratedEmpty`; rows reuse the transaction row style; signed amounts with `formatSigned` and the income/expense colors). **Step 4: Run** the new test plus `*QuickAdd*` and `*FinanceFlow*` → PASS. **Step 5: Commit** `feat(import): review screen and pre-filled quick add`.

### Task 8: Settings screen for import apps and samples

**Files:**
- Create: `app/src/main/java/id/famos/app/feature/importing/ImportSettings.kt`
- Modify: `app/src/main/java/id/famos/app/MainNav.kt` (routes `import/settings`, `import/samples`)
- Modify: `app/src/main/java/id/famos/app/feature/settings/Settings.kt` (row "Impor notifikasi")
- Test: `app/src/test/java/id/famos/app/ui/ImportSettingsFlowTest.kt`

**Interfaces:**
- Consumes: `ImportAccess`, `ImportSettingsStore`, `ImportRepository.observeSamples/clearSamples`, `LedgerRepository.observeActiveWallets`.
- Produces: `ImportSettingsScreen(onBack, onOpenSamples)` and `ImportSamplesScreen(onBack)`.

- [ ] **Step 1: Failing Compose test:** open Atur → "Impor notifikasi"; without permission the screen shows "Izin akses notifikasi belum aktif" and the button "Buka pengaturan izin"; with a seeded sample the samples screen lists its text and "Hapus semua" empties it; toggling an app switch (with `id.co.bri.brimo` registered in the shadow package manager) stores `enabled = true` in `ImportSettingsStore`; choosing a wallet stores `walletId`.
- [ ] **Step 2: Run** → fail. **Step 3: Implement.** Permission button fires `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`; when granted but `ImportAccess.connected == false` show a warning with "Sambungkan ulang" calling `ImportAccess.requestReconnect`. Each installed app row: label, `Switch`, wallet picker (`WalletChips`). Samples screen: list of package, time and raw text, "Salin" per item (clipboard) and "Hapus semua". **Step 4: Run** → PASS. **Step 5: Commit** `feat(import): import settings and samples screens`.

### Task 9: Cleanup scheduling, docs, version and APK

**Files:**
- Modify: `app/src/main/java/id/famos/app/core/reminder/ReminderRunner.kt` or `FamosApp.kt` (call `container.imports.cleanup()` once per app start in `appScope`)
- Modify: `README.md` (feature, device checklist, Android limits), `docs/firebase-setup.md` (note: no rules change needed)
- Modify: `app/build.gradle.kts` (versionCode 16, versionName 0.10.0)

- [ ] **Step 1:** Add the cleanup call and a test in `ImportRepositoryTest` already covering `cleanup` (Task 5); no new behavior.
- [ ] **Step 2:** README: "Impor notifikasi" section (enable permission, choose apps and wallets, review queue), manual checklist (post a test notification with `adb shell cmd notification post -S bigtext -t 'BRImo' tag 'Pembayaran Rp 25.000 ke Warung berhasil'` only works for the shell package, so the checklist says to make a small real payment instead), and the limit that notifications posted while the service is off cannot be recovered.
- [ ] **Step 3:** Bump version; run `./gradlew :app:testDebugUnitTest :app:assembleRelease -q`; expect 0 failed.
- [ ] **Step 4:** `apksigner verify`, `aapt2 dump badging` shows versionCode 16 / 0.10.0; copy to `dist/famos-0.10.0.apk`.
- [ ] **Step 5:** Commit `feat(import): notification import; v0.10.0`.

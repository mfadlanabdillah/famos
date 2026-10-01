# Monthly Report Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A monthly report per calendar month (summary, last month's notes, what changed, budgets, AI suggestion with one-tap budget actions, decisions, "discussed"), synced notes and review state, day-1 reminder, release 0.8.0.

**Architecture:** Numbers are computed live by a pure `MonthReportCalculator` from one ledger aggregate query plus budgets; only talk outcomes are stored (`month_reviews`, `month_notes`, Room v6, synced like `budget_limits`). AI advice streams through the existing `AiRepository`, a pure `AiActionParser` validates the trailing JSON actions, and the result is saved whole in `month_reviews.ai` with a numbers fingerprint for staleness.

**Tech Stack:** Kotlin, Compose M3, Room (KSP), kotlinx.serialization, OkHttp SSE, Firestore, Robolectric, MockWebServer, Firestore emulator (node).

**Spec:** `docs/superpowers/specs/2026-10-01-famos-monthly-report-design.md`

## Global Constraints

- Calendar months only; month keys are `YearMonth.toString()` ("YYYY-MM").
- Thresholds: what changed = |spent − avg3| ≥ 20% of avg3 AND ≥ Rp100.000; "Baru" when avg3 = 0 and spent ≥ Rp100.000; max 5, sorted by absolute rupiah difference.
- avg3 = mean of M−3..M−1 including zero months.
- Notes 1–200 chars; one document per note; soft delete.
- AI: button-triggered, existing consent; never send transactions, wallet names, transaction notes or note texts; max 3 actions; amount ≤ 3 × avg3 (≤ 3 × spent(M) when avg3 = 0), rounded to Rp10.000; save only on complete stream.
- Performance: report computation < 150 ms with 10,000 transactions.
- UI copy in Indonesian; code, comments, commits in English. Colors only from `FamosTheme.colors`.
- Firestore rules gain `month_reviews`, `month_notes` — release notes must say "publish ulang rules".
- Never `fallbackToDestructiveMigration`; explicit `MIGRATION_5_6`.

## Review Focus

- Report for a month with no transactions at all (fresh install, or navigating far back) — must render summary zeros, hide empty sections, no crash on division by zero.
- Income zero but expenses present — % spent must be null (no "Infinity%"), expense change null when M−1 has no expense.
- AI answer with the JSON fence missing/truncated mid-stream, or the fence appearing before the prose — text shown, no chips, nothing thrown.
- Both phones marking "discussed" or requesting AI at the same time — one whole value wins; no mixed AI fields.
- Deleted category referenced by an old note-less AI action or by spending — skipped silently, no crash.

Each line has a test in the owning task (Task 1: empty month and zero income; Task 2: missing/truncated fence; Task 3: whole-field AI LWW via sync; Task 2: deleted/unknown category).

---

## File Structure

- `core/domain/MonthReport.kt` — pure model + `MonthReportCalculator` + fingerprint.
- `core/ai/AiActionParser.kt` — split prose / JSON, validate actions.
- `core/db/ReportEntities.kt` — `MonthReviewEntity`, `MonthNoteEntity`, `ReportDao`.
- `core/data/ReportRepository.kt` — observe report, notes CRUD, discussed, AI save/apply.
- `core/ai/MonthAdvisor.kt` — builds AI payload, streams, parses, saves.
- `core/reminder/MonthlyReportReminder.kt` — `DailyTask` for the day-1 notification.
- `feature/report/Report.kt` — report screen, note sheet; `feature/finance/Budgets.kt` category detail gets header.
- Modified: `FamosDatabase`, `BackupModels/Manager`, `RemoteMappers`, `SyncSink`, `SyncManager`, `firestore.rules`, `firebase/rules.test.mjs`, `AiRepository`, `AiPrompts`, `ReminderRunner`, `AndroidNotifier`, `MainActivity`, `MainNav`, `AppContainer`, `Finance.kt`, `Dashboard.kt`, `LedgerDao`.

---

### Task 1: MonthReportCalculator

**Files:**
- Create: `app/src/main/java/id/famos/app/core/domain/MonthReport.kt`
- Test: `app/src/test/java/id/famos/app/core/domain/MonthReportCalculatorTest.kt`

**Interfaces:**
- Consumes: `MonthCategoryTotal(month, categoryId, total)` (signed; expense negative), `CategoryEntity`, `CategoryKind`.
- Produces:
  ```kotlin
  data class ReportSummary(val income: Long, val expense: Long, val remainder: Long, val spentPercent: Int?, val expenseChangePercent: Int?)
  data class CategoryChange(val categoryId: String, val spent: Long, val lastMonth: Long, val avg3: Long, val isNew: Boolean) { val diff: Long; val changePercent: Int? }
  data class ReportNumbers(val month: YearMonth, val summary: ReportSummary, val changes: List<CategoryChange>, val spentByCategory: Map<String, Long>, val avg3ByCategory: Map<String, Long>, val lastMonthByCategory: Map<String, Long>, val fingerprint: String)
  object MonthReportCalculator { fun compute(month: YearMonth, totals: List<MonthCategoryTotal>, kinds: Map<String, CategoryKind>): ReportNumbers; fun fingerprint(income: Long, expense: Long, byCategory: Map<String, Long>): String; const val MIN_DIFF = 100_000L; const val MIN_PERCENT = 20 }
  ```

- [ ] **Step 1: Write failing tests**

```kotlin
class MonthReportCalculatorTest {
    private val sep = YearMonth.of(2026, 9)
    private val kinds = mapOf("food" to CategoryKind.EXPENSE, "fun" to CategoryKind.EXPENSE, "shop" to CategoryKind.EXPENSE, "salary" to CategoryKind.INCOME)
    private fun t(m: String, c: String, v: Long) = MonthCategoryTotal(m, c, v)

    @Test fun summaryAndChanges() {
        val totals = listOf(
            t("2026-06", "shop", -2_000_000), t("2026-07", "shop", -2_100_000), t("2026-08", "shop", -2_200_000), t("2026-09", "shop", -2_900_000),
            t("2026-06", "food", -1_000_000), t("2026-07", "food", -1_000_000), t("2026-08", "food", -1_000_000), t("2026-09", "food", -1_100_000),
            t("2026-09", "fun", -300_000),
            t("2026-08", "salary", 10_000_000), t("2026-09", "salary", 12_500_000),
        )
        val r = MonthReportCalculator.compute(sep, totals, kinds)
        assertEquals(12_500_000, r.summary.income)
        assertEquals(4_300_000, r.summary.expense)
        assertEquals(8_200_000, r.summary.remainder)
        assertEquals(34, r.summary.spentPercent)
        assertEquals(34, r.summary.expenseChangePercent) // 3_200_000 -> 4_300_000
        assertEquals(listOf("shop", "fun"), r.changes.map { it.categoryId }) // food +10% not shown
        assertTrue(r.changes.single { it.categoryId == "fun" }.isNew)
        assertEquals(2_100_000, r.changes.first().avg3)
    }

    @Test fun emptyMonthAndZeroIncome() {
        val r = MonthReportCalculator.compute(sep, emptyList(), kinds)
        assertEquals(ReportSummary(0, 0, 0, null, null), r.summary)
        assertTrue(r.changes.isEmpty())
        val r2 = MonthReportCalculator.compute(sep, listOf(t("2026-09", "food", -50_000)), kinds)
        assertNull(r2.summary.spentPercent)
        assertNull(r2.summary.expenseChangePercent)
    }

    @Test fun smallRupiahChangeIgnoredAndMaxFive() {
        val many = (1..7).flatMap { i -> listOf(t("2026-08", "c$i", -100_000), t("2026-09", "c$i", -(100_000 + i * 200_000L))) }
        val k = (1..7).associate { "c$it" to CategoryKind.EXPENSE }
        val r = MonthReportCalculator.compute(sep, many + t("2026-09", "tiny", -60_000), k + ("tiny" to CategoryKind.EXPENSE))
        assertEquals(listOf("c7", "c6", "c5", "c4", "c3"), r.changes.map { it.categoryId })
    }

    @Test fun fingerprintStableAndOrderIndependent() {
        val a = MonthReportCalculator.fingerprint(1, 2, linkedMapOf("a" to 1L, "b" to 2L))
        val b = MonthReportCalculator.fingerprint(1, 2, linkedMapOf("b" to 2L, "a" to 1L))
        assertEquals(a, b)
        assertEquals(16, a.length)
        assertNotEquals(a, MonthReportCalculator.fingerprint(1, 3, mapOf("a" to 1L, "b" to 2L)))
    }
}
```

- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*MonthReportCalculatorTest'` — expect compile failure.
- [ ] **Step 3: Implement**

```kotlin
object MonthReportCalculator {
    const val MIN_DIFF = 100_000L
    const val MIN_PERCENT = 20
    const val MAX_CHANGES = 5

    fun compute(month: YearMonth, totals: List<MonthCategoryTotal>, kinds: Map<String, CategoryKind>): ReportNumbers {
        val key = month.toString(); val prev = month.minusMonths(1).toString()
        val window = (1..3).map { month.minusMonths(it.toLong()).toString() }.toSet()
        fun expenseOf(m: String) = totals.filter { it.month == m && kinds[it.categoryId] == CategoryKind.EXPENSE }.associate { it.categoryId to -it.total }
        fun incomeOf(m: String) = totals.filter { it.month == m && kinds[it.categoryId] == CategoryKind.INCOME }.sumOf { it.total }
        val spent = expenseOf(key); val last = expenseOf(prev)
        val avg3 = totals.filter { it.month in window && kinds[it.categoryId] == CategoryKind.EXPENSE }
            .groupBy { it.categoryId }.mapValues { (_, l) -> -l.sumOf { it.total } / 3 }
        val income = incomeOf(key); val expense = spent.values.sum(); val lastExpense = last.values.sum()
        val summary = ReportSummary(
            income, expense, income - expense,
            spentPercent = if (income > 0) (expense * 100 / income).toInt() else null,
            expenseChangePercent = if (lastExpense > 0) (((expense - lastExpense) * 100.0 / lastExpense).roundToInt()) else null,
        )
        val changes = (spent.keys + avg3.keys).map { id -> CategoryChange(id, spent[id] ?: 0, last[id] ?: 0, avg3[id] ?: 0, isNew = (avg3[id] ?: 0) == 0L) }
            .filter { c -> abs(c.diff) >= MIN_DIFF && (c.isNew || abs(c.diff) * 100 >= c.avg3 * MIN_PERCENT) }
            .sortedByDescending { abs(it.diff) }.take(MAX_CHANGES)
        return ReportNumbers(month, summary, changes, spent, avg3, last, fingerprint(income, expense, spent))
    }

    fun fingerprint(income: Long, expense: Long, byCategory: Map<String, Long>): String {
        val canonical = "$income|$expense|" + byCategory.toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" }
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    }
}
// CategoryChange: val diff get() = spent - avg3; val changePercent get() = if (avg3 > 0) ((diff * 100.0) / avg3).roundToInt() else null
```

- [ ] **Step 4: Run tests — PASS.**
- [ ] **Step 5: Commit** `feat(report): month report calculator with changes and fingerprint`

### Task 2: AiActionParser

**Files:**
- Create: `app/src/main/java/id/famos/app/core/ai/AiActionParser.kt`
- Test: `app/src/test/java/id/famos/app/core/ai/AiActionParserTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable data class BudgetAction(val categoryId: String, val amount: Long, val reason: String = "")
  data class ParsedAdvice(val prose: String, val actions: List<BudgetAction>)
  object AiActionParser {
      fun visibleProse(streamed: String): String  // text before the first ```json fence, trimmed
      fun parse(full: String, expenseCategories: Set<String>, avg3: Map<String, Long>, spent: Map<String, Long>, nextLimits: Map<String, Long>): ParsedAdvice
  }
  ```

- [ ] **Step 1: Failing tests**

```kotlin
class AiActionParserTest {
    private val cats = setOf("food", "shop")
    private val avg = mapOf("food" to 1_000_000L, "shop" to 2_000_000L)
    private fun p(s: String, next: Map<String, Long> = emptyMap()) = AiActionParser.parse(s, cats, avg, mapOf("food" to 1_200_000L), next)

    @Test fun validActionsRoundedAndProseSplit() {
        val r = p("## Ringkasan\nOke.\n```json\n{\"actions\":[{\"categoryId\":\"food\",\"amount\":1234567,\"reason\":\"naik\"}]}\n```")
        assertEquals("## Ringkasan\nOke.", r.prose)
        assertEquals(listOf(BudgetAction("food", 1_240_000, "naik")), r.actions)
    }
    @Test fun brokenOrMissingJsonGivesProseOnly() {
        assertEquals(emptyList<BudgetAction>(), p("Teks saja").actions)
        assertEquals("Teks", p("Teks\n```json\n{\"actions\":[{\"categ").prose)
        assertEquals(emptyList<BudgetAction>(), p("Teks\n```json\n{\"actions\":[{\"categ").actions)
    }
    @Test fun invalidActionsDropped() {
        val json = """{"actions":[{"categoryId":"salary","amount":5000000},{"categoryId":"ghost","amount":100000},{"categoryId":"food","amount":9000000},{"categoryId":"food","amount":0},{"categoryId":"shop","amount":1500000}]}"""
        assertEquals(listOf("shop"), p("x\n```json\n$json\n```").actions.map { it.categoryId })
    }
    @Test fun equalToCurrentLimitDroppedAndMaxThree() {
        val json = """{"actions":[{"categoryId":"food","amount":1000000},{"categoryId":"shop","amount":1000000},{"categoryId":"shop","amount":1100000},{"categoryId":"food","amount":900000},{"categoryId":"shop","amount":1200000}]}"""
        val r = p("x\n```json\n$json\n```", next = mapOf("food" to 1_000_000L))
        assertEquals(3, r.actions.size)
        assertTrue(r.actions.none { it.categoryId == "food" && it.amount == 1_000_000L })
    }
    @Test fun visibleProseHidesFenceWhileStreaming() {
        assertEquals("Halo", AiActionParser.visibleProse("Halo\n```js"))
        assertEquals("Halo", AiActionParser.visibleProse("Halo\n``"))
    }
}
```

- [ ] **Step 2: Run — fails.**
- [ ] **Step 3: Implement**

```kotlin
object AiActionParser {
    private const val FENCE = "```json"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    @Serializable private data class Payload(val actions: List<BudgetAction> = emptyList())

    /** Prose shown while streaming: cut at the fence, or at a trailing partial fence ("`", "``", "```j"…). */
    fun visibleProse(streamed: String): String {
        val i = streamed.indexOf("```")
        val cut = if (i >= 0) streamed.substring(0, i) else streamed.trimEnd('`')
        return cut.trim()
    }

    fun parse(full: String, expenseCategories: Set<String>, avg3: Map<String, Long>, spent: Map<String, Long>, nextLimits: Map<String, Long>): ParsedAdvice {
        val prose = visibleProse(full)
        val start = full.indexOf(FENCE)
        if (start < 0) return ParsedAdvice(prose, emptyList())
        val body = full.substring(start + FENCE.length).substringBefore("```").trim()
        val raw = runCatching { json.decodeFromString(Payload.serializer(), body).actions }.getOrDefault(emptyList())
        val actions = raw.asSequence()
            .filter { it.categoryId in expenseCategories && it.amount > 0 }
            .map { it.copy(amount = roundUp(it.amount)) }
            .filter { a -> val base = avg3[a.categoryId]?.takeIf { it > 0 } ?: spent[a.categoryId] ?: 0; base > 0 && a.amount <= base * 3 }
            .filter { nextLimits[it.categoryId] != it.amount }
            .distinctBy { it.categoryId to it.amount }
            .take(3).toList()
        return ParsedAdvice(prose, actions)
    }

    private fun roundUp(v: Long) = (v + 9_999) / 10_000 * 10_000
}
```
(Note: test `validActionsRoundedAndProseSplit` expects 1_234_567 → 1_240_000, i.e. round up.)

- [ ] **Step 4: PASS.**  **Step 5: Commit** `feat(report): AI action parser with validation`

### Task 3: Data, repository, sync, backup, rules

**Files:**
- Create: `core/db/ReportEntities.kt`, `core/data/ReportRepository.kt`
- Modify: `core/db/FamosDatabase.kt` (v6, entities, `reportDao()`, `MIGRATION_5_6`), `core/db/LedgerDao.kt` (`observeMonthCategoryTotals`, `topRowsForCategory`), `core/sync/RemoteMappers.kt`, `core/sync/SyncSink.kt` (`SyncedWrites.review/note`), `core/sync/SyncManager.kt`, `core/backup/BackupModels.kt`, `core/backup/BackupManager.kt` (SCHEMA_VERSION 5), `core/di/AppContainer.kt`, `firestore.rules`, `firebase/rules.test.mjs`
- Test: `core/data/ReportRepositoryTest.kt`, `core/sync/ReportSyncTest.kt`, extend `core/db/MigrationTest.kt`, `core/backup/BackupManagerTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable @Entity("month_reviews") data class MonthReviewEntity(@PrimaryKey val id: String /*YYYY-MM*/, @Contextual val discussedAt: Instant? = null, val discussedBy: String? = null, val ai: String? = null, @Contextual val createdAt: Instant, @Contextual val updatedAt: Instant, @Contextual val deletedAt: Instant? = null, val updatedBy: String? = null, val updatedByName: String? = null)
  @Serializable @Entity("month_notes", indices=[Index("month")]) data class MonthNoteEntity(@PrimaryKey val id: String, val month: String, val text: String, val achieved: Boolean? = null, val authorName: String? = null, createdAt, updatedAt, deletedAt, updatedBy, updatedByName)
  @Serializable data class SavedAdvice(val prose: String, val actions: List<BudgetAction>, val fingerprint: String, val model: String, val createdAt: String)
  data class MonthReport(val numbers: ReportNumbers, val categories: Map<String, CategoryEntity>, val budgets: List<BudgetRow>, val lastNotes: List<MonthNoteEntity>, val notes: List<MonthNoteEntity>, val review: MonthReviewEntity?, val advice: SavedAdvice?, val nextLimits: Map<String, Long>) { val adviceStale: Boolean; val hasData: Boolean }
  class ReportRepository(db, clock, sync, budgets: BudgetRepository) {
      fun today(): LocalDate
      fun observe(month: YearMonth): Flow<MonthReport>
      suspend fun numbers(month: YearMonth): ReportNumbers
      suspend fun hasTransactions(month: YearMonth): Boolean
      suspend fun addNote(month: YearMonth, text: String, author: String?)   // throws LedgerException("Catatan 1–200 karakter")
      suspend fun editNote(id: String, text: String)
      suspend fun deleteNote(id: String)
      suspend fun setAchieved(id: String, achieved: Boolean?)
      suspend fun setDiscussed(month: YearMonth, by: String?)    // null by = undo
      suspend fun saveAdvice(month: YearMonth, advice: SavedAdvice)
      suspend fun applyAction(month: YearMonth, action: BudgetAction)  // budgets.setLimit(cat, month+1, amount, false)
      fun observeUndiscussed(month: YearMonth): Flow<Boolean>  // true when month has tx and review not discussed
  }
  ReportDao: observeReview(id), review(id), upsertReview, observeNotes(month), note(id), upsertNote, allReviews, allNotes, insertReviews, insertNotes, clearReviews, clearNotes
  LedgerDao: fun observeMonthCategoryTotals(from, to): Flow<List<MonthCategoryTotal>>; suspend fun countInRange(from, to): Int; suspend fun topRowsForCategory(categoryId, from, to, limit): List<TransactionRow>
  SyncCollection.MONTH_REVIEWS("month_reviews"), MONTH_NOTES("month_notes")
  ```

- [ ] **Step 1: Failing tests** — `ReportRepositoryTest` (in-memory db, fixed clock 2026-10-01):
  - `observeBuildsReport`: seed expenses in Jun–Sep for cat-groceries/cat-food, budget for Sep; `observe(sep).first()` has summary expense, a change for groceries, budget row, `hasData` true.
  - `notesFlowAcrossMonths`: `addNote(sep, "Nabung 2 jt", "Rina")` → `observe(oct).first().lastNotes.single().text == "Nabung 2 jt"`; `setAchieved` true reflected; `deleteNote` hides it; `addNote(sep, "")` and 201 chars throw.
  - `discussedAndUndo`: `observeUndiscussed(sep)` true → `setDiscussed(sep, "Rina")` → false and review.discussedBy == "Rina" → `setDiscussed(sep, null)` → true.
  - `adviceStaleAfterNewTransaction`: save advice with current fingerprint → `adviceStale` false; add a Sep expense → true.
  - `applyActionSetsNextMonthBudget`: `applyAction(sep, BudgetAction("cat-food", 1_500_000))` → `budgets.limitFor("cat-food", oct) == 1_500_000` and `observe(sep).first().nextLimits["cat-food"] == 1_500_000`.
  - `emptyMonth`: `observe(YearMonth.of(2020,1)).first()` has `hasData == false`, zero summary.
- `ReportSyncTest` (two `SyncTestDevice`s like `BudgetSyncTest`): note from A appears on B; B `setDiscussed` → A `observeUndiscussed` false after `a.sync.syncOnce()`; advice saved on A readable on B; A and B both save different advice offline, both online and sync → both devices hold the same whole `SavedAdvice` (one of the two, never mixed).
- `MigrationTest`: add `migrate5To6` creating both tables (follow existing migration test pattern).
- `BackupManagerTest`: round trip includes a review and a note.
- [ ] **Step 2: Run — fails.**
- [ ] **Step 3: Implement**
  - Entities + DAO as in Interfaces; `MIGRATION_5_6`:
    ```sql
    CREATE TABLE IF NOT EXISTS `month_reviews` (`id` TEXT NOT NULL, `discussedAt` INTEGER, `discussedBy` TEXT, `ai` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `updatedBy` TEXT, `updatedByName` TEXT, PRIMARY KEY(`id`))
    CREATE TABLE IF NOT EXISTS `month_notes` (`id` TEXT NOT NULL, `month` TEXT NOT NULL, `text` TEXT NOT NULL, `achieved` INTEGER, `authorName` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `updatedBy` TEXT, `updatedByName` TEXT, PRIMARY KEY(`id`))
    CREATE INDEX IF NOT EXISTS `index_month_notes_month` ON `month_notes` (`month`)
    ```
  - `observe(month)`: `combine(ledger.observeMonthCategoryTotals(month.minusMonths(3).atDay(1), month.atEndOfMonth()), ledger.observeCategories(), budgets.observeMonth(month), dao.observeNotes(month.minusMonths(1).toString()), dao.observeNotes(month.toString()), dao.observeReview(month.toString()), budgetDao.observeLimits(month.plusMonths(1).toString()))` (nest two `combine`s since >5 flows) → `MonthReport`. `advice` decoded from `review.ai` with `runCatching`. `adviceStale = advice != null && advice.fingerprint != numbers.fingerprint`. `hasData = summary.income != 0L || summary.expense != 0L`.
  - Writes go through `SyncedWrites.review(e)` / `SyncedWrites.note(e)` (copy of `budget(e)` with `reportDao`).
  - `RemoteMappers.toRemote(MonthReviewEntity)` = `discussedAt` (ISO string or null), `discussedBy`, `ai` + meta; `review(id, m)`; same for notes (`month`, `text`, `achieved`, `authorName`).
  - `SyncManager`: uploadAll loops over `allReviews()`/`allNotes()`; apply branch per collection like `BUDGETS`.
  - Backup: `BackupData.monthReviews`, `monthNotes` default `emptyList()`; export/clear/insert; `SCHEMA_VERSION = 5` with comment "5: monthly reviews and notes".
  - `firestore.rules`: add `'month_reviews', 'month_notes'` to the collection list; `rules.test.mjs`: member can write/read both, non-member denied.
  - `AppContainer`: `val reports by lazy { ReportRepository(db, clock, sync, budgets) }`.
- [ ] **Step 4: Run** unit tests + `cd firebase && npm test` — PASS.
- [ ] **Step 5: Commit** `feat(report): reviews and notes (room v6), repository, sync, rules, backup v5`

### Task 4: AI month advice

**Files:**
- Create: `core/ai/MonthAdvisor.kt`
- Modify: `core/ai/AiRepository.kt` (add `fun stream(system: String, user: String): Flow<String>` using `ready()`; expose `suspend fun model(): String`), `core/ai/AiPrompts.kt` (`MONTH_REQUEST`), `core/di/AppContainer.kt`
- Test: `core/ai/MonthAdvisorTest.kt` (MockWebServer SSE like `AiRepositoryTest`)

**Interfaces:**
- Consumes: `ReportRepository.numbers/observe/saveAdvice`, `AiActionParser`, `AiRepository.stream`.
- Produces: `class MonthAdvisor(ai: AiRepository, reports: ReportRepository, db: FamosDatabase, clock: Clock) { fun advise(month: YearMonth): Flow<String> /* emits visible prose */ ; fun payload(report: MonthReport): String }`

- [ ] **Step 1: Failing tests**
  - `savesWholeAdviceOnComplete`: SSE chunks "## Ringkasan\\nNaik.", "\\n```json\\n{\\\"actions\\\":[{\\\"categoryId\\\":\\\"cat-food\\\",\\\"amount\\\":1500000}]}\\n```"; collect → last emitted == "## Ringkasan\nNaik."; `observe(sep).first().advice!!.actions.single().amount == 1_500_000`; fingerprint equals numbers fingerprint.
  - `stopSavesNothing`: collect `take(1)` → advice null.
  - `payloadExcludesPrivateText`: seed a transaction note "rahasia", wallet "BCA Pribadi", a month note "Nabung 2 jt"; `payload` does not contain any of them, contains `"notesAchieved"` and `"cat-food"`.
- [ ] **Step 2: fails. Step 3: Implement**
  - Payload (kotlinx `@Serializable` `MonthAdvicePayload(month, income, expense, remainder, categories: List<CatLine(id, name, spent, lastMonth, avg3, budget: Long?, nextBudget: Long?)>, changes: List<String /*ids*/>, notesAchieved: Int, notesTotal: Int)`).
  - `AiPrompts.MONTH_REQUEST`: Indonesian instructions: sections `## Ringkasan`, `## Yang perlu diperhatikan`, `## Saran` (2–4 points), then exactly one ```json block `{"actions":[{"categoryId":"…","amount":123,"reason":"…"}]}` with at most 3 budget changes for next month, using only category ids from the data, or `{"actions":[]}`.
  - `advise`: `ai.stream(AiPrompts.SYSTEM, AiPrompts.monthMessage(payload) )` → accumulate, `emit(AiActionParser.visibleProse(acc))`; after completion parse with expense ids, avg3, spent, nextLimits; blank prose → `AiException(EMPTY_ANSWER)`; `reports.saveAdvice(month, SavedAdvice(...))`.
  - `AppContainer`: `val monthAdvisor by lazy { MonthAdvisor(ai, reports, db, clock) }`.
- [ ] **Step 4: PASS. Step 5: Commit** `feat(report): AI month advice with validated budget actions`

### Task 5: Day-1 reminder

**Files:**
- Create: `core/reminder/MonthlyReportReminder.kt`
- Modify: `core/reminder/ReminderRunner.kt` (`fun interface DailyTask { suspend fun run(today: LocalDate) }`, constructor param `tasks: List<DailyTask> = emptyList()`, run after posting sources inside the lock), `core/reminder/AndroidNotifier.kt` (`postReport(month: YearMonth)`, channel `report` "Laporan bulanan", extra `OPEN_REPORT = "report"` + `EXTRA_MONTH`), `MainActivity.kt` (`DeepLink.reportMonth: String?`), `core/di/AppContainer.kt`
- Test: `core/reminder/MonthlyReportReminderTest.kt`

**Interfaces:**
- Produces: `class MonthlyReportReminder(db: FamosDatabase, reports: ReportRepository, post: (YearMonth) -> Unit) : DailyTask`; `DeepLink(refType, refId, budget = false, reportMonth: String? = null)`.

- [ ] **Step 1: Failing tests**: on 2026-10-01 with a Sep transaction → posts Sep once (second run no post: notification log `report-2026-09`/2026-10-01); on 2026-10-02 after a missed day 1 (no log) → still posts (catch-up within the first 7 days); on 2026-10-08 → nothing; Sep without transactions → nothing.
- [ ] **Step 2: fails. Step 3: Implement**: if `today.dayOfMonth <= 7`, `prev = YearMonth.from(today).minusMonths(1)`, refId `report-$prev`, dueDate `today.withDayOfMonth(1)`; skip when the log has any entry with that refId and dueDate (`notificationLogDao().firedFor(refId, dueDate)` — add query `SELECT COUNT(*) … WHERE refId = :refId AND dueDate = :dueDate`), or when `!reports.hasTransactions(prev)`; else `post(prev)` and insert the log row with `firedOn = today`. Ensure `logDao.prune` keeps 60 days (fine).
- [ ] **Step 4: PASS** (plus existing reminder tests). **Step 5: Commit** `feat(report): day-1 report reminder and deep link`

### Task 6: Report UI and entry points

**Files:**
- Create: `feature/report/Report.kt` (`ReportViewModel`, `ReportScreen(month, onBack, onOpenCategory)`, `NoteSheet`)
- Modify: `feature/finance/Budgets.kt` (`CategoryTransactionsScreen` → header card with spent, vs last month, vs avg3, top 5 contributors), `feature/finance/Finance.kt` (`MonthCard` gets "📊 Laporan ›" → `onOpenReport(month)`; `FinanceScreen` param `onOpenReport: (YearMonth) -> Unit`), `feature/dashboard/Dashboard.kt` (`ReportCard` when `reports.observeUndiscussed(prev)`; param `onOpenReport: (YearMonth) -> Unit`), `MainNav.kt` (routes `report/{month}`, `category-month/{categoryId}/{month}`, replace `category-tx`; deep link `reportMonth`)
- Test: `ui/ReportFlowTest.kt`

**Interfaces:**
- Consumes: `ReportRepository`, `MonthAdvisor.advise`, `AiActionParser`, `budgetStatusText/overText/budgetColor`, `PaceBar`, `IllustratedEmpty`, `PrimaryButton`, `monthLabel`, `famosViewModel`.

- [ ] **Step 1: Failing UI test** (Robolectric, `TestFamosApp`, fake AI via MockWebServer configured through `AiSettingsStore`+`SecretStore` in container, consent true):
  - Seed last month expenses; Keuangan → Transaksi → ‹ to last month → "📊 Laporan ›" → wait "YANG BERUBAH".
  - "+ Tulis catatan" → type "Nabung 2 jt" → "Simpan" → text visible.
  - "✨ Minta saran AI" → wait "Terapkan: Makan Rp1.500.000" → tap → wait "✓ Diterapkan"; assert `budgets.limitFor("cat-food", month+1) == 1_500_000`.
  - "✓ Sudah dibahas" → wait "Dibahas oleh".
- [ ] **Step 2: fails. Step 3: Implement** the screen per spec §1/§4:
  - Header TopAppBar "Laporan {monthLabel}" with back and ‹ › (state in VM `month: MutableStateFlow`), ⋮ menu "Batalkan tanda dibahas" when discussed.
  - Hero card (gradient): "Sisa"/"Minus", ▲ masuk ▼ keluar, "% terpakai", "vs {bulan lalu}: keluar −6% 👍 / +12%"; current month shows "Sementara · sampai {formatDate(today)}".
  - Sections with `SectionHeader`: "CATATAN BULAN LALU" (rows with ✓/✗ toggles cycling null→true→false→null), "YANG BERUBAH" (rows tap → `onOpenCategory`; "Baru" label; empty → "Pola belanja stabil 👍"), "ANGGARAN" (rows using `overText`/"Sisa"), "SARAN AI" (button / streaming text via `MarkdownText` already used by AI screen / saved prose + stale banner "Data berubah sejak saran dibuat · Minta ulang" + action chips "Terapkan: {name} {Rp}" or "✓ Diterapkan" when `nextLimits[cat] == amount`; consent dialog reused from AI screen when `ConsentRequiredException`), "KEPUTUSAN {NEXT MONTH}" (notes, long-press edit/delete, "+ Tulis catatan"), bottom `PrimaryButton("✓ Sudah dibahas")` or "Dibahas oleh {name} · {date}".
  - Hide empty sections except "Yang berubah"; when `!hasData` show `IllustratedEmpty(EMPTY_HISTORY, "Belum ada transaksi di {bulan}")` and still notes/decisions.
  - `NoteSheet`: ModalBottomSheet with `OutlinedTextField` (max 200, counter), "Simpan"; use `collectAsState` inside the sheet.
  - Category detail header: new `CategoryMonthViewModel` reading `reports.numbers(month)` and `ledger.topRowsForCategory(id, from, to, 5)`.
  - Dashboard `ReportCard`: "📊 Laporan {bulan lalu} siap · Buka" shown when undiscussed.
- [ ] **Step 4: PASS** whole suite. **Step 5: Commit** `feat(report): report screen, notes, AI actions, entry points`

### Task 7: Performance, screenshots, release 0.8.0

**Files:**
- Modify: `core/db/LedgerPerformanceTest.kt` (add report timing), `ui/ScreenshotTour.kt` (report + category detail, seed a note and saved advice), `app/build.gradle.kts` (versionCode 9, versionName "0.8.0"), `README.md`, `docs/firebase-setup.md`

- [ ] **Step 1:** Perf test: with the existing 10k-transaction fixture, measure `reports.observe(month).first()` after warm-up; assert < 150 ms.
- [ ] **Step 2:** Screenshot tour shots `13-laporan`, `14-kategori-detail` (light + dark); review images.
- [ ] **Step 3:** Version bump; README feature paragraph "Laporan bulanan", spec link, `dist/famos-0.8.0.apk`, checklist lines (tanggal 1 notifikasi, catatan sinkron, Terapkan saran, publish ulang rules); `docs/firebase-setup.md` "Update 0.8.0 (Laporan bulanan)".
- [ ] **Step 4:** Full unit tests, `cd firebase && npm test`, `./gradlew :app:assembleRelease`, apksigner verify, aapt badging 0.8.0/9, `default_web_client_id` present, copy `dist/famos-0.8.0.apk`.
- [ ] **Step 5: Commit** `feat(report): perf check, screenshot tour; chore: v0.8.0` (exclude firebase/package-lock.json, .agents/, .claude/, .pi/, .commandcode/, skills-lock.json).

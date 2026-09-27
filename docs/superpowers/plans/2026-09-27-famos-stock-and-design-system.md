# FamOS Stock Module + Design System Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add refill-cycle based consumable stock tracking with reminders, and restyle the whole app with the "C — Berani & ceria" design system including dark mode.

**Architecture:** Stock is a new feature package plus a `StockReminderSource`; the reminder engine only learns per-item leads. Pure `StockCalculator` holds all rules. The design system lives in `core/ui/theme` (tokens, `FamosColors` CompositionLocal) and `core/ui/components`; screens consume only tokens.

**Tech Stack:** same as MVP (Kotlin, Compose M3, Room + KSP, DataStore, WorkManager, Robolectric).

**Spec:** `docs/superpowers/specs/2026-09-27-famos-stock-and-design-system-design.md`

## Global Constraints

- Room version 2 with explicit `MIGRATION_1_2`; never destructive migration.
- Backup `SCHEMA_VERSION = 2`; v1 backups must still import.
- Stock leads {3, 1, 0}; asset/bill leads stay {7, 3, 1, 0}; overdue reminds daily.
- No hex colors in feature screens; only tokens / `FamosTheme.colors`.
- Dynamic color off; `themeMode` SYSTEM (default) / LIGHT / DARK.
- UI copy Indonesian.

## Review Focus

1. Upgrading an installed v1 database must keep assets, bills, records — `MigrationTest` (Task 3).
2. Importing an old v1 backup zip after the upgrade must work — `BackupManagerTest.importsV1Backup` (Task 4).
3. Refilling twice on the same day must not produce a 0-day interval that collapses the estimate — `StockCalculatorTest.ignoresZeroGaps` (Task 2).
4. Deleting the latest refill record must move `lastRefillDate` back — `StockRepositoryTest` (Task 3).
5. A stock item 7 days from empty must not notify (only 3/1/0) — `ReminderPlannerTest.perItemLeads` (Task 1).

---

### Task 1: Per-item reminder leads
**Files:** Modify `core/reminder/DueItem.kt`, `ReminderPlanner.kt`, `core/domain/RefType.kt` (add STOCK), `AndroidNotifier.kt` (stock wording, when branches). Test: `ReminderPlannerTest.kt`.
**Interfaces:** `data class DueItem(..., val leads: Set<Long> = ReminderPlanner.DEFAULT_LEADS)`; `ReminderPlanner.DEFAULT_LEADS`; `STOCK_LEADS = setOf(3L, 1L, 0L)`.
- [ ] Failing test: item with `STOCK_LEADS` at +7 not selected, at +3 selected, at −2 selected.
- [ ] Implement; fix exhaustive `when` on RefType across code (MainNav deep link, dashboard icon).
- [ ] Tests pass; commit `feat: per-item reminder leads`.

### Task 2: StockCalculator
**Files:** Create `core/domain/StockCalculator.kt`. Test `StockCalculatorTest.kt`.
**Interfaces:**
```kotlin
enum class IntervalSource { HISTORY, ESTIMATE }
enum class UsageLevel { OK, LOW, EMPTY }
data class StockStatus(val intervalDays: Int, val source: IntervalSource, val historyCount: Int,
  val estimatedEmpty: LocalDate, val effectiveDue: LocalDate, val usage: Float, val level: UsageLevel)
object StockCalculator {
  fun intervalDays(refillDates: List<LocalDate>, estimateDays: Int): Pair<Int, IntervalSource>
  fun status(lastRefillDate: LocalDate, refillDates: List<LocalDate>, estimateDays: Int, snoozedUntil: LocalDate?, today: LocalDate): StockStatus
}
```
- [ ] Failing tests: no history → estimate; gaps [10,14,12,20] → mean of last 3 = 15; rounding 13.5 → 14 (HALF_UP); zero gaps ignored; snooze moves `effectiveDue` only; usage clamps to 1; levels OK/LOW/EMPTY thresholds.
- [ ] Implement; pass; commit `feat: stock calculator`.

### Task 3: Stock storage, migration, repository, reminder source
**Files:** Modify `core/db/Entities.kt` (StockItemEntity), `Daos.kt` (StockDao; RecordDao `stockRefillDates(refId)`), `FamosDatabase.kt` (version 2, `MIGRATION_1_2`), `app/build.gradle.kts` (test assets = schemas). Create `core/data/StockRepository.kt`, `core/reminder/StockReminderSource.kt`; modify `AppContainer.kt`, `RecordRepository.softDelete` (recompute stock lastRefillDate). Tests: `StockRepositoryTest.kt`, `MigrationTest.kt`.
**Interfaces:** `StockRepository(db, clock)`: `observeAll()`, `observe(id)`, `get(id)`, `create(item)` (inserts initial record), `update(item)`, `softDelete(id)`, `status(item): StockStatus`, `refill(id, date, amount?, note?)`, `snooze(id, days)`, `observeRefillDates()`.
- [ ] Failing tests: create inserts initial record; refill updates lastRefillDate & clears snooze; snooze sets date; deleting latest refill record rolls lastRefillDate back; migration 1→2 keeps bill row and stock table queryable.
- [ ] Implement; pass; commit `feat: stock storage and migration`.

### Task 4: Backup v2
**Files:** Modify `BackupModels.kt`, `BackupManager.kt`. Test `BackupManagerTest.kt`.
- [ ] Failing tests: round trip includes stock items; v1 manifest+data without `stockItems` imports; schemaVersion 3 rejected.
- [ ] Implement; pass; commit `feat: backup schema v2 with stock`.

### Task 5: Design system foundation
**Files:** Create `core/ui/theme/Tokens.kt`, `FamosColors.kt`, `Type.kt`, `Theme.kt` (replace old `core/ui/Theme.kt`); `core/ui/components/*.kt` (HeroCard, CategoryChip, StatusCard, UsageBar, Buttons, GradientFab, move EmptyState/WarningBanner/SectionHeader). Modify `SettingsStore` (`themeMode`), `MainActivity` (theme from settings). Test: `SettingsStoreTest` for themeMode default SYSTEM and persistence; `CategoryColorsTest` mapping RefType → category colors.
- [ ] Tests, implement, assembleDebug, commit `feat: design system tokens and components`.

### Task 6: Stock screens + navigation
**Files:** Create `feature/stock/Stock.kt` (list, detail, form, refill sheet, snooze). Modify `MainNav.kt` (5 tabs, routes `stock/{id}`, `stock-form?id=`), `AndroidNotifier`/deep link for STOCK.
- [ ] Implement; assembleDebug; commit `feat: stock screens`.

### Task 7: Restyle dashboard and existing screens
**Files:** Modify `feature/dashboard/Dashboard.kt` (HeroCard, chip filter, StatusCard, per-category actions, stock refill sheet), `feature/asset/Assets.kt`, `feature/bill/Bills.kt`, `feature/record/*`, `feature/settings/Settings.kt` (Tampilan section), `feature/onboarding/Onboarding.kt`. Create `DashboardSummary` pure function + test (`perluAksi`, bill total within 7 days incl. overdue, category counts).
- [ ] Failing test for `dashboardSummary`; implement; restyle; commit `feat: restyle app with design system`.

### Task 8: Flow test, release, docs
**Files:** Modify `AppFlowTest.kt` (new labels), create `StockFlowTest.kt` (add stock, refill, snooze, dark theme). Modify README, version 0.2.0.
- [ ] All tests pass, `assembleRelease`, copy `dist/famos-0.2.0.apk`, commit `chore: v0.2.0`.

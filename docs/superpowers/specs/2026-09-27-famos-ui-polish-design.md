# FamOS — UI Polish v0.5 — Design Spec

Date: 2026-09-27
Status: Approved (brainstorming with screenshot audit + visual companion)

## 1. Findings addressed (all 11 approved)

1. Card titles use `onSurface`; the relative status ("Telat 2 hari", "Hari ini") is the coloured second line; date/amount are small caption text.
2. Per-row filled buttons → `CheckButton` (40 dp outlined circle ✓, fills green on tap; content description = action label).
3. Two red permission banners → one yellow row "⚠ N izin perlu diaktifkan ›" opening a bottom sheet with one action per missing permission.
4. No duplicated date + status.
5. Detail screens (asset, bill, stock) → `StatusHeader` (category icon tile, big status, sub-text, actions, optional progress bar: km for vehicles, usage for stock) + `InfoGrid` (2 columns) + history with an empty-state illustration.
6. Atur → `SettingsGroup` cards with `SettingsRow` (icon tile, title, subtitle, trailing value/chevron/status dot).
7. Bottom navigation indicator uses the primary purple.
8. Record form → summary card (category icon, item, period, late days, big amount; tap amount to edit), `PhotoPickerTile` dashed tiles, primary "✓ Tandai lunas" / "✓ Servis selesai".
9. Expenses: hero shows this month's total, % change vs last month and a 6-bar sparkline; tapping the hero opens a new **Pengeluaran** screen (stacked bar chart per category drawn with Compose Canvas, 6/12-month toggle, legend, tap a bar to select a month, per-category breakdown for the selected month).
10. Motion: check tap → icon fills (200 ms), confirm haptic, row animates out (`animateItem`); stock/km bars and chart grow on first show (600 ms); hero numbers count up. All disabled when the system animator scale is 0.
11. Greeting "Selamat pagi/siang/sore/malam, <nama>" (name from account; no name in local mode) and four Compose-drawn illustrations: all clear, no stock, no assets/bills, empty history.

## 2. Units

- `core/domain/ExpenseCalculator` (pure): `monthly(records, months, today): List<MonthExpense(month, bills, services, stock)>`, `change(current, previous): Int?` (null when previous is 0). `AiSnapshotBuilder` uses it (single source of truth).
- `core/ui/Greeting.kt`: `greeting(hour, name?)` — 04–10 pagi, 11–14 siang, 15–17 sore, else malam.
- `core/ui/Motion.kt`: `rememberAnimationsEnabled()` reading `Settings.Global.ANIMATOR_DURATION_SCALE`.
- `core/ui/components`: `CheckButton`, `StatusHeader`, `InfoGrid`, `SettingsGroup`/`SettingsRow`, `PhotoPickerTile`, `Illustration(kind)`, `ExpenseBars` (sparkline + full chart), `PermissionRow` + sheet.
- `feature/expense/Expense.kt`: screen + view model (route `expense`).

## 3. Testing

- Unit: `ExpenseCalculator` (month bucketing, categories, empty months, change %), greeting boundaries, permission count.
- Existing UI tests updated for new labels/content descriptions.
- `ScreenshotTour` (Robolectric, light + dark) kept in the repo, skipped unless `-Pscreenshots` sets `famos.screenshots=true`; used to compare before/after.

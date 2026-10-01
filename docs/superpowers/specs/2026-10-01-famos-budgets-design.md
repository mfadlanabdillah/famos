# FamOS — Budgets per Category (finance sub-project 2) — Design Spec

Date: 2026-10-01
Status: Approved in brainstorming (visual companion)
Builds on: `2026-10-01-famos-finance-ledger-design.md`

## 0. Intent

Goal B of the finance work: limit spending with a budget per expense category and warn before
it runs out. Decisions: monthly limit per category (categories without a limit stay free); set
once and valid every month, with optional one-month exceptions; no rollover; notifications at
80% and 100% (once per category per month, on both phones, including when the partner's
transaction arrives by sync) plus yellow/red states in the app; a pace indicator ("ahead of
schedule, runs out ~day 17").

Success: budgets for 5 categories set in under a minute; the warning appears within seconds of
the crossing transaction being saved or synced; one screen shows which categories are fine,
almost used up, or over.

## 1. Data (Room v5)

- `budget_limits` (synced): `categoryId`, `amount: Long`, `fromMonth: String` ("YYYY-MM"),
  `onlyThisMonth: Boolean`, meta columns. Deterministic ids `bl-{categoryId}-{month}-d`
  (default version) and `bl-{categoryId}-{month}-o` (one-month exception). `amount = 0` means
  "no budget from this month".
- `budget_alerts` (local, not synced): primary key (`month`, `categoryId`, `threshold`).
- Limit for month M: the exception with `fromMonth = M` if present, else the default version
  with the greatest `fromMonth <= M`. Limit 0 ⇒ no budget.
- Spent for M: expense lines of the category in M (positive), from the ledger.
- Migration 4→5 creates both tables. Backup schema 4 adds `budgetLimits`.

## 2. Logic (`BudgetCalculator`, pure)

- percent = spent / limit; level OK (< 80%), WARN (80–99%), OVER (≥ 100%).
- Pace (current month only): allowance today = limit × day / daysInMonth; AHEAD when spent >
  allowance × 1.1; projected run-out day = ceil(limit / (spent / day)) when it falls inside the
  month and spent < limit.
- Summary: total limit, total spent (budgeted categories only), remainder.
- Suggestion: average monthly spend of the category over the last 3 complete months (null when
  fewer than 3 months have data).

## 3. Alerts

`BudgetAlertMonitor` collects budget statuses for the current month in the app scope (so local
saves, synced transactions and limit changes all trigger it). For each category reaching 80% or
100% without a stored alert: post a notification on channel "Anggaran" ("Makan sudah 82% — sisa
Rp360.000 untuk 12 hari" / "Hiburan lewat Rp50.000") and store the alert. When a category falls
below a stored threshold (limit raised, transaction deleted) the alert row is removed so it can
fire again. Tapping opens Keuangan → Anggaran.

## 4. UI

- Keuangan sections: Transaksi · Anggaran · Tagihan · Dompet.
- Anggaran: month card (‹ ›, remainder, total limit, % used, bar with today-marker) and the
  budgeted categories sorted OVER → WARN → AHEAD → OK, each with icon, status text, spent of
  limit, coloured bar with today-marker; tapping a row lists that category's transactions for
  the month; "+ Atur anggaran kategori"; empty state with illustration.
- Budget editor sheet: category, amount via the shared keypad, suggestion chip, "Mulai bulan
  ini & seterusnya" (default) or "Hanya bulan ini", "Hapus anggaran".
- Beranda: one card "⚠ N anggaran perlu perhatian" only when some category is WARN, OVER or
  AHEAD; opens Keuangan → Anggaran.
- Quick add: after choosing an expense category with a budget, a line "Makan: sisa Rp360.000"
  (yellow/red when this transaction would cross 80%/100%).

## 5. Sync, rules, AI

Collection `budget_limits` under the household; rules allow it for members (rules must be
republished). AI snapshot gains `budgets` (category, limit, spent per month).

## 6. Testing

Unit: levels, pace, run-out day, month edges, limit resolution (default, exception, removal,
new version). Room: active-limit query, migration 4→5, alerts once per threshold and re-armed
after raising the limit. Sync: limit set on A appears on B; alert fires on B for a transaction
synced from A. UI: set a budget, cross 80% with quick add, Beranda card. Rules: emulator test
for `budget_limits`.

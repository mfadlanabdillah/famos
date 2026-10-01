# FamOS — Monthly Report + AI Suggestions (finance sub-project 3) — Design Spec

Date: 2026-10-01
Status: Approved in brainstorming (visual companion)
Builds on: `2026-10-01-famos-finance-ledger-design.md`, `2026-10-01-famos-budgets-design.md`

## 0. Intent

Goal D of the finance work: material for a monthly talk between the two partners and for AI
analysis. Decisions:

- Used both ways: opened together on one phone at the start of a month (read top to bottom
  like a story), and read alone on either phone for any month at any time.
- The talk produces something in the app: shared notes ("decisions for next month") that come
  back in the next month's report to be checked, and one-tap budget actions.
- AI is optional and button-triggered (existing privacy principle). The report is complete
  without AI; AI adds a short narrative and up to 3 budget actions that can be applied with a tap.
- A report exists for every month; the current month is marked provisional. On the 1st at the
  notification hour a notification says last month's report is ready; a Beranda card stays
  until either partner marks the report "discussed" (synced).
- Calendar months, same as budgets. Pay-cycle months (e.g. 25th–24th) are out of scope.
- Numbers are always computed live from the ledger (single source of truth). Only the outcome
  of the talk is stored. A stored AI suggestion carries a fingerprint of the numbers it used and
  is flagged stale when they change.

Success: last month's report opens in under 150 ms with 10,000 transactions; a note written on
one phone appears on the other within seconds of sync; applying an AI action changes next
month's budget in one tap.

## 1. Report content (`MonthReportCalculator`, pure)

Input: month M; ledger totals for M and M−1; per-category expense totals for M and for the three
months M−3..M−1; budget rows for M; notes of M−1. Output `MonthReport`:

1. **Summary**: income, expense, remainder, % of income spent (null without income), expense
   change vs M−1 in % (null when M−1 has no expense).
2. **Last month's notes**: notes with `month = M−1`, each with `achieved` (null/true/false).
3. **What changed**: expense categories where |spent(M) − avg3| ≥ 20% of avg3 **and**
   ≥ Rp100.000; `avg3` = mean of M−3..M−1 including zero months. A category with avg3 = 0 and
   spent ≥ Rp100.000 is "Baru". At most 5, sorted by absolute rupiah difference. Empty ⇒ the UI
   shows "Pola belanja stabil 👍".
4. **Budgets**: rows from `BudgetRepository.observeMonth(M)`. For a past month the pace
   indicator is not shown (final state only: Aman · sisa / Habis / Lewat).
5. **AI suggestion** (section 3).
6. **Decisions for next month**: notes with `month = M`.
7. **Discussed**: `discussedAt` / `discussedBy` of review M.

`fingerprint(M)`: SHA-256 (hex, first 16 chars) of a canonical string of income, expense and the
sorted per-category totals of M. Computed by the calculator.

**Category detail** (`category-month/{categoryId}/{month}`): header card with spent in M, change
vs M−1 and vs avg3 (e.g. "🛒 Belanja harian naik 38%"), the 5 largest transactions of the
category in M as contributors, then the paged transaction list (existing
`pagedRowsForCategory`). Replaces the 0.7.0 `category-tx` route, so taps from Anggaran also get
the header.

## 2. Data, sync, reminders (Room v6)

- `month_reviews` (synced): id = month "YYYY-MM"; `discussedAt: Instant?`,
  `discussedBy: String?` (display name); `ai: String?` — one JSON field holding
  `{summary, suggestionsMarkdown, actions[], fingerprint, model, createdAt}` so concurrent AI
  requests on both phones resolve to one whole result under per-field LWW; meta columns.
- `month_notes` (synced): id uuid; `month` (the report month the note was written in);
  `text` (1–200 chars); `achieved: Boolean?`; `authorName`; meta columns incl. soft delete.
  One document per note so both partners can write at the same time.
- Migration 5→6 creates both tables (index on `month_notes.month`). Backup schema 5 adds
  `monthReviews` and `monthNotes`.
- `SyncCollection.MONTH_REVIEWS("month_reviews")`, `MONTH_NOTES("month_notes")`, remote
  mappers, `SyncedWrites`, apply + uploadAll. `firestore.rules` adds both collections (members
  only); rules emulator tests extended. **Rules must be republished.**
- "Applied" state of an AI action is not stored: an action shows "✓ Diterapkan" when the budget
  limit for M+1 already equals its amount; otherwise the chip can be tapped.
- Reminder: a `DailyTask` run by the existing `ReminderRunner` after its sources (notification
  hour, catch-up after the phone was off, reboot). Not a `ReminderSource`: a report is not a due
  item and must not appear in the dashboard buckets or repeat daily as "overdue". Deduplicated
  through the existing notification log (refId `report-{M−1}`, dueDate = day 1 of M). On day 1 it notifies "📊 Laporan {M−1} siap · waktunya ngobrol bulanan"
  when M−1 has at least one transaction, once per month per phone. Tap opens `report/{M−1}`.
- Beranda card "📊 Laporan {M−1} siap · Buka" while review M−1 is not discussed and M−1 has
  transactions; disappears on both phones once one partner marks it discussed.

## 3. AI suggestion

- Trigger: "✨ Minta saran AI" in the report. Uses the existing AI settings, consent dialog and
  error messages; without a key: "Isi API key di Atur".
- Sent: data of month M only — income, expense, remainder; per-category totals for M, M−1 and
  avg3 with category id and name; the "what changed" list; budget status for M and limits for
  M+1; number of last month's notes achieved / total. Not sent: individual transactions, wallet
  names, transaction notes, note texts.
- Prompt asks for short markdown (Ringkasan, Yang perlu diperhatikan, Saran with 2–4 points),
  then a final ```json block `{"actions":[{"categoryId","amount","reason"}]}` with at most 3
  actions. Streaming as today; the UI hides everything from the opening ```json fence.
- `AiActionParser` validates: category exists and is EXPENSE; 0 < amount ≤ 3 × avg3 (or ≤ 3 ×
  spent(M) when avg3 = 0); rounded to Rp10.000; actions equal to the current M+1 limit dropped;
  at most 3. Broken or missing JSON ⇒ text only, no chips, no error.
- Saved to `month_reviews.ai` only when the stream completes; Stop or error saves nothing.
  "Minta ulang" overwrites. The partner reads the saved result via sync without calling AI.
- Stale: when `fingerprint(M)` differs from the saved one, show "Data berubah sejak saran dibuat ·
  Minta ulang" above the saved text.
- "Terapkan" calls `BudgetRepository.setLimit(categoryId, M+1, amount, onlyThisMonth = false)`.

## 4. UI

- `report/{month}`: one LazyColumn in section order of §1; empty sections hidden except "What
  changed". Header with ‹ › month switch; current month labelled "Sementara · sampai {today}".
- "+ Tulis catatan" opens a small bottom sheet with one text field (max 200). Long-press a note:
  edit / delete. ✓/✗ on last month's notes toggles `achieved` (anyone can change it).
- "✓ Sudah dibahas" becomes "Dibahas oleh {name} · {date}"; undo via the ⋮ menu.
- Entry points: "📊 Laporan ›" on the month card in Keuangan → Transaksi (month being viewed);
  Beranda card; day-1 notification (deep link via `MainActivity.EXTRA_OPEN`, same mechanism as
  budget alerts). The general AI analysis screen stays unchanged.

## 5. Performance

The report uses three aggregate queries (month totals, per-category totals for M−3..M, budgets)
plus one "top 5 per category" query on the detail screen. Target < 150 ms for 10,000
transactions, checked in a performance test like the ledger one.

## 6. Testing

- Unit: `MonthReportCalculator` (20% / Rp100.000 thresholds, "Baru", month without data, % with
  zero income, fingerprint stable and order-independent); `AiActionParser` (valid, broken JSON,
  unknown or income category, extreme amount, equal to current limit, more than 3); migration
  5→6; backup v5 round trip.
- Sync: note from A appears on B; "discussed" on B removes the Beranda card on A; AI result
  saved on A is readable on B.
- Rules emulator: both collections, members only.
- UI (Robolectric): open report from the month card, write a note, apply an AI action (fake AI
  server) ⇒ next month's budget changes, mark discussed.
- Screenshot tour: report and category detail, light and dark.
- Release 0.8.0: README, manual checklist, `docs/firebase-setup.md` "Update 0.8.0" (republish
  rules).

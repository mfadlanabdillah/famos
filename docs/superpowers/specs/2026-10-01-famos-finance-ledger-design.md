# FamOS — Finance Ledger (sub-project 1 of 4) — Design Spec

Date: 2026-10-01
Status: Approved in brainstorming (visual companion)

## 0. Intent

**Problem (user):** the household has no record of money coming in and going out.

**Goals (user):** know income vs expenses and what is left each month (A); budgets per
category with warnings (B); balance per wallet — bank, e-wallet, cash (C); material for a
monthly talk with the partner and for AI analysis (D).

**Decomposition** — each with its own spec → plan → implementation:
1. **This spec — ledger foundation:** wallets, categories, transactions (income, expense,
   transfer, split), balances, monthly summary, quick add, auto transactions from bills /
   services / stock refills, sync, backup. Serves A and C.
2. Budgets per category + warnings (B).
3. Monthly report + deeper AI analysis (D).
4. Automatic import (bank / e-wallet notifications or CSV).

**Decisions:** manual entry first, import later; paying a bill / finishing a service /
refilling stock creates an expense automatically; everything is shared within the household;
recurring income (salary) is entered manually for now; IDR only.

**Success:** one transaction recorded in about 5 seconds; each wallet balance can match the
real balance; at month end income, expenses, remainder and per-category breakdown are
visible at once; Keuangan tab opens in under 300 ms with 10,000 transactions.

## 1. Data model (Room v4)

All tables carry `id` (UUID), `createdAt`, `updatedAt`, `deletedAt`, `updatedBy`,
`updatedByName`.

- `wallets`: `name`, `type` (BANK, EWALLET, CASH, OTHER), `icon` (emoji),
  `openingBalance: Long`, `openingDate: LocalDate`, `archived: Boolean`, `sortOrder: Int`.
- `categories`: `name`, `kind` (EXPENSE, INCOME, ADJUSTMENT), `icon`, `systemKey: String?`
  (`BILLS`, `SERVICE`, `STOCK`, `ADJUSTMENT`), `hidden`, `sortOrder`. System categories can
  be renamed but not deleted or hidden. Fixed ids for seeded categories (`cat-food`,
  `cat-bills`, …) so two phones never create duplicates.
- `transactions` (journal header): `type` (EXPENSE, INCOME, TRANSFER, ADJUSTMENT), `date`,
  `note`, `source` (MANUAL, BILL, SERVICE, STOCK, IMPORT).
- `transaction_lines`: `transactionId`, `walletId`, `categoryId?`, `amount: Long` (signed
  rupiah), `memo?`, `date` (copied from header), `deletedAt` (copied from header).
  Indexes: `(walletId)`, `(categoryId, date)`, `(date)`, `(transactionId)`.
- `records` gains `transactionId: String?` (indexed).

Seed: wallet `wallet-main` "Utama" (CASH, 0). Categories — expense: Makan 🍜, Belanja harian
🛒, Transport 🛵, Tagihan 🧾 (BILLS), Servis 🔧 (SERVICE), Stok rumah 📦 (STOCK), Kesehatan
💊, Hiburan 🎬, Lainnya ⋯; income: Gaji 💼, Pemasukan lain 💰; adjustment: Penyesuaian saldo
⚖️ (ADJUSTMENT).

### Ledger rules (`LedgerRules`, pure)
- EXPENSE: ≥1 line, every amount < 0, every category of kind EXPENSE.
- INCOME: ≥1 line, every amount > 0, every category of kind INCOME.
- TRANSFER: exactly 2 lines, different wallets, no categories, amounts sum to 0, non-zero.
- ADJUSTMENT: exactly 1 line, non-zero, category ADJUSTMENT.
- Line date = header date; deleted header ⇒ lines deleted.

### Derived values (SQL)
- Wallet balance (as of today) = `openingBalance` + `SUM(amount)` of active lines with
  `date <= today`.
- Monthly totals = `SUM` of active lines grouped by month and category kind, excluding
  TRANSFER (no category) and ADJUSTMENT categories.

## 2. Linking with existing features

- Bill paid / service completed / stock refilled with an amount > 0 creates an EXPENSE
  (source BILL / SERVICE / STOCK, category by system key, chosen wallet — default the
  last-used wallet) and stores its id in `records.transactionId`, all in one Room
  transaction. No amount ⇒ no transaction.
- Soft-deleting the record soft-deletes its transaction and vice versa. Editing the amount
  or wallet of a linked transaction is allowed from the transaction screen.
- Migration 3→4: create tables + indexes, add `records.transactionId`, seed, and for every
  record with `amount > 0` create an EXPENSE in `wallet-main` and link it.
- `ExpenseCalculator` and the old Pengeluaran screen are replaced by ledger SQL summaries.

## 3. UI

- **Navigation:** Beranda · Rumah (segmented Aset | Stok) · **+** (centre, quick add) ·
  Keuangan (segmented Transaksi | Tagihan | Dompet) · Atur. Deep links unchanged.
- **Quick add sheet:** segmented Keluar | Masuk | Transfer; large amount with an in-sheet
  keypad (1–9, 000, 0, ⌫, max 13 digits); category grid (most used first, "⋯" for all);
  wallet chips (last used preselected); date (default today) and note; "Split" turns the
  single category into lines whose sum must equal the amount ("Kurang Rp12.000" disables
  Simpan). Transfer shows "dari" and "ke" wallet chips instead of categories.
- **Keuangan → Transaksi:** month header (‹ month ›, remainder, income, expense, % of
  income spent), transactions grouped by day with day subtotal, paged (Paging 3). Rows show
  icon, title (note or category), category · wallet · who, "otomatis" for linked ones.
- **Keuangan → Dompet:** total balance, wallet list with balances (negative in red), add
  wallet; wallet detail with its transactions and **Sesuaikan saldo** (creates an
  ADJUSTMENT for the difference).
- **Transaction detail:** lines, wallet(s), category, who/when, link to source item, edit,
  delete.
- **Beranda hero:** total balance, this month income/expense, 6-month expense sparkline,
  "Analisis AI"; tapping opens Keuangan.
- **Atur → Keuangan:** manage categories (add, rename, icon, hide, reorder) and wallets
  (add, edit, archive).
- Existing record form / refill sheet gain wallet chips.

## 4. Sync, backup, AI

- Firestore: `households/{hid}/wallets`, `categories`, `transactions` (header + `lines`
  array in one document; LWW per document field ⇒ lines replace as a unit). Rules allow the
  new collections for members.
- Backup `SCHEMA_VERSION = 3` with wallets, categories, transactions, lines; v1/v2 import
  then runs the same record→transaction backfill.
- AI snapshot adds wallet balances and monthly income/expense per category.

## 5. Edge cases

- Wallet with transactions: archive only. Hidden category stays on past transactions.
- Negative balances allowed (shown red).
- Future-dated transactions excluded from "today" balance.
- ADJUSTMENT excluded from income/expense totals.

## 6. Testing

- Unit: `LedgerRules`, keypad input, month summary math.
- Robolectric: migration 3→4 backfill, SQL balances/summaries vs manual sums, record ↔
  transaction link both directions, archive, 10,000-transaction performance (< 300 ms for
  summary + first page), sync (two devices transfer and agree on balances), backup v3 round
  trip and v2 import.
- UI: quick add (+ → keypad → category → Simpan), transfer, split, wallets.
  `ScreenshotTour` updated.

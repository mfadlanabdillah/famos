# FamOS — Consumable Stock Module + Design System — Design Spec

Date: 2026-09-27
Status: Approved (brainstorming session, visual companion)
Builds on: `2026-09-27-famos-android-mvp-design.md`

## 1. Scope

1. **Stock module**: track household consumables (gas, water gallon, rice, soap)
   by refill cycle and remind before the estimated run-out date.
2. **Design system "C — Berani & ceria"**: fixed brand palette, category and
   status colors, shared components, applied to every screen; dark mode with a
   manual Light / Dark / System setting.

Non-goals: quantity tracking (kg, pcs), shopping list, photos for refills,
dynamic (wallpaper) color.

## 2. Stock data

New Room table `stock_items`:
- `id` (UUID), `name`, `icon` (emoji from a fixed list:
  🔥 💧 🍚 🧴 🧻 🥚 🛢️ 🧼 ☕ 🍼 📦)
- `estimateDays: Int` (≥ 1) — user's initial guess of the cycle length
- `lastRefillDate: LocalDate`, `snoozedUntil: LocalDate?`, `note?`
- `createdAt`, `updatedAt`, `deletedAt?`

Refill history reuses `records` with `refType = STOCK`
(`periodDueDate` = estimated run-out date at refill time, `doneAt` = refill
date, `amount?`, `note?`). `RefType` gains `STOCK`; stored as text, so the
`records` table is unchanged.

**Migration 1 → 2**: explicit `CREATE TABLE stock_items`. Tested with
`MigrationTestHelper` against the exported schema `1.json`.

## 3. Stock rules (`StockCalculator`, pure Kotlin)

- Creating an item also inserts a STOCK record with `doneAt = lastRefillDate`
  (the "Terakhir diisi" field), so every refill date lives in `records`.
- `refillDates` = sorted distinct `doneAt` of non-deleted STOCK records for the item.
- `intervals` = day gaps between consecutive sorted refill dates, keeping the
  last 3 gaps that are ≥ 1 day.
- `intervalDays` = rounded mean of `intervals`, or `estimateDays` if empty.
  `intervalSource` = HISTORY or ESTIMATE.
- `estimatedEmpty = lastRefillDate + intervalDays`.
- `effectiveDue = max(estimatedEmpty, snoozedUntil ?: estimatedEmpty)`.
- `usage = clamp(daysSince(lastRefillDate) / intervalDays, 0, 1)`.
- Usage level: OVERDUE/EMPTY if `today >= effectiveDue` (red); LOW if
  `usage >= 0.9` or `daysUntil(effectiveDue) <= 3` (orange); otherwise OK (green).
- **Refill(date, amount?, note?)**: insert STOCK record with
  `periodDueDate = effectiveDue`, set `lastRefillDate = date` (only if later
  than current), clear `snoozedUntil`.
- **Snooze(n days)**, n ∈ {1, 3, 7}, default 3: `snoozedUntil = today + n`.
  Does not change the interval estimate.
- Deleting a refill record recomputes `lastRefillDate` as the latest remaining
  refill date, or leaves it unchanged if no records remain.

## 4. Reminder engine changes

- `DueItem` gains `leads: Set<Long>` (default `ReminderPlanner.DEFAULT_LEADS` =
  {7, 3, 1, 0}). `ReminderPlanner.select` uses each item's `leads`; overdue items
  still remind every day.
- `StockReminderSource`: one `DueItem` per active stock item,
  `dueDate = effectiveDue`, `leads = {3, 1, 0}`, `refType = STOCK`,
  title = item name, amount = null.
- Notification text for STOCK: "diperkirakan habis hari ini" /
  "diperkirakan habis N hari lagi" / "diperkirakan sudah habis N hari".
- Tapping a stock notification opens the stock item detail.

## 5. Backup

- `SCHEMA_VERSION = 2`; `BackupData.stockItems: List<StockItemEntity> = emptyList()`.
- Version 1 backups import (no stock items); version > 2 is rejected.
- Manifest gains `stockItems: Int = 0`.

## 6. Stock UI

- **Tab Stok** (5th bottom tab; order: Beranda, Aset, Tagihan, Stok, Atur):
  cards sorted by `effectiveDue`; each shows emoji, name, status text
  ("Habis hari ini" / "±N hari lagi" / "Telat N hari"), "isi tiap ±N hr",
  `UsageBar` colored by level, **Isi ulang** button. When due or overdue, an
  extra row "Masih ada?" with **Tunda 3 hr** (long-press offers 1 / 3 / 7).
  Gradient FAB to add. Empty state: "Belum ada stok. Tambahkan gas, galon, beras…".
- **Refill bottom sheet**: date (default today), amount (optional), note
  (optional), Simpan → snackbar "<name> diisi ulang · perkiraan berikutnya <date>".
- **Detail**: estimated empty date, interval with source
  ("dari N isi ulang terakhir" / "tebakan awal"), refill history with delete,
  edit and delete actions.
- **Form**: emoji grid, name, "Biasanya habis dalam … hari", "Terakhir diisi"
  (default today, create mode only — later dates come from refills), note.
  Validation: name required, days ≥ 1.

## 7. Design system

**Tokens** (`core/ui/theme/Tokens.kt`), light / dark:

| Token | Light | Dark |
|-------|-------|------|
| primary | #5B3FD9 | #9B87FF |
| onPrimary | #FFFFFF | #1B1147 |
| gradientStart / End | #5B3FD9 / #E0487A | #4A33B8 / #B8385F |
| background | #F6F5FB | #14112A |
| surface | #FFFFFF | #211C3D |
| outline | #D8D2F0 | #3B3468 |
| onSurface | #1B1636 | #ECE9FA |
| category.bill (fg / container / onContainer) | #E0487A / #FFE3EC / #B0154A | #FF7FA6 / #4A1A2E / #FFB3CA |
| category.stock | #F2B705 / #FFF1CC / #7A5200 | #FFD24D / #3F3210 / #FFE08A |
| category.service | #1FA2E0 / #DDF4FF / #0B5C85 | #5CC4F5 / #10324A / #A6E0FF |
| status.overdue | #D92D4B | #FF6B81 |
| status.today | #E89B00 | #FFB84D |
| status.ok | #22A36B | #4FD39A |
| usageTrack | #EEEAF8 | #2F2956 |

Spacing 4 / 8 / 12 / 16 / 24 dp. Radius 12 (buttons, chips-inner),
16 (cards), 22 (hero), full (chips).
Typography: hero 24/800, screen title 18/700 (TopAppBar), card title 14/600,
body 14/400, caption 12/400.

**Theme**: `FamosTheme(themeMode)` maps tokens to a Material 3 `ColorScheme`
and provides `FamosColors` (category, status, gradient, usageTrack) through a
`CompositionLocal`. Dynamic color is off. `themeMode` (SYSTEM default /
LIGHT / DARK) is stored in DataStore and chosen in Pengaturan → Tampilan.

**Components** (`core/ui/components/`): `HeroCard`, `CategoryChip`,
`StatusCard` (colored left stripe by category), `UsageBar`, `PrimaryButton`,
`GhostButton`, `GradientFab`, `EmptyState`, `WarningBanner`, `SectionHeader`.
Screens must not use hex colors directly.

**Beranda**: HeroCard ("N perlu aksi", total bill amount due within 7 days
including overdue), category chips (Tagihan / Stok / Servis) that filter the
list (tap again to clear), sections Telat / Hari ini / 7 hari ke depan with
`StatusCard`s; action button label per category: "Lunas" (bill), "Selesai"
(service), "Isi" (stock, opens refill sheet).

All existing screens (Aset, Tagihan, forms, detail, Pengaturan, Onboarding)
are restyled with the tokens and components.

## 8. Testing

- JVM unit: `StockCalculator` (no history uses estimate; mean of last 3 gaps;
  rounding; snooze moves due but not interval; usage clamp; level thresholds),
  `ReminderPlanner` per-item leads (stock at 7 days not selected, at 3 selected).
- Robolectric: stock repository (refill, snooze, delete record recomputes
  `lastRefillDate`), `MigrationTestHelper` 1 → 2 keeps existing rows,
  backup v2 round trip including stock and v1 backup import.
- Compose flow test: add stock item, refill from the Stok tab, snooze, theme
  switch to Dark renders without crash; existing flow test updated to new labels.

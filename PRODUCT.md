# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

A two-person Indonesian household: the app owner and their partner. Both use FamOS on their own Android phones. One person maintains records and settings; both read the same household picture, mark things done, and discuss the monthly report together.

## Product Purpose

FamOS keeps a household from missing asset service, recurring bills, and consumable refills, and gives the couple one local record of where the money went. It combines reminders, a cash ledger, budgets, and a monthly review in one Android app. Success means daily reliability: a due date is never missed and recorded data is never lost.

## Positioning

A local-first household operations app, not a finance SaaS: service schedules, consumable cycles, bills, and the couple's cash ledger share one local database, so the app works fully with no account and no server. Optional Firebase pair sync and optional AI analysis extend that core without becoming requirements.

## Operating Context

- Used daily for quick capture: logging income, expense, or transfer in about five seconds via the **+** button.
- Used around due dates: 08:00 reminders at H-7, H-3, H-1, and H0 for bills and service, and H-3, H-1, and estimated-empty for stock.
- Used monthly: a shared report page per month for the couple to compare against last month, check last month's notes, review budget status, and mark the month as discussed.
- Payment notifications from Indonesian banks and e-wallets (BRImo, GoPay, Livin', DANA, OVO, ShopeePay, Jenius, BCA, myBCA, Jago, SeaBank, OCTO, UOB TMRW, BNI, Flip, LinkAja) are read on-device and land in a confirmation queue.
- Installed by sideloading an APK; updates must preserve all existing data through automatic database migration.
- Data lives on the phones. Optional pair sync uses the household's own Firebase project. Everything else runs offline.

## Capabilities and Constraints

Confirmed functionality:

- Assets with service intervals by distance or months; bills with monthly due dates; consumable stock with refill-cycle estimates; service/payment/refill history.
- Wallets (bank, e-wallet, cash) with balances; income, expense, and transfer entries; splitting one receipt across categories; monthly summary.
- Monthly budgets per expense category, with spending pace, 80%/100% notifications, and one-month exclusions.
- Monthly report page: month-over-month comparison, category changes against a three-month average, budget status, optional AI suggestions with an "Apply" action, shared decision notes, and a "discussed" marker.
- Automatic expense recording when a bill, service, or stock refill is paid.
- Notification import with on-device parsing, pairing of opposite same-amount notifications into one transfer, and a confirmation queue.
- Optional Firebase sync for a two-person household: per-field conflict resolution; photos stay on the phone that took them.
- Optional AI analysis through an OpenAI-compatible API (default Sumopod, `glm-5.3-flash`): insight and chat, only on explicit action after consent.

Technical constraints:

- Kotlin + Jetpack Compose, minSdk 28, targetSdk 36.
- Room is the local source of truth; offline-first is mandatory.
- Reminders use local alarms/WorkManager and must fire without a server.
- Firebase sync and AI analysis are optional and must never block local use.
- Photos, account numbers, license plates, and notes are never sent to a server or AI.
- UI language is Indonesian. No multi-language requirement.
- No accounts required for local mode.

Undecided: none recorded.

## Brand Commitments

- Product name: FamOS (Family OS).
- Indonesian-language interface and copy.
- The approved design system in `docs/superpowers/specs/2026-09-27-famos-stock-and-design-system-design.md` ("C — Berani & ceria") governs the visual world until deliberately replaced.

## Evidence on Hand

- `PRD.md` — early MVP product requirements (v0.1, scope since revised by specs).
- `docs/superpowers/specs/` — approved specs for MVP, stock and design system, AI analysis, finance ledger, budgets, monthly report, notification import, UI polish, and household sync.
- `docs/superpowers/plans/` — implementation plans.
- `dist/famos-0.10.1.apk` — shippable build.
- `firestore.rules` with emulator tests under `firebase/`.

No customers, testimonials, benchmarks, pricing, or press exist. Future work must not fabricate them.

## Product Principles

1. Local-first trust: every core task works with no network, no account, and no server.
2. Capture in seconds: fast entry beats rich entry; friction is a product bug.
3. Remind before it is due, not after: proactive, reliable notifications are the core value.
4. One shared truth for two people: both partners see the same picture, and disagreement is resolved by conversation, not silent overwrite.
5. Optional means optional: sync and AI add value but never become prerequisites or hidden data leaks.

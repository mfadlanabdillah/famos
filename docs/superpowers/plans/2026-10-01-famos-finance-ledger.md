# FamOS Finance Ledger Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wallets, categories and a journal-style ledger (income, expense, transfer, split, adjustment) with SQL balances, quick add, auto transactions from existing features, sync and backup.
**Architecture:** Pure `LedgerRules`/`Keypad`/`MonthSummary` in `core/domain`; Room v4 tables with indexed aggregate queries; `LedgerRepository` owns all ledger writes (validation + record linking in one Room transaction) and pushes through `SyncedWrites`; Compose screens in `feature/finance`.
**Tech Stack:** existing + androidx.paging (runtime, compose, room-paging).
**Spec:** `docs/superpowers/specs/2026-10-01-famos-finance-ledger-design.md`

## Global Constraints
- Amounts are `Long` rupiah; never Double.
- Every ledger write goes through `LedgerRepository` (rules checked, lines' date/deletedAt mirror header).
- Migrations explicit; backups v1–v3 import.
- Transfer and adjustment never count as income/expense.

## Review Focus
1. Backfill must not create transactions for records without amount (`MigrationTest`).
2. Deleting a bill payment record removes its expense from the wallet balance (`LedgerRepositoryTest`).
3. Transfer leaves total balance unchanged (`LedgerRepositoryTest`).
4. Future-dated line not in today's balance (`LedgerDaoTest`).
5. Two phones: transfer on A, expense on B ⇒ same balances on both (`LedgerSyncTest`).

### Task 1: Pure domain — LedgerRules, Keypad, MonthSummary (TDD)
### Task 2: Room v4 — entities, DAOs, migration 3→4 with seed + backfill (TDD)
### Task 3: LedgerRepository + record linking + sync mapping/rules (TDD)
### Task 4: Backup v3, AI snapshot, replace ExpenseCalculator
### Task 5: UI — navigation (Rumah, +, Keuangan), quick add, transactions (paging), wallets, detail, Atur → Keuangan, hero, wallet chips in existing forms
### Task 6: UI tests, performance test, ScreenshotTour, release 0.6.0

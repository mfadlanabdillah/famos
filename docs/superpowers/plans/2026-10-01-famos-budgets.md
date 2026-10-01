# FamOS Budgets Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Versioned monthly budgets per expense category with pace, warnings at 80/100%, Anggaran screen, Beranda card and quick-add hint.
**Architecture:** Pure `BudgetCalculator`; Room v5 `budget_limits` (synced) + `budget_alerts` (local); `BudgetRepository` resolves limits per month in SQL and joins ledger spend; `BudgetAlertMonitor` observes statuses in the app scope.
**Tech Stack:** existing.
**Spec:** `docs/superpowers/specs/2026-10-01-famos-budgets-design.md`

## Global Constraints
- Past months keep the limit version valid then.
- Alerts never repeat for the same month/category/threshold on one device.

## Review Focus
1. Changing the default in October must not change September's limit (`BudgetRepositoryTest`).
2. One-month exception reverts next month.
3. Alert re-arms after raising a limit; never duplicates (`BudgetAlertMonitorTest`).
4. Transaction synced from the partner triggers the alert (`BudgetSyncTest`).
5. Run-out day on the 1st and last day of month (`BudgetCalculatorTest`).

### Task 1: BudgetCalculator (TDD)
### Task 2: Room v5 + BudgetRepository + sync/rules/backup/AI (TDD)
### Task 3: BudgetAlertMonitor + notification channel (TDD)
### Task 4: UI — Anggaran section, editor sheet, Beranda card, quick-add hint, notification routing
### Task 5: Tests, screenshot tour, release 0.7.0

# FamOS UI Polish v0.5 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Apply the 11 approved UI findings, add the expenses sparkline + screen, motion and illustrations.
**Architecture:** New shared components in `core/ui/components`; pure `ExpenseCalculator` + greeting helpers tested on the JVM; screens restyled one by one.
**Tech Stack:** Compose Material 3, Canvas; no new dependencies.
**Spec:** `docs/superpowers/specs/2026-09-27-famos-ui-polish-design.md`

## Global Constraints
- No hex colours in screens; tokens only. Animations respect animator scale 0.
- Existing tests keep passing; UI tests updated only for changed labels.

## Review Focus
1. Month with no records shows 0, not missing, in the chart (`ExpenseCalculatorTest`).
2. Change % when last month is 0 → no percentage shown (not ∞).
3. CheckButton must stay accessible: content description = "Tandai lunas IPL Cluster" etc. (flow tests use it).
4. Dark mode legibility of new components (screenshot tour).
5. Greeting hour boundaries 10/11, 14/15, 17/18 (`GreetingTest`).

### Task 1: ExpenseCalculator + greeting + AiSnapshot reuse (TDD)
### Task 2: Components (CheckButton, StatusHeader, InfoGrid, Settings rows, PhotoPickerTile, Illustration, ExpenseBars, PermissionRow, Motion)
### Task 3: Beranda (greeting, hero sparkline, permission row, rows, animated removal) + Expense screen + nav colour
### Task 4: Detail screens, Atur, record form, list empty states
### Task 5: Tests updated, ScreenshotTour, before/after review, release 0.5.0

---
version: 1
slug: "famos-app-feature-dashboard-dashboard-kt-725970e5"
primary_target: "app/src/main/java/id/famos/app/feature/dashboard/Dashboard.kt"
related_targets: []
---

# Beranda

Mode: Operate. Native Android, Kotlin + Jetpack Compose.

Audience: a two-person Indonesian household; the owner maintains the records and both partners read the same picture.
Job: see what needs action today, trust the recorded balance, and open or finish an item in one tap.
Action: open a due item, mark it done, or go to the ledger.
Constraints: behavior, copy, navigation, data, and screen inventory stay as shipped. Visual system only.
Unresolved: none.

## Direction contract

THESIS: Beranda is the household file, not a finance dashboard: today's obligations are papers clipped to the current sheet, each carrying a stamped state. It refuses the gradient hero, category chips, and rounded status-card stack.

OWN-WORLD: archive green #2F5D50, paper #F4F2EB, ink #1C2420, stamp red #B3261E, document blue #1F4E79, rule #C9C4B6. Tabbed folder index, typed labels, monospaced figures, one-pixel ruled columns, rotated rubber stamps. Archivo for labels and headings; Chivo Mono for money and dates. No gradients, no left-edge stripe, no pill controls, no decorative icons.

STORY: The visitor reads the balance as a recorded fact, sees overdue and today's items as the first papers in the file, and can open or finish one without leaving Beranda.

FIRST VIEWPORT: 390 x 844. Status bar; top app bar "Beranda" with date and settings. A folder tab "BERKAS KELUARGA" sits over a paper sheet; the sheet starts with "SALDO TERCATAT" and a large tabular amount, plus a rotated "TERCATAT" stamp. Below, a red-ruled "TELAT" section, then "HARI INI", then "7 HARI"; each row is a ruled slip with title, due date, amount, and a stamp or action. A budget bar and report notice follow on the same sheet. The standard Material bottom navigation stays.

FORM: Buku Administrasi Keluarga: an Indonesian household admin folder of tabbed sections, typed slips, and official stamps. Code-led.
SEED: seed:38dfb36c8595dc5d

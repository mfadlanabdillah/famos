# FamOS Household Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Two people share one household's data across phones via Firestore, with per-field last-write-wins, while the app keeps working offline and in local mode.

**Architecture:** Room remains the source of truth. Repositories push changes through a `SyncSink` to `SyncManager`, which writes changed fields to a `RemoteStore` (Firestore or an in-memory fake) and applies remote snapshots back into Room. Auth and household/invite operations sit behind interfaces so everything but the Firebase adapters is tested with fakes.

**Tech Stack:** Firebase BoM 34.19.0 (auth, firestore), Credential Manager 1.6.0 + googleid 1.2.1, play-services-code-scanner 16.1.0, zxing core 3.5.4, kotlinx-coroutines-play-services, Firebase emulator for rules.

**Spec:** `docs/superpowers/specs/2026-09-27-famos-household-sync-design.md`

## Global Constraints

- App must build and all tests pass without `google-services.json`.
- `photoPath` is never sent; max 2 members; invites 7 days, single use.
- Writes are fire-and-forget; never await a Firestore write on the UI path.
- Room migration 2→3 explicit and tested.

## Review Focus

1. Offline edit on both phones to different fields of one bill → both survive (`TwoDeviceSyncTest`).
2. Remote apply must not echo back as a new write (`SyncManagerTest.noEcho`).
3. Refill recorded on both phones offline → `lastRefillDate` ends at the latest date (`reconcile` test).
4. "Pakai data household" makes a backup before clearing local data (`JoinTest`).
5. Non-member cannot read a household; joining without a valid invite fails (rules test).

---

### Task 1: Room v3 + entity fields + remote mappers
Files: `core/db/Entities.kt`, `FamosDatabase.kt` (MIGRATION_2_3), `core/sync/RemoteMappers.kt`; tests `MigrationTest` (2→3), `RemoteMappersTest` (round trip, photoPath excluded, diffFields).

### Task 2: SyncManager + FakeRemoteStore + repository hooks
Files: `core/sync/RemoteStore.kt`, `FakeRemoteStore` (test), `core/sync/SyncManager.kt`, `SyncConfigStore.kt`; repositories get `SyncSink`; tests `SyncManagerTest`, `TwoDeviceSyncTest`.

### Task 3: Household service (create, invite, join merge/replace, leave) over RemoteStore
Files: `core/sync/HouseholdService.kt`, `InviteCode.kt`; tests `HouseholdServiceTest`, `JoinTest`.

### Task 4: Firebase adapters + conditional build + auth
Files: gradle (conditional google-services, deps), `core/sync/FirestoreRemoteStore.kt`, `core/auth/AuthService.kt` (+ Firebase impl), `SyncWorker.kt`, `AppContainer` wiring. Build verification.

### Task 5: Security rules + emulator tests
Files: `firestore.rules`, `firebase.json`, `firebase/rules.test.mjs`, `firebase/package.json`.

### Task 6: UI — account, sign-in, invite QR, join flow, "oleh" labels, offline banner
Files: `feature/account/*.kt`, detail/record rows, Settings, Dashboard; Compose flow test for local-mode account section.

### Task 7: Docs + release 0.4.0
Files: `docs/firebase-setup.md`, README, version bump, release APK.

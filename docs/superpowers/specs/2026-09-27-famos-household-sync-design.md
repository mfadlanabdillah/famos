# FamOS — Household Sync (2 users) — Design Spec

Date: 2026-09-27
Status: Approved (brainstorming session)
Changes PRD v0.1 locked decisions: backend is **Firebase** (not Ktor/homelab).

## 1. Decisions

| Topic | Decision |
|-------|----------|
| Backend | Firebase: Firestore + Auth, Spark (free) plan |
| Conflicts | Last-write-wins **per field** (`set(data, mergeFields(changed))`) |
| Photos | Stay local on the device that took them; record syncs `hasPhoto` + `photoOwnerName` |
| Login | Google (Credential Manager) **and** email/password (verify + reset) |
| Join | QR code (Google Code Scanner, no camera permission) + text code fallback |
| Joiner's existing data | Ask: **Gabungkan** (upload) or **Pakai data household** (discard local); auto backup first |
| Members | Max 2 per household |

## 2. Architecture

- Room stays the source of truth for UI, reminders, backup and AI.
- `RemoteStore` interface wraps Firestore (`FirestoreRemoteStore`) and has an
  in-memory `FakeRemoteStore` for tests.
- **Write path**: repositories write Room, then call `SyncSink.push(collection,
  id, old, new)`. `SyncManager` stamps `updatedBy`/`updatedByName`, computes
  changed fields (`diffFields(oldMap, newMap)`) and calls
  `RemoteStore.write(hid, collection, id, data, fields)` — fire-and-forget
  (Firestore persists and retries offline writes). New docs are written in full.
- **Read path**: while the app runs, `RemoteStore.listen` per collection →
  `SyncManager.applyRemote` upserts into Room without pushing back. In the
  background, `SyncWorker` (periodic 1 h, network required) calls
  `fetchAll` and applies.
- **Derived-field reconciliation** after applying remote data:
  stock `lastRefillDate = max(field, latest STOCK record doneAt)`;
  asset `lastServiceDate = max(field, latest ASSET record doneAt)` (and
  `lastServiceKm` from that record when it is newer). If the reconciled value
  differs, it is saved and pushed.
- Local-only fields never synced: `photoPath`.
- `SyncConfig` (DataStore): `householdId`, `uid`, `displayName`, `lastSyncAt`.
- Without `app/google-services.json` the Google Services plugin is not
  applied; `SyncManager.available = false`, the app runs in local mode and
  Atur shows "Sinkronisasi belum dikonfigurasi".

## 3. Firestore layout

```
households/{hid}  { name, ownerUid, members: [uid], memberNames: {uid: name}, joinCode?, createdAt }
households/{hid}/{assets|bills|stock|records}/{id}  { ...entity fields, updatedBy, updatedByName }
invites/{code}    { householdId, householdName, memberCount, createdBy, expiresAt, usedBy? }
```
Dates as ISO `YYYY-MM-DD` strings, instants as epoch millis, enums as names.
Invite code: 6 chars from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`, valid 7 days,
single use.

Join = one batched write: invite `usedBy = uid` + household
`members arrayUnion uid`, `memberNames.uid = name`, `joinCode = code`.

## 4. Security rules (`firestore.rules`)

- Household read / subcollection read-write: members only.
- Create household: verified user, `members == [uid]`, `ownerUid == uid`.
- Member update: anything except `ownerUid`.
- Join update by non-member: verified, fewer than 2 members, members becomes
  old + [uid], only `members`, `memberNames`, `joinCode` change, and
  `invites/{joinCode}` belongs to the household, is unexpired and unused.
- Invites: `get` by signed-in users (no `list`); create by members of the
  household; delete by creator; update only to set `usedBy` to self once.
- Verified = `email_verified` or Google sign-in.

## 5. Room v3

`MIGRATION_2_3` adds `updatedBy TEXT`, `updatedByName TEXT` to assets, bills,
stock_items, records; records also `hasPhoto INTEGER NOT NULL DEFAULT 0`,
`photoOwnerName TEXT`. New records set `hasPhoto = photoPath != null`,
`photoOwnerName = current name`.

## 6. UI

- **Atur → Akun & Household** (top): local mode / signed in without household
  (Buat, Gabung) / household (name, members, sync status "Tersinkron · 14:32"
  or "Menunggu koneksi", Undang pasangan, Keluar household, Keluar akun).
- **Masuk**: "Lanjut dengan Google", email + password with Masuk, Daftar,
  Lupa password; verification banner; creating/joining requires a verified
  account.
- **Undang**: QR (zxing) + code text + "Berlaku sampai …", Bagikan, Batalkan.
- **Gabung**: Pindai QR / ketik kode → confirmation with household name →
  if local data exists: dialog with counts, **Gabungkan** / **Pakai data
  household** (backup snapshot made first).
- Detail screens: "Diubah <name> · <time>". Records: "Dibayar oleh <name>",
  "📷 Foto ada di HP <name>" when the photo is on the other phone, "⚠ Dicatat
  dua kali" when two bill records share a period.
- Beranda: small banner when there are unsent changes while offline.

## 7. Testing

- Robolectric with `FakeRemoteStore`: field diff, full doc on create, remote
  apply without echo, soft delete sync, two devices editing different fields
  both kept, derived-field reconciliation, join merge vs replace (backup
  first), photoPath never sent, migration 2→3.
- Security rules with the Firestore emulator (`firebase-tools`,
  `@firebase/rules-unit-testing`) in `firebase/`.
- Manual (needs the user's Firebase project): Google sign-in, two real phones.

## 8. Setup (user)

`docs/firebase-setup.md`: create project (Spark), add Android app
`id.famos.app` with debug + release SHA-1, enable Google and Email/Password
providers, create Firestore, deploy `firestore.rules`, put
`google-services.json` in `app/` (gitignored).

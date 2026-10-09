# FamOS — Notification Import (finance sub-project 4) — Design Spec

Date: 2026-10-09
Status: Approved in brainstorming (sections 1–3)
Builds on: `2026-10-01-famos-finance-ledger-design.md`

## 0. Intent

Record bank and e-wallet transactions with less typing by reading the phone's own payment
notifications. Decisions:

- Source: notifications first. CSV/statement import is a later sub-project that can reuse the
  review queue and the matcher.
- Apps read: BRImo, GoPay (Gojek), Livin' by Mandiri, DANA, OVO, ShopeePay (Shopee), Jenius. The user
  enables each app and maps it to one wallet. Package names are discovered from installed apps, not
  hard-coded as the only source.
- Nothing is saved without a human check. Parsed notifications go to a review queue; the user
  saves, edits or discards each item.
- A top-up that produces two notifications (for example BRI out, GoPay in) is proposed as one
  Transfer.
- Parsing is rule based and fully on the device. No notification text is sent to a server or to
  the AI. Texts that cannot be read are kept locally as samples so rules can be fixed from real data.
- The queue is per phone and is not synced. Only transactions saved from it travel through the
  normal ledger sync.

Success: a notification from an enabled app appears in the queue within a few seconds of arrival;
a saved item is an ordinary transaction (budgets, report and sync work with no extra code); the same
notification is never queued twice; disabling the permission leaves the rest of the app unchanged.

## 1. Flow and components

1. `PaymentNotificationService` (a `NotificationListenerService`) receives each posted
   notification. It reads the package name first and releases the notification untouched when the
   package is not enabled. Only enabled packages have their text read.
2. `NotificationParser` (pure function, no Android types) turns title and text into an
   `ImportCandidate` or a failure reason.
3. `ImportRepository` fingerprints the candidate, ignores duplicates, guesses wallet and category,
   and stores the item in `import_queue` with status PENDING. Failures go to `unparsed_samples`.
4. `TransferMatcher` (pure) pairs opposite candidates and the repository records the pairing.
5. The review screen lists PENDING items. Saving opens the existing quick-add sheet pre-filled and
   saves through `LedgerRepository.save`, so sync, budgets and reports are unchanged.

The service only extracts strings and calls a processing function (`ImportProcessor.process`) that
holds all logic. The processor is what tests call.

## 2. Data

### `import_queue` (Room v7, local, not synced)

| Column | Meaning |
|---|---|
| `id` | UUID |
| `fingerprint` | SHA-256 of package + amount + text + posted minute; unique index |
| `packageName`, `postedAt` | origin and time |
| `amount`, `direction` | whole rupiah, IN or OUT |
| `counterparty` | merchant or other party, nullable, max 40 characters |
| `walletId`, `categoryId` | guesses, editable at review |
| `pairId` | set when two items are paired as a Transfer; the pair shares the id |
| `status` | PENDING, SAVED, DISCARDED, EXPIRED |
| `rawText` | original text; cleared when the item is SAVED, DISCARDED or EXPIRED |
| `createdAt`, `updatedAt` | bookkeeping |

### `unparsed_samples` (local)

Package, posted time and raw text of notifications from enabled packages that were not readable.
Capped at the 50 newest rows. Never part of backup, sync or logs.

### Settings (DataStore)

Per app: enabled flag and mapped wallet id. Stored locally per phone.

### Migration

`MIGRATION_6_7` adds both tables and indexes. Backup `SCHEMA_VERSION` stays 5: the queue is not backed up.

## 3. Parser rules (`NotificationParser`)

- Amount: `Rp 1.234.567` or `Rp1.234.567,00`; the first standalone amount wins. An amount that
  follows the word "saldo" is ignored.
- Direction: incoming keywords (diterima, masuk, top up berhasil, transfer dari, refund) and
  outgoing keywords (pembayaran, dibayar, transfer ke, keluar, belanja, tarik). Both or neither
  present: unreadable.
- Counterparty: the text after "ke", "dari", "di" or "kepada" up to the next punctuation or
  keyword, trimmed to 40 characters.
- One-time passwords, promotions and balance-only messages are dropped without being stored.
- Rules are a data table per package (extra keywords per app) on top of the generic rules, so a fix
  for one app does not touch the others.

## 4. Guesses and pairing

- Wallet: the wallet mapped to the app. An unmapped app asks once, at first use in the review screen.
- Category: the category of the latest transaction with the same counterparty (case-insensitive);
  empty when unknown.
- Transfer pairing: opposite directions, identical amount, posted within 5 minutes, different
  wallets, both PENDING. The pair is shown as one Transfer row with a Split button that clears the
  `pairId`. Admin fees are not matched: different amounts stay separate.

## 5. Screens

- Atur → Impor notifikasi: permission status with a button to the system screen; installed
  matching apps with a switch and wallet picker each; a link to Contoh notifikasi (raw samples,
  Copy and Delete all); a warning when the service is not connected, with a Reconnect button
  (`requestRebind`).
- Menunggu konfirmasi: reached from Keuangan, from a Beranda card ("N transaksi menunggu") and a
  badge on the tab. Each row shows a signed amount, counterparty, wallet, guessed category and time.
  Tap opens the pre-filled quick-add sheet. Swipe or a Discard button discards. "Save all with a
  category" saves every item that already has one.
- The quick-add sheet gesture is disabled (0.9.0); the review screen uses the sheet as is.

## 6. Permission and lifecycle

- Notification access is requested with a short explanation, then the system screen. Without it
  the feature is off and nothing else changes.
- Some phones stop the service in the background; the Impor screen detects this and offers
  reconnect. Notifications posted while the service is off cannot be recovered. This is an Android
  limit and is stated in the README.

## 7. Robustness and privacy

- Processing runs off the main thread. A notification posted twice (an update) is dropped by the
  fingerprint.
- Cleanup: SAVED and DISCARDED items older than 30 days are deleted; PENDING items older than 60
  days become EXPIRED.
- Raw text is excluded from backup, sync and logs.
- Parse failures never throw into the service: they are caught and stored as samples.

## 8. Testing

- `NotificationParserTest`: table of texts (incoming, outgoing, balance, one-time password,
  promotion, repeated amounts, decimal formats).
- `TransferMatcherTest`: valid pair, time gap, different amounts, same wallet.
- `ImportRepositoryTest`: dedup, wallet and category guesses, save through the ledger, discard,
  expiry, pair and split.
- `ImportProcessorTest`: end to end from strings to queue rows, disabled package ignored, failure
  to sample.
- Compose tests: review screen, save pre-fills the sheet, save all, settings screen states.
- Migration test for v6 → v7.
- Manual device checklist in the README (post a test notification, check the queue, check
  reconnect).

## 9. Out of scope

CSV/statement import; syncing the queue between phones; reading SMS; AI parsing of notifications;
matching admin fees in transfers; automatic saving without review.

## 10. Open items to settle in the plan

- Exact keyword tables per app. They start generic and are refined from the samples screen after
  the first real notifications.
- Whether the review screen is a tab inside Keuangan or a separate route (plan decides; a route
  reachable from Keuangan and Beranda is the default).

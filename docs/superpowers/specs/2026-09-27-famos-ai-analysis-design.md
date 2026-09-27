# FamOS — AI Analysis (Insight + Chat) — Design Spec

Date: 2026-09-27
Status: Approved (brainstorming session)
Builds on: MVP spec and stock/design-system spec.

## 1. Scope

- **Insight** on demand: a structured analysis of the household's bills,
  services and stock over the last 12 months, with 3–5 concrete suggestions.
- **Chat**: free-form questions about the household data.
- Provider: any OpenAI-compatible API. Default base URL
  `https://ai.sumopod.com/v1`, default model `glm-5.3-flash` (verified
  2026-09-27: `/v1/models`, `/v1/chat/completions`, SSE streaming work; the
  model is a reasoning model, so `max_tokens` must be large).

Non-goals: automatic/scheduled analysis, tool calling, sending photos.

## 2. Security and privacy

- The API key is **never** in source, git, tests, or the APK. The user enters
  it in Atur → AI. It is encrypted with AES-256-GCM using a key held in the
  Android Keystore (alias `famos_ai_key`) and the ciphertext + IV are stored
  in DataStore. Shown masked (`sk-YP••••9g`).
- Base URL must start with `https://`.
- Before the first request a consent dialog explains what is sent. Consent
  is stored and can be revoked in Atur → AI (revoking blocks requests until
  consent is given again).
- Sent: item names, amounts, intervals, due dates, and payment / service /
  refill history (dates, amounts, km, days late) for the last 12 months, plus
  monthly totals per category.
- **Not sent**: photos, `accountRef`, `plate`, `note`, `penaltyNote`,
  soft-deleted items or records.
- Manifest gains `android.permission.INTERNET` (first network permission).

## 3. Components (`core/ai/`)

- `AiConfig(baseUrl, model, consent)` in `AiSettingsStore` (DataStore).
- `SecretStore` interface `{ get(): String?; set(value: String); clear() }`;
  `KeystoreSecretStore` (production), `InMemorySecretStore` (tests).
- `AiClient(http: OkHttpClient)`:
  - `suspend fun listModels(baseUrl, key): List<String>` — GET `/models`;
    keep entries whose `mode` is `chat` or missing, excluding ids containing
    `embedding`, sorted.
  - `fun chatStream(baseUrl, key, model, messages): Flow<String>` — POST
    `/chat/completions` with `stream: true`, `max_tokens: 4000`,
    `temperature: 0.3`; emits `choices[0].delta.content` chunks; ignores
    `reasoning_content`, empty deltas, comments; stops on `data: [DONE]`.
    Cancelling the collector cancels the HTTP call.
  - Timeouts: connect 15 s, read 120 s.
  - Errors → `AiException(message)`: 401/403 "API key salah atau tidak
    berlaku", 404 "Model atau endpoint tidak ditemukan", 429 "Terlalu banyak
    permintaan, coba lagi nanti", 5xx "Server AI sedang bermasalah",
    `UnknownHostException`/`ConnectException` "Tidak ada koneksi internet",
    `SocketTimeoutException` "Waktu habis menunggu jawaban AI".
- `SseParser`: pure function turning SSE lines into content chunks / done.
- `AiSnapshotBuilder(db, clock)`: builds `AiSnapshot` (kotlinx.serialization)
  as compact JSON: `today`, `bills[]`, `assets[]`, `stock[]`,
  `monthlyTotals[] {month "2026-09", bills, services, stock}`. Late days for a
  bill payment = `max(0, doneAt - periodDueDate)`.
- `AiPrompts`: Indonesian system prompt (household assistant; use only the
  given data; never invent numbers; say when data is missing; Rupiah format
  `Rp350.000`; concise markdown). Insight prompt requests sections
  `## Ringkasan`, `## Tren pengeluaran`, `## Stok`, `## Ketepatan bayar`,
  `## Saran` (3–5 bullets).
- `AiRepository`:
  - `insight: Flow<Insight?>` from `filesDir/ai/insight.json`
    (`text`, `createdAt`, `model`).
  - `generateInsight(): Flow<String>` streams accumulated text; saves on completion.
  - `chat: Flow<List<ChatMessage>>` from `filesDir/ai/chat.json`
    (`role` USER/ASSISTANT, `text`, `at`), capped at 50 messages.
  - `ask(question): Flow<String>` sends system prompt + snapshot + last 20
    messages + question; appends both messages on completion (partial answer
    kept with suffix " …(terputus)" on error/cancel).
  - `clearChat()`.
  - Precondition errors: no key → "Isi API key di Atur → AI"; no consent →
    `ConsentRequired`.
- AI files are not part of backup.

## 4. UI

- Beranda HeroCard: translucent white button "✨ Analisis AI" → route `ai`.
- **Consent dialog** (first use or after revocation) with Setuju / Batal.
- **Layar AI** (TopAppBar "Analisis AI", action "Hapus chat"):
  - No key: EmptyState "Isi API key di Atur → AI" + button to settings.
  - Insight card: markdown text, caption "Dibuat <date time> · <model>",
    **Perbarui** (↔ **Stop** while streaming); first time a large
    **Buat insight** button.
  - Chat: user bubbles right (primary), AI bubbles left (surface, markdown),
    3 suggestion chips when empty, input + send button (disabled while
    streaming).
  - Errors: snackbar; partial text stays.
- **Atur → AI** section: API key (masked, Ubah / Hapus dialog), Base URL
  (dialog with https validation), Model (dialog: list from server + manual
  field), Tes koneksi (lists models and sends a 1-message request; shows
  "Terhubung · <model>" or the error), Cabut persetujuan.
- `Markdown` composable: `#`/`##`/`###` headings, `**bold**`, `- `/`* `/`1. `
  lists, paragraphs.

## 5. Testing

- Unit: `SseParser` (content chunks, reasoning ignored, `[DONE]`, keep-alive
  comments), `AiSnapshotBuilder` (no sensitive fields in JSON, deleted and
  >12-month data excluded, late days, monthly totals), markdown parser,
  base URL validation, key masking.
- MockWebServer: streaming assembles text; request has `Authorization:
  Bearer`, chosen model, `stream: true`; 401 → message; model list filtered.
- Robolectric: `AiRepository` saves insight, caps chat at 50, keeps partial
  answer on error, requires consent and key.
- No test calls the real server; the real key never appears in the repo.

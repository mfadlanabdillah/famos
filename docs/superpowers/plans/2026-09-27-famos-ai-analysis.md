# FamOS AI Analysis Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On-demand AI insight and chat over household data through an OpenAI-compatible API, with the key stored encrypted on device.

**Architecture:** `core/ai` holds pure pieces (SSE parser, snapshot builder, prompts, markdown parser) tested on the JVM, an OkHttp `AiClient` tested with MockWebServer, and `AiRepository` orchestrating settings, secret, snapshot and file storage. `feature/ai` renders the screen; settings gains an AI section.

**Tech Stack:** existing stack + OkHttp 5 (+ mockwebserver for tests), Android Keystore AES-GCM.

**Spec:** `docs/superpowers/specs/2026-09-27-famos-ai-analysis-design.md`

## Global Constraints

- The real API key never appears in code, tests, git, or APK.
- Base URL must be `https://`; default `https://ai.sumopod.com/v1`, model `glm-5.3-flash`.
- `max_tokens` 4000, `temperature` 0.3, `stream: true`.
- Never send photos, accountRef, plate, note, penaltyNote, or soft-deleted data.
- Consent required before any request.

## Review Focus

1. Snapshot JSON must not contain plate / accountRef / notes even when set — `AiSnapshotBuilderTest.excludesSensitive` (Task 2).
2. Reasoning-only SSE chunks must not produce text or an empty answer being saved as insight — `SseParserTest`, `AiRepositoryTest.emptyAnswerNotSaved` (Tasks 1, 4).
3. Wrong key (401) must show a clear message, not a crash — `AiClientTest.unauthorized` (Task 3).
4. Cancelling mid-stream keeps partial chat text — `AiRepositoryTest.partialKept` (Task 4).
5. http:// base URL rejected — `AiValidationTest` (Task 1).

---

### Task 1: Pure helpers — SSE parser, validation, masking, markdown parser
Files: `core/ai/Sse.kt`, `core/ai/AiValidation.kt`, `core/ui/MarkdownParser.kt`; tests alongside.
- [ ] Tests fail → implement → pass → commit `feat(ai): sse parser, validation, markdown parser`.

### Task 2: AiSnapshotBuilder + prompts
Files: `core/ai/AiSnapshot.kt`, `core/ai/AiSnapshotBuilder.kt`, `core/ai/AiPrompts.kt`; Robolectric test with in-memory DB.
- [ ] Tests fail → implement → pass → commit `feat(ai): data snapshot and prompts`.

### Task 3: AiClient (OkHttp, streaming, errors)
Files: `core/ai/AiClient.kt`; deps okhttp + mockwebserver; manifest INTERNET; `AiClientTest` with MockWebServer.
- [ ] Tests fail → implement → pass → commit `feat(ai): openai-compatible streaming client`.

### Task 4: Settings, secret store, repository
Files: `core/ai/SecretStore.kt` (Keystore + in-memory), `core/ai/AiSettingsStore.kt`, `core/ai/AiRepository.kt`, `AppContainer` wiring; `AiRepositoryTest` (MockWebServer + in-memory secret).
- [ ] Tests fail → implement → pass → commit `feat(ai): repository, encrypted key, settings`.

### Task 5: UI — AI screen, consent, hero button, Atur → AI, Markdown composable
Files: `feature/ai/Ai.kt`, `core/ui/Markdown.kt`, `feature/settings/AiSettings.kt`, `MainNav.kt`, `Dashboard.kt`, `Settings.kt`.
- [ ] assembleDebug, flow test (no-key state shows guidance; settings AI section visible) → commit `feat(ai): analysis screen and settings`.

### Task 6: Release
- [ ] All tests, version 0.3.0, assembleRelease, dist APK, README → commit `chore: v0.3.0`.

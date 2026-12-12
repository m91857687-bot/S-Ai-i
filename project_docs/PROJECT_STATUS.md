# PROJECT_STATUS — 2026-11-26

## Phase 1
- Requirements, architecture and project scaffold generated.
- User confirmed applicationId/namespace `com.sai.app` and minSdk 26.
- Gradle sync/build and device launch were not run. The user's workflow is to complete all five phases, then run consolidated tests and repairs in Google AI Studio.

## Phase 2 — implementation started
- Added Arabic-first Compose chat interface and message composer.
- Added Google sign-in entry point through Supabase Auth OAuth/deep link (`sai://auth`).
- Added Supabase client configuration through Gradle properties.
- Added SQL migration for profiles, conversations, messages, indexes, profile trigger and RLS.
- AI response generation is not connected; no fake assistant responses are produced. Real model integration belongs to Phase 3.
- Message state is currently in-memory only; persistent conversation CRUD/sync remains for later persistence work.
- Supabase project values and Google OAuth provider setup are not yet supplied/configured.
- Gradle sync/build, SQL migration, Google OAuth flow and runtime behavior have NOT been tested.

## Next
1. User supplies/configures Supabase project URL and publishable/anon key locally (never service-role key).
2. Configure Google provider and redirect URL in Supabase.
3. Review Phase 2 UI and backend migration; update based on user feedback.
4. Complete remaining Phase 2 integration work, then request approval before Phase 3.


## Supabase project configuration update
- User supplied the Supabase project URL and a publishable key.
- Values were written to the ignored root `local.properties` file.
- Gradle app configuration now reads custom values from `local.properties` (or CI Gradle project properties).
- This only configures the client endpoint/key. SQL migration execution, Google OAuth provider setup, redirect allow-list, and actual sign-in remain pending.
- No build or live network test was run.

## Phase 3 — initial increment started
- Added six stable model slots to the Android model registry.
- Connected the first slot's metadata to the existing Gemma 4 Worker URL.
- Left five slots disabled because their final model IDs and Worker URLs have not been supplied/approved.
- Added gateway API/security contract and Cloudflare free-tier research notes.
- No production AI request is wired yet: the existing Worker evidence is a prior GET test only; authenticated POST/JWT verification/rate limits/six-worker routing are not established.
- Phase 2 is not fully complete: Google OAuth verification, session lifecycle and persistent conversation CRUD remain outstanding. This dependency is explicitly retained rather than falsely marked complete.
- No SQL has been executed; all migrations remain staged for the end of all five phases.
- No Gradle sync/build or runtime test was run in this increment.

## Phase 4 — initial increment started
- Added Website Studio and Image Tools navigation screens.
- Website Studio accepts a natural-language prompt, imports HTML or ZIP and previews the discovered `index.html`; it intentionally has no manual code editor.
- WebView preview disables JavaScript, file/content access and network loads in this increment.
- Image tools include prompt UI, device image picker and analysis action surfaces.
- Website generation/edit, image generation and vision requests are not connected to real Workers yet; the UI reports this instead of fabricating results.
- ZIP CSS/image/script resources, durable project import/export, cloud persistence, image upload/storage, and chat image orchestration remain pending.
- No SQL was executed; database changes remain staged until all five phases are complete.
- No Gradle sync/build, emulator test or live backend/model request was run.

## Phase 4 continuation update (2026-11-26)
- Website Studio now supports local HTML/ZIP import, bounded ZIP extraction, local project preview with local asset routing, and ZIP export.
- AI website generation/editing, image generation, vision inference, cloud project persistence, and chat image orchestration remain pending.
- No build or runtime tests were executed in this update.
- SQL execution remains deferred until all five phases are complete.

## Phase 5 — initial increment started (2026-11-26)
- Added DataStore-based local persistence for the active chat message list.
- Added a settings screen storing theme and language preferences locally.
- Added staged `0002_phase5_user_settings.sql` with owner-scoped RLS; it has NOT been executed.
- Reworked bottom navigation so Chat, Website Studio and Image Tools are reachable from the main screen.
- Disabled JavaScript in the imported untrusted website preview as a safer default.
- Full multi-conversation management, app-wide preference application, cloud sync/outbox/conflict handling, completed auth lifecycle, secured AI gateway, real website/image AI endpoints and final integrated testing remain incomplete.
- No Gradle sync/build, unit test, device test, live backend request or SQL execution was performed.
- Per user decision, all SQL remains staged until all five phases are complete.

## AI Architecture Replacement — Unified Orchestrator & Three Ecosystems (2026-11-29)
- Replaced legacy AI system (`IntentRouter`, `AiModelRegistry`, `AiModel`, `GemmaWorkerClient`, `CloudflareVisionClient`, `CloudflareImageGenClient`) with the unified Orchestrator architecture (`ai/orchestrator/`, `ai/speech/`, `ai/files/`, `ai/ecosystem/`).
- Added `ConversationContextManager` and `TaskDagRunner` for sequential/parallel task coordination, attachment IDs, pending-question photo binding, and FLUX reference image edit chains.
- Added document/archive input & output handling (`DOCX`, `PDF`, `TXT`, `XLSX`, `CSV`, `PPTX`, `ZIP`) via Android SAF and `FileProvider`, plus `.m4a` voice recording for Whisper Large V3 Turbo that places transcripts into the input box without auto-sending.
- Preserved all existing user conversations (`ChatLocalStore`), media files, Google Sign-In (`SupabaseAuthRepository`), UI design, existing live Workers, and Supabase SQL/RLS untouched.
- Staged reference Backend files (`backend/orchestrator-worker/`, `backend/file-engine/`, `backend/supabase-staged/`) without deploying or modifying live services.



## V6 — Server Memory & Artifact Persistence
- Added server-side conversation history loading through Supabase.
- Added durable request idempotency ledger and controller task/lineage records.
- Added durable context state and attachment metadata registry.
- Added private `sai-artifacts` Storage bucket integration with signed URLs for generated outputs.
- Added server-generated user identity propagation from Router to the assigned Orchestrator.
- Added request-level usage telemetry fields for controller calls.
- Live deployment and end-to-end testing remain pending.


## V7 update — 2026-11-30
- Main GLM controller can explicitly command real file generation through the existing Documents Worker.
- Added DOCX/XLSX/PPTX/PDF/CSV/TXT generation paths.
- Added Browser Run binding for PDF rendering.
- Added Supabase migration 0007 for file-generation task metadata.
- Architecture remains 3 ecosystems × 6 Workers = 18 Workers, plus Router.

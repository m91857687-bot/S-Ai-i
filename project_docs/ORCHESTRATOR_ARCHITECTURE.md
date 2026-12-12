# S AI Unified Orchestrator & Three-Ecosystem Architecture

## Replaced Legacy System
All legacy client-side routing (`IntentRouter`), static model catalogue (`AiModelRegistry`, `AiModel`), and direct single-model workers (`GemmaWorkerClient`, `CloudflareVisionClient`, `CloudflareImageGenClient`) have been removed from the Android codebase.

## New Android Architecture
- **Configuration (`core/config/GatewayConfig.kt`):** Reads public endpoint URLs (`SAI_ORCHESTRATOR_URL`, `SAI_WHISPER_URL`, `SAI_FILE_ENGINE_URL`, `SAI_ECOSYSTEM_SYNC_URL`) from `BuildConfig`. Never exposes model IDs, ecosystem slots, or secrets.
- **Unified Orchestrator Client (`ai/orchestrator/OrchestratorGateway.kt`):** Sends authenticated requests (`Authorization: Bearer <Supabase JWT>`) to `/v1/orchestrate`, where **GLM-4.7-Flash** plans and executes sequential/parallel tasks across the user's assigned ecosystem.
- **Context & Lineage (`ai/orchestrator/ConversationContextManager.kt`):**
  - Preserves attachment IDs, task summaries, pending question prompts (e.g., photo-only replies bound to an earlier question), and reference-image edit chains for **FLUX.2 Klein 4B**.
- **Task Execution Coordinator (`ai/orchestrator/TaskDagRunner.kt`):**
  - Encodes multi-modal attachments in parallel, invokes the Orchestrator sequentially, and materializes generated images and output files in parallel.
- **Document & File Engine Support (`feature/files/` + `ai/files/FileEngineGateway.kt`):**
  - Supports `DOCX`, `PDF`, `TXT`, `XLSX`, `CSV`, `PPTX`, and `ZIP` via Android SAF (`OpenMultipleDocuments`), with safe ZIP entry inspection and Download/Share helpers.
- **Voice Input (`feature/voice/` + `ai/speech/WhisperSpeechGateway.kt`):**
  - Records `.m4a` AAC audio (`RECORD_AUDIO` runtime permission) and transcribes via **Whisper Large V3 Turbo** directly into the composer input box for user review before sending.
- **Ecosystem Assignment (`ai/ecosystem/EcosystemAccountSync.kt`):**
  - Triggers silent backend registration after Google Sign-In so first-time users are permanently assigned round-robin to Ecosystem 1, 2, or 3 on the server.

## Preserved Assets & Data
- All existing Google Sign-In flows (`SupabaseAuthRepository`, `AuthViewModel`, `LoginScreen`), visual identity (`SAITheme`, `ElectricBlueGlow`), and saved local conversations (`ChatLocalStore` `saved_conversations_v2`) are preserved with backward-compatible serialization.
- Existing Workers and Supabase SQL/RLS/Auth remain untouched.

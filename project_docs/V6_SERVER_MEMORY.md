# S AI V6 — Server Memory & Artifact Persistence

V6 moves the durable state that matters to the backend while keeping Android as the user interface and local cache.

## Request lifecycle

`Android -> Router -> assigned ecosystem Orchestrator -> GLM controller -> specialists -> GLM -> Supabase`

The Router adds `x-sai-user-id` only after validating the user's Supabase JWT. The Orchestrator uses that server-generated identity for persistence.

## Durable state

### `sai_request_runs`

Provides request idempotency. A completed request with the same UUID is returned without re-running the models.

### `sai_task_runs`

Records each controller command, round, dependency list, execution mode, status, output attachment IDs, summary and duration.

### `sai_context_states`

Stores pending-question state, active image reference, image edit lineage, known attachment IDs and recent task summaries.

### `sai_attachments`

Stores metadata for user inputs and generated artifacts. Binary user inputs are not duplicated into Postgres.

## Generated artifacts

Generated binary outputs can be uploaded by the Orchestrator to the private `sai-artifacts` bucket. The client receives a time-limited signed URL. This keeps the main controller response small and avoids repeatedly embedding generated binaries in JSON.

## Honest boundary

V6 does not claim that all binary generation formats are complete. Artifact storage is complete as a persistence mechanism; the actual generators for DOCX/XLSX/PDF/PPTX still need dedicated implementations where requested.

# S AI V6 Deployment

## Topology

There are **18 Workers in 18 Cloudflare accounts**:

- Ecosystem 1: Orchestrator, Chat, Vision, Documents, Image, Whisper
- Ecosystem 2: Orchestrator, Chat, Vision, Documents, Image, Whisper
- Ecosystem 3: Orchestrator, Chat, Vision, Documents, Image, Whisper
- Plus one public Router Worker

The first Worker in every ecosystem is the **GLM-4.7-Flash main controller**.

## V6 controller behavior

The Router only authenticates the user and chooses the user's permanent ecosystem. It does not choose specialist models.

The ecosystem Orchestrator:

1. loads durable conversation history from Supabase when server persistence is configured;
2. asks GLM to produce a structured task plan;
3. validates the plan and its task budget;
4. executes independent specialist commands in parallel;
5. executes dependent commands after their dependencies finish;
6. stores task/lineage records;
7. gives the specialist results back to GLM;
8. allows GLM to issue follow-up commands when the first round is insufficient;
9. stores generated artifacts in the private `sai-artifacts` Supabase Storage bucket when they fit the configured server-storage limit;
10. returns short-lived signed URLs for stored artifacts;
11. writes the final user/assistant messages and context state to Supabase;
12. stores a request result so a repeated request ID is idempotent.

## Secrets

### Every specialist Worker

```text
INTERNAL_TOKEN
```

### Every Orchestrator

```text
INTERNAL_TOKEN
CHAT_TOKEN
VISION_TOKEN
DOCUMENTS_TOKEN
IMAGE_TOKEN
WHISPER_TOKEN
SUPABASE_SERVER_KEY   # preferred current Supabase secret key
```

For compatibility with older Supabase projects, `SUPABASE_SERVICE_ROLE_KEY` is also accepted.

### Router

```text
SUPABASE_SERVER_KEY   # preferred
ECOSYSTEM_1_TOKEN
ECOSYSTEM_2_TOKEN
ECOSYSTEM_3_TOKEN
```

The legacy `SUPABASE_SERVICE_ROLE_KEY` is also accepted.

**Never put either server key or any Cloudflare internal token in the Android APK.**

## Supabase

Run migrations in order:

```text
supabase/migrations/0001_phase2_auth_chat.sql
supabase/migrations/0002_phase5_user_settings.sql
supabase/migrations/0003_phase6_projects_media_usage.sql
supabase/migrations/0004_ecosystem_assignment.sql
supabase/migrations/0005_sai_server_memory_runs.sql
```

The V6 migration creates:

- `sai_request_runs` — request idempotency and final-response ledger
- `sai_task_runs` — controller task/lineage history
- `sai_context_states` — durable conversation/image context
- `sai_attachments` — attachment and generated-artifact metadata
- `sai-artifacts` — private Storage bucket for generated outputs

## Deployment order

1. Execute the five Supabase migrations.
2. Deploy the five specialist Workers in each ecosystem.
3. Record their Worker URLs.
4. Put the specialist URLs into the corresponding Orchestrator `wrangler.toml`.
5. Configure each Orchestrator's Supabase URL and server key secret.
6. Deploy each Orchestrator.
7. Record the three Orchestrator URLs.
8. Put those URLs into the Router `wrangler.toml`.
9. Configure Router Supabase URL and server key.
10. Deploy Router.
11. Set Android `SAI_ORCHESTRATOR_URL` to the Router URL.
12. Run live tests for authentication, round-robin assignment, text, image, documents, audio, follow-up controller rounds, persistence and artifact downloads.

## Artifact storage behavior

Generated images/files are first produced by the specialist Worker. The main controller then uploads them to the private Supabase Storage bucket when they are within the server-storage limit. The Android client receives a signed download URL rather than a large base64 payload.

If storage is unavailable or an artifact is above the configured server-storage limit, the V6 code keeps the binary response as a fallback instead of pretending that storage succeeded.

## Important current limitation

PPTX input is not claimed as supported by the Cloudflare Markdown Conversion path until a real parser is added. Real DOCX/XLSX/PDF/CSV conversion uses Cloudflare's Markdown Conversion binding where the current account/model plan supports it.

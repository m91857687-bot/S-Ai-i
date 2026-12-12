# S AI V7 Deployment

## Topology

The topology remains exactly **18 Workers across 18 Cloudflare accounts + 1 public Router Worker**.

Each ecosystem still contains exactly six Workers:

1. Orchestrator — GLM-4.7-Flash main controller
2. Chat — GPT-OSS-20B
3. Vision — Llama 4 Scout
4. Documents — Gemma 4 + file extraction + real file generation
5. Image — FLUX.2 Klein 4B
6. Whisper — Whisper Large V3 Turbo

V7 does **not** add a seventh Worker.

## V7 file generation

The Documents Worker can now generate real files:

- DOCX
- XLSX
- PPTX
- PDF
- CSV
- TXT

DOCX/XLSX/CSV/TXT are generated directly in the Documents Worker.
PPTX uses `pptxgenjs` 4.0.1, which provides an ES module build documented for Cloudflare Workers/serverless environments.
PDF uses the Cloudflare Browser Run `BROWSER` binding so the Worker can render HTML/CSS to a real PDF.

Cloudflare Browser Run is available on Free and Paid plans; Free accounts currently have a 10-minute/day Browser Run allowance, while Paid plans include 10 hours/month before additional usage is billed. Check the current plan/limits before production launch.

## Documents Worker configuration

Each of the three Documents Workers needs this binding in `wrangler.toml`:

```toml
[browser]
binding = "BROWSER"
```

The Documents Worker package includes:

```json
"dependencies": {
  "pptxgenjs": "4.0.1"
}
```

Run `npm install` inside each Documents Worker before deployment so Wrangler can bundle the dependency.

## Controller protocol

When GLM decides that the user needs a real file, it sends a structured task containing:

- `operation: "GENERATE_FILE"`
- `outputFormat: "docx" | "xlsx" | "pptx" | "pdf" | "csv" | "txt"`
- optional `fileName`
- the exact generation instruction
- dependencies when earlier analysis is required

This keeps file generation under the main controller instead of putting file decisions in Android.

## Supabase

Run migrations in order, including the new V7 migration:

```text
supabase/migrations/0001_phase2_auth_chat.sql
supabase/migrations/0002_phase5_user_settings.sql
supabase/migrations/0003_phase6_projects_media_usage.sql
supabase/migrations/0004_ecosystem_assignment.sql
supabase/migrations/0005_sai_server_memory_runs.sql
supabase/migrations/0007_sai_file_generation.sql
```

Migration 0007 adds controller file-generation metadata to `sai_task_runs`.

## Deployment order

1. Run the Supabase migrations.
2. In each ecosystem, deploy Chat, Vision, Documents, Image and Whisper.
3. Configure the Documents Worker's `BROWSER` binding.
4. Record all five specialist Worker URLs.
5. Configure and deploy the Orchestrator.
6. Record the three Orchestrator URLs.
7. Configure and deploy the Router.
8. Set Android `SAI_ORCHESTRATOR_URL` to the Router URL.
9. Run live tests for DOCX, XLSX, PPTX and PDF generation.

## Honest testing boundary

V7 was statically type-checked in this workspace. DOCX/XLSX/PPTX generation was also exercised locally and the generated OOXML packages opened successfully in LibreOffice during validation.

The real Cloudflare Browser Run PDF path and the 18 deployed Workers still require deployment in the user's actual Cloudflare accounts. They have not been falsely marked as live-tested here.

# S AI V5 Deployment

## Topology

There are 18 Workers in 18 Cloudflare accounts:

- Ecosystem 1: Orchestrator, Chat, Vision, Documents, Image, Whisper
- Ecosystem 2: Orchestrator, Chat, Vision, Documents, Image, Whisper
- Ecosystem 3: Orchestrator, Chat, Vision, Documents, Image, Whisper
- Plus one public Router Worker

The first Worker in every ecosystem is the GLM-4.7-Flash main controller.

## Controller behavior

The Router chooses the user's permanent ecosystem. The ecosystem Orchestrator then:

1. asks GLM to produce a structured task plan;
2. validates the plan;
3. executes independent specialist commands in parallel;
4. executes dependent commands after their dependencies finish;
5. gives the results back to GLM;
6. allows GLM to issue follow-up commands when necessary;
7. asks GLM to synthesize one final response.

The client never selects a specialist model.

## Secrets

Each specialist Worker:

```text
INTERNAL_TOKEN
```

Each Orchestrator:

```text
INTERNAL_TOKEN
CHAT_TOKEN
VISION_TOKEN
DOCUMENTS_TOKEN
IMAGE_TOKEN
WHISPER_TOKEN
```

Router:

```text
SUPABASE_SERVICE_ROLE_KEY
ECOSYSTEM_1_TOKEN
ECOSYSTEM_2_TOKEN
ECOSYSTEM_3_TOKEN
```

No secret belongs in the Android APK.

## Deployment order

1. Run the Supabase ecosystem assignment migration.
2. Deploy the five specialist Workers in each ecosystem.
3. Record their Worker URLs.
4. Put the specialist URLs into the corresponding Orchestrator `wrangler.toml`.
5. Deploy each Orchestrator.
6. Record the three Orchestrator URLs.
7. Put those URLs into the Router `wrangler.toml`.
8. Deploy the Router.
9. Set the Android `SAI_ORCHESTRATOR_URL` to the Router URL.
10. Run live end-to-end tests for login, routing, text, image, documents, and audio.

## Documents

The Documents Worker uses the Workers AI Markdown Conversion binding to convert supported binary formats to text/Markdown before sending the extracted content to Gemma. Cloudflare currently documents support for PDF, DOCX, XLS/XLSM/XLSB, CSV and several other formats. PPTX is not listed in the current supported-format list and therefore is not claimed as supported yet.

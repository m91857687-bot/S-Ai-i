# S AI V5 — Main Controller Command Protocol

## Core rule
Each ecosystem has one main GLM-4.7-Flash Orchestrator. It is the only decision-maker inside that ecosystem.

The Android client and public Router do not choose specialist models.

## Controller loop
1. Router authenticates the user and forwards the request to the permanently assigned ecosystem Orchestrator.
2. GLM receives the user request, recent context, attachments, and any previous specialist results.
3. GLM returns a structured command plan.
4. The Orchestrator validates the plan and dispatches specialist commands.
5. Independent commands run in parallel; commands with `dependsOn` run after their dependencies.
6. Specialist results are returned to the Orchestrator.
7. GLM reviews those results and can issue additional commands when the first round is insufficient.
8. When enough evidence exists, GLM produces one final user-facing response.

## Command roles
- CHAT -> GPT-OSS-20B
- VISION -> Llama 4 Scout
- DOCUMENTS -> Gemma 4 + Cloudflare Markdown Conversion
- IMAGE -> FLUX.2 Klein 4B
- WHISPER -> Whisper Large V3 Turbo

The controller never receives provider secrets and never exposes internal model/account information to Android.

## Safety limits
- Maximum controller rounds: 4
- Maximum total specialist tasks per request: 20
- Maximum tasks in one round: 8
- Specialist command timeout: 60 seconds
- Failed specialist requests may be retried once.
- Binary image/file payloads are not copied into the controller's result context after generation; only metadata/results are retained there.

## File processing
The Documents Worker now uses Cloudflare Workers AI Markdown Conversion for supported binary formats before asking Gemma to analyze the extracted content. Current Cloudflare documentation lists PDF, DOCX, XLS/XLSM/XLSB, CSV and other formats as supported. PPTX is not currently listed in that supported-format list, so the system must not pretend to parse PPTX until a real parser is added.

## V6 persistence layer

The controller loop remains the V5 decision protocol, but V6 makes the state durable:

- Server conversation history is loaded from Supabase when configured.
- Request IDs are idempotent through `sai_request_runs`.
- Every specialist command is recorded in `sai_task_runs`.
- Conversation context and image lineage are recorded in `sai_context_states`.
- Input and generated attachment metadata are recorded in `sai_attachments`.
- Generated binaries can be stored privately and returned through signed URLs.

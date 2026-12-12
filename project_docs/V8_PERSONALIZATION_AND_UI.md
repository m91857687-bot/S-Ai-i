# S AI V8 — Personalization, Memory, UI and Image Worker

## User experience

- The chat uses a clean sans-serif typography with comfortable 16sp body text and 25sp line height.
- Assistant messages are presented in a ChatGPT-like open layout instead of a large bordered card.
- The main controller is instructed to use emojis selectively according to the message type and language, without emoji spam.
- Supported app languages: English, Arabic, Spanish, Simplified Chinese, Portuguese.
- `system` language uses the Android device locale. If Android selects an unsupported locale, the default English resources are used.

## Personalization

Settings > Personalization contains:

1. Memory
   - Lists saved memories.
   - User can add and delete memories.
   - User can also say phrases such as "remember this" / "احفظ هذا في ذاكرتك" in chat.
   - The main controller may save durable, useful, non-sensitive facts/preferences on its own.
   - Secrets such as passwords, API keys and verification codes are rejected from memory storage.
2. Custom instructions
   - User-defined communication instructions stored server-side.
   - Included in controller and final synthesis context.
3. About me
   - Optional profile generated from useful, non-sensitive conversation context.
   - Can be disabled at any time. When disabled, S AI does not use or update the profile.

## Server API

`GET /v1/personalization`

Returns memories, custom instructions and About me state.

`POST /v1/personalization`

Supported actions:
- `save_memory`
- `delete_memory`
- `save_instructions`
- `set_about_me`

The Router authenticates the user with Supabase and forwards the request only to the user's assigned ecosystem Orchestrator.

## Image Worker

Each ecosystem still has exactly six Workers. The IMAGE Worker uses:

`@cf/black-forest-labs/flux-2-klein-4b`

It accepts text prompts, optional width/height/guidance/seed, and up to four reference images through multipart input. FLUX.2 Klein 4B uses a fixed four-step distilled pipeline; the Worker does not expose a configurable `steps` field.

Reference images are prepared on Android at up to 512px so they satisfy the documented multi-reference input constraint.

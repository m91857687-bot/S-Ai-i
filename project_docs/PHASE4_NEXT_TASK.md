# Phase 4 — Next implementation tasks

1. Finalize the authenticated Cloudflare gateway request/response contract and deploy secure POST routes. The current known Worker was only verified with a GET smoke test; do not send user prompts or images to it yet.
2. Implement an Android gateway client that obtains the current Supabase access token from the auth session and sends requests over HTTPS.
3. Implement website generation/edit responses as a validated file manifest (path + content + MIME), then apply them atomically to the local workspace with strict path/size limits.
4. Implement image generation response handling (binary or provider URL contract), local save/share, and error/timeout states.
5. Implement vision upload using the prepared JPEG, with user consent and strict size/time limits.
6. Implement chat attachment orchestration: vision helper output returns to the original primary chat model without changing the conversation's primary model.
7. Keep all schema changes as SQL migration files only; do not execute them on Supabase until all five phases are complete.

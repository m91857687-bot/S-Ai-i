# S AI V8 deployment notes

## Architecture remains unchanged

- 3 ecosystems.
- 6 Cloudflare accounts per ecosystem.
- 1 Worker per account.
- 18 specialist/main Workers total, plus Router.
- The first Worker in every ecosystem is the main GLM controller.
- The main controller alone decides which of the other five Workers to call, can run them in parallel/sequentially, receives results, can request follow-up work, and writes the final response.

## New Supabase migration

Run:

`supabase/migrations/0008_sai_personalization.sql`

It creates:

- `sai_memories`
- `sai_custom_instructions`
- `sai_user_profiles`

and expands supported client locale preferences to `system`, `en`, `ar`, `es`, `zh`, `pt`.

## New Router paths

The authenticated Android client uses the Router for:

- `GET /v1/personalization`
- `POST /v1/personalization`
- `POST /v1/orchestrate`

The Router verifies the Supabase JWT and forwards the request to the user's permanently assigned ecosystem.

## Image Worker

Each IMAGE Worker uses:

`@cf/black-forest-labs/flux-2-klein-4b` for standard images and `black-forest-labs/flux-3-image-klein` for high-resolution/text-heavy images.

It is still one of the six Workers and is never deployed as a seventh Worker.

Set the secret:

`wrangler secret put INTERNAL_TOKEN`

The Orchestrator's `IMAGE_TOKEN` must match this value.

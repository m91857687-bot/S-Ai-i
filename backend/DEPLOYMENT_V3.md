# S AI V3 deployment — 3 ecosystems × 6 Cloudflare accounts

## Topology

There are **18 Workers in 18 Cloudflare accounts**:

| Ecosystem | Account/Worker | Model |
|---|---|---|
| 1 | E1 Orchestrator | GLM-4.7-Flash |
| 1 | E1 Chat | GPT-OSS-20B |
| 1 | E1 Vision | Llama 4 Scout |
| 1 | E1 Documents | Gemma 4 26B A4B |
| 1 | E1 Image | FLUX.2 Klein 4B |
| 1 | E1 Whisper | Whisper Large V3 Turbo |
| 2 | E2 Orchestrator | same |
| 2 | E2 Chat | same |
| 2 | E2 Vision | same |
| 2 | E2 Documents | same |
| 2 | E2 Image | same |
| 2 | E2 Whisper | same |
| 3 | E3 Orchestrator | same |
| 3 | E3 Chat | same |
| 3 | E3 Vision | same |
| 3 | E3 Documents | same |
| 3 | E3 Image | same |
| 3 | E3 Whisper | same |

Plus one public Router Worker. The Router does not call Workers AI.

## Why this matches your new requirement

One Cloudflare account contains one Worker. Therefore each model gets its own Cloudflare account and its own Workers AI binding. Each ecosystem repeats the six-account pattern independently.

## Deploy specialist workers first

For every specialist Worker, in its own Cloudflare account:

```bash
npm install
npx wrangler login
npx wrangler deploy
npx wrangler secret put INTERNAL_TOKEN
```

Use a different strong random `INTERNAL_TOKEN` for every Worker.

Record each deployed URL.

## Deploy Orchestrator

For the ecosystem's Orchestrator account:

```bash
npm install
npx wrangler deploy
npx wrangler secret put INTERNAL_TOKEN
npx wrangler secret put CHAT_TOKEN
npx wrangler secret put VISION_TOKEN
npx wrangler secret put DOCUMENTS_TOKEN
npx wrangler secret put IMAGE_TOKEN
npx wrangler secret put WHISPER_TOKEN
```

`INTERNAL_TOKEN` is the token used by the Router to reach the Orchestrator.
The five role tokens are the tokens configured on the five specialist Workers.

Then set the five `*_WORKER_URL` values in `wrangler.toml` and redeploy.

## Router

Configure:

- `SUPABASE_URL`
- `ECOSYSTEM_1_ORCHESTRATOR_URL`
- `ECOSYSTEM_2_ORCHESTRATOR_URL`
- `ECOSYSTEM_3_ORCHESTRATOR_URL`

Secrets:

```bash
npx wrangler secret put SUPABASE_SERVICE_ROLE_KEY
npx wrangler secret put ECOSYSTEM_1_TOKEN
npx wrangler secret put ECOSYSTEM_2_TOKEN
npx wrangler secret put ECOSYSTEM_3_TOKEN
```

Each `ECOSYSTEM_N_TOKEN` must equal the `INTERNAL_TOKEN` of that ecosystem's Orchestrator.

## Supabase

Run `backend/supabase-staged/0005_ecosystem_assignment_atomic.sql` after checking your existing schema. It creates the permanent atomic round-robin assignment function.

## Security rules

- No Cloudflare secret goes into Android.
- Android talks only to Router.
- Router talks only to the assigned Orchestrator.
- Orchestrator talks only to its own five specialist Workers.
- Specialist Workers reject requests without their internal token.
- Ecosystem numbers and model names are never returned to Android.

## Verification sequence

1. Google login.
2. Router validates Supabase session.
3. Supabase function returns permanent ecosystem assignment.
4. Router forwards to that ecosystem's Orchestrator.
5. Orchestrator plans tasks using GLM.
6. Independent specialist Workers execute tasks.
7. Orchestrator synthesizes one final response.
8. Android receives only the public response payload.

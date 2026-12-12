# S AI Architecture — Six Workers per Ecosystem

## Runtime topology

Android -> Router Worker -> exactly one ecosystem Orchestrator.

There are three independent ecosystems. Each ecosystem has six Cloudflare accounts, with one Worker in each account:

1. Orchestrator — GLM-4.7-Flash
2. Chat — GPT-OSS-20B
3. Vision — Llama 4 Scout 17B 16E
4. Documents — Gemma 4 26B A4B + file conversion
5. Image — FLUX.2 Klein 4B
6. Speech — Whisper Large V3 Turbo

Total: 18 Workers across 18 accounts, plus one public Router Worker.

## Responsibility

The Router performs only authentication, permanent ecosystem assignment, and forwarding.

The Orchestrator is the main brain of its ecosystem. GLM plans tasks, sends commands to specialists, collects results, may issue follow-up commands, and synthesizes the final answer.

Android never calls specialist Workers directly and never receives model/account details.

## Assignment

The Supabase RPC atomically assigns new users round-robin with:

`((registration_order - 1) % 3) + 1`

The assignment is permanent.

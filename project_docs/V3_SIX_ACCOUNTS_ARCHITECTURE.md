# S AI V3 — 3 ecosystems × 6 Cloudflare accounts

Each ecosystem contains exactly six Cloudflare accounts, with exactly one Worker in each account:
1. Orchestrator — GLM-4.7-Flash
2. Chat — GPT-OSS-20B
3. Vision — Llama 4 Scout 17B 16E
4. Documents — Gemma 4 26B A4B
5. Image — FLUX.2 Klein 4B
6. Speech — Whisper Large V3 Turbo

Total: 18 Cloudflare accounts / 18 Workers, plus one public Router Worker. The Router performs authentication and permanent ecosystem assignment only. The Orchestrator calls the five specialist Workers using private internal tokens. Android never calls a specialist directly.

Important: Workers AI model availability and pricing are controlled by Cloudflare. The model IDs are configured centrally in source and must be rechecked before deployment.

# Cloudflare Workers AI — free-tier constraints checked 2026-11-26

Cloudflare's official pricing documentation says Workers AI has a total free allocation of 10,000 Neurons per day. The allocation is shared by all Workers AI models within an account and resets at 00:00 UTC. On Workers Free, requests fail after the allocation is exhausted. Workers Paid is priced at $0.011 per 1,000 Neurons above the daily free allocation. Some model IDs require a paid billing method and cannot be treated as free merely because an account has unused Neurons.

The existing architecture uses six separate Cloudflare accounts, one per endpoint. If each account independently qualifies for its own free allocation, each account's quota is separate; this does not make each model in a given account receive a separate 10,000-Neuron quota. Account eligibility and billing settings must be checked in each dashboard before launch.

Do not select models that require Workers Paid or prepaid AI Gateway credits, because the project constraint is to avoid mandatory paid access. Recheck the official model catalog and pricing before final model approval; availability and billing requirements can change.

Official sources:
- https://developers.cloudflare.com/workers-ai/platform/pricing/
- https://developers.cloudflare.com/workers-ai/models/
- https://developers.cloudflare.com/changelog/post/2026-07-28-models-require-workers-paid/

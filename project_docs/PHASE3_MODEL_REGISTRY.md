# Phase 3 — AI Model Registry and Routing

## Product-level slots
The app is prepared for six independently hosted model endpoints, one Cloudflare account/Worker per slot:

1. Primary chat — configured to the existing Gemma 4 Worker.
2. Chat specialist — pending endpoint/model selection.
3. Reasoning specialist — pending endpoint/model selection.
4. Code / website specialist — pending endpoint/model selection.
5. Image generation — pending endpoint/model selection.
6. Vision specialist — pending endpoint/model selection.

The slot roles are an initial architecture proposal, not a final commitment to provider model IDs. The user has not approved the remaining five model names or supplied their Worker URLs. Unconfigured slots are disabled and must not be presented as operational.

## Confirmed first endpoint
- Worker: `s-ai-gatewa`
- URL: `https://s-ai-gatewa.m562552hgy.workers.dev/`
- Provider model ID: `@cf/google/gemma-4-26b-a4b-it`
- User previously verified a GET test response from this endpoint. That proves the simple test route worked at that time only; it does not prove authenticated chat POST, streaming, conversation context, or production security.

## Required server-side flow
Android app -> Supabase-authenticated request -> S AI Gateway -> selected account-specific Worker -> Cloudflare Workers AI.

The Android app must never contain Cloudflare account API tokens, Worker secrets, or service-role credentials. A client-visible endpoint URL is not a secret. The gateway must validate the Supabase JWT, authorize model/feature access, enforce request size and rate limits, route only to configured Workers, normalize provider responses, and return safe errors.

## Chat context policy
The conversation's selected primary chat model remains the owner of the conversation. If a message includes an image, the orchestrator may call the vision endpoint as a helper, then pass the vision result and conversation context to the original chat model. The helper must not replace the conversation's primary model.

## Current implementation boundary
The Android registry contains six stable slots. Only Gemma is enabled. No assistant response is fabricated. The app is not yet wired to send production chat requests because the current Worker was only verified using a GET test route, and the current Supabase auth/session flow is not yet complete.

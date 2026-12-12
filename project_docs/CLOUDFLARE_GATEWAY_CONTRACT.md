# S AI Gateway Contract — Phase 3

## Proposed authenticated request
`POST /v1/chat`

Headers:
- `Authorization: Bearer <Supabase access token>`
- `Content-Type: application/json`

Body:
```json
{
  "conversationId": "uuid",
  "modelId": "gemma-primary",
  "messages": [
    {"role": "user", "content": "..."}
  ]
}
```

## Proposed response
```json
{
  "requestId": "opaque-id",
  "modelId": "gemma-primary",
  "output": {"role": "assistant", "content": "..."},
  "usage": {"inputTokens": 0, "outputTokens": 0}
}
```

Usage fields may be omitted when the provider does not return reliable token accounting. Do not invent usage numbers.

## Required gateway controls
- Validate Supabase JWT signature/issuer/audience and expiry; do not trust a user ID supplied in JSON.
- Keep all account tokens and inter-worker credentials in Cloudflare Worker Secrets.
- Allowlist six known model IDs and their configured Worker destinations.
- Reject disabled/unconfigured slots.
- Enforce body size, timeout, concurrency and per-user rate limits.
- Avoid logging prompts, image payloads, JWTs or secrets.
- Return normalized error codes without exposing provider internals.
- Apply CORS only to known app/web origins where applicable; CORS is not authentication.

This is a design contract, not an assertion that the existing Worker currently implements these routes or controls.

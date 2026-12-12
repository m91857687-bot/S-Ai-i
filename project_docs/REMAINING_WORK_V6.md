# S AI V6 — Honest Remaining Work

Completed in V6:
- server-side conversation history loading;
- durable request idempotency;
- durable controller task/lineage records;
- durable context state;
- attachment metadata registry;
- private generated-artifact storage with signed URLs;
- request-level usage telemetry with duration/provider-usage fields;
- Router -> Orchestrator user identity propagation.

Still required before public production launch:
1. Execute migration 0005 in the real Supabase project.
2. Deploy all 18 Workers plus Router in the user's actual Cloudflare accounts.
3. Configure the 18 specialist/orchestrator internal tokens and all Worker URLs.
4. Live-test the full controller loop against real Workers AI models.
5. Add robust server-side rate limiting/concurrency controls and abuse protection.
6. Add streaming for long controller responses and long-running operations.
7. Complete real file generation for requested output formats (DOCX/XLSX/PDF/PPTX where needed).
8. Add a real PPTX input parser if PPTX upload is required.
9. Add large-file resumable upload flow instead of base64 JSON for large Android inputs.
10. Restrict public CORS/origins and perform a security review before launch.
11. Verify current Cloudflare model availability, pricing and account limits immediately before deployment.
12. Run Android release build and device tests after the backend URL is configured.

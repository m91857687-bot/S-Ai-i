# Phase 5 — next tasks

1. Expand local persistence from one active chat to a full conversation repository (create/list/rename/archive/delete, messages per conversation).
2. Apply theme and language preferences across the full Compose application and persist selected model preference with explicit server availability checks.
3. Complete auth session restoration, sign-out, account state UI and OAuth redirect documentation/configuration.
4. Implement cloud repository interfaces and sync orchestration (pending-write queue, idempotency, bounded retry/backoff, conflict policy) without executing SQL.
5. Add staged migrations for any final schema requirements and reconcile all migrations only after all five phases.
6. Complete AI gateway and media integration only after inspecting/deploying secure Worker POST endpoints; do not treat the current GET test as production inference.
7. Consolidate test instructions and handoff checklist for Google AI Studio after phase completion.

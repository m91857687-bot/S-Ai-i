# Phase 4 — Website Studio

## Product rules
- Website creation and modification happen through natural-language prompts.
- No manual HTML/CSS/JS source editor is exposed to the user.
- Provide preview, import, and export actions.

## Implemented in the current increment
- Prompt-only create/edit action surface; it clearly reports that AI generation is not connected.
- Import a standalone HTML file or ZIP project into app-private persistent storage.
- ZIP extraction rejects absolute paths, traversal paths, colon paths, excessive file counts, and oversized entries/projects (500 files, 8 MB per file, 30 MB total).
- Standalone HTML import is limited to 8 MB.
- ZIP import requires `index.html` at the project root.
- ZIP export of the locally imported project using Android's document picker.
- WebView resolves project-local CSS/images/scripts through a strict virtual origin (`https://preview.sai.local`). File/content access is disabled and non-local network requests are blocked.
- JavaScript is enabled for normal site interactions; no JavaScript bridge is exposed to the page.

## Not implemented / pending
- Real AI website generation and prompt-based editing POST calls.
- Authenticated gateway contract, server-side project ownership checks, model routing and quotas.
- Persistent cloud project/version storage and Supabase/Storage RLS integration (SQL remains staged only).
- ZIP formats with a wrapping top-level folder; current importer expects root `index.html`.
- Full HTML/WebView security review before public release.

## Required backend contract
`POST /v1/website/generate` and `POST /v1/website/edit` must require Supabase JWT, validate prompt and project size, select only the authorized code/website model, and return a structured project manifest plus files. The Android client must not contain provider credentials or call Cloudflare account APIs directly.

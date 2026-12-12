# DECISIONS

## Confirmed decisions
- Product: S AI; Android application.
- Package/application ID: `com.sai.app` — confirmed by user on 2026-11-26. It can still be changed before publication, but treat it as the selected ID unless the user requests a change.
- Minimum Android version: Android 8.0 (API 26) — confirmed by user on 2026-11-26.
- Kotlin, Jetpack Compose, Material 3, MVVM + Clean Architecture.
- Supabase for authentication/data; Cloudflare Workers for model gateway/routing.
- Six model endpoints target; separate Cloudflare account/Worker per model.
- Gemma 4 is the first model endpoint.
- Website Studio is prompt-driven, with preview and project import/export; no manual code editor.
- Arabic/English with RTL/LTR.

## Still to verify
- Gradle/AGP/Kotlin/Compose version compatibility through an actual Gradle sync and build.
- Device/emulator launch and runtime behavior.
- Production security controls and backend integration.

## Phase 2 implementation decisions
- Chat UI is Arabic-first in this increment; localization resources and complete RTL/LTR switching are handled in the broader app polish work.
- Chat does not fabricate assistant replies. Model gateway integration is Phase 3.
- Google account sign-in uses Supabase Auth OAuth deep-link return URI `sai://auth`.
- Supabase URL and publishable/anon key are supplied through Gradle project properties/local.properties; service-role credentials are forbidden in the Android client.
- Phase 2 SQL defines profiles, conversations and messages with owner-based RLS. SQL has been authored but not executed against the user's Supabase project.
- Chat message UI state is currently in-memory; persistent cloud CRUD and durable local cache remain to be implemented in subsequent Phase 2/persistence work.

## Phase 3 initial decisions
- Six logical model slots are represented in code; one Cloudflare account/Worker is intended per slot.
- Only the existing Gemma 4 endpoint is enabled. The other five slots remain disabled until selected and configured.
- Model roles are provisional architecture slots, not final model/provider approvals.
- The conversation primary model remains unchanged when a vision helper is invoked; the helper's result is returned to the original model for final response.
- All Cloudflare secrets remain server-side. Android receives only the public gateway URL and the user's Supabase access token when authenticated.
- No SQL execution on Supabase until all five phases are complete, per user instruction.

## Phase 5 workflow decisions
- User explicitly defers all SQL execution until after all five development phases; migrations may be authored and revised but must not be run during development.
- Consolidated build, runtime, integration and repair testing is planned in Google AI Studio after all phases. Intermediate code must be labeled untested unless actually tested.
- Local-first persistence is used as an interim implementation; cloud sync remains a separately staged integration and must not be represented as complete.

# AUTHENTICATION — Phase 2

## Selected flow
- Supabase Auth with Google as identity provider.
- Android app launches Supabase's Google OAuth flow and receives the redirect at `sai://auth`.
- The app forwards incoming intents to `supabase.handleDeeplinks(intent)`.
- The Supabase session is managed by the SDK; access tokens will be attached to the S AI gateway in Phase 3.

## Required dashboard setup
1. Enable Google under Supabase Authentication > Providers.
2. Configure Google OAuth credentials according to Supabase's current Android instructions.
3. Add `sai://auth` to the Supabase redirect allow-list.
4. Set the Supabase project URL and publishable/anon key as Gradle project properties.

## Security
- The Android app must never contain the Supabase service-role/secret key.
- RLS remains mandatory even though the client has a publishable/anon key.
- A successful Google provider screen is not proof of successful Supabase authentication; test the complete callback/session flow during the consolidated QA pass.

## Current implementation state
Supabase client and OAuth invocation are wired in source. Provider configuration, credentials, live sign-in and session persistence have not been verified against the user's project.

# SUPABASE_ARCHITECTURE

## Client
- Supabase Kotlin client in Android for Auth and PostgREST.
- Client receives only project URL and publishable/anon key through local Gradle properties.
- No service-role key in APK.

## Auth
- Google provider via Supabase Auth OAuth.
- App redirect URI: `sai://auth`.
- Supabase access token is intended for authenticated gateway requests in Phase 3.

## Database
- `profiles`: one row per auth user, created by an auth.users trigger.
- `conversations`: owned by `auth.users.id`.
- `messages`: tied to both conversation and owner; policies check ownership and conversation membership.
- Migration: `supabase/migrations/0001_phase2_auth_chat.sql`.

## RLS
RLS is enabled for all three tables. Policies restrict read/write operations to the authenticated owner. The SQL is authored but must still be run and tested in the actual Supabase project.

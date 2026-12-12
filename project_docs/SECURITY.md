# SECURITY
- Never ship Cloudflare secrets or Supabase service-role key in APK.
- Supabase publishable/anon key may be in the client only with strict RLS on every user-owned table.
- Enforce RLS on user-owned tables; migration defines owner-based policies for profiles, conversations and messages.
- Gateway validates Supabase JWT; never trust user_id supplied by client.
- Protect model Workers from unrestricted public inference.
- Apply body limits, output limits, per-user rate limits, concurrency limits and timeouts.
- CORS is not authentication. Do not expose raw provider errors.
- Keep local.properties out of version control.


## Supabase client key
The current app uses the project's `sb_publishable_...` key. A publishable key is designed to be exposed in client apps; it does not replace authorization. All user-owned tables must retain correctly tested RLS policies. Never use a `service_role` or secret key in Android, source control, or the ZIP intended for public distribution. The local `local.properties` file is ignored by Git, but anyone who receives a copy of this configured ZIP can read the publishable key.

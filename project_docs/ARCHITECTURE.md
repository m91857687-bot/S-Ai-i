# ARCHITECTURE
Android layers: Presentation (Compose/ViewModels), Domain (entities/use cases/contracts), Data (Room/Supabase/API), Core (network/database/design system/common).
Flow: Android -> S AI Gateway -> model router -> model-specific Cloudflare Worker -> Workers AI.
Supabase Auth identifies users; PostgreSQL stores user data with RLS.
A model registry stores model key, capability, worker route, enabled status and limits. Do not hard-code provider secrets or worker credentials in the APK.
For image questions, vision analyzes the image; its result is passed to the conversation's original primary model.

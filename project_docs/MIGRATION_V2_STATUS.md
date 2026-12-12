# S AI Pro Max — Migration V2 Status

## Completed in this package
- Replaced the single AI execution entrypoint with a routing-only Worker plus three separately deployable Ecosystem Workers.
- Each Ecosystem Worker contains the same six-role orchestration stack.
- Updated the vision role from the old Moondream reference to Cloudflare's current Llama 4 Scout model ID.
- Kept the requested GLM-4.7-Flash, GPT-OSS-20B, Gemma 4 26B A4B, FLUX.2 Klein 4B, and Whisper Large V3 Turbo IDs.
- Added private router-to-ecosystem authentication so ecosystem Workers cannot be called directly by Android clients.
- Added a permanent atomic Supabase assignment migration using registration order and `((order - 1) % 3) + 1`.
- Android remains unaware of ecosystem numbers and model IDs; it continues to use one orchestrator URL.

## Deployment prerequisites
- The router needs the Supabase service-role secret and the three ecosystem URLs.
- Each ecosystem needs its own `ROUTER_SHARED_SECRET` and Workers AI `AI` binding.
- The existing Android build configuration can continue using `SAI_ORCHESTRATOR_URL` for the router.
- The live Cloudflare/Supabase credentials are intentionally absent.

## Verification limitation
The Android unit-test command could not be executed in this environment because Gradle attempted to download Gradle 9.3.1 and outbound network access is unavailable. Therefore this package is not labeled as a fully build-verified release.

Also, the current File Engine in the original project is explicitly a staged reference implementation and does not yet contain the real DOCX/PDF/XLSX/PPTX processing libraries. That component must be completed before claiming production-ready file creation/processing.

## Cloudflare quota isolation
Three Workers in one Cloudflare account do not by themselves guarantee three independent Workers AI quotas. For hard resource isolation, place the three Ecosystems in separate Cloudflare accounts and keep the router in a trusted routing account.

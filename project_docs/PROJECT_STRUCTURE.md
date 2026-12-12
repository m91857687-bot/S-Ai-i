# PROJECT_STRUCTURE

- `app/`: Android application, manifest, Gradle configuration.
- `app/src/main/java/com/sai/app/core/config/`: runtime-safe client configuration.
- `data/auth/`: Supabase client provider and Auth repository implementation.
- `domain/auth/`: authentication repository contract.
- `feature/chat/`: chat message model and ViewModel.
- `MainActivity.kt`: Compose app shell, account panel, chat screen and composer.
- `supabase/migrations/`: versioned SQL schema, triggers and RLS policies.
- `project_docs/`: product specification, architecture, security and phase status.

The current chat message list is in-memory. Room-backed local history and full cloud conversation synchronization are not represented as complete yet.
- `feature/website/WebsiteStudioScreen.kt`: prompt-based Website Studio UI, HTML/ZIP index preview; no manual code editor.
- `feature/image/ImageToolsScreen.kt`: image generation prompt UI, device image picker and vision action surface.
- `project_docs/PHASE4_*.md`: Website Studio, image pipeline and phase status contracts.

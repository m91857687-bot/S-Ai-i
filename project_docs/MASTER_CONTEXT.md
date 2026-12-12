# MASTER_CONTEXT

S AI is an Android AI assistant with chat, image generation/understanding, document processing, speech transcription, and prompt-driven Website Studio.

Architecture:
- Kotlin, Jetpack Compose, Material 3, MVVM + Clean Architecture.
- Supabase for authentication and application data.
- Cloudflare Workers and Workers AI for the AI backend.
- Three independent ecosystems.
- Each ecosystem has six Cloudflare accounts and exactly one Worker in each account.
- The first Worker in every ecosystem is the GLM-4.7-Flash main controller.

The main controller is responsible for understanding the request, issuing structured commands to specialist Workers, collecting results, requesting follow-up work when needed, and synthesizing one final answer.

Specialists:
- GPT-OSS-20B: general chat, writing, programming.
- Llama 4 Scout 17B 16E: vision.
- Gemma 4 26B A4B: documents/data after real file conversion.
- FLUX.2 Klein 4B: image generation/editing.
- Whisper Large V3 Turbo: speech-to-text.

The public Router chooses the permanent ecosystem. Android never receives ecosystem numbers or model names and never contains Cloudflare secrets.

Do not call the system production-ready until live deployment, quota/account behavior, end-to-end tests, security hardening, durable context, and file-generation coverage are verified.

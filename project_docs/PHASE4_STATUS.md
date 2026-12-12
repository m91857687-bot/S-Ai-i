# Phase 4 Status — Continued implementation increment

## Website Studio
- [x] Prompt-only create/edit UI; no manual source editor.
- [x] Standalone HTML and ZIP import into app-private local project storage.
- [x] ZIP path traversal and size/file-count guards.
- [x] Local project ZIP export through Android document picker.
- [x] Local HTML preview with local asset resolution through a restricted virtual origin.
- [x] Disable file/content access and block external network requests in preview.
- [ ] Real AI website generation/editing through authenticated gateway POST.
- [ ] Support ZIPs with a single wrapping root folder.
- [ ] Cloud persistence, revisions, ownership and RLS integration.

## Image generation and understanding
- [x] Prompt UI for image generation.
- [x] Android image picker for vision input.
- [ ] Real image-generation Worker/model integration after free-tier eligibility and API contract verification.
- [ ] Real vision Worker/model integration.
- [ ] Generated image rendering, save/share, and metadata persistence.
- [ ] Chat attachment and helper-vision -> original-primary-model orchestration.
- [ ] Upload limits, MIME validation, image resizing/compression and secure storage lifecycle.

No Gradle build, emulator test, backend request, or real model generation/vision request was run in this increment. SQL remains staged and is not executed until all five phases are complete, per user decision.

## Continued implementation — image input and project import
- [x] Normalize ZIP archives that contain one wrapping root directory with `index.html` inside it.
- [x] Validate selected image MIME types (JPEG/PNG/WebP) and reject invalid image data.
- [x] Enforce 12MB source-image limit before decode.
- [x] Downsample large images to a maximum 1600px edge and compress to JPEG <= 2MB before a future vision request.
- [x] Run image preparation on an IO coroutine and report that the image remains local; no upload occurs.
- [ ] Connect image preparation to an authenticated vision endpoint after the gateway contract and Worker are deployed.

No model call or remote upload was performed. Gradle/build/device tests remain deferred to the final integrated test pass by user decision.

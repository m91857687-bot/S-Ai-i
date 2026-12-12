# S AI V9 — Dual Image Model Routing

Each ecosystem still has exactly one IMAGE Worker. That Worker routes internally between two image models based on the command issued by the main GLM controller.

## STANDARD
`@cf/black-forest-labs/flux-2-klein-4b`

Used for ordinary images, quick concepts, previews, normal illustrations, and latency-sensitive generation.

## HIGH_TEXT
`black-forest-labs/flux-3-image-klein`

Used for advertisements, posters, banners, product creatives, typography-heavy designs, and explicit 2K/4K/high-resolution requests. Cloudflare currently documents native 4K output, up to 10 reference images, and bounding-box layout control for this model.

## Controller behavior
The main GLM decides the mode. It sends `imageModel=HIGH_TEXT` when the request needs high-resolution or typography-oriented image generation; otherwise it sends `imageModel=STANDARD`. The Android client does not choose the model and the user is not shown internal model names.

## Important
FLUX 3 Image Klein is a third-party model in Cloudflare's current catalog and its Workers AI model ID is `black-forest-labs/flux-3-image-klein` (without the `@cf/` prefix).

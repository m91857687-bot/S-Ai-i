# S AI Pro Max V9

V9 keeps the 3 ecosystems x 6 Cloudflare accounts x 6 Workers architecture.

Each ecosystem still has exactly one IMAGE Worker. The main GLM controller chooses the image mode:
- STANDARD: FLUX.2 Klein 4B for ordinary/fast images.
- HIGH_TEXT: FLUX 3 Image Klein for advertisements, posters, banners, typography-heavy and high-resolution image requests.

Users never see internal model names. The image Worker performs the final model routing.

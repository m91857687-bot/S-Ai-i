# S AI V7 — 2026-11-30

- Added structured `GENERATE_FILE` commands to the main GLM controller protocol.
- Added output format and file name metadata to controller tasks.
- Added real DOCX generation inside the Documents Worker.
- Added real XLSX generation inside the Documents Worker.
- Added real PPTX generation using PptxGenJS.
- Added real PDF generation through Cloudflare Browser Run.
- Added CSV/TXT generation.
- Added Supabase migration 0007 for file-generation task metadata.
- Kept the six-Worker-per-ecosystem architecture unchanged.

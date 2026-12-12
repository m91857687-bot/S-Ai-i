# S AI V7 — Real File Generation

V7 keeps file generation inside the existing Documents Worker. No seventh Worker was introduced.

## Controller flow

`User -> Router -> GLM controller -> DOCUMENTS GENERATE_FILE -> binary artifact -> Supabase Storage -> signed URL -> Android`

The controller can also do:

`DOCUMENTS ANALYZE -> GLM reviews result -> DOCUMENTS GENERATE_FILE`

by using task dependencies.

## Formats

### DOCX

Generated as a real Office Open XML Word package with title, subtitle, paragraphs, headings, bullets and tables.

### XLSX

Generated as a real Office Open XML workbook with up to 12 sheets and structured rows/cells.

### PPTX

Generated with PptxGenJS 4.0.1. The Documents Worker uses the ES module API and returns the generated presentation as a Uint8Array/base64 artifact.

### PDF

Generated from sanitized HTML/CSS through Cloudflare Browser Run's PDF Quick Action. This provides proper browser rendering for Arabic/RTL HTML and normal page layout instead of pretending a text response is a PDF.

### CSV/TXT

Generated directly as UTF-8 files.

## Input parsing

Cloudflare Workers AI Markdown Conversion remains the binary extraction path for supported input formats. Current Cloudflare documentation lists PDF, DOCX, XLSX/XLSM/XLSB/XLS, CSV, images and several other formats. PPTX is not included in that supported-format list, so V7 does not claim PPTX input parsing.

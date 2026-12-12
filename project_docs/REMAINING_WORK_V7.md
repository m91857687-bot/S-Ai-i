# S AI V7 — Remaining Work

Completed in V7:

- explicit controller file-generation commands;
- real DOCX generation;
- real XLSX generation;
- real PPTX generation;
- real CSV/TXT generation;
- real PDF rendering path through Browser Run;
- durable task metadata for file-generation operations;
- no seventh Worker added.

Still required before public production launch:

1. Execute the Supabase V7 migration in the real project.
2. Install and bundle `pptxgenjs` in each Documents Worker during deployment.
3. Configure Browser Run binding on the three Documents Workers.
4. Deploy all 18 Workers and Router in the real Cloudflare accounts.
5. Live-test the controller loop and all file formats.
6. Add server-side rate limiting/concurrency controls.
7. Add large-file resumable uploads instead of base64 JSON for large Android inputs.
8. Add streaming for long controller operations.
9. Add a real PPTX input parser if PPTX uploads are required.
10. Add richer spreadsheet formatting/formulas and richer document layouts where needed.
11. Run a complete Android Release build and device test against the live Router.

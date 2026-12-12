# S AI Simplified Backend (1 Worker + 1 SQL File)

تم اعتماد البنية البسيطة الموحّدة بدل البنية القديمة (18 ووركر + 8 ملفات SQL):

- **ووركر Cloudflare واحد فقط:** `backend/simple-worker/worker.js`
  - **Binding:** `AI` (Workers AI)
  - **Variables/Secrets:** `SUPABASE_URL` + `SUPABASE_PUBLISHABLE_KEY`
  - بدون `INTERNAL_TOKEN` أو ووركرات داخلية أو `service_role`.
  - يوجه الطلبات بكود JavaScript مباشر (0 استدعاءات AI للتوجيه) مع سلسلة بدائل من 4 نماذج للمحادثة.
- **ملف SQL واحد فقط لـ Supabase:** `supabase/SAI_SIMPLE_SETUP.sql`

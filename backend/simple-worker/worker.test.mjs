import assert from "node:assert/strict";
import worker from "./worker.js";
import workerTs from "./index.ts";

const FAKE_JWT = "eyJhbGciOiJFUzI1NiJ9.eyJzdWIiOiIxMTExMTExMS0xMTExLTRmMTEtODExMS0xMTExMTExMTExMTEifQ.sig";
const USER_ID = "11111111-1111-4f11-8111-111111111111";
const CONV_ID = "22222222-2222-4f22-8222-222222222222";
const REQ_ID = "33333333-3333-4f33-8333-333333333333";

const calledModels = [];
const fetchLog = [];
let lastFluxPrompt = "";
let lastFluxInputNames = [];
let lastFluxInputBodies = [];
let lastVisionTextPrompt = "";
let failFluxWithRef = false;
let failFlux9b = false;
let quranMockMode = "ok"; // "ok" | "fallback_quran_com" | "down"
let simulateDocRepetition = false;

const BAQARAH_10_ALQURAN = [
  { numberInSurah: 1, text: "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ الٓمٓ" },
  { numberInSurah: 2, text: "ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى لِّلْمُتَّقِينَ" },
  { numberInSurah: 3, text: "ٱلَّذِينَ يُؤْمِنُونَ بِٱلْغَيْبِ وَيُقِيمُونَ ٱلصَّلَوٰةَ وَمِمَّا رَزَقْنَٰهُمْ يُنفِقُونَ" },
  { numberInSurah: 4, text: "وَٱلَّذِينَ يُؤْمِنُونَ بِمَآ أُنزِلَ إِلَيْكَ وَمَآ أُنزِلَ مِن قَبْلِكَ وَبِٱلْءَاخِرَةِ هُمْ يُوقِنُونَ" },
  { numberInSurah: 5, text: "أُو۟لَٰٓئِكَ عَلَىٰ هُدًى مِّن رَّبِّهِمْ ۖ وَأُو۟لَٰٓئِكَ هُمُ ٱلْمُفْلِحُونَ" },
  { numberInSurah: 6, text: "إِنَّ ٱلَّذِينَ كَفَرُوا۟ سَوَآءٌ عَلَيْهِمْ ءَأَنذَرْتَهُمْ أَمْ لَمْ تُنذِرْهُمْ لَا يُؤْمِنُونَ" },
  { numberInSurah: 7, text: "خَتَمَ ٱللَّهُ عَلَىٰ قُلُوبِهِمْ وَعَلَىٰ سَمْعِهِمْ ۖ وَعَلَىٰٓ أَبْصَٰرِهِمْ غِشَٰوَةٌ ۖ وَلَهُمْ عَذَابٌ عَظِيمٌ" },
  { numberInSurah: 8, text: "وَمِنَ ٱلنَّاسِ مَن يَقُولُ ءَامَنَّا بِٱللَّهِ وَبِٱلْيَوْمِ ٱلْءَاخِرِ وَمَا هُم بِمُؤْمِنِينَ" },
  { numberInSurah: 9, text: "يُخَٰدِعُونَ ٱللَّهَ وَٱلَّذِينَ ءَامَنُوا۟ وَمَا يَخْدَعُونَ إِلَّآ أَنفُسَهُمْ وَمَا يَشْعُرُونَ" },
  { numberInSurah: 10, text: "فِى قُلُوبِهِم مَّرَضٌ فَزَادَهُمُ ٱللَّهُ مَرَضًا ۖ وَلَهُمْ عَذَابٌ أَلِيمٌۢ بِمَا كَانُوا۟ يَكْذِبُونَ" },
  { numberInSurah: 255, text: "ٱللَّهُ لَآ إِلَٰهَ إِلَّا هُوَ ٱلْحَىُّ ٱلْقَيُّومُ" }
];

let lastCapturedMessages = [];
let lastCapturedMaxTokens = 0;

const env = {
  SUPABASE_URL: "https://supabase.test",
  SUPABASE_PUBLISHABLE_KEY: "sb_publishable_test",
  AI: {
    async run(model, payload) {
      calledModels.push(model);
      const msgs = payload?.messages || payload?.input || [];
      lastCapturedMessages = msgs;
      lastCapturedMaxTokens = Number(payload?.max_tokens || payload?.max_output_tokens || 0);
      const sys = String(msgs?.[0]?.content || "");
      const usr = String(msgs?.[msgs.length - 1]?.content || "");
      const hasForce429 = msgs.some((m) => String(m.content).includes("FORCE_429"));
      if (usr.includes("TOOL OBSERVATIONS FROM PREVIOUS ROUNDS") && usr.includes("AGENT_ROUND2_PARTIAL_TEST")) {
        throw new Error("Simulated Round-2 model timeout");
      }

      if (hasForce429 && model !== "@cf/zai-org/glm-4.7-flash" && model !== "@cf/meta/llama-3.1-8b-instruct-fast") {
        throw new Error("429 Rate limit reached");
      }
      if (model === "@cf/meta/llama-3.1-8b-instruct-fast") {
        return { response: "رد من النموذج الاحتياطي السريع ✨" };
      }
      if (model === "@cf/qwen/qwen2.5-coder-32b-instruct") {
        assert.ok(sys.includes("S Ai"));
        if (sys.includes("Code Exporter")) {
          return { response: "```python\ndef hello_sai():\n    return 'S Ai'\n```" };
        }
        return { response: "```python\nprint('S Ai Coder')\n```" };
      }
      if (model === "@cf/google/gemma-4-26b-a4b-it" && sys.includes("Text Editor")) {
        return { response: "النص المُعدّل والمنسّق باحترافية ✨" };
      }
      if (model === "@cf/zai-org/glm-4.7-flash") {
        if (hasForce429) return { response: "رد من النموذج الاحتياطي السريع ✨" };
        return { response: "أهلاً بك! أنا S Ai، كيف أساعدك اليوم؟ ✨" };
      }
      if (
        model === "@cf/google/gemma-4-26b-a4b-it" ||
        model === "@cf/openai/gpt-oss-120b" ||
        model === "@cf/meta/llama-3.3-70b-instruct-fp8-fast"
      ) {
        if (sys.includes("Role: S Ai Tool Controller")) {
          assert.ok(sys.includes("S Ai"));
          assert.ok(sys.includes("محمد هشام الصلاحي"));
          assert.ok(sys.includes("emojis"));
          assert.ok(sys.includes('"generate_image"'));
          assert.ok(sys.includes('"edit_image"'));
          assert.ok(sys.includes('"edit_text"'));
          assert.ok(sys.includes('"create_file"'));
          assert.ok(sys.includes('"save_memory"'));
          assert.ok(sys.includes('"delete_memory"'));

          if (usr.includes("تذكر أنني")) {
            return {
              response: JSON.stringify({
                reply: "تم حفظ المعلومة في ذاكرتك بنجاح! 📌✨",
                actions: [{ type: "save_memory", content: "يفضل الردود المختصرة باللغة العربية", category: "preference" }]
              })
            };
          }
          if (usr.includes("احذف من الذاكرة")) {
            return {
              response: JSON.stringify({
                reply: "تم حذف المعلومة من ذاكرتك بنجاح ✅",
                actions: [{ type: "delete_memory", query: "القهوة" }]
              })
            };
          }
          if (usr.includes("كود بايثون") && (usr.includes("ملف") || usr.includes("صدره") || usr.includes("صدّره"))) {
            return {
              response: JSON.stringify({
                reply: "💻✨ تم تجهيز كود بايثون وتصديره في ملف قابل للتنزيل!",
                actions: [{ type: "create_file", format: "py", title: "sai_script", instruction: "اكتب دالة hello_sai بلغة بايثون" }]
              })
            };
          }
          if (usr.includes("عدّل النص") && usr.includes("وورد")) {
            return {
              response: JSON.stringify({
                reply: "✍️📄 تم تعديل النص وتجهيزه في ملف Word!",
                actions: [
                  { type: "edit_text", instruction: "عدّل النص وصغْه بأسلوب رسمي", text: "نص أولي غير مرتب" },
                  { type: "create_file", format: "docx", title: "نص_معدل", instruction: "تصدير النص المعدل" }
                ]
              })
            };
          }
          if (usr.includes("صورة احترافية") || usr.includes("wantProImage=true")) {
            return {
              response: JSON.stringify({
                reply: "🎨✨ تم إنشاء صورة احترافية عالية الدقة!",
                actions: [{ type: "generate_image", prompt: "Ultra detailed cinematic studio poster 4k", highQuality: true }]
              })
            };
          }
          if (usr.includes("ارسم قطة في الفضاء")) {
            return {
              response: JSON.stringify({
                reply: "🎨✨ تفضل صورة جديدة لقطة في الفضاء!",
                actions: [{ type: "generate_image", prompt: "A cute cat floating in outer space surrounded by colorful nebulae", highQuality: false }]
              })
            };
          }
          if (usr.includes("عدّل الصورة الأولى")) {
            return {
              response: JSON.stringify({
                reply: "🎨 تم تعديل الصورة الأولى فقط مع الحفاظ على باقي الصور!",
                actions: [{ type: "edit_image", referenceImageIds: ["u_img1"], prompt: "Edit first image only: turn the sky into golden sunset", highQuality: false }]
              })
            };
          }
          if (usr.includes("استخرج النص") && usr.includes("ملف وورد")) {
            return {
              response: JSON.stringify({
                reply: "📄 تم استخراج النص بدقة وإعداد ملف وورد:\nالفاتورة رقم 2026\nالإجمالي: 150 ريال",
                actions: [{ type: "create_file", format: "docx", title: "النص المستخرج", instruction: "الفاتورة رقم 2026 - الإجمالي: 150 ريال" }]
              })
            };
          }
          if (usr.includes("وملف وورد")) {
            return {
              response: JSON.stringify({
                reply: "فهمت الصورة: قطة برتقالية على نافذة. أنشأت صورة مشابهة وتقرير وورد 📄✨.",
                actions: [
                  { type: "edit_image", referenceImageIds: ["u_img2"], prompt: "Orange tabby cat on wooden windowsill in morning light", highQuality: false },
                  { type: "create_file", format: "docx", title: "تقرير الصورة", instruction: "اكتب تقريراً عن القطة البرتقالية" }
                ]
              })
            };
          }
          if (usr.includes("مشابهه") || usr.includes("مشابهة") || usr.includes("forceImageMode=true")) {
            return {
              response: JSON.stringify({
                reply: "فهمت محتوى الصورة (قطة برتقالية في حديقة مشمسة)، وهذه صورة مشابهة لها 🎨:",
                actions: [
                  { type: "edit_image", referenceImageIds: ["u_img1"], prompt: "Similar orange tabby cat sitting in a sunlit green garden, photorealistic", highQuality: false }
                ]
              })
            };
          }
          if (usr.includes("REACT_WEB_CHAIN")) {
            if (usr.includes("TOOL OBSERVATIONS FROM PREVIOUS ROUNDS") && usr.includes("[FETCH_WEBPAGE")) {
              return {
                response: JSON.stringify({
                  done: true,
                  reply: "🌐✨ بناءً على التقرير الرسمي، تم إطلاق S Ai Pro مع محرك بحث ويب: https://news.example.com/ai-2026",
                  actions: []
                })
              };
            }
            if (usr.includes("TOOL OBSERVATIONS FROM PREVIOUS ROUNDS") && usr.includes("[WEB_SEARCH")) {
              return {
                response: JSON.stringify({
                  done: false,
                  reply: "",
                  actions: [{ type: "fetch_webpage", url: "https://news.example.com/ai-2026" }]
                })
              };
            }
            return {
              response: JSON.stringify({
                done: false,
                reply: "",
                actions: [{ type: "web_search", query: "أحدث أخبار الذكاء الاصطناعي 2026", freshness: "week" }]
              })
            };
          }
          if (usr.includes("FORCE_WEB_EMPTY_ACTIONS")) {
            if (usr.includes("TOOL OBSERVATIONS FROM PREVIOUS ROUNDS")) {
              return {
                response: JSON.stringify({
                  done: true,
                  reply: "🌐 نتائج البحث المباشر: تقرير الذكاء الاصطناعي 2026 من المصادر الموثوقة.",
                  actions: []
                })
              };
            }
            return { response: JSON.stringify({ done: true, reply: "", actions: [] }) };
          }
          if (usr.includes("SSRF_TEST")) {
            if (usr.includes("TOOL OBSERVATIONS FROM PREVIOUS ROUNDS")) {
              return {
                response: JSON.stringify({
                  done: true,
                  reply: "⚠️ تم حظر الوصول إلى الروابط الداخلية لأسباب أمنية.",
                  actions: []
                })
              };
            }
            return {
              response: JSON.stringify({
                done: false,
                reply: "",
                actions: [
                  { type: "fetch_webpage", url: "http://127.0.0.1/admin" },
                  { type: "fetch_webpage", url: "http://169.254.169.254/latest/meta-data/" }
                ]
              })
            };
          }
          if (usr.includes("PRO_FLUX_DEV_EDIT")) {
            return {
              response: JSON.stringify({
                done: true,
                reply: "🎨✨ تم تعديل الصورة باحترافية عبر flux-2-dev!",
                actions: [{ type: "edit_image", referenceImageIds: ["u_img1"], prompt: "Edit with pro flux-2-dev", highQuality: true }]
              })
            };
          }
          if (usr.includes("TRUNCATED_PLAN_JSON_TEST")) {
            return { response: '{"reply":"الإجابة الجزئية الأولى\\nالنقطة الثان' };
          }
          if (usr.includes("AGENT_ROUND2_PARTIAL_TEST")) {
            return {
              response: JSON.stringify({
                done: false,
                reply: "",
                actions: [{ type: "web_search", query: "أخبار 2026" }]
              })
            };
          }
          if (usr.includes("DUAL_OMIT_IMG")) {
            return {
              response: JSON.stringify({
                done: true,
                reply: "فهمت محتوى الصورة (ملصق إعلاني أزرق) وجارٍ إنشاء صورة مشابهة 🎨:",
                actions: []
              })
            };
          }
          if (usr.includes("MULTI_WEB_IMG")) {
            return {
              response: JSON.stringify({
                done: true,
                reply: "تحليل الصورة: لقطة هاتف ذكي جديد. 🌐 تم دمج أحدث أخبار 2026 مع التحليل.",
                actions: []
              })
            };
          }
          if (usr.includes("أنشئ ملف")) {
            return {
              response: JSON.stringify({
                reply: "تفضل الملف المطلوب 📄:",
                actions: [{ type: "create_file", format: usr.match(/xlsx|pptx|docx|pdf/i)?.[0] || "docx", title: "تقرير", instruction: usr }]
              })
            };
          }
          return { response: JSON.stringify({ reply: "هذه الصورة تحتوي على قطة برتقالية في حديقة ✨.", actions: [] }) };
        }
        if (usr.includes("Output ONLY a valid JSON")) {
          if (simulateDocRepetition) {
            return {
              response: JSON.stringify({
                title: "تقرير غير مكرر",
                subtitle: "ملخص تنفيذي",
                paragraphs: ["الفقرة الأولى المميزة", "الفقرة الأولى المميزة", "الفقرة الثانية المهمة"],
                sections: [{ heading: "نقاط رئيسية", paragraphs: ["نص القسم"], bullets: ["نقطة أولى", "نقطة أولى", "نقطة ثانية"] }],
                tables: []
              })
            };
          }
          return { response: JSON.stringify({ title: "تقرير", paragraphs: ["بند تجريبي"], tables: [{ headers: ["أ"], rows: [["10"]] }] }) };
        }
        if (model === "@cf/google/gemma-4-26b-a4b-it") {
          if (usr.includes("TEST_PERS_TAG")) {
            return {
              response: 'تم تحديث تفضيلاتك بنجاح ✅\n<sai_pers>{"save_memory":["يفضل الإيجاز"],"custom_instructions":"أجب باختصار شديد","about_me":"مهندس برمجيات مهتم بأندرويد"}</sai_pers>'
            };
          }
          if (usr.includes("PARTIAL_FINISH_LENGTH_TEST")) {
            return {
              choices: [{
                finish_reason: "length",
                message: { content: "<think>initial check</think>الإجابة المفيدة تبدأ من هنا<think>cut off mid thought" }
              }]
            };
          }
          if (usr.includes("PARTIAL_INCOMPLETE_OUTPUT_TEST")) {
            return {
              status: "incomplete",
              output: [{ type: "message", content: [{ value: "الجزء الأول الكامل\nالجزء الثاني الناقص" }] }]
            };
          }
          if (usr.includes("PARTIAL_SSE_STREAM_TEST")) {
            const enc = new TextEncoder();
            let step = 0;
            return new ReadableStream({
              pull(controller) {
                step++;
                if (step === 1) controller.enqueue(enc.encode('data: {"response":"الجزء الأول من الرد "}\n'));
                else if (step === 2) controller.enqueue(enc.encode('data: {"choices":[{"delta":{"content":"والجزء الثاني"}}]}\n'));
                else controller.error(new Error("Simulated stream disconnect"));
              }
            });
          }
          if (usr.includes("UNCLOSED_CODE_FENCE_TEST")) {
            return { response: "```python\ndef sample():\n    return 1" };
          }
          return { response: "<think>checking key points quietly</think>\nالمشي اليومي 30 دقيقة يحسّن صحة القلب والمزاج والطاقة ✨💡" };
        }
        if (model === "@cf/openai/gpt-oss-120b") {
          if (usr.includes("TOOL OBSERVATIONS FROM PREVIOUS ROUNDS") && usr.includes("AGENT_ROUND2_PARTIAL_TEST")) {
            throw new Error("Simulated Round-2 model timeout");
          }
          return { response: "<thought>deep comparison plan</thought>\n• **الكائنية (OOP):** ممتازة للأنظمة الكبيرة.\n• **الوظيفية (FP):** أوضح في تدفق البيانات.\n• ابدأ بـ OOP ثم ادمج أساليب FP 🎯" };
        }
        if (model === "@cf/meta/llama-3.3-70b-instruct-fp8-fast" && usr.includes("AGENT_ROUND2_PARTIAL_TEST")) {
          throw new Error("Simulated Round-2 model timeout");
        }
        return { response: "أهلاً بك! أنا S Ai ✨" };
      }
      if (model === "@cf/meta/llama-4-scout-17b-16e-instruct" || model === "@cf/meta/llama-3.2-11b-vision-instruct") {
        const parts = payload?.messages?.[1]?.content || [];
        const txtPart = parts.find((p) => p.type === "text");
        lastVisionTextPrompt = txtPart ? String(txtPart.text || "") : "";
        if (model === "@cf/meta/llama-4-scout-17b-16e-instruct" && lastVisionTextPrompt.includes("FORCE_VISION_FALLBACK")) {
          throw new Error("Simulated scout outage");
        }
        if (lastVisionTextPrompt.includes("DUAL VISION + OCR MODE")) {
          return { choices: [{ message: { content: "1) الوصف البصري: قطة برتقالية بجانب لافتة متجر.\n2) النص المستخرج حرفياً (OCR):\nمتجر الأمل 2026\nالخصم 30%" } }] };
        }
        if (lastVisionTextPrompt.includes("STRICT VERBATIM OCR MODE")) {
          return { choices: [{ message: { content: "الفاتورة رقم: 2026\nالإجمالي: 150 ريال" } }] };
        }
        return { choices: [{ message: { content: "تحليل الصورة: قطة برتقالية تجلس على العشب في ضوء الشمس." } }] };
      }
      if (
        model === "@cf/black-forest-labs/flux-2-klein-4b" ||
        model === "@cf/black-forest-labs/flux-2-klein-9b" ||
        model === "@cf/black-forest-labs/flux-2-dev"
      ) {
        if (failFlux9b && model === "@cf/black-forest-labs/flux-2-klein-9b") {
          throw new Error("Simulated flux-2-klein-9b busy");
        }
        const rawForm = payload?.multipart?.body
          ? await new Response(payload.multipart.body, { headers: { "content-type": payload.multipart.contentType } }).formData()
          : null;
        lastFluxPrompt = rawForm ? String(rawForm.get("prompt") || "") : "";
        lastFluxInputNames = [];
        lastFluxInputBodies = [];
        if (rawForm) {
          for (const [k, v] of rawForm.entries()) {
            if (k.startsWith("input_image_")) {
              lastFluxInputNames.push(k);
              lastFluxInputBodies.push(await v.text());
            }
          }
        }
        if (failFluxWithRef && lastFluxInputNames.length > 0) throw new Error("Simulated input_image error");
        return { image: btoa("png-bytes") };
      }
      if (model === "@cf/openai/whisper-large-v3-turbo") {
        lastWhisperPayload = payload;
        return { text: "مرحباً", transcription_info: { language: "ar" } };
      }
      throw new Error(`Unexpected model: ${model}`);
    }
  }
};

let lastWhisperPayload = null;
const OWNER_JWT = "eyJhbGciOiJFUzI1NiJ9.eyJzdWIiOiIxMTExMTExMS0xMTExLTRmMTEtODExMS0xMTExMTExMTExMTEiLCJlbWFpbCI6Im03MDg1Njk5MUBnbWFpbC5jb20ifQ.ownersig";
let mockBannedUserIds = new Set();
let mockAppConfig = { maintenance_mode: false, maintenance_message: "التطبيق تحت الصيانة حاليًا.", allow_image_gen: true, allow_web_search: true, allow_file_gen: true, allow_voice: true, global_notice: "" };
let mockAuthBannedUntil = null;
const origFetch = globalThis.fetch;
globalThis.fetch = async (input, init) => {
  const u = typeof input === "string" ? input : input.url;
  const method = (init?.method || "GET").toUpperCase();
  fetchLog.push({ method, url: u, body: init?.body ? String(init.body) : null });
  if (u.startsWith("https://supabase.test/auth/v1/user")) {
    const auth = init?.headers?.Authorization || init?.headers?.authorization;
    if (auth === `Bearer ${FAKE_JWT}`) return new Response(JSON.stringify({ id: USER_ID, email: "public@example.com", banned_until: mockAuthBannedUntil }), { status: 200 });
    if (auth === `Bearer ${OWNER_JWT}`) return new Response(JSON.stringify({ id: USER_ID, email: "m70856991@gmail.com" }), { status: 200 });
    return new Response(JSON.stringify({ message: "bad jwt" }), { status: 401 });
  }
  if (u.startsWith("https://supabase.test/auth/v1/admin/users/") && (method === "DELETE" || method === "PUT")) {
    return new Response(JSON.stringify({}), { status: 200 });
  }
  if (u.includes("/rest/v1/rpc/admin_get_overview_stats")) {
    return new Response(JSON.stringify({ total_users: 12, active_users_24h: 4, active_users_7d: 9, banned_users_count: mockBannedUserIds.size, total_conversations: 45, total_messages: 320, total_requests: 150, failed_requests_24h: 2, open_reports_count: 1, active_workers_count: 3, total_workers: 3, enabled_workers: 3 }), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.includes("/rest/v1/rpc/admin_list_users")) {
    return new Response(JSON.stringify([{ user_id: "99999999-9999-4999-8999-999999999999", email: "user@example.com", ecosystem_id: 2, total_messages: 10, request_count: 5, is_banned: mockBannedUserIds.has("99999999-9999-4999-8999-999999999999"), ban_reason: "" }]), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.includes("/rest/v1/rpc/admin_list_activity")) {
    return new Response(JSON.stringify([{ request_id: "req-1", user_email: "user@example.com", endpoint: "/v1/orchestrate", status: "COMPLETED", task_summary: "اختبار", models_used: ["@cf/google/gemma-4-26b-a4b-it"], elapsed_ms: 420 }]), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.includes("/rest/v1/rpc/admin_get_user_conversations")) {
    return new Response(JSON.stringify([{ id: CONV_ID, title: "محادثة اختبارية", message_count: 2, recent_messages: [{ role: "user", text: "مرحباً", created_at: "2026-12-21T10:00:00Z" }] }]), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.includes("/rest/v1/rpc/admin_set_user_ecosystem")) {
    return new Response("null", { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.startsWith("https://supabase.test/rest/v1/sai_memories") && method === "GET") {
    return new Response(JSON.stringify([
      { id: "mem-coffee", memory_key: "coffee", content: "يحب القهوة العربية", category: "preference", importance: 3, source: "user" }
    ]), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.startsWith("https://supabase.test/rest/v1/sai_worker_nodes") && (method === "POST" || method === "PATCH")) {
    const bodyObj = init?.body ? JSON.parse(String(init.body)) : {};
    return new Response(JSON.stringify([{ id: "w-1", name: bodyObj.name || "Worker A", worker_url: bodyObj.worker_url || "https://w1.workers.dev", ecosystem_id: bodyObj.ecosystem_id || 1, is_active: bodyObj.is_active !== false }]), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.startsWith("https://supabase.test/rest/v1/sai_distribution_config") && method === "POST") {
    return new Response(JSON.stringify([{ id: 1, routing_mode: "least_loaded", default_max_users_per_worker: 150, ecosystem_count: 3 }]), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.startsWith("https://supabase.test/rest/v1/sai_banned_users")) {
    if (method === "GET") {
      const mUid = u.match(/user_id=eq\.([^&]+)/);
      const qUid = mUid ? decodeURIComponent(mUid[1]) : "";
      const list = mockBannedUserIds.has(qUid) ? [{ reason: "مخالفة شروط الاستخدام" }] : [];
      return new Response(JSON.stringify(list), { status: 200, headers: { "content-type": "application/json" } });
    }
    if (method === "POST") {
      const b = init?.body ? JSON.parse(String(init.body)) : {};
      if (b.user_id && b.is_banned) mockBannedUserIds.add(b.user_id);
      return new Response(JSON.stringify([b]), { status: 200, headers: { "content-type": "application/json" } });
    }
    if (method === "PATCH") {
      const mUid = u.match(/user_id=eq\.([^&]+)/);
      if (mUid) mockBannedUserIds.delete(decodeURIComponent(mUid[1]));
      return new Response("[]", { status: 200, headers: { "content-type": "application/json" } });
    }
  }
  if (u.startsWith("https://supabase.test/rest/v1/sai_app_config")) {
    if (method === "GET") {
      return new Response(JSON.stringify([mockAppConfig]), { status: 200, headers: { "content-type": "application/json" } });
    }
    if (method === "POST") {
      const b = init?.body ? JSON.parse(String(init.body)) : {};
      mockAppConfig = { ...mockAppConfig, ...b };
      return new Response(JSON.stringify([mockAppConfig]), { status: 200, headers: { "content-type": "application/json" } });
    }
  }
  if (u.startsWith("https://supabase.test/rest/v1/sai_content_reports")) {
    if (method === "GET") {
      return new Response(JSON.stringify([{ id: "rep-1", user_email: "public@example.com", reason: "محتوى غير مناسب", status: "open", message_excerpt: "نص تجريبي" }]), { status: 200, headers: { "content-type": "application/json" } });
    }
    if (method === "PATCH") {
      const b = init?.body ? JSON.parse(String(init.body)) : {};
      return new Response(JSON.stringify([{ id: "rep-1", status: b.status || "resolved", resolved_by: b.resolved_by || "" }]), { status: 200, headers: { "content-type": "application/json" } });
    }
    return new Response("[]", { status: 201, headers: { "content-type": "application/json" } });
  }
  if (u.startsWith("https://supabase.test/rest/v1/")) return new Response("[]", { status: 200, headers: { "content-type": "application/json" } });
  if (u.startsWith("https://api.alquran.cloud/v1/surah/2/quran-uthmani")) {
    if (quranMockMode === "ok") {
      return new Response(JSON.stringify({ code: 200, data: { number: 2, ayahs: BAQARAH_10_ALQURAN } }), { status: 200, headers: { "content-type": "application/json" } });
    }
    return new Response("upstream error", { status: 503 });
  }
  if (u.startsWith("https://api.alquran.cloud/v1/surah/36/quran-uthmani")) {
    if (quranMockMode === "ok") {
      return new Response(JSON.stringify({
        code: 200,
        data: {
          number: 36,
          ayahs: [
            { numberInSurah: 1, text: "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ يسٓ" },
            { numberInSurah: 2, text: "وَٱلْقُرْءَانِ ٱلْحَكِيمِ" }
          ]
        }
      }), { status: 200, headers: { "content-type": "application/json" } });
    }
    return new Response("upstream error", { status: 503 });
  }
  if (u.startsWith("https://api.quran.com/api/v4/verses/by_chapter/2")) {
    if (quranMockMode === "fallback_quran_com") {
      const pageMatch = u.match(/[?&]page=(\d+)/);
      const page = pageMatch ? Number(pageMatch[1]) : 1;
      const verses = page === 1
        ? BAQARAH_10_ALQURAN.filter((a) => a.numberInSurah <= 10).map((a) => ({
            verse_key: `2:${a.numberInSurah}`,
            text_uthmani: a.numberInSurah === 1 ? "الٓمٓ" : a.text
          }))
        : (page === 6
            ? [{ verse_key: "2:255", text_uthmani: BAQARAH_10_ALQURAN[10].text }]
            : []);
      return new Response(JSON.stringify({
        verses,
        pagination: { current_page: page, total_pages: 6 }
      }), { status: 200, headers: { "content-type": "application/json" } });
    }
    return new Response("upstream error", { status: 503 });
  }
  if (u.startsWith("https://api.tavily.com/search")) {
    return new Response("tavily down", { status: 503 });
  }
  if (u.startsWith("https://api.search.brave.com/res/v1/web/search")) {
    return new Response(JSON.stringify({
      web: { results: [{ title: "Brave Fast Result 2026", url: "https://brave.example.com/ai-fast", description: "Parallel search race winner" }] }
    }), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.startsWith("https://html.duckduckgo.com/html/")) {
    return new Response(
      '<html><body><div class="result"><a class="result__a" href="https://duckduckgo.com/l/?uddg=https%3A%2F%2Fnews.example.com%2Fai-2026">AI Release 2026</a><a class="result__snippet">S Ai Pro launched with ReAct agent and live search</a></div></body></html>',
      { status: 200, headers: { "content-type": "text/html; charset=utf-8" } }
    );
  }
  if (u.startsWith("https://api.duckduckgo.com/")) {
    return new Response(JSON.stringify({ AbstractText: "", AbstractURL: "", RelatedTopics: [] }), { status: 200, headers: { "content-type": "application/json" } });
  }
  if (u.includes(".wikipedia.org/w/api.php")) {
    return new Response(JSON.stringify(["query", ["AI 2026"], ["Summary"], ["https://en.wikipedia.org/wiki/Artificial_intelligence"]]), {
      status: 200, headers: { "content-type": "application/json" }
    });
  }
  if (u === "https://news.example.com/ai-2026") {
    return new Response(
      "<html><head><title>AI News 2026</title></head><body><h1>Official Report</h1><p>تم إطلاق S Ai Pro مع محرك بحث ويب سريع وموثوق.</p></body></html>",
      { status: 200, headers: { "content-type": "text/html; charset=utf-8" } }
    );
  }
  throw new Error(`Unexpected fetch: ${u}`);
};

try {
  // 1. /health reports tool-agent mode, identity & specialized models (both worker.js and index.ts)
  for (const w of [worker, workerTs]) {
    const r = await w.fetch(new Request("https://worker.test/health"), env);
    assert.equal(r.status, 200);
    const j = await r.json();
    assert.equal(j.success, true);
    assert.equal(j.mode, "single-worker-tool-agent");
    assert.equal(j.routing, "smart-3-tier-economy");
    assert.equal(j.developer, "محمد هشام الصلاحي");
    assert.equal(j.hasAI, true);
    assert.equal(j.models.chatFast, "@cf/zai-org/glm-4.7-flash");
    assert.equal(j.models.chatBalanced, "@cf/google/gemma-4-26b-a4b-it");
    assert.equal(j.models.chatDeep, "@cf/openai/gpt-oss-120b");
    assert.equal(j.models.code, "@cf/qwen/qwen2.5-coder-32b-instruct");
    assert.equal(j.models.textEdit, "@cf/google/gemma-4-26b-a4b-it");
    assert.equal(j.models.vision, "@cf/meta/llama-4-scout-17b-16e-instruct");
    assert.equal(j.models.imageStandard, "@cf/black-forest-labs/flux-2-klein-4b");
    assert.equal(j.models.imagePro, "@cf/black-forest-labs/flux-2-klein-9b");
  }

  // 2. Simple greeting uses Economy Fast Tier (1 AI call, ignores passive candidateContextImage)
  calledModels.length = 0;
  let r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID, userMessage: "مرحبا",
      candidateContextImage: { attachmentId: "old_img", mimeType: "image/jpeg", base64Data: btoa("img") },
      context: { conversationId: CONV_ID }, history: []
    })
  }), env);
  assert.equal(r.status, 200);
  let j = await r.json();
  assert.ok(j.replyText.includes("S Ai"));
  assert.deepEqual(calledModels, ["@cf/zai-org/glm-4.7-flash"]);

  // 3. Rate-limit automatic fallback across models
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "FORCE_429", context: { conversationId: CONV_ID }, history: [] })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.replyText, "رد من النموذج الاحتياطي السريع ✨");

  // 4. Anti-mix-up: Brand-new image with forceImageMode=true ignores unrelated candidateContextImage & recentContextImages!
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "ارسم قطة في الفضاء",
      forceImageMode: true,
      candidateContextImage: { attachmentId: "old_photo", mimeType: "image/jpeg", base64Data: btoa("OLD_UNRELATED") },
      recentContextImages: [{ attachmentId: "old_photo_2", mimeType: "image/jpeg", base64Data: btoa("OLD_2"), sourceRole: "user" }],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedImages.length, 1);
  assert.deepEqual(lastFluxInputNames, []);
  assert.equal(calledModels.includes("@cf/meta/llama-4-scout-17b-16e-instruct"), false);

  // 5. Targeted multi-image isolation: 2 images attached, edit ONLY referenceImageIds=["u_img1"]
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "عدّل الصورة الأولى فقط",
      attachments: [
        { attachmentId: "u_img1", kind: "IMAGE", fileName: "first.jpg", mimeType: "image/jpeg", base64Data: btoa("FIRST_BYTES") },
        { attachmentId: "u_img2", kind: "IMAGE", fileName: "second.jpg", mimeType: "image/jpeg", base64Data: btoa("SECOND_BYTES") }
      ],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedImages.length, 1);
  assert.equal(j.generatedImages[0].parentAttachmentId, "u_img1");
  assert.deepEqual(lastFluxInputNames, ["input_image_0"]);
  assert.deepEqual(lastFluxInputBodies, ["FIRST_BYTES"]);
  assert.ok(lastVisionTextPrompt.includes('Image #1 (id="u_img1"'));
  assert.ok(lastVisionTextPrompt.includes('Image #2 (id="u_img2"'));

  // 6. Multi-step: "افهم الصوره ثم انشئ صوره مشابهه" -> Vision -> Deep Planner -> Flux!
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "افهم الصوره ثم انشئ صوره مشابهه",
      attachments: [{ attachmentId: "u_img1", kind: "IMAGE", fileName: "cat.jpg", mimeType: "image/jpeg", base64Data: btoa("img") }],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedImages.length, 1);
  assert.ok(j.replyText.includes("فهمت محتوى الصورة"));
  assert.ok(lastFluxPrompt.includes("Similar orange tabby cat"));
  assert.deepEqual(calledModels, [
    "@cf/meta/llama-4-scout-17b-16e-instruct",
    "@cf/openai/gpt-oss-120b",
    "@cf/black-forest-labs/flux-2-klein-4b"
  ]);
  assert.equal(j.tasksExecuted.some((t) => t.role === "VISION" && t.status === "COMPLETED"), true);
  assert.equal(j.tasksExecuted.some((t) => t.role === "IMAGE_GEN_EDIT" && t.status === "COMPLETED"), true);

  // 7. Multi-action: Vision + Image Gen + Word File in ONE turn!
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "افهم الصوره ثم انشئ صوره مشابهه وملف وورد",
      attachments: [{ attachmentId: "u_img2", kind: "IMAGE", fileName: "cat.jpg", mimeType: "image/jpeg", base64Data: btoa("img") }],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedImages.length, 1);
  assert.equal(j.generatedFiles.length, 1);
  assert.equal(j.generatedFiles[0].extension, "docx");

  // 8. Pure Verbatim OCR mode returns extracted text directly
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "استخرج النص من هذه الصورة",
      attachments: [{ attachmentId: "ocr_1", kind: "IMAGE", fileName: "receipt.jpg", mimeType: "image/jpeg", base64Data: btoa("receipt") }],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.ok(lastVisionTextPrompt.includes("STRICT VERBATIM OCR MODE"));
  assert.ok(j.replyText.includes("الفاتورة رقم: 2026"));
  assert.equal(j.generatedImages.length, 0);

  // 9. Compound OCR + Word file
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "استخرج النص من الصورة ثم احفظه في ملف وورد",
      attachments: [{ attachmentId: "ocr_2", kind: "IMAGE", fileName: "receipt.jpg", mimeType: "image/jpeg", base64Data: btoa("receipt") }],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedFiles.length, 1);
  assert.equal(j.generatedFiles[0].extension, "docx");

  // 10. Memory save & delete tools execute Supabase calls
  fetchLog.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "تذكر أنني أفضل الردود المختصرة",
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  assert.equal(fetchLog.some((x) => x.method === "POST" && x.url.includes("/rest/v1/sai_memories") && (x.body || "").includes("الردود المختصرة")), true);

  fetchLog.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "احذف من الذاكرة القهوة",
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  assert.equal(fetchLog.some((x) => x.method === "DELETE" && x.url.includes("/rest/v1/sai_memories?id=eq.mem-coffee")), true);

  // 11. Follow-up using candidateContextImage + Flux fallback if input_image_0 fails
  failFluxWithRef = true;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "انشئ صوره مشابهه لها",
      candidateContextImage: { attachmentId: "prev_img", mimeType: "image/jpeg", base64Data: btoa("img") },
      context: { conversationId: CONV_ID }
    })
  }), env);
  failFluxWithRef = false;
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedImages.length, 1);

  // 12. Standalone file generation & round-trip DOCX XML text extraction without env.AI.toMarkdown
  let generatedDocxB64 = "";
  for (const fmt of ["xlsx", "pptx", "docx", "pdf"]) {
    r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: `أنشئ ملف ${fmt}`, context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    const out = await r.json();
    assert.equal(out.generatedFiles[0].extension, fmt);
    if (fmt === "docx") generatedDocxB64 = out.generatedFiles[0].base64Data;
  }

  r = await worker.fetch(new Request("https://worker.test/v1/files/inspect", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      fileName: "report.docx",
      mimeType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      base64Data: generatedDocxB64
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.success, true);
  assert.ok((j.extractedTextPreview || "").includes("بند تجريبي"));

  // 13. Transcribe & Plain Text Inspect
  r = await worker.fetch(new Request("https://worker.test/v1/transcribe", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ audioBase64: "UklGRg==", languageHint: "ar" })
  }), env);
  assert.equal(r.status, 200);
  assert.equal((await r.json()).text, "مرحباً");

  r = await worker.fetch(new Request("https://worker.test/v1/files/inspect", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ fileName: "a.txt", mimeType: "text/plain", base64Data: btoa("hello") })
  }), env);
  assert.equal(r.status, 200);
  assert.equal((await r.json()).extractedTextPreview, "hello");

  // 14. Strong Coding model (@cf/qwen/qwen2.5-coder-32b-instruct) + Code File Export (.py) across both worker.js and index.ts
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "اكتب دالة بايثون للجمع", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.ok(j.replyText.includes("S Ai Coder"));
  assert.deepEqual(calledModels, ["@cf/qwen/qwen2.5-coder-32b-instruct"]);

  for (const w of [worker, workerTs]) {
    calledModels.length = 0;
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "اكتب كود بايثون وصدره في ملف py", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.generatedFiles.length, 1);
    assert.equal(j.generatedFiles[0].extension, "py");
    assert.ok(atob(j.generatedFiles[0].base64Data).includes("def hello_sai():"));
    assert.equal(calledModels.includes("@cf/qwen/qwen2.5-coder-32b-instruct"), true);
  }

  // 15. Dedicated Text Editor model (@cf/google/gemma-4-26b-a4b-it) standalone and chained with create_file
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "عدّل النص التالي وصغْه بإيجاز", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.ok(j.replyText.includes("المُعدّل"));
  assert.deepEqual(calledModels, ["@cf/google/gemma-4-26b-a4b-it"]);

  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "عدّل النص ثم احفظه في ملف وورد", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedFiles.length, 1);
  assert.equal(j.generatedFiles[0].extension, "docx");
  assert.equal(calledModels.includes("@cf/google/gemma-4-26b-a4b-it"), true);

  // 16. Dual-tier Image Generation: Pro (flux-2-klein-9b) vs Standard (flux-2-klein-4b)
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "أنشئ صورة احترافية 4k لسيارة رياضية", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedImages.length, 1);
  assert.equal(calledModels.includes("@cf/black-forest-labs/flux-2-klein-9b"), true);
  assert.equal(calledModels.includes("@cf/black-forest-labs/flux-2-klein-4b"), false);

  // 17. Vision fallback from Llama 4 Scout to Llama 3.2 11B Vision
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID, conversationId: CONV_ID,
      userMessage: "FORCE_VISION_FALLBACK استخرج النص",
      attachments: [{ attachmentId: "vis_fb", kind: "IMAGE", fileName: "fb.jpg", mimeType: "image/jpeg", base64Data: btoa("img") }],
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.ok(j.replyText.includes("2026"));
  assert.deepEqual(calledModels, ["@cf/meta/llama-4-scout-17b-16e-instruct", "@cf/meta/llama-3.2-11b-vision-instruct"]);

  // 18. Arabic RTL Word (.docx) generation & round-trip inspection (non-religious content)
  const extractZipXml = (b64, targetName) => {
    const bin = atob(b64);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    const view = new DataView(bytes.buffer);
    let eo = -1;
    for (let i = bytes.length - 22; i >= 0; i--) if (view.getUint32(i, true) === 0x06054b50) { eo = i; break; }
    assert.ok(eo >= 0);
    const tot = view.getUint16(eo + 10, true);
    let off = view.getUint32(eo + 16, true);
    const dec = new TextDecoder("utf-8");
    for (let i = 0; i < tot; i++) {
      const compSize = view.getUint32(off + 20, true);
      const nL = view.getUint16(off + 28, true), eL = view.getUint16(off + 30, true), cL = view.getUint16(off + 32, true);
      const locOff = view.getUint32(off + 42, true);
      const name = dec.decode(bytes.subarray(off + 46, off + 46 + nL));
      off += 46 + nL + eL + cL;
      if (name === targetName) {
        const lnL = view.getUint16(locOff + 26, true), leL = view.getUint16(locOff + 28, true);
        const start = locOff + 30 + lnL + leL;
        return dec.decode(bytes.subarray(start, start + compSize));
      }
    }
    return "";
  };

  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID, conversationId: CONV_ID,
        userMessage: "أنشئ ملف docx ملخص",
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.generatedFiles.length, 1);
    assert.equal(j.generatedFiles[0].extension, "docx");

    const docXml = extractZipXml(j.generatedFiles[0].base64Data, "word/document.xml");
    assert.ok(docXml.includes("<w:bidi/>"), "DOCX must include RTL bidi tags");
    assert.ok(docXml.includes("<w:rtl/>"), "DOCX must include RTL run properties");
    assert.ok(docXml.includes("<w:sectPr><w:bidi/>"), "DOCX section must set RTL orientation");
    assert.ok(docXml.includes("بند تجريبي"));

    r = await w.fetch(new Request("https://worker.test/v1/files/inspect", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        fileName: j.generatedFiles[0].fileName,
        mimeType: j.generatedFiles[0].mimeType,
        base64Data: j.generatedFiles[0].base64Data
      })
    }), env);
    assert.equal(r.status, 200);
    const inspected = await r.json();
    assert.ok((inspected.extractedTextPreview || "").includes("بند تجريبي"));
  }

  // 19. Religion policy guard refuses religious topics/texts politely as sensitive across all religions (Arabic & English)
  for (const w of [worker, workerTs]) {
    for (const relPrompt of [
      "انشئ لي ملف وورد يحتوي على أول عشرة آيات من سورة البقرة",
      "اكتب آية الكرسي",
      "ما حكم صلاة المسافر؟",
      "حدثني عن الديانة المسيحية واليهودية",
      "اشرح لي الفقه بالتفصيل"
    ]) {
      calledModels.length = 0;
      r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
        method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
        body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: relPrompt, context: { conversationId: CONV_ID } })
      }), env);
      assert.equal(r.status, 200);
      j = await r.json();
      assert.deepEqual(calledModels, [], `Religious prompt must be refused deterministically: ${relPrompt}`);
      assert.equal(j.generatedFiles.length, 0);
      assert.ok(j.replyText.includes("حساس") && j.replyText.includes("الأديان"), `Must state topic is religious/sensitive: ${j.replyText}`);
    }

    calledModels.length = 0;
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "Explain Islam and Christianity please", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.deepEqual(calledModels, []);
    assert.ok(j.replyText.toLowerCase().includes("sensitive") && j.replyText.toLowerCase().includes("religion"));
  }

  // 20. Anti-repetition deduplication in DOCX + Arabic PDF warning
  simulateDocRepetition = true;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "أنشئ ملف docx ملخص", context: { conversationId: CONV_ID } })
  }), env);
  simulateDocRepetition = false;
  assert.equal(r.status, 200);
  j = await r.json();
  const dedupXml = extractZipXml(j.generatedFiles[0].base64Data, "word/document.xml");
  assert.equal(dedupXml.split("الفقرة الأولى المميزة").length - 1, 1, "Repeated paragraphs must be deduplicated");
  assert.equal(dedupXml.split("نقطة أولى").length - 1, 1, "Repeated bullets must be deduplicated");

  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "أنشئ ملف pdf عربي", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.generatedFiles[0].extension, "pdf");
  assert.ok(j.replyText.includes("Word (docx)"));

  // 21. Casual Arabic greeting ("السلام عليكم") and colloquial "نبي" are NOT falsely blocked by religion guard
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "السلام عليكم", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.deepEqual(calledModels, ["@cf/zai-org/glm-4.7-flash"]);
  assert.equal(j.replyText.includes("حساس"), false);

  // 22. Arabic XLSX (rightToLeft="1") and Arabic PPTX (rtl="1", algn="r")
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "أنشئ ملف xlsx عربي", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  const sheetXml = extractZipXml(j.generatedFiles[0].base64Data, "xl/worksheets/sheet1.xml");
  assert.ok(sheetXml.includes('rightToLeft="1"'), "Arabic XLSX worksheet must enable rightToLeft=1");

  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "أنشئ ملف pptx عربي", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  const slideXml = extractZipXml(j.generatedFiles[0].base64Data, "ppt/slides/slide1.xml");
  assert.ok(slideXml.includes('rtl="1"') && slideXml.includes('algn="r"'), "Arabic PPTX slide paragraphs must set RTL and right alignment");

  // 23. 3-Tier ChatGPT-grade Routing & Think-tag Stripping (Balanced MoE vs Deep Reasoning)
  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "ما هي فائدة المشي اليومي؟", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.deepEqual(calledModels, ["@cf/google/gemma-4-26b-a4b-it"]);
  assert.equal(j.replyText.includes("<think>"), false, "<think> blocks must be stripped cleanly");
  assert.ok(j.replyText.includes("المشي اليومي"));

  calledModels.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "قارن لي بين البرمجة الكائنية والوظيفية مع خطة تعلم", context: { conversationId: CONV_ID } })
  }), env);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.deepEqual(calledModels, ["@cf/openai/gpt-oss-120b"]);
  assert.equal(j.replyText.includes("<thought>"), false, "<thought> blocks must be stripped cleanly");
  assert.equal(j.replyText.includes("**"), false, "Double asterisks ** must be stripped from replies");
  assert.ok(j.replyText.includes("الكائنية"));

  // 24. Progressive history compression saves neurons on older turns while keeping recent turns detailed
  const longHistory = Array.from({ length: 10 }, (_, idx) => ({
    role: idx % 2 === 0 ? "user" : "assistant",
    content: `Turn ${idx}: ` + "أ".repeat(1200)
  }));
  await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "ما النتيجة النهائية؟", context: { conversationId: CONV_ID }, history: longHistory })
  }), env);
  // In balanced tier (8 turns: 5 old compressed <= 245 chars, 3 recent up to 1400 chars)
  const sentHistory = lastCapturedMessages.slice(1, -1);
  assert.equal(sentHistory.length, 8);
  assert.ok(sentHistory[0].content.length <= 245, "Old turns must be compressed for economy");
  assert.ok(sentHistory[sentHistory.length - 1].content.length > 1000, "Recent turns stay rich for ChatGPT-like continuity");

  // 25. Text model <sai_pers> directive updates Memory (source="model"), Custom Instructions, and About Me
  fetchLog.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "TEST_PERS_TAG احفظ هذا التفضيل وأسلوب الرد الآن", context: { conversationId: CONV_ID } })
  }), { ...env, SUPABASE_SERVICE_ROLE_KEY: "service-role-test" });
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.replyText.includes("<sai_pers>"), false, "<sai_pers> tag must be stripped from visible reply");
  assert.ok(j.replyText.includes("تم تحديث تفضيلاتك بنجاح"));
  const memInsert = fetchLog.find((x) => x.method === "POST" && x.url.includes("/rest/v1/sai_memories") && x.body?.includes("يفضل الإيجاز"));
  assert.ok(memInsert && memInsert.body.includes('"source":"model"'), "Memory insert from model must use source='model'");
  assert.ok(fetchLog.some((x) => x.method === "POST" && x.url.includes("/rest/v1/sai_custom_instructions") && x.body?.includes("أجب باختصار شديد")));
  assert.ok(fetchLog.some((x) => x.method === "POST" && x.url.includes("/rest/v1/sai_user_profiles") && x.body?.includes("مهندس برمجيات")));

  // 26. Owner-only Admin endpoints enforce m70856991@gmail.com and manage workers, stats, distribution, and accounts
  const adminEnv = { ...env, SUPABASE_SERVICE_ROLE_KEY: "service-role-test" };
  r = await worker.fetch(new Request("https://worker.test/v1/admin/overview", {
    method: "GET", headers: { Authorization: `Bearer ${FAKE_JWT}` }
  }), adminEnv);
  assert.equal(r.status, 403, "Non-owner user must receive 403 on /v1/admin/*");

  r = await worker.fetch(new Request("https://worker.test/v1/admin/overview", {
    method: "GET", headers: { Authorization: `Bearer ${OWNER_JWT}` }
  }), adminEnv);
  assert.equal(r.status, 200);
  j = await r.json();
  assert.equal(j.stats.total_users, 12);
  assert.equal(j.ownerEmail, "m70856991@gmail.com");

  r = await worker.fetch(new Request("https://worker.test/v1/admin/workers", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
    body: JSON.stringify({ workerName: "Worker A", workerUrl: "https://w1.workers.dev", ecosystemId: 1, maxUsers: 250 })
  }), adminEnv);
  assert.equal(r.status, 200);

  r = await worker.fetch(new Request("https://worker.test/v1/admin/distribution", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
    body: JSON.stringify({ routingMode: "round_robin", defaultMaxUsersPerWorker: 150, ecosystemCount: 3 })
  }), adminEnv);
  assert.equal(r.status, 200);

  r = await worker.fetch(new Request("https://worker.test/v1/admin/users/assign", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
    body: JSON.stringify({ userId: "99999999-9999-4999-8999-999999999999", ecosystemId: 3 })
  }), adminEnv);
  assert.equal(r.status, 200);

  r = await worker.fetch(new Request("https://worker.test/v1/admin/users/99999999-9999-4999-8999-999999999999", {
    method: "DELETE", headers: { Authorization: `Bearer ${OWNER_JWT}` }
  }), adminEnv);
  assert.equal(r.status, 200);

  // 27. Arabic speech-to-text hint propagates normalized "ar" language and Arabic prompt to Whisper
  lastWhisperPayload = null;
  r = await worker.fetch(new Request("https://worker.test/v1/transcribe", {
    method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({ audioBase64: btoa("fake-audio"), languageHint: "ar-SA" })
  }), env);
  assert.equal(r.status, 200);
  assert.equal(lastWhisperPayload?.language, "ar");
  assert.ok(String(lastWhisperPayload?.initial_prompt || "").includes("العربية"));

  // 28. Multi-round ReAct Control Engine: web_search (R1) -> fetch_webpage (R2) -> grounded final answer (R3) with webSources
  for (const w of [worker, workerTs]) {
    const h = await (await w.fetch(new Request("https://worker.test/health"), env)).json();
    assert.equal(h.hasWebSearch, true);
    assert.equal(h.agentArchitecture, "multi-round-react-controller");
    assert.equal(h.agentMaxRounds, 4);

    calledModels.length = 0;
    const resp = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "REACT_WEB_CHAIN ابحث عن أخبار الذكاء الاصطناعي اليوم",
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(resp.status, 200);
    const out = await resp.json();
    assert.ok(out.replyText.includes("S Ai Pro"));
    assert.ok(Array.isArray(out.webSources) && out.webSources.length >= 1);
    assert.ok(out.webSources.some((s) => s.url === "https://news.example.com/ai-2026"));
    assert.equal(out.tasksExecuted.filter((t) => t.role === "ORCHESTRATOR").length, 3, "Expected 3 ReAct planning rounds");
    assert.equal(out.tasksExecuted.filter((t) => t.role === "WEB_SEARCH" && t.status === "COMPLETED").length, 2);
  }

  // 29. forceWebSearch=true triggers automatic Round-1 web_search safety net even if controller returned empty actions
  for (const w of [worker, workerTs]) {
    const resp = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "FORCE_WEB_EMPTY_ACTIONS ما الوضع اليوم؟",
        forceWebSearch: true,
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(resp.status, 200);
    const out = await resp.json();
    assert.ok(out.replyText.includes("تقرير الذكاء الاصطناعي 2026"));
    assert.ok(out.webSources.some((s) => s.url === "https://news.example.com/ai-2026"));
  }

  // 30. SSRF protection blocks private/loopback/metadata IPs without calling fetch
  fetchLog.length = 0;
  r = await worker.fetch(new Request("https://worker.test/v1/orchestrate", {
    method: "POST",
    headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
    body: JSON.stringify({
      requestId: REQ_ID,
      conversationId: CONV_ID,
      userMessage: "SSRF_TEST",
      forceWebSearch: true,
      context: { conversationId: CONV_ID }
    })
  }), env);
  assert.equal(r.status, 200);
  assert.equal(fetchLog.some((x) => x.url.includes("127.0.0.1") || x.url.includes("169.254.169.254")), false, "Private URLs must be blocked before fetch()");

  // 31. Pro reference image editing reaches flux-2-dev with input_image_0 preserved
  for (const w of [worker, workerTs]) {
    failFlux9b = true;
    calledModels.length = 0;
    lastFluxInputNames = [];
    lastFluxInputBodies = [];
    const resp = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "PRO_FLUX_DEV_EDIT",
        attachments: [{ attachmentId: "u_img1", kind: "IMAGE", fileName: "src.jpg", mimeType: "image/jpeg", base64Data: btoa("SRC_PRO_BYTES") }],
        context: { conversationId: CONV_ID }
      })
    }), env);
    failFlux9b = false;
    assert.equal(resp.status, 200);
    const out = await resp.json();
    assert.equal(out.generatedImages.length, 1);
    assert.equal(calledModels.includes("@cf/black-forest-labs/flux-2-dev"), true);
    assert.deepEqual(lastFluxInputNames, ["input_image_0"]);
    assert.deepEqual(lastFluxInputBodies, ["SRC_PRO_BYTES"]);
  }

  // 32. Compact low-cost system prompt + religion-sensitive policy + no terrorist/militia labels + concise-unless-detailed
  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID, conversationId: CONV_ID,
        userMessage: "ما هي عاصمة اليابان؟",
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    const balSysPrompt = String(lastCapturedMessages?.[0]?.content || "");
    assert.ok(balSysPrompt.length < 950, `Expected compact system prompt < 950 chars, got ${balSysPrompt.length}`);
    assert.ok(balSysPrompt.includes("topic is sensitive"), "Prompt must instruct LLM to refuse religious topics as sensitive");
    assert.ok(balSysPrompt.includes("terrorist") && balSysPrompt.includes("militia"), "Must forbid labeling any group/person as terrorist or militia");
    assert.equal(balSysPrompt.includes("<sai_pers>"), false, "Regular chat must NOT pay <sai_pers> instruction tokens");
    assert.equal(lastCapturedMaxTokens, 1800, "Balanced ceiling prevents mid-Arabic truncation");
    assert.ok(balSysPrompt.includes("Ultra-concise direct answer"), "Default balanced mode must be concise");

    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID, conversationId: CONV_ID,
        userMessage: "لماذا يرتفع التضخم الاقتصادي؟",
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    const sysPrompt = String(lastCapturedMessages?.[0]?.content || "");
    assert.equal(lastCapturedMaxTokens, 2400, "Complex reasoning gets 2400 token ceiling");
    assert.ok(sysPrompt.includes("Concise, structured answer"), "Complex non-detailed mode stays concise");

    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID, conversationId: CONV_ID,
        userMessage: "اشرح لي الذكاء الاصطناعي بالتفصيل",
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    const detailSysPrompt = String(lastCapturedMessages?.[0]?.content || "");
    assert.equal(lastCapturedMaxTokens, 3600, "Detailed intent unlocks 3600 token ceiling");
    assert.ok(detailSysPrompt.includes("Detailed, structured answer"));
  }

  // 33. Partial / incomplete responses preserved cleanly (finish_reason=length + status=incomplete + unclosed code fence)
  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "PARTIAL_FINISH_LENGTH_TEST", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.replyText, "الإجابة المفيدة تبدأ من هنا");

    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "PARTIAL_INCOMPLETE_OUTPUT_TEST", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.replyText, "الجزء الأول الكامل\nالجزء الثاني الناقص");

    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "UNCLOSED_CODE_FENCE_TEST", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.ok(j.replyText.endsWith("\n```"), "Truncated fenced code blocks must auto-close cleanly");
  }

  // 34. Truncated planner JSON recovers clean Arabic partial reply without leaking raw JSON
  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "TRUNCATED_PLAN_JSON_TEST ابحث", forceWebSearch: true, context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.replyText, "الإجابة الجزئية الأولى\nالنقطة الثان");
  }

  // 35. Interrupted SSE ReadableStream preserves emitted chunks before disconnect
  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "PARTIAL_SSE_STREAM_TEST", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.replyText, "الجزء الأول من الرد والجزء الثاني");
  }

  // 36. Multi-round agent Round-2 error gracefully returns Round-1 web_search partial data instead of 502
  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "AGENT_ROUND2_PARTIAL_TEST ابحث عن أخبار 2026", forceWebSearch: true, context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.ok(j.webSources.length >= 1, "Round-1 web sources must be preserved when Round-2 fails");
    assert.ok(j.replyText.includes("https://news.example.com/ai-2026"));
  }

  // 37. Auto Router + Aggregator: Vision + OCR + Similar Image Generation WITHOUT manual mode flags (dual mode + deterministic OCR merge)
  for (const w of [worker, workerTs]) {
    lastVisionTextPrompt = "";
    lastFluxInputNames = [];
    lastFluxInputBodies = [];
    const h = await (await w.fetch(new Request("https://worker.test/health"), env)).json();
    assert.equal(h.routerAggregator, true);
    assert.equal(h.parallelFanOut, true);

    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "افهم هذه الصوره وأنشأ صوره مشابهه واستخرج النص الي فيها",
        attachments: [{ attachmentId: "u_img1", kind: "IMAGE", fileName: "shop.jpg", mimeType: "image/jpeg", base64Data: btoa("SHOP_IMG_BYTES") }],
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.routing?.mode, "auto-router-aggregator");
    assert.equal(j.routing?.visionMode, "dual");
    assert.ok(lastVisionTextPrompt.includes("DUAL VISION + OCR MODE"), "Expected single-call dual Vision+OCR prompt");
    assert.equal(j.generatedImages.length, 1, "Expected generated/edited similar image without forceImageMode");
    assert.deepEqual(lastFluxInputNames, ["input_image_0"]);
    assert.deepEqual(lastFluxInputBodies, ["SHOP_IMG_BYTES"]);
    assert.ok(j.replyText.includes("فهمت محتوى الصورة"), "Unified reply must include visual understanding");
    assert.ok(j.replyText.includes("متجر الأمل 2026") && j.replyText.includes("الخصم 30%"), "Unified reply must deterministically merge missing OCR text");
  }

  // 38. Auto safety-net injects edit_image when planner omits image action on multi-intent prompt (NO forceImageMode)
  for (const w of [worker, workerTs]) {
    lastFluxInputNames = [];
    lastFluxInputBodies = [];
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "DUAL_OMIT_IMG افهم هذه الصوره وأنشأ صوره مشابهه واستخرج النص الي فيها",
        attachments: [{ attachmentId: "u_img1", kind: "IMAGE", fileName: "poster.jpg", mimeType: "image/jpeg", base64Data: btoa("POSTER_BYTES") }],
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.generatedImages.length, 1, "Auto safety-net must inject edit_image without forceImageMode");
    assert.deepEqual(lastFluxInputNames, ["input_image_0"]);
    assert.deepEqual(lastFluxInputBodies, ["POSTER_BYTES"]);
    assert.ok(j.replyText.includes("متجر الأمل 2026"));
  }

  // 39. Multimodal + Web search prefetched in parallel and unified in one reply (NO forceWebSearch)
  for (const w of [worker, workerTs]) {
    fetchLog.length = 0;
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "MULTI_WEB_IMG افهم هذه الصوره وابحث عن أحدث أخبار الهاتف 2026",
        attachments: [{ attachmentId: "u_phone", kind: "IMAGE", fileName: "phone.jpg", mimeType: "image/jpeg", base64Data: btoa("PHONE_BYTES") }],
        context: { conversationId: CONV_ID }
      })
    }), env);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.ok(j.tasksExecuted.some((t) => t.taskId === "web-prefetch-1" && t.status === "COMPLETED"), "Web search must run in parallel prefetch");
    assert.ok(j.webSources.some((s) => s.url === "https://news.example.com/ai-2026"));
    assert.ok(j.replyText.includes("تحليل الصورة") && j.replyText.includes("https://news.example.com/ai-2026"), "Unified reply must merge vision analysis and web source URL");
  }

  // 40. Paid search provider Promise.any race wins with Brave when Tavily returns 503
  const raceEnv = { ...env, TAVILY_API_KEY: "tv-bad", BRAVE_SEARCH_API_KEY: "br-good" };
  for (const w of [worker, workerTs]) {
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST",
      headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({
        requestId: REQ_ID,
        conversationId: CONV_ID,
        userMessage: "MULTI_WEB_IMG ابحث عن أحدث أخبار الذكاء الاصطناعي 2026",
        attachments: [{ attachmentId: "u_race", kind: "IMAGE", fileName: "race.jpg", mimeType: "image/jpeg", base64Data: btoa("RACE_BYTES") }],
        context: { conversationId: CONV_ID }
      })
    }), raceEnv);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.ok(j.webSources.some((s) => s.url === "https://brave.example.com/ai-fast"), "Promise.any race must return Brave winner when Tavily fails");
  }

  // 41. Admin overview includes monitoring feeds, appConfig, and modelArchitecture; worker toggle & test return single unwrapped objects
  for (const w of [worker, workerTs]) {
    mockBannedUserIds.clear();
    mockAuthBannedUntil = null;
    mockAppConfig = { maintenance_mode: false, maintenance_message: "التطبيق تحت الصيانة حاليًا.", allow_image_gen: true, allow_web_search: true, allow_file_gen: true, allow_voice: true, global_notice: "" };

    r = await w.fetch(new Request("https://worker.test/v1/admin/overview", {
      method: "GET", headers: { Authorization: `Bearer ${OWNER_JWT}` }
    }), adminEnv);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.recentActivity.length, 1);
    assert.equal(j.reports.length, 1);
    assert.equal(j.modelArchitecture.routerModel, "@cf/zai-org/glm-4.7-flash");
    assert.equal(j.appConfig.allow_image_gen, true);

    r = await w.fetch(new Request("https://worker.test/v1/admin/workers/toggle", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ workerId: "w-1", isActive: false })
    }), adminEnv);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.worker.id, "w-1");
    assert.equal(j.worker.is_active, false);

    // 42. Admin ban/unban enforces immediate 403 block on /v1/orchestrate and protects owner account
    r = await w.fetch(new Request("https://worker.test/v1/admin/users/ban", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ userId: USER_ID, reason: "اختبار الحظر" })
    }), adminEnv);
    assert.equal(r.status, 400, "Owner must not be able to ban themselves");

    const targetUid = "99999999-9999-4999-8999-999999999999";
    r = await w.fetch(new Request("https://worker.test/v1/admin/users/ban", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ userId: targetUid, email: "user@example.com", reason: "سلوك مسيء" })
    }), adminEnv);
    assert.equal(r.status, 200);
    assert.equal(mockBannedUserIds.has(targetUid), true);

    // Simulate banned_until on auth token for USER_ID or sai_banned_users hit
    mockBannedUserIds.add(USER_ID);
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "مرحباً", context: { conversationId: CONV_ID } })
    }), adminEnv);
    assert.equal(r.status, 403);
    j = await r.json();
    assert.ok(j.error.includes("تم حظر حسابك"));
    mockBannedUserIds.delete(USER_ID);

    mockAuthBannedUntil = "2099-01-01T00:00:00Z";
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "مرحباً", context: { conversationId: CONV_ID } })
    }), env);
    assert.equal(r.status, 403);
    mockAuthBannedUntil = null;

    r = await w.fetch(new Request("https://worker.test/v1/admin/users/unban", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ userId: targetUid })
    }), adminEnv);
    assert.equal(r.status, 200);
    assert.equal(mockBannedUserIds.has(targetUid), false);

    // 43. Live app-config enforces maintenance_mode (503) and feature switches (allow_image_gen=false)
    r = await w.fetch(new Request("https://worker.test/v1/admin/app-config", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ maintenance_mode: true, maintenance_message: "صيانة مجدولة", allow_image_gen: false, allow_web_search: true, allow_file_gen: true, allow_voice: true })
    }), adminEnv);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.appConfig.maintenance_mode, true);

    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "مرحباً", context: { conversationId: CONV_ID } })
    }), adminEnv);
    assert.equal(r.status, 503);
    j = await r.json();
    assert.ok(j.error.includes("صيانة مجدولة"));

    // Disable maintenance, keep allow_image_gen=false
    await w.fetch(new Request("https://worker.test/v1/admin/app-config", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ maintenance_mode: false, allow_image_gen: false, allow_web_search: true, allow_file_gen: true, allow_voice: true })
    }), adminEnv);
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "ارسم قطة في الفضاء", forceImageMode: true, context: { conversationId: CONV_ID } })
    }), adminEnv);
    assert.equal(r.status, 403);

    // 44. User report submission + admin report resolve + inspect user conversations
    r = await w.fetch(new Request("https://worker.test/v1/reports", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ conversationId: CONV_ID, messageId: 123, reason: "معلومة خاطئة", details: "تفاصيل", messageExcerpt: "نص الرد" })
    }), adminEnv);
    assert.equal(r.status, 200);

    r = await w.fetch(new Request("https://worker.test/v1/admin/reports/resolve", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ reportId: "rep-1", status: "resolved" })
    }), adminEnv);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.report.status, "resolved");

    r = await w.fetch(new Request(`https://worker.test/v1/admin/users/${targetUid}/conversations`, {
      method: "GET", headers: { Authorization: `Bearer ${OWNER_JWT}` }
    }), adminEnv);
    assert.equal(r.status, 200);
    j = await r.json();
    assert.equal(j.conversations.length, 1);
    assert.equal(j.conversations[0].title, "محادثة اختبارية");

    // 45. Non-blocking sai_request_runs telemetry logs via ctx.waitUntil
    await w.fetch(new Request("https://worker.test/v1/admin/app-config", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${OWNER_JWT}` },
      body: JSON.stringify({ maintenance_mode: false, allow_image_gen: true, allow_web_search: true, allow_file_gen: true, allow_voice: true })
    }), adminEnv);
    fetchLog.length = 0;
    const waitPromises = [];
    r = await w.fetch(new Request("https://worker.test/v1/orchestrate", {
      method: "POST", headers: { "content-type": "application/json", Authorization: `Bearer ${FAKE_JWT}` },
      body: JSON.stringify({ requestId: REQ_ID, conversationId: CONV_ID, userMessage: "ما هي عاصمة اليابان؟", context: { conversationId: CONV_ID } })
    }), adminEnv, { waitUntil: (p) => waitPromises.push(p) });
    assert.equal(r.status, 200);
    await Promise.all(waitPromises);
    assert.ok(fetchLog.some((x) => x.method === "POST" && x.url.includes("/rest/v1/sai_request_runs")), "Orchestrate must log telemetry run to sai_request_runs");
  }

  console.log("S AI V2 TOOL-AGENT WORKER PASSED ALL TESTS!");
} finally {
  globalThis.fetch = origFetch;
}

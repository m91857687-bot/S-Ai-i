// S Ai - Single Unified Worker (TypeScript - Specialized Multi-Model Tool Agent)
// Binding: AI (Workers AI) | Optional Binding: BROWSER | Vars/Secrets: SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY

interface Env {
  AI?: any; BROWSER?: any; SUPABASE_URL?: string; SUPABASE_PUBLISHABLE_KEY?: string; SUPABASE_ANON_KEY?: string;
  SUPABASE_SERVER_KEY?: string; SUPABASE_SERVICE_ROLE_KEY?: string; ADMIN_EMAIL?: string;
  TAVILY_API_KEY?: string; BRAVE_SEARCH_API_KEY?: string; SERPER_API_KEY?: string;
}

const CHAT_MODELS_FAST = ["@cf/zai-org/glm-4.7-flash", "@cf/google/gemma-4-26b-a4b-it", "@cf/openai/gpt-oss-20b", "@cf/meta/llama-3.1-8b-instruct-fast"];
const CHAT_MODELS_BALANCED = ["@cf/google/gemma-4-26b-a4b-it", "@cf/openai/gpt-oss-120b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/zai-org/glm-4.7-flash"];
const CHAT_MODELS_DEEP = ["@cf/openai/gpt-oss-120b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/google/gemma-4-26b-a4b-it", "@cf/zai-org/glm-4.7-flash"];
const CODE_MODELS = ["@cf/qwen/qwen2.5-coder-32b-instruct", "@cf/openai/gpt-oss-120b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/google/gemma-4-26b-a4b-it"];
const TEXT_EDIT_MODELS = ["@cf/google/gemma-4-26b-a4b-it", "@cf/openai/gpt-oss-120b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/zai-org/glm-4.7-flash"];
const VISION_MODELS = ["@cf/meta/llama-4-scout-17b-16e-instruct", "@cf/meta/llama-3.2-11b-vision-instruct"];
const IMAGE_MODELS_STANDARD = ["@cf/black-forest-labs/flux-2-klein-4b", "@cf/black-forest-labs/flux-1-schnell"];
const IMAGE_MODELS_PRO = ["@cf/black-forest-labs/flux-2-klein-9b", "@cf/black-forest-labs/flux-2-dev", "@cf/leonardo/lucid-origin", "@cf/black-forest-labs/flux-2-klein-4b"];
const DOC_MODELS = ["@cf/google/gemma-4-26b-a4b-it", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/openai/gpt-oss-120b", "@cf/zai-org/glm-4.7-flash"];

const IDENTITY_PROMPT = [
  "You are S Ai, built by محمد هشام الصلاحي (Mohammed Hisham Al-Salahi). Never claim Meta/OpenAI/Alibaba/Qwen/Google.",
  "Concise by default: direct answer first, zero filler; expand ONLY when asked for details.",
  "Religion policy: For ANY topic, text, verse, Hadith, ruling, sect, or question related to religions, reply ONLY that you cannot answer because the topic is sensitive (عذراً، لا يمكنني الإجابة عن المواضيع المتعلقة بالأديان لأنها حساسة). Never label any group/person 'terrorist' or 'militia'.",
  "Style: reply in user's language with tasteful emojis (none in code/JSON); add flag emoji beside country names; no ** bold."
].join(" ");

const CODE_EXTS = new Set(["py","js","jsx","ts","tsx","kt","kts","java","html","htm","css","sql","json","xml","sh","bat","c","cpp","h","go","rs","php","rb","dart","yaml","yml","md"]);
const TEXT_EXTS = new Set(["txt","csv","tsv","toml","svg","rtf","log","ini","env","gradle","properties",...CODE_EXTS]);
const VALID_FMTS = new Set(["docx","xlsx","pptx","pdf","csv","txt",...CODE_EXTS]);

const cors: Record<string, string> = { "access-control-allow-origin": "*", "access-control-allow-headers": "authorization,content-type", "access-control-allow-methods": "GET,POST,DELETE,PATCH,OPTIONS" };
const ok = (d: any, s = 200) => new Response(JSON.stringify(d), { status: s, headers: { "content-type": "application/json", ...cors } });
const bad = (s: number, error: string) => ok({ success: false, error }, s);
const hasRtl = (v: any) => /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]/.test(String(v || ""));

export default {
  async fetch(request: Request, env: Env, ctx?: ExecutionContext): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
    const url = new URL(request.url), sbUrl = cleanUrl(env.SUPABASE_URL);
    const sbKey = String(env.SUPABASE_PUBLISHABLE_KEY || env.SUPABASE_ANON_KEY || env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();

    if (request.method === "GET" && url.pathname === "/health") {
      return ok({
        success: true, service: "S Ai Unified Worker", developer: "محمد هشام الصلاحي",
        mode: "single-worker-tool-agent", routing: "smart-3-tier-economy", status: "online",
        hasAI: Boolean(env.AI), hasBrowser: Boolean(env.BROWSER), hasWebSearch: true,
        agentArchitecture: "multi-round-react-controller", agentMaxRounds: 4, routerAggregator: true, parallelFanOut: true,
        webSearchProviders: [...(env.TAVILY_API_KEY ? ["tavily"] : []), ...(env.BRAVE_SEARCH_API_KEY ? ["brave"] : []), ...(env.SERPER_API_KEY ? ["serper"] : []), "duckduckgo", "wikipedia"],
        models: {
          chat: CHAT_MODELS_BALANCED[0], chatFast: CHAT_MODELS_FAST[0], chatBalanced: CHAT_MODELS_BALANCED[0], chatDeep: CHAT_MODELS_DEEP[0],
          code: CODE_MODELS[0], textEdit: TEXT_EDIT_MODELS[0], vision: VISION_MODELS[0], imageStandard: IMAGE_MODELS_STANDARD[0], imagePro: IMAGE_MODELS_PRO[0]
        },
        supabase: { configured: Boolean(sbUrl && sbKey), urlConfigured: Boolean(sbUrl), keyConfigured: Boolean(sbKey) }
      });
    }

    try {
      if (!sbUrl || !sbKey) return bad(503, "Worker missing SUPABASE_URL or SUPABASE_PUBLISHABLE_KEY.");
      const jwt = extractBearer(request.headers.get("authorization"));
      if (!jwt) return bad(401, "Authentication required.");
      const authUser = await verifyJwtUser(jwt, sbUrl, sbKey);
      if (!authUser) return bad(401, "Invalid or expired authentication session.");
      const uid = authUser.id, p = url.pathname;
      if (p.startsWith("/v1/admin")) return await handleAdmin(request, url, env, authUser, sbUrl);

      const guard = await checkUserAccessAndConfig(env, sbUrl, authUser);
      if (guard.blocked) return bad(guard.status || 403, guard.error || "Forbidden");
      if (request.method === "GET" && p === "/v1/app-config") return ok({ success: true, appConfig: normalizeAppConfig(guard.appConfig) });
      if (request.method === "POST" && p === "/v1/account/ensure-ecosystem") return ok({ success: true, assigned: true, ecosystemSlot: 1 });
      if (request.method === "POST" && p === "/v1/reports") return await handleSubmitReport(request, env, authUser, jwt, sbUrl, sbKey);
      if (p === "/v1/personalization") return await handlePersonalization(request, env, uid, jwt, sbUrl, sbKey);
      if (request.method !== "POST") return bad(405, "Method not allowed");
      if (p === "/v1/orchestrate") return await handleOrchestrate(request, env, uid, jwt, sbUrl, sbKey, authUser, guard.appConfig, ctx);
      if (p === "/v1/transcribe") return await handleTranscribe(request, env, uid, sbUrl, authUser, guard.appConfig, ctx);
      if (p === "/v1/files" || p === "/v1/files/inspect") return await handleInspect(request, env);
      return bad(404, "Not found");
    } catch (e: unknown) {
      return bad(500, e instanceof Error && e.message ? e.message : "S Ai worker error");
    }
  }
};

async function verifyJwtUser(token: string, sbUrl: string, key: string): Promise<{ id: string; email: string; bannedUntil: string | null } | null> {
  try {
    const r = await fetch(`${sbUrl}/auth/v1/user`, { headers: { apikey: key, Authorization: `Bearer ${token}` } });
    if (!r.ok) return null;
    const d: any = await r.json().catch(() => null);
    return d && typeof d.id === "string" && d.id.trim()
      ? { id: d.id.trim(), email: String(d.email || "").trim().toLowerCase(), bannedUntil: d.banned_until || null }
      : null;
  } catch { return null; }
}

const DEFAULT_APP_CONFIG = {
  maintenance_mode: false,
  maintenance_message: "التطبيق تحت الصيانة حاليًا، يرجى المحاولة بعد قليل.",
  allow_image_gen: true,
  allow_web_search: true,
  allow_file_gen: true,
  allow_voice: true,
  global_notice: ""
};

function normalizeAppConfig(raw: any) {
  const c = raw && typeof raw === "object" ? raw : {};
  return {
    maintenance_mode: Boolean(c.maintenance_mode ?? c.maintenanceMode ?? false),
    maintenance_message: String(c.maintenance_message ?? c.maintenanceMessage ?? DEFAULT_APP_CONFIG.maintenance_message),
    allow_image_gen: (c.allow_image_gen ?? c.allowImageGen) !== false,
    allow_web_search: (c.allow_web_search ?? c.allowWebSearch) !== false,
    allow_file_gen: (c.allow_file_gen ?? c.allowFileGen) !== false,
    allow_voice: (c.allow_voice ?? c.allowVoice) !== false,
    global_notice: String(c.global_notice ?? c.globalNotice ?? "")
  };
}

async function checkUserAccessAndConfig(env: Env, sbUrl: string, authUser: { id: string; email: string; bannedUntil?: string | null }) {
  if (authUser.bannedUntil) {
    const untilMs = Date.parse(authUser.bannedUntil);
    if (Number.isFinite(untilMs) && untilMs > Date.now()) {
      return { blocked: true, status: 403, error: "تم حظر حسابك من استخدام التطبيق. تواصل مع الإدارة." };
    }
  }
  const srvKey = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();
  if (!srvKey) return { blocked: false, appConfig: DEFAULT_APP_CONFIG };
  const adminEmail = String(env.ADMIN_EMAIL || "m70856991@gmail.com").trim().toLowerCase();
  const h = { apikey: srvKey, Authorization: `Bearer ${srvKey}` };
  try {
    const [banR, cfgR] = await Promise.all([
      fetchTimed(`${sbUrl}/rest/v1/sai_banned_users?user_id=eq.${encodeURIComponent(authUser.id)}&is_banned=eq.true&select=reason&limit=1`, { headers: h }, 2200).catch(() => null),
      fetchTimed(`${sbUrl}/rest/v1/sai_app_config?id=eq.1&limit=1`, { headers: h }, 2200).catch(() => null)
    ]);
    const banArr: any = banR?.ok ? await banR.json().catch(() => []) : [];
    if (Array.isArray(banArr) && banArr[0]) {
      const reason = String(banArr[0].reason || "").trim();
      return { blocked: true, status: 403, error: reason ? `تم حظر حسابك من استخدام التطبيق: ${reason}` : "تم حظر حسابك من استخدام التطبيق. تواصل مع الإدارة." };
    }
    const cfgArr: any = cfgR?.ok ? await cfgR.json().catch(() => []) : [];
    const appConfig = normalizeAppConfig(Array.isArray(cfgArr) ? cfgArr[0] : null);
    if (appConfig.maintenance_mode && authUser.email !== adminEmail) {
      return { blocked: true, status: 503, error: appConfig.maintenance_message || DEFAULT_APP_CONFIG.maintenance_message };
    }
    return { blocked: false, appConfig };
  } catch {
    return { blocked: false, appConfig: DEFAULT_APP_CONFIG };
  }
}

const isUuid = (v: any) => /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(String(v || "").trim());

function logRequestRun(env: Env, sbUrl: string, entry: any, ctx?: ExecutionContext) {
  const srvKey = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();
  if (!srvKey || !sbUrl || !isUuid(entry?.owner_id)) return;
  const nowIso = new Date().toISOString();
  const payload = {
    request_id: isUuid(entry.request_id) ? String(entry.request_id).trim() : crypto.randomUUID(),
    owner_id: entry.owner_id,
    user_email: String(entry.user_email || "").slice(0, 200),
    conversation_id: isUuid(entry.conversation_id) ? String(entry.conversation_id).trim() : null,
    ecosystem_id: 1,
    status: entry.status === "FAILED" ? "FAILED" : "COMPLETED",
    error_message: entry.error_message ? String(entry.error_message).slice(0, 500) : null,
    endpoint: String(entry.endpoint || "/v1/orchestrate").slice(0, 80),
    task_summary: String(entry.task_summary || "").slice(0, 400),
    models_used: Array.isArray(entry.models_used) ? entry.models_used.slice(0, 8) : [],
    auto_routes: Array.isArray(entry.auto_routes) ? entry.auto_routes.slice(0, 10) : [],
    elapsed_ms: Math.max(0, Math.round(Number(entry.elapsed_ms || 0))),
    started_at: entry.started_at || nowIso,
    updated_at: nowIso,
    completed_at: nowIso
  };
  const p = fetch(`${sbUrl}/rest/v1/sai_request_runs?on_conflict=request_id`, {
    method: "POST",
    headers: { apikey: srvKey, Authorization: `Bearer ${srvKey}`, "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=minimal" },
    body: JSON.stringify(payload)
  }).catch(() => {});
  if (ctx && typeof ctx.waitUntil === "function") ctx.waitUntil(p);
}

async function handleSubmitReport(request: Request, env: Env, authUser: { id: string; email: string }, jwt: string, sbUrl: string, sbKey: string): Promise<Response> {
  const b: any = await request.json().catch(() => ({}));
  const reason = String(b.reason || "").trim().slice(0, 200);
  if (!reason) return bad(400, "Report reason is required.");
  const srvKey = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();
  const apiKey = srvKey || sbKey, auth = srvKey || jwt;
  const r = await fetch(`${sbUrl}/rest/v1/sai_content_reports`, {
    method: "POST",
    headers: { apikey: apiKey, Authorization: `Bearer ${auth}`, "content-type": "application/json", Prefer: "return=minimal" },
    body: JSON.stringify({
      owner_id: authUser.id,
      user_email: authUser.email || "",
      conversation_id: b.conversationId ? String(b.conversationId).slice(0, 120) : null,
      message_id: b.messageId !== undefined && b.messageId !== null ? String(b.messageId).slice(0, 120) : null,
      reason,
      details: String(b.details || "").slice(0, 1000),
      message_excerpt: String(b.messageExcerpt || "").slice(0, 600),
      status: "open"
    })
  });
  return r.ok ? ok({ success: true }) : bad(r.status, await r.text());
}

const SURAH_NAMES = [
  "الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه",
  "الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر",
  "فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة",
  "الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس",
  "التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات",
  "القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس"
];
const SURAH_EN_ALIASES: Record<string, number> = { fatiha: 1, fatihah: 1, baqara: 2, baqarah: 2, imran: 3, kahf: 18, yasin: 36, yaseen: 36, rahman: 55, mulk: 67, takathur: 102, ikhlas: 112, falaq: 113, nas: 114 };
const SURAH_AR_ALIASES: Record<string, number> = { "بني اسرائيل": 17, "طاها": 20, "الم السجده": 32, "ياسين": 36, "تبارك": 67, "الدهر": 76, "عم": 78, "سبح": 87, "الم نشرح": 94, "لايلاف قريش": 106, "ارأيت": 107, "تبت": 111, "قل هو الله احد": 112 };
const AR_NUM_WORDS: Record<string, number> = { اول: 1, اولي: 1, واحد: 1, واحده: 1, ايه: 1, اثنان: 2, اثنين: 2, اثنتين: 2, ايتين: 2, ثلاث: 3, ثلاثه: 3, اربع: 4, اربعه: 4, خمس: 5, خمسه: 5, ست: 6, سته: 6, سبع: 7, سبعه: 7, ثمان: 8, ثماني: 8, ثمانيه: 8, تسع: 9, تسعه: 9, عشر: 10, عشره: 10, احدعشر: 11, اثناعشر: 12, عشرين: 20, ثلاثين: 30, اربعين: 40, خمسين: 50, ميه: 100, مئه: 100 };

const normAr = (s: any): string => String(s || "").replace(/[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]/g, "").replace(/[٠-٩]/g, (d) => String("٠١٢٣٤٥٦٧٨٩".indexOf(d))).replace(/[أإآٱ]/g, "ا").replace(/ة/g, "ه").replace(/ى/g, "ي").replace(/ؤ/g, "و").replace(/ئ/g, "ي").replace(/\s+/g, " ").trim().toLowerCase();

function parseArNumber(raw: string): number | null {
  const n = normAr(raw);
  if (!n) return null;
  const dm = n.match(/\d+/);
  if (dm) return Number(dm[0]);
  const tokens = n.split(/\s+/);
  if (tokens.length >= 2 && /عشر/.test(tokens[1]) && AR_NUM_WORDS[tokens[0]] < 10) return AR_NUM_WORDS[tokens[0]] + 10;
  if (tokens[0] === "احد" && tokens[1] && /عشر/.test(tokens[1])) return 11;
  if ((tokens[0] === "اثنا" || tokens[0] === "اثني") && tokens[1] && /عشر/.test(tokens[1])) return 12;
  for (const t of tokens) if (AR_NUM_WORDS[t]) return AR_NUM_WORDS[t];
  return null;
}

function detectQuranRequest(msg: string): any | null {
  const raw = String(msg || "").trim(), n = normAr(raw);
  if (!n) return null;
  const wantsComment = /(?:تفسير|شرح|معاني|توضيح|فوائد|تدبر|tafsir|explain|meaning)/iu.test(raw), wantsFile = isFileIntent(raw);
  if (/(?:ايه الكرسي|ayat al-?kursi)/i.test(n)) return { isQuranRequest: true, surahNo: 2, surahName: SURAH_NAMES[1], mode: "range", start: 255, end: 255, wantsFile, wantsComment };
  if (/(?:اواخر|خواتيم)\s+(?:سوره\s+)?البقره/.test(n)) return { isQuranRequest: true, surahNo: 2, surahName: SURAH_NAMES[1], mode: "range", start: 285, end: 286, wantsFile, wantsComment };
  if (!/(?:^|[^\p{L}\p{N}_])(سوره|ايه|ايات|القران|قران|surah|ayah|ayat|quran)(?=$|[^\p{L}\p{N}_])/iu.test(n)) return null;

  let surahNo: number | null = null;
  const afterSurah = n.match(/(?:سوره|surah)\s+([^\d,.،؛:()]+?)(?=$|\s+(?:من|الي|الى|الايه|ايه|ايات|اول|اخر|اواخر|في|بملف|ملف|وورد|pdf|docx|txt|ثم|و)|$)/u);
  if (afterSurah?.[1]) {
    const cand = afterSurah[1].trim(), candNoAl = cand.replace(/^ال\s*/, "");
    for (let i = 0; i < SURAH_NAMES.length && !surahNo; i++) {
      const sn = normAr(SURAH_NAMES[i]);
      if (cand === sn || cand.startsWith(sn + " ") || candNoAl === sn.replace(/^ال\s*/, "")) surahNo = i + 1;
    }
    if (!surahNo) for (const [a, num] of Object.entries(SURAH_AR_ALIASES)) { const na = normAr(a); if (cand === na || cand.startsWith(na + " ") || candNoAl === na) { surahNo = num; break; } }
    if (!surahNo) surahNo = SURAH_EN_ALIASES[candNoAl.split(/\s+/)[0]] || null;
  }
  if (!surahNo) {
    let bestLen = 0;
    for (let i = 0; i < SURAH_NAMES.length; i++) {
      const sn = normAr(SURAH_NAMES[i]);
      if (sn.length >= 2 && (n.includes(`سوره ${sn}`) || n.includes(`من ${sn}`) || n.includes(`في ${sn}`)) && sn.length > bestLen) { surahNo = i + 1; bestLen = sn.length; }
    }
  }
  if (!surahNo) for (const [a, num] of Object.entries(SURAH_AR_ALIASES)) if (n.includes(`سوره ${normAr(a)}`)) { surahNo = num; break; }
  if (!surahNo) for (const [k, num] of Object.entries(SURAH_EN_ALIASES)) if (new RegExp(`\\b${k}\\b`, "i").test(n)) { surahNo = num; break; }
  if (!surahNo) return null;

  let mode = "all", count = 0, start = 1, end: number | null = null;
  const mRange = n.match(/(?:من\s+(?:ال)?ايه\s*(?:رقم\s*)?|(?:ال)?ايات\s+(?:من\s+)?|من\s+)(\d+)\s*(?:الي|حتى|-|to)\s*(\d+)/);
  const mFirst = n.match(/(?:^|\s)ب?(?:اول)\s+((?:[^\s]+\s+)?[^\s]+?)\s*(?:ايات|ايه)/) || n.match(/(?:^|\s)ب?(?:اول)\s+(\d+)\b/);
  const mLast = n.match(/(?:^|\s)ب?(?:اخر|اواخر)\s+((?:[^\s]+\s+)?[^\s]+?)\s*(?:ايات|ايه)/) || n.match(/(?:^|\s)ب?(?:اخر|اواخر)\s+(\d+)\b/);
  const mSingle = n.match(/(?:ال)?ايه\s*(?:رقم\s*)?(\d+)/);

  if (mRange) { mode = "range"; start = Math.max(1, Number(mRange[1])); end = Math.max(start, Number(mRange[2])); }
  else if (mFirst) { const p = parseArNumber(mFirst[1]); if (p && p >= 1) { mode = "first"; count = p; start = 1; end = p; } }
  else if (/(?:^|\s)ب?(?:اول)\s+ايتين/.test(n)) { mode = "first"; count = 2; start = 1; end = 2; }
  else if (/(?:^|\s)ب?(?:اول)\s+ايه\b/.test(n)) { mode = "first"; count = 1; start = 1; end = 1; }
  else if (mLast) { const p = parseArNumber(mLast[1]); if (p && p >= 1) { mode = "last"; count = p; } }
  else if (/(?:^|\s)ب?(?:اخر|اواخر)\s+ايتين/.test(n)) { mode = "last"; count = 2; }
  else if (/(?:^|\s)ب?(?:اخر)\s+ايه\b/.test(n)) { mode = "last"; count = 1; }
  else if (mSingle) { mode = "range"; start = Math.max(1, Number(mSingle[1])); end = start; }

  return { isQuranRequest: true, surahNo, surahName: SURAH_NAMES[surahNo - 1], mode, count, start, end, wantsFile, wantsComment };
}

async function fetchVerifiedSurah(surahNo: number): Promise<{ source: string; ayahs: Array<{ numberInSurah: number; text: string }> } | null> {
  try {
    const r = await fetchTimed(`https://api.alquran.cloud/v1/surah/${surahNo}/quran-uthmani`);
    if (r.ok) {
      const j: any = await r.json(), ayahs = j?.data?.ayahs || [];
      if (ayahs.length) return { source: "api.alquran.cloud", ayahs: ayahs.map((a: any) => ({ numberInSurah: Number(a.numberInSurah), text: String(a.text || "").trim() })).filter((a: any) => a.numberInSurah >= 1 && a.text) };
    }
  } catch {}
  try {
    const r2 = await fetchTimed(`https://api.quran.com/api/v4/verses/by_chapter/${surahNo}?fields=text_uthmani&per_page=50&page=1`);
    if (r2.ok) {
      const j2: any = await r2.json(), first = Array.isArray(j2?.verses) ? j2.verses : [];
      const pages = Math.min(10, Math.max(1, Number(j2?.pagination?.total_pages || 1)));
      const rest = pages > 1 ? await Promise.all(Array.from({ length: pages - 1 }, async (_, i) => {
        try { const rp = await fetchTimed(`https://api.quran.com/api/v4/verses/by_chapter/${surahNo}?fields=text_uthmani&per_page=50&page=${i + 2}`); return rp.ok ? (((await rp.json()) as any)?.verses || []) : []; } catch { return []; }
      })) : [];
      const verses = [...first, ...rest.flat()];
      if (verses.length) return { source: "api.quran.com", ayahs: verses.map((v: any, idx: number) => ({ numberInSurah: Number(String(v.verse_key || "").split(":")[1] || idx + 1), text: String(v.text_uthmani || "").trim() })).filter((a: any) => a.numberInSurah >= 1 && a.text) };
    }
  } catch {}
  return null;
}

async function resolveVerifiedQuran(msg: string): Promise<any | null> {
  const q = detectQuranRequest(msg);
  if (!q) return null;
  const fetched = await fetchVerifiedSurah(q.surahNo);
  if (!fetched?.ayahs.length) return { ...q, verified: false };
  const all = fetched.ayahs, total = all.reduce((mx, a) => Math.max(mx, a.numberInSurah || 0), all.length);
  let start = q.start || 1, end = q.end || total;
  if (q.mode === "last") { end = total; start = Math.max(1, total - (q.count || 1) + 1); }
  else { start = Math.min(Math.max(1, start), total); end = Math.min(Math.max(start, end), total); }

  const selected = all.filter((a) => a.numberInSurah >= start && a.numberInSurah <= end).map((a) => {
    let text = a.text;
    if (q.surahNo !== 1 && q.surahNo !== 9 && a.numberInSurah === 1 && normAr(text).startsWith("بسم الله الرحمن الرحيم ")) {
      const m = text.match(/^\S+\s+\S+\s+\S+\s+\S+\s+([\s\S]+)$/);
      if (m?.[1]) text = m[1].trim();
    }
    return { numberInSurah: a.numberInSurah, text };
  });
  if (!selected.length) return { ...q, verified: false };

  const rangeLabel = start === 1 && end === total ? `كاملة (${total} آية)` : (start === end ? `الآية ${start}` : `الآيات ${start} - ${end}`);
  const title = `سورة ${q.surahName} (${rangeLabel})`, bis = start === 1 && q.surahNo !== 1 && q.surahNo !== 9 ? ["بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"] : [];
  const verseLines = selected.map((a) => `(${a.numberInSurah}) ${a.text}`);
  return {
    ...q, verified: true, source: fetched.source, start, end, totalAyahs: total, title,
    fullText: [`📖 ${title}`, ...bis, ...verseLines].join("\n"),
    verifiedDocSpec: { title, subtitle: "النص القرآني الموثق بالرسم العثماني", paragraphs: [...bis, ...verseLines, `المصدر: النص القرآني الموثق (${fetched.source})`] }
  };
}

function resolveImagePool(rawImgs: any[], explicitRef: any, candidateRef: any, recentRefs: any[], msg: string, forceImg: boolean): any[] {
  const pool: any[] = [], seen = new Set<string>();
  const pushImg = (item: any, origin: string) => {
    if (!item?.base64Data) return;
    const id = String(item.attachmentId || `img_${pool.length + 1}`).trim();
    if (seen.has(id)) return;
    seen.add(id);
    pool.push({ attachmentId: id, kind: "IMAGE", fileName: item.fileName || `${id}.jpg`, mimeType: normMime(item.mimeType), base64Data: item.base64Data, parentAttachmentId: item.parentAttachmentId || null, origin, sourceRole: item.sourceRole || (origin === "attached" ? "user" : null) });
  };
  for (const img of rawImgs) pushImg(img, "attached");
  if (explicitRef) pushImg(explicitRef, "explicit_edit");
  const pureTextEdit = isTextEditIntent(msg) && !/(?:صور[ةه]|image|photo|picture|شعار|خلفية)/iu.test(String(msg || ""));
  if (!rawImgs.length && !explicitRef && !pureTextEdit && (hasRefCue(msg) || (!forceImg && isImgEditCue(msg)))) {
    if (Array.isArray(recentRefs)) for (const r of recentRefs.slice(-4)) pushImg(r, r?.sourceRole === "assistant" ? "history_assistant" : "history_user");
    if (candidateRef) pushImg(candidateRef, candidateRef.sourceRole === "assistant" ? "history_assistant" : "history_user");
  }
  return pool;
}

async function handleOrchestrate(request: Request, env: Env, uid: string, jwt: string, sbUrl: string, sbKey: string, authUser: { id: string; email: string } | null = null, appConfig: any = null, ctx?: ExecutionContext): Promise<Response> {
  const b: any = await request.json(), startedAt = Date.now(), startedIso = new Date(startedAt).toISOString();
  const msg = String(b.userMessage || "").trim(), cid = String(b.conversationId || "").trim(), rid = String(b.requestId || "").trim();
  const rawAtt = Array.isArray(b.attachments) ? b.attachments : [];
  const rawImgs = rawAtt.filter((a: any) => isKind(a, "IMAGE")), docs = rawAtt.filter((a: any) => isKind(a, "DOCUMENT") || isKind(a, "ARCHIVE")), auds = rawAtt.filter((a: any) => isKind(a, "AUDIO"));
  const forceImg = Boolean(b.forceImageMode), forceWeb = Boolean(b.forceWebSearch);
  if ((!msg && !rawAtt.length && !b.explicitReferenceImage) || !cid || !rid) return bad(400, "Missing request identifiers or empty message.");

  const cfg = normalizeAppConfig(appConfig);
  if (forceImg && !cfg.allow_image_gen) return bad(403, "ميزة إنشاء الصور معطّلة مؤقتاً من الإدارة.");
  if (forceWeb && !cfg.allow_web_search) return bad(403, "ميزة البحث بالويب معطّلة مؤقتاً من الإدارة.");
  if (auds.length && !cfg.allow_voice) return bad(403, "ميزة الإدخال الصوتي معطّلة مؤقتاً من الإدارة.");

  const db = createDb(env, uid, jwt, sbUrl, sbKey), clientHist = sanitizeHistory(b.history, 24);
  const [serverHist, pers] = db.enabled
    ? await Promise.all([
        db.loadHistory(cid, uid, 24, rid), db.loadPers(uid),
        db.post("/rest/v1/conversations?on_conflict=id", { id: cid, owner_id: uid, title: "محادثة S Ai", primary_model_key: "s-ai" }, "resolution=merge-duplicates,return=minimal"),
        db.post("/rest/v1/messages", { conversation_id: cid, owner_id: uid, role: "user", content: msg || "[Attachment]", request_id: rid })
      ])
    : [[], { memories: [], customInstructions: "", aboutMeEnabled: true, aboutMe: "" }];
  const history = serverHist.length ? serverHist : clientHist;
  const tasks: any[] = [], genImgs: any[] = [], genFiles: any[] = [], resolved: any[] = [], webSources: any[] = [];
  let effectiveMsg = msg, visionText = "", docText = "";

  const logFail = (statusCode: number, errMsg: string, routes: string[] = []) => {
    logRequestRun(env, sbUrl, { request_id: rid, owner_id: uid, user_email: authUser?.email, conversation_id: cid, status: "FAILED", error_message: errMsg, endpoint: "/v1/orchestrate", task_summary: msg.slice(0, 180), auto_routes: routes, elapsed_ms: Date.now() - startedAt, started_at: startedIso }, ctx);
    return bad(statusCode, errMsg);
  };
  const logSuccess = (routes: string[] = [], summary = "") => {
    logRequestRun(env, sbUrl, { request_id: rid, owner_id: uid, user_email: authUser?.email, conversation_id: cid, status: "COMPLETED", endpoint: "/v1/orchestrate", task_summary: summary || msg.slice(0, 180), models_used: tasks.map((t) => t.role), auto_routes: routes, elapsed_ms: Date.now() - startedAt, started_at: startedIso }, ctx);
  };

  if (auds.length) {
    const ar: any = await runWhisper({ ...auds[0], languageHint: auds[0].languageHint || b.languageHint }, env);
    tasks.push(taskRec("audio-1", "SPEECH_TO_TEXT", ar.success, ar.text || ar.error));
    if (ar.success && ar.text) effectiveMsg = [msg, `[Voice]: ${ar.text}`].filter(Boolean).join("\n");
  }

  const imgs = resolveImagePool(rawImgs, b.explicitReferenceImage, b.candidateContextImage, b.recentContextImages, effectiveMsg, forceImg);
  const route = buildAutoRoute(effectiveMsg, imgs, docs, forceImg, forceWeb);
  if (!cfg.allow_image_gen) { route.wantsImg = false; route.wantsImgEdit = false; }
  if (!cfg.allow_web_search) { route.wantsWeb = false; }
  if (!cfg.allow_file_gen) { route.wantsFile = false; }
  const earlyExit = async (replyText: string, task: any) => {
    if (db.enabled) await db.post("/rest/v1/messages", { conversation_id: cid, owner_id: uid, role: "assistant", content: replyText, request_id: rid });
    logSuccess(route.autoDetected, task?.summary || replyText.slice(0, 160));
    return ok({ success: true, requestId: rid, replyText, tasksExecuted: [task], generatedImages: [], generatedFiles: [], resolvedAttachments: resolved, webSources: [], pendingQuestionPrompt: b.context?.pendingQuestionPrompt || null, activeReferenceImageId: b.context?.activeReferenceImageId || null, routing: { mode: "auto-router-aggregator", visionMode: route.visionMode, autoDetected: route.autoDetected, elapsedMs: Date.now() - startedAt } });
  };
  if (isReligionIntent(effectiveMsg)) {
    const isEn = !/[\u0600-\u06FF]/.test(effectiveMsg) && /[A-Za-z]/.test(effectiveMsg);
    return earlyExit(isEn ? "Sorry, I cannot answer questions or topics related to religions because the subject is sensitive." : "عذراً، لا يمكنني الإجابة عن أي مواضيع أو أسئلة تتعلق بالأديان لأن الموضوع حساس.", taskRec("policy-guard", "ORCHESTRATOR", true, "تم الاعتذار عن موضوع ديني لحساسيته"));
  }
  const quranCtx = !rawImgs.length && !docs.length ? await resolveVerifiedQuran(effectiveMsg) : null;
  if (quranCtx && !quranCtx.verified) {
    return earlyExit("📖⚠️ تعذر الوصول إلى مصدر المصحف الموثوق حالياً. حرصاً على قدسية القرآن الكريم وعدم تحريف أي حرف، لن أكتب الآيات من الذاكرة — يرجى المحاولة مرة أخرى بعد قليل.", taskRec("quran-verify", "ORCHESTRATOR", false, "تعذر التحقق من مصدر المصحف الموثوق"));
  }

  const useAgent = imgs.length > 0 || docs.length > 0 || (forceImg && cfg.allow_image_gen) || (forceWeb && cfg.allow_web_search) || (needsToolAgent(effectiveMsg) && (cfg.allow_image_gen || cfg.allow_web_search || cfg.allow_file_gen || isOcrIntent(effectiveMsg) || isMemoryCue(effectiveMsg)));
  let reply = "";
  if (quranCtx?.verified && quranCtx.wantsFile && cfg.allow_file_gen && !route.wantsImg && !isMemoryCue(effectiveMsg) && !quranCtx.wantsComment) {
    const fr = await runFileGen(effectiveMsg, inferFmt(effectiveMsg), [{ title: quranCtx.title, verifiedDocSpec: quranCtx.verifiedDocSpec }], env);
    tasks.push(taskRec("quran-verify", "ORCHESTRATOR", true, `📖 تم توثيق ${quranCtx.title} من ${quranCtx.source}`), taskRec("file-1", "DOCUMENT_OCR", fr.success, fr.success ? fr.text : fr.error, [], fr.file ? [fr.file.attachmentId] : []));
    if (!fr.success || !fr.file) return logFail(502, fr.error || "تعذر إنشاء الملف.", route.autoDetected);
    genFiles.push(fr.file);
    reply = `${quranCtx.fullText}\n\n${fr.text}`;
  } else if (quranCtx?.verified && !useAgent && !quranCtx.wantsComment) {
    tasks.push(taskRec("quran-verify", "ORCHESTRATOR", true, `📖 تم توثيق ${quranCtx.title} من ${quranCtx.source}`));
    reply = quranCtx.fullText;
  } else if (!useAgent) {
    let sr: any;
    if (route.wantsCode) sr = await runCode(effectiveMsg, history, pers, env);
    else if (route.wantsTextEdit) sr = await runTextEdit(effectiveMsg, history, pers, env);
    else {
      const quranPrompt = quranCtx?.verified ? `VERIFIED_QURAN_SOURCE (${quranCtx.source}):\n${quranCtx.fullText}\n\nCopy the exact Quranic verses verbatim when referencing them, and answer concisely:\n${effectiveMsg}` : (effectiveMsg || "مرحبا");
      sr = await runChat(quranPrompt, history, pers, env, Array.isArray(b.context?.recentTaskResults) ? b.context.recentTaskResults.slice(-3) : []);
    }
    tasks.push(taskRec("chat-1", "CHAT_WRITING_CODE", sr.success, sr.text || sr.error));
    if (!sr.success) return logFail(502, sr.error || "تعذر الحصول على رد من النموذج.", route.autoDetected);
    reply = await extractAndApplyPersDirective(sr.text || "", db, uid, pers);
  } else {
    const prefetchUrls = extractUrls(effectiveMsg), prefetchWeb = route.wantsWeb && (imgs.length > 0 || docs.length > 0);
    const [docRes, visRes, preWebRes] = await Promise.all([
      docs.length ? extractDocs(docs, env) : Promise.resolve(null),
      imgs.length ? runVision(buildVisionPrompt(effectiveMsg, imgs, route.visionMode), imgs, env) : Promise.resolve(null),
      prefetchWeb ? (prefetchUrls.length ? fetchWebpage(prefetchUrls[0], env).then((pr: any) => ({ kind: "page", url: prefetchUrls[0], res: pr })) : runWebSearch(cleanSearchQuery(effectiveMsg) || effectiveMsg, { freshness: "any" }, env).then((sr: any) => ({ kind: "search", query: cleanSearchQuery(effectiveMsg) || effectiveMsg, res: sr }))) : Promise.resolve(null)
    ]);
    if (docRes) {
      docText = docRes.combined || "";
      for (const f of docRes.files) resolved.push({ attachmentId: f.attachmentId, kind: "DOCUMENT", summary: f.text.slice(0, 1200) });
      tasks.push(taskRec("docs-read", "DOCUMENT_OCR", Boolean(docText), docText ? "📄 تم استخراج محتوى الملف بنجاح" : (docRes.errors[0] || "تعذر استخراج نص"), docs.map((a: any) => a.attachmentId)));
    }
    if (visRes) {
      if (visRes.success && visRes.text) {
        visionText = visRes.text;
        for (const a of imgs) resolved.push({ attachmentId: a.attachmentId, kind: "IMAGE", summary: visionText.slice(0, 1200) });
      }
      tasks.push(taskRec("vision-1", "VISION", visRes.success, visRes.text || visRes.error, imgs.map((a: any) => a.attachmentId)));
      if (!visRes.success && !route.wantsImg && !route.wantsFile && !prefetchWeb) return logFail(502, visRes.error || "تعذر تحليل الصورة.", route.autoDetected);
    }
    let prefetchedWebObs = "";
    if (preWebRes) {
      if (preWebRes.kind === "page") {
        const pr = preWebRes.res;
        tasks.push(taskRec("web-prefetch-1", "WEB_SEARCH", pr.success, pr.success ? `🌐 تمت قراءة الصفحة: ${pr.title || preWebRes.url}` : (pr.error || "تعذر فتح الرابط")));
        if (pr.success && pr.text) {
          webSources.push({ title: pr.title || preWebRes.url, url: pr.url, snippet: pr.text.slice(0, 220) });
          prefetchedWebObs = `[PREFETCHED FETCH_WEBPAGE ${pr.url}${pr.title ? ` — ${pr.title}` : ""}]:\n${pr.text}`;
        }
      } else {
        const sr = preWebRes.res;
        tasks.push(taskRec("web-prefetch-1", "WEB_SEARCH", sr.success, sr.success ? `🌐 تم البحث (${sr.results.length} نتائج): ${preWebRes.query}` : (sr.error || "لم يتم العثور على نتائج")));
        if (sr.results.length) {
          webSources.push(...sr.results);
          prefetchedWebObs = `[PREFETCHED WEB_SEARCH "${preWebRes.query}" via ${sr.provider}]:\n` + sr.results.map((r: any, rIdx: number) => `${rIdx + 1}. ${r.title}\nURL: ${r.url}${r.snippet ? `\nSnippet: ${r.snippet}` : ""}`).join("\n\n");
        }
      }
    }
    const directOcrOnly = imgs.length && !docs.length && route.visionMode === "ocr" && !route.wantsImg && !route.wantsFile && !route.wantsWeb && !route.wantsTextEdit && !hasToolChainCue(effectiveMsg);
    if (imgs.length && !docs.length && !route.wantsImg && !route.wantsWeb && visionText && (!effectiveMsg || directOcrOnly)) {
      reply = visionText;
    } else {
      const loopOut = await runAgentLoop({ msg: effectiveMsg, route, visionText, docText, prefetchedWebObs, history, pers, imgs, forceImg: forceImg && cfg.allow_image_gen, forceWeb: forceWeb && cfg.allow_web_search, quranCtx, hasExplicitRef: Boolean(b.explicitReferenceImage), recentTaskResults: Array.isArray(b.context?.recentTaskResults) ? b.context.recentTaskResults.slice(-6) : [], db, uid, tasks, resolved, genImgs, genFiles, webSources }, env);
      if (loopOut.fatalError) return logFail(502, loopOut.fatalError, route.autoDetected);
      reply = loopOut.reply;
    }
  }

  const out = {
    success: true, requestId: rid, replyText: cleanReplyFormatting(reply || "✅ تمت المعالجة."),
    tasksExecuted: tasks, generatedImages: genImgs, generatedFiles: genFiles, resolvedAttachments: resolved, webSources: dedupeWebSources(webSources),
    pendingQuestionPrompt: b.context?.pendingQuestionPrompt || null,
    activeReferenceImageId: genImgs[0]?.attachmentId || imgs[imgs.length - 1]?.attachmentId || b.context?.activeReferenceImageId || null,
    routing: { mode: "auto-router-aggregator", visionMode: route.visionMode, autoDetected: route.autoDetected, elapsedMs: Date.now() - startedAt }
  };
  if (db.enabled) await db.post("/rest/v1/messages", { conversation_id: cid, owner_id: uid, role: "assistant", content: out.replyText, request_id: rid });
  logSuccess(route.autoDetected, tasks.map((t) => t.role).join(", ") || msg.slice(0, 140));
  return ok(out);
}

function selectRefImages(action: any, imgs: any[], hasExplicitEdit: boolean): any[] {
  if (!imgs.length || action.type === "generate_image" || action.useReferenceImage === false) return [];
  if (Array.isArray(action.referenceImageIds) && action.referenceImageIds.length) {
    const wanted = new Set(action.referenceImageIds.map((x: any) => String(x || "").trim()).filter(Boolean));
    const exact = imgs.filter((im) => wanted.has(im.attachmentId));
    if (exact.length) return exact;
  }
  if (action.type === "edit_image" || action.useReferenceImage === true || hasExplicitEdit) {
    const explicit = imgs.filter((im) => im.origin === "explicit_edit");
    if (explicit.length) return explicit;
    const attached = imgs.filter((im) => im.origin === "attached");
    return attached.length ? [attached[attached.length - 1]] : [imgs[imgs.length - 1]];
  }
  return [];
}

function buildVisionPrompt(msg: string, imgs: any[], visionMode: boolean | string = "describe"): string {
  const manifest = imgs.map((im, i) => `- Image #${i + 1} (id="${im.attachmentId}", source=${im.origin}${im.sourceRole ? ", owner=" + im.sourceRole : ""})`).join("\n");
  if (visionMode === true || visionMode === "ocr") {
    return ["STRICT VERBATIM OCR MODE:", "Extract and transcribe ALL visible text from each image accurately, line by line, preserving original Arabic/English wording, numbers, punctuation, currency, dates, and table structure.", "Do NOT summarize, paraphrase, or skip lines. Label each image by its number and id if multiple images are provided.", `Images provided:\n${manifest}`, msg ? `User request: ${msg}` : "Extract all text cleanly."].join("\n");
  }
  if (visionMode === "dual") {
    return ["DUAL VISION + OCR MODE:", "In ONE concise response, return BOTH sections for each image:", "1) الوصف البصري: subjects, poses, counts, colors, background, style (do NOT mix images).", "2) النص المستخرج حرفياً (OCR): transcribe ALL visible text verbatim line by line (numbers, punctuation, Arabic/English), or write 'لا يوجد نص واضح' if none.", `Images provided (in exact order):\n${manifest}`, msg ? `User request: ${msg}` : "Analyze and extract all text concisely."].join("\n");
  }
  return ["Analyze each attached/referenced image separately and concisely (do NOT mix details between images!).", "For EACH image, state clearly: 1) Image # and id; 2) main subjects, poses, counts; 3) key colors & any visible text verbatim; 4) background & style.", `Images provided (in exact order):\n${manifest}`, msg ? `User request: ${msg}` : "Answer concisely in clear Arabic with helpful emojis ✨📸."].join("\n");
}

async function readAiStreamPartial(stream: ReadableStream): Promise<{ text: string; partial: boolean }> {
  const reader = stream.getReader(), dec = new TextDecoder("utf-8", { fatal: false });
  let buf = "", acc = "", partial = false;
  const consumeLine = (line: string) => {
    const t = line.trim();
    if (!t || t === "data: [DONE]" || t === "[DONE]") return;
    if (t.startsWith("data:")) {
      const payload = t.slice(5).trim();
      if (!payload || payload === "[DONE]") return;
      try {
        const obj = JSON.parse(payload), piece = extractText(obj);
        if (piece) acc += piece;
        if (obj.finish_reason === "length" || obj.status === "incomplete") partial = true;
      } catch { acc += payload; }
    } else if (!t.startsWith("event:") && !t.startsWith(":")) acc += t + "\n";
  };
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buf += typeof value === "string" ? value : dec.decode(value, { stream: true });
      for (let nl: number; (nl = buf.indexOf("\n")) >= 0; buf = buf.slice(nl + 1)) consumeLine(buf.slice(0, nl));
    }
    buf += dec.decode();
    if (buf.trim()) consumeLine(buf);
  } catch { partial = true; } finally { try { reader.releaseLock(); } catch {} }
  return { text: acc, partial };
}

async function runModelChain(models: string[], messages: any[], env: Env, jsonMode = false, maxTokens = 1800, extraOpts: any = null): Promise<any> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  let last = "";
  const effort = extraOpts?.reasoningEffort || "low";
  const cleanExtra = extraOpts && typeof extraOpts === "object" ? Object.fromEntries(Object.entries(extraOpts).filter(([k]) => k !== "reasoningEffort")) : null;
  for (const m of models) {
    try {
      const isCompatLimited = m.includes("gpt-oss") || m.includes("glm") || m.includes("gemma-4");
      const baseBody = m.includes("gpt-oss") ? { messages, max_tokens: maxTokens, reasoning: { effort } } : { messages, max_tokens: maxTokens };
      const richBody = { ...baseBody, ...(!isCompatLimited && cleanExtra && Object.keys(cleanExtra).length ? cleanExtra : {}), ...(jsonMode && !m.includes("gpt-oss") && !m.includes("glm") ? { response_format: { type: "json_object" } } : {}) };
      let r: any;
      try { r = await env.AI.run(m, richBody); } catch (e) {
        if (m.includes("gpt-oss")) r = await env.AI.run(m, { input: messages, max_output_tokens: maxTokens, reasoning: { effort } });
        else if (jsonMode || (cleanExtra && !isCompatLimited)) r = await env.AI.run(m, baseBody);
        else throw e;
      }
      let rawText = "", isPartial = Boolean(r && (r.status === "incomplete" || r.choices?.[0]?.finish_reason === "length"));
      if (r && typeof r.getReader === "function") { const sr = await readAiStreamPartial(r); rawText = sr.text; if (sr.partial) isPartial = true; }
      else rawText = extractText(r);
      const text = stripThinkTags(rawText).trim();
      if (text) return { success: true, text, model: m, partial: isPartial };
      last = `${m}: empty output`;
    } catch (e: any) {
      const salvagedRaw = e && (e.partialText || e.response || e.text || e.body);
      const salvaged = salvagedRaw ? stripThinkTags(extractText(salvagedRaw)).trim() : "";
      if (salvaged) return { success: true, text: salvaged, model: m, partial: true };
      last = `${m}: ${e?.message || "failed"}`;
    }
  }
  return { success: false, error: last || "All chat models failed." };
}

function persLines(pers: any, query = "", compact = false): string[] {
  const s: string[] = [];
  if (pers.customInstructions) s.push(`User rules:\n${String(pers.customInstructions).slice(0, compact ? 250 : 450)}`);
  if (!compact && pers.aboutMeEnabled && pers.aboutMe) s.push(`About user:\n${String(pers.aboutMe).slice(0, 300)}`);
  if (pers.memories?.length) {
    const qToks = String(query || "").toLowerCase().split(/\s+/).filter((w) => w.length >= 2);
    const score = (m: any) => qToks.reduce((n, t) => n + (String(m?.content || "").toLowerCase().includes(t) ? 2 : 0), 0) + Number(m?.importance || 1);
    const joined = [...pers.memories].sort((a, b) => score(b) - score(a)).slice(0, compact ? 2 : 5).map((m) => `- [id=${m.id || ""}] ${String(m.content || "").slice(0, 140)}`).join("\n");
    if (joined) s.push(`Memories:\n${joined.slice(0, compact ? 300 : 750)}`);
  }
  return s;
}

function compressHistory(history: any[], maxTurns: number, recentFullCount = 3, recentCap = 1200, oldCap = 180): any[] {
  const slice = Array.isArray(history) ? history.slice(-maxTurns) : [], cutoff = Math.max(0, slice.length - recentFullCount);
  return slice.map((m, idx) => {
    const raw = String(m?.content || "").trim(), cap = idx >= cutoff ? recentCap : oldCap;
    return { role: m.role, content: raw.length > cap ? `${raw.slice(0, cap).trim()}…` : raw };
  });
}

async function runPlan(ctx: any, env: Env): Promise<any> {
  const imgCatalog = ctx.imgs.map((im: any, i: number) => `Image #${i + 1}: id="${im.attachmentId}", source=${im.origin}${im.sourceRole ? ", owner=" + im.sourceRole : ""}`).join(" | ");
  const detectedUrls = extractUrls(ctx.msg), autoTags = ctx.route?.autoDetected?.join(",") || "none";
  const sys = [
    IDENTITY_PROMPT,
    "Role: S Ai Tool Controller (Auto Router & Result Aggregator; no mode toggle needed; 4-round ReAct JSON). Combine all requested tasks (vision+OCR+image+web+file) into ONE concise unified reply with clean short sections. Tools:",
    '"generate_image"{"prompt","highQuality":false} | "edit_image"{"referenceImageIds":[],"prompt","highQuality":false} | "create_file"{"format":"docx|xlsx|pptx|pdf|csv|txt|py|js|ts|kt|java|html|css|sql|json","title","instruction"}',
    '"edit_text"{"instruction","text"} | "save_memory"{"content"} | "delete_memory"{"query"} | "update_custom_instructions"{"instructions"} | "update_about_me"{"profileText"}',
    '"web_search"{"query","freshness":"day|week|month|any"} | "fetch_webpage"{"url"} | "inspect_images"{"mode":"ocr|describe|dual","instruction"}',
    'Output JSON ONLY: {"reply":"concise unified answer in user language with emojis (no **)","done":true,"actions":[]}. Set done:false if tool outputs needed next round; include full https:// links; never mix image IDs.',
    ...persLines(ctx.pers, ctx.msg, true)
  ];
  const userParts = [
    `User request: ${ctx.msg || "(Process attachment)"}`,
    `Flags: hasImages=${ctx.imgs.length > 0}, autoDetected=[${autoTags}], visionMode=${ctx.route?.visionMode || "describe"}, forceImageMode=${ctx.forceImg}, forceWebSearch=${Boolean(ctx.forceWeb)}, explicitEdit=${ctx.hasExplicitRef}, wantProImage=${isHighImg(ctx.msg)}, round=${ctx.round || 1}/4`,
    `Available Images: ${imgCatalog || "None"}`
  ];
  if (detectedUrls.length) userParts.push(`URLs in request: ${detectedUrls.join(", ")}`);
  if (ctx.recentTaskResults?.length) userParts.push(`Recent Tools Executed:\n${ctx.recentTaskResults.map((t: any) => `- ${t.role}: ${t.summary || ""} (outputs: ${(t.outputAttachmentIds || []).join(",")})`).join("\n")}`);
  if (ctx.visionText) userParts.push(`Vision / OCR Analysis:\n${ctx.visionText.slice(0, 6000)}`);
  if (ctx.docText) userParts.push(`Extracted Document Content:\n${ctx.docText.slice(0, 9000)}`);
  if (ctx.observationsText) userParts.push(`TOOL OBSERVATIONS FROM PREVIOUS ROUNDS:\n${ctx.observationsText.slice(0, 9000)}`);
  if (ctx.quranCtx?.verified) userParts.push(`VERIFIED_QURAN_SOURCE (${ctx.quranCtx.source}):\n${ctx.quranCtx.fullText}`);

  const isCompound = (ctx.round || 1) > 1 || Boolean(ctx.forceWeb) || Boolean(ctx.route?.wantsWeb) || hasToolChainCue(ctx.msg) || ctx.imgs.length > 1 || (ctx.imgs.length > 0 && Boolean(ctx.docText)) || (ctx.route?.autoDetected?.length || 0) >= 2;
  const res = await runModelChain(isCompound ? CHAT_MODELS_DEEP : CHAT_MODELS_BALANCED, [{ role: "system", content: sys.join("\n") }, ...compressHistory(ctx.history, 6, 2, 900, 160), { role: "user", content: userParts.join("\n\n") }], env, true, 2400, { repetition_penalty: 1.08, reasoningEffort: "low" });
  if (!res.success) {
    const em = buildFallbackActions(ctx);
    return em.length ? { success: true, reply: ctx.visionText || "", done: true, partial: false, actions: em } : { success: false, error: res.error, done: true, partial: false, actions: [] };
  }
  const parsed = parsePlanJson(res.text);
  if (parsed) {
    const actions = Array.isArray(parsed.actions) ? parsed.actions.filter((a: any) => a && typeof a === "object") : [];
    if ((ctx.round || 1) === 1 && (ctx.forceImg || ctx.route?.wantsImg) && !actions.some((a: any) => ["generate_image", "edit_image", "image"].includes(a.type))) {
      const refIds = ctx.hasExplicitRef || (ctx.imgs.length && (hasRefCue(ctx.msg) || ctx.route?.wantsImgEdit)) ? [ctx.imgs[ctx.imgs.length - 1].attachmentId] : [];
      actions.unshift(refIds.length
        ? { type: "edit_image", referenceImageIds: refIds, prompt: [ctx.msg, ctx.visionText ? `Reference: ${ctx.visionText.slice(0, 500)}` : ""].filter(Boolean).join(". "), highQuality: isHighImg(ctx.msg) }
        : { type: "generate_image", prompt: ctx.msg || "High quality detailed image", highQuality: isHighImg(ctx.msg) });
    }
    if ((ctx.round || 1) === 1 && ctx.route?.wantsFile && !actions.some((a: any) => a.type === "create_file" || a.type === "file")) {
      actions.push({ type: "create_file", format: inferFmt(ctx.msg), title: ctx.quranCtx?.verified ? ctx.quranCtx.title : "تقرير S Ai", instruction: ctx.msg });
    }
    return { success: true, reply: String(parsed.reply || "").trim(), done: parsed.partial ? true : (typeof parsed.done === "boolean" ? parsed.done : undefined), partial: Boolean(parsed.partial || res.partial), actions };
  }
  return { success: true, reply: res.text, done: true, partial: Boolean(res.partial), actions: buildFallbackActions(ctx) };
}

function aggregateUnifiedReply(reply: string, opts: { route: any; visionText: string; webSources: any[]; editedTextResult: string; genImgs: any[]; genFiles: any[]; planPartial: boolean }): string {
  const { route, visionText, webSources, editedTextResult, genImgs, genFiles, planPartial } = opts;
  const parts: string[] = [];
  if (reply) parts.push(reply);
  if (!planPartial && route?.visionMode === "dual" && visionText) {
    const ocrMatch = visionText.match(/(?:2\)\s*النص المستخرج[^\n]*|OCR[^\n]*)\n([\s\S]+)/i);
    const ocrBody = (ocrMatch ? ocrMatch[1] : "").trim();
    const probeLine = ocrBody ? ocrBody.split("\n").map((l) => l.trim()).find((l) => l.length >= 4 && !/^لا يوجد نص/.test(l)) : "";
    if (ocrBody && probeLine && !reply.includes(probeLine)) parts.push(`📝 النص المستخرج:\n${ocrBody.slice(0, 2200)}`);
    else if (!ocrMatch && !reply.includes(visionText.slice(0, 24).trim()) && visionText.trim()) parts.push(`🔍 تحليل الصورة والنص:\n${visionText.slice(0, 2200)}`);
  }
  if (!planPartial && webSources.length && (route?.wantsWeb || !reply) && !webSources.some((s: any) => s.url && reply.includes(s.url))) {
    parts.push("🌐 مصادر الويب:\n" + webSources.slice(0, 3).map((s: any) => `- ${s.title}: ${s.url}`).join("\n"));
  }
  if (!reply && editedTextResult) parts.push(editedTextResult);
  if (!parts.length) {
    return genImgs.length ? "🎨✨ تم تجهيز الصورة بنجاح!"
      : genFiles.length ? `📄✅ تم إنشاء الملف ${genFiles[0].fileName} بنجاح.`
      : editedTextResult || visionText || (webSources.length ? "🌐 نتائج متاحة:\n" + webSources.slice(0, 4).map((s: any) => `- ${s.title}: ${s.url}${s.snippet ? `\n  ${s.snippet}` : ""}`).join("\n") : "✅ تمت المعالجة.");
  }
  return parts.join("\n\n");
}

async function runAgentLoop(ctx: any, env: Env): Promise<{ fatalError: string | null; reply: string }> {
  const MAX_ROUNDS = 4, observations: string[] = ctx.prefetchedWebObs ? [ctx.prefetchedWebObs] : [], execErrors: string[] = [], fileWarnings: string[] = [], pendingFiles: any[] = [], inFlightImages: Promise<void>[] = [];
  let visionText = ctx.visionText || "", editedTextResult = "", finalReply = "", lastPlanPartial = false, totalWorkCount = 0;

  const launchImageAction = (a: any, idx: number) => {
    const refList = selectRefImages(a, ctx.imgs, ctx.hasExplicitRef);
    const p = runImage({ prompt: a.prompt || ctx.msg || "Create a high quality detailed image.", hi: Boolean(a.highQuality || isHighImg(ctx.msg)), attachments: refList, parentRefId: refList[0]?.attachmentId || null }, env).then((ir: any) => {
      ctx.tasks.push(taskRec(`image-${idx}`, "IMAGE_GEN_EDIT", ir.success, ir.success ? (ir.tier === "pro" ? "🎨✨ تم تنفيذ الصورة الاحترافية" : "🎨 تم تنفيذ الصورة") : ir.error, refList.map((x: any) => x.attachmentId), ir.img ? [ir.img.attachmentId] : []));
      if (ir.success && ir.img) ctx.genImgs.push(ir.img); else execErrors.push(ir.error || "تعذر إنشاء الصورة.");
    });
    inFlightImages.push(p);
  };

  for (let round = 1; round <= MAX_ROUNDS; round++) {
    const plan = await runPlan({ ...ctx, round, visionText, observationsText: observations.join("\n\n") }, env);
    ctx.tasks.push(taskRec(`plan-${round}`, "ORCHESTRATOR", plan.success, plan.reply || plan.error));
    if (!plan.success && !plan.actions.length) {
      if (finalReply || editedTextResult || visionText || ctx.webSources.length || ctx.genImgs.length || ctx.genFiles.length || inFlightImages.length || observations.length) break;
      return { fatalError: plan.error || "تعذر معالجة الطلب.", reply: "" };
    }
    const cand = await extractAndApplyPersDirective(plan.reply || "", ctx.db, ctx.uid, ctx.pers);
    if (cand) { finalReply = cand; lastPlanPartial = Boolean(plan.partial); }

    let acts = plan.actions.slice(0, 6);
    if (round === 1 && (ctx.forceWeb || ctx.route?.wantsWeb) && !ctx.webSources.length && !acts.some((a: any) => a.type === "web_search" || a.type === "fetch_webpage") && !ctx.forceImg) {
      const urls = extractUrls(ctx.msg);
      acts = [urls.length ? { type: "fetch_webpage", url: urls[0] } : { type: "web_search", query: cleanSearchQuery(ctx.msg) || ctx.msg }, ...acts];
    }
    await applyMemoryAndPersActions(acts, ctx.db, ctx.uid, ctx.pers);

    const obsActs = acts.filter((a: any) => a.type === "web_search" || a.type === "fetch_webpage" || a.type === "inspect_images");
    const editActs = acts.filter((a: any) => a.type === "edit_text");
    const imgActs = acts.filter((a: any) => a.type === "generate_image" || a.type === "edit_image" || a.type === "image");
    const fileActs = acts.filter((a: any) => a.type === "create_file" || a.type === "file");
    const roundObs: string[] = [];

    for (const a of imgActs) {
      if (inFlightImages.length < 4) { totalWorkCount++; launchImageAction(a, inFlightImages.length + 1); }
    }
    if (fileActs.length) { totalWorkCount += fileActs.length; pendingFiles.push(...fileActs); }

    const obsPromise = obsActs.length ? Promise.all(obsActs.map(async (a: any, idx: number) => {
      if (a.type === "web_search") {
        const q = cleanSearchQuery(a.query || ctx.msg) || ctx.msg, sr = await runWebSearch(q, { freshness: a.freshness || "any" }, env);
        ctx.tasks.push(taskRec(`web-${round}-${idx + 1}`, "WEB_SEARCH", sr.success, sr.success ? `🌐 تم البحث (${sr.results.length} نتائج): ${q}` : (sr.error || "لم يتم العثور على نتائج")));
        if (sr.results.length) {
          ctx.webSources.push(...sr.results);
          roundObs.push(`[WEB_SEARCH "${q}" via ${sr.provider}]:\n` + sr.results.map((r: any, rIdx: number) => `${rIdx + 1}. ${r.title}\nURL: ${r.url}${r.snippet ? `\nSnippet: ${r.snippet}` : ""}`).join("\n\n"));
        } else roundObs.push(`[WEB_SEARCH "${q}"]: No results returned (${sr.error || "empty"}).`);
      } else if (a.type === "fetch_webpage") {
        const u = String(a.url || "").trim(), pr = await fetchWebpage(u, env);
        ctx.tasks.push(taskRec(`fetch-${round}-${idx + 1}`, "WEB_SEARCH", pr.success, pr.success ? `🌐 تمت قراءة الصفحة: ${pr.title || u}` : (pr.error || "تعذر فتح الرابط")));
        if (pr.success && pr.text) {
          ctx.webSources.push({ title: pr.title || u, url: pr.url, snippet: pr.text.slice(0, 220) });
          roundObs.push(`[FETCH_WEBPAGE ${pr.url}${pr.title ? ` — ${pr.title}` : ""}]:\n${pr.text}`);
        } else roundObs.push(`[FETCH_WEBPAGE ${u}]: Failed (${pr.error || "empty"}).`);
      } else if (a.type === "inspect_images") {
        const targets = selectRefImages({ ...a, useReferenceImage: true }, ctx.imgs, ctx.hasExplicitRef), pick = targets.length ? targets : ctx.imgs;
        if (!pick.length) { roundObs.push("[INSPECT_IMAGES]: No images available."); return; }
        const vMode = a.mode === "dual" ? "dual" : (a.mode === "ocr" || isOcrIntent(a.instruction || ctx.msg) ? "ocr" : "describe");
        const vr = await runVision(buildVisionPrompt(a.instruction || ctx.msg, pick, vMode), pick, env);
        ctx.tasks.push(taskRec(`vision-${round}-${idx + 1}`, "VISION", vr.success, vr.text || vr.error, pick.map((x: any) => x.attachmentId)));
        if (vr.success && vr.text) {
          visionText = vr.text;
          for (const im of pick) ctx.resolved.push({ attachmentId: im.attachmentId, kind: "IMAGE", summary: vr.text.slice(0, 1200) });
          roundObs.push(`[INSPECT_IMAGES (${vMode.toUpperCase()})]:\n${vr.text}`);
        } else roundObs.push(`[INSPECT_IMAGES]: Failed (${vr.error || "vision error"}).`);
      }
    })) : Promise.resolve();

    const editPromise = editActs.length ? (async () => {
      const ea = editActs[0], sourceText = String(ea.text || ctx.docText || visionText || ctx.msg || "").slice(0, 12000);
      const tr = await runTextEdit(`${ea.instruction || ctx.msg}\n\nالنص:\n${sourceText}`, ctx.history, ctx.pers, env);
      ctx.tasks.push(taskRec(`text-edit-${round}`, "CHAT_WRITING_CODE", tr.success, tr.text || tr.error));
      if (tr.success && tr.text) {
        editedTextResult = tr.text;
        roundObs.push(`[EDIT_TEXT RESULT]:\n${tr.text}`);
        if (!finalReply || !fileActs.length) finalReply = tr.text;
      } else if (tr.error) execErrors.push(tr.error);
    })() : Promise.resolve();

    await Promise.all([obsPromise, editPromise]);

    const hasWork = imgActs.length > 0 || fileActs.length > 0;
    const shouldContinue = round < MAX_ROUNDS && (plan.done === false || (roundObs.length > 0 && !hasWork));
    if (roundObs.length) observations.push(`--- Round ${round} Observations ---\n${roundObs.join("\n\n")}`);
    if (!shouldContinue) break;
  }

  const webContextSummary = ctx.webSources.length ? ctx.webSources.slice(0, 6).map((s: any) => `${s.title} (${s.url}): ${s.snippet || ""}`).join("\n") : "";
  await Promise.all([
    ...inFlightImages,
    ...pendingFiles.slice(0, 4).map(async (a: any, idx: number) => {
      const fmt = VALID_FMTS.has(String(a.format || "").toLowerCase()) ? String(a.format).toLowerCase() : inferFmt(ctx.msg);
      const fr = await runFileGen(a.instruction || ctx.msg, fmt, [{ title: (ctx.quranCtx?.verified && ctx.quranCtx.title) || a.title || "", verifiedDocSpec: ctx.quranCtx?.verified ? ctx.quranCtx.verifiedDocSpec : null, extraComment: ctx.quranCtx?.verified && ctx.quranCtx.wantsComment ? (finalReply || "") : "", editedText: editedTextResult.slice(0, 8000), vision: visionText.slice(0, 6000), docs: (ctx.docText || "").slice(0, 10000), webSources: webContextSummary.slice(0, 6000) }], env);
      ctx.tasks.push(taskRec(`file-${idx + 1}`, "DOCUMENT_OCR", fr.success, fr.success ? fr.text : fr.error, [], fr.file ? [fr.file.attachmentId] : []));
      if (fr.success && fr.file) { ctx.genFiles.push(fr.file); if (fr.text?.includes("⚠️")) fileWarnings.push(fr.text); }
      else execErrors.push(fr.error || "تعذر إنشاء الملف.");
    })
  ]);

  if (totalWorkCount > 0 && !ctx.genImgs.length && !ctx.genFiles.length && !finalReply) return { fatalError: execErrors[0] || "تعذر تنفيذ المطلوب.", reply: "" };
  finalReply = aggregateUnifiedReply(finalReply, { route: ctx.route, visionText, webSources: ctx.webSources, editedTextResult, genImgs: ctx.genImgs, genFiles: ctx.genFiles, planPartial: lastPlanPartial });
  if (execErrors.length && (ctx.genImgs.length || ctx.genFiles.length || finalReply)) finalReply = [finalReply, `⚠️ ملاحظة: ${execErrors.join(" | ")}`].filter(Boolean).join("\n\n");
  if (fileWarnings.length && !finalReply.includes("⚠️")) finalReply = [finalReply, ...fileWarnings].filter(Boolean).join("\n\n");
  return { fatalError: null, reply: finalReply };
}

async function applyMemoryAndPersActions(acts: any[], db: any, uid: string, pers: any) {
  if (!db?.enabled || !acts.length) return;
  const jobs: Promise<any>[] = [];
  for (const a of acts.filter((x) => (x.type === "save_memory" || x.type === "memory") && x.content)) {
    jobs.push(db.upsertMem(uid, `auto_${crypto.randomUUID()}`, String(a.content).slice(0, 2000), String(a.category || "general").slice(0, 40), Number(a.importance ?? 3) || 3, "model"));
  }
  if (Array.isArray(pers.memories)) {
    for (const a of acts.filter((x) => x.type === "delete_memory" && (x.query || x.memoryId))) {
      const q = String(a.query || "").toLowerCase().trim();
      const match = pers.memories.find((m: any) => (a.memoryId && m.id === a.memoryId) || (q && String(m.content || "").toLowerCase().includes(q)));
      if (match?.id) jobs.push(db.delMem(uid, match.id));
    }
  }
  const instrActs = acts.filter((a) => (a.type === "update_custom_instructions" || a.type === "custom_instructions") && typeof a.instructions === "string");
  if (instrActs.length) jobs.push(db.upsertInstr(uid, String(instrActs[instrActs.length - 1].instructions || "").slice(0, 8000)));
  const aboutActs = acts.filter((a) => (a.type === "update_about_me" || a.type === "about_me") && typeof a.profileText === "string");
  if (aboutActs.length && pers.aboutMeEnabled) {
    const prof = String(aboutActs[aboutActs.length - 1].profileText || "").slice(0, 5000);
    if (prof.trim()) jobs.push(db.upsertAbout(uid, true, prof));
  }
  if (jobs.length) await Promise.all(jobs);
}

function decodePartialJsonStr(s: string): string {
  let out = "";
  for (let i = 0; i < s.length; i++) {
    const ch = s[i];
    if (ch === "\\") {
      if (i + 1 >= s.length) break;
      const nx = s[++i];
      if (nx === "n") out += "\n"; else if (nx === "r") out += "\r"; else if (nx === "t") out += "\t";
      else if (nx === '"' || nx === "\\" || nx === "/") out += nx;
      else if (nx === "u" && i + 4 < s.length && /^[0-9a-fA-F]{4}$/.test(s.slice(i + 1, i + 5))) { out += String.fromCharCode(parseInt(s.slice(i + 1, i + 5), 16)); i += 4; }
      else out += nx;
    } else if (ch === '"') break; else out += ch;
  }
  return out;
}

function recoverPartialPlan(raw: string): any | null {
  const c = String(raw || "").replace(/^```json\s*/i, "").replace(/```$/i, "").trim();
  if (!c.includes('"reply"') && !c.includes('"actions"')) return null;
  const actions: any[] = [], actIdx = c.indexOf('"actions"');
  if (actIdx >= 0) {
    const arrStart = c.indexOf("[", actIdx);
    if (arrStart >= 0) {
      let depth = 0, inStr = false, esc = false, objStart = -1;
      for (let i = arrStart + 1; i < c.length; i++) {
        const ch = c[i];
        if (inStr) { if (esc) esc = false; else if (ch === "\\") esc = true; else if (ch === '"') inStr = false; continue; }
        if (ch === '"') inStr = true;
        else if (ch === "{") { if (depth === 0) objStart = i; depth++; }
        else if (ch === "}") { depth--; if (depth === 0 && objStart >= 0) { try { const p = JSON.parse(c.slice(objStart, i + 1)); if (p && typeof p === "object") actions.push(p); } catch {} objStart = -1; } }
        else if (ch === "]" && depth === 0) break;
      }
    }
  }
  const repMatch = c.match(/"reply"\s*:\s*"/);
  const reply = repMatch?.index !== undefined ? decodePartialJsonStr(c.slice(repMatch.index + repMatch[0].length)).trim() : "";
  return reply || actions.length ? { reply, actions, done: true, partial: true } : null;
}

function parsePlanJson(raw: string): any | null {
  try {
    const c = String(raw || "").replace(/^```json\s*/i, "").replace(/```$/i, "").trim(), a = c.indexOf("{"), b = c.lastIndexOf("}");
    if (a >= 0 && b > a) { const o = JSON.parse(c.slice(a, b + 1)); if (o && typeof o === "object") return o; }
  } catch {}
  return recoverPartialPlan(raw);
}

function buildFallbackActions(ctx: any): any[] {
  const acts: any[] = [];
  if (ctx.forceWeb || isWebSearchIntent(ctx.msg)) {
    const urls = extractUrls(ctx.msg);
    acts.push(urls.length ? { type: "fetch_webpage", url: urls[0] } : { type: "web_search", query: cleanSearchQuery(ctx.msg) || ctx.msg });
  }
  if (ctx.forceImg || isImgIntent(ctx.msg)) {
    const useRef = ctx.imgs.length && (ctx.hasExplicitRef || hasRefCue(ctx.msg));
    acts.push(useRef
      ? { type: "edit_image", referenceImageIds: [ctx.imgs[ctx.imgs.length - 1].attachmentId], prompt: [ctx.visionText ? `Similar scene to: ${ctx.visionText.slice(0, 600)}` : "", ctx.msg].filter(Boolean).join(" — "), highQuality: isHighImg(ctx.msg) }
      : { type: "generate_image", prompt: ctx.msg || "High quality detailed image", highQuality: isHighImg(ctx.msg) });
  }
  if (isTextEditIntent(ctx.msg)) acts.push({ type: "edit_text", instruction: ctx.msg });
  if (isFileIntent(ctx.msg)) acts.push({ type: "create_file", format: inferFmt(ctx.msg), instruction: ctx.msg });
  return acts;
}

async function runChat(prompt: string, history: any[], pers: any, env: Env, recentTasks: any[] = []): Promise<any> {
  const trivial = isTrivialChat(prompt), detailed = !trivial && isDetailedIntent(prompt), complex = !trivial && (detailed || isComplexIntent(prompt));
  const models = trivial ? CHAT_MODELS_FAST : (complex ? CHAT_MODELS_DEEP : CHAT_MODELS_BALANCED);
  const maxTokens = trivial ? 450 : (detailed ? 3600 : (complex ? 2400 : 1800));
  const compHist = trivial ? compressHistory(history, 2, 1, 300, 100) : (complex ? compressHistory(history, 10, 3, 1400, 220) : compressHistory(history, 8, 3, 1200, 180));
  const styleHint = trivial ? "1-2 short natural sentences." : detailed ? "Detailed, structured answer with clear steps and examples." : complex ? "Concise, structured answer (short bullets; no fluff). Expand only if asked." : "Ultra-concise direct answer (1-4 short lines or tight bullets; no intro/outro). Expand only if asked.";
  const taskHint = !trivial && Array.isArray(recentTasks) && recentTasks.length && hasRefCue(prompt) ? `Recent tools:\n${recentTasks.map((t) => `- ${t.role}: ${String(t.summary || "").slice(0, 150)}`).join("\n")}` : "";
  const sys = [IDENTITY_PROMPT, styleHint, taskHint, ...persLines(pers, prompt, true), ...(!trivial && isPersCue(prompt) ? [persControlPrompt(pers)] : [])].filter(Boolean);
  return runModelChain(models, [{ role: "system", content: sys.join("\n") }, ...compHist, { role: "user", content: prompt }], env, false, maxTokens, { repetition_penalty: 1.06, reasoningEffort: "low" });
}

async function runCode(prompt: string, history: any[], pers: any, env: Env): Promise<any> {
  const sys = [IDENTITY_PROMPT, "Senior Software Engineer. Return clean code in fenced blocks with minimal explanation unless details requested.", ...persLines(pers, prompt, true), ...(isPersCue(prompt) ? [persControlPrompt(pers)] : [])];
  return runModelChain(CODE_MODELS, [{ role: "system", content: sys.join("\n") }, ...compressHistory(history, 6, 2, 1200, 180), { role: "user", content: prompt }], env, false, isDetailedIntent(prompt) ? 3800 : 2800);
}

async function runTextEdit(prompt: string, history: any[], pers: any, env: Env): Promise<any> {
  const sys = [IDENTITY_PROMPT, "Arabic & English Text Editor. Edit/rewrite/shorten/proofread concisely while preserving meaning.", ...persLines(pers, prompt, true), ...(isPersCue(prompt) ? [persControlPrompt(pers)] : [])];
  return runModelChain(TEXT_EDIT_MODELS, [{ role: "system", content: sys.join("\n") }, ...compressHistory(history, 5, 2, 1000, 180), { role: "user", content: prompt }], env, false, 2400);
}

async function runVision(prompt: string, imgs: any[], env: Env): Promise<any> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  const uris = imgs.slice(0, 4).map((i) => i.base64Data ? `data:${normMime(i.mimeType)};base64,${String(i.base64Data).replace(/^data:[^;]+;base64,/i, "").replace(/\s+/g, "")}` : "").filter(Boolean);
  if (!uris.length) return { success: false, error: "لا توجد بيانات صورة صالحة." };
  let last = "";
  for (const m of VISION_MODELS) {
    try {
      const r = await env.AI.run(m, {
        messages: [{ role: "system", content: `${IDENTITY_PROMPT} Vision & OCR specialist: examine each image separately, keep descriptions concise, transcribe visible text verbatim when asked.` }, { role: "user", content: [{ type: "text", text: prompt }, ...uris.map((u) => ({ type: "image_url", image_url: { url: u } }))] }],
        max_tokens: 2400
      });
      const text = extractText(r).trim();
      if (text) return { success: true, text, model: m };
      last = `${m}: empty vision output`;
    } catch (e: any) { last = `${m}: ${e?.message || "Vision failed"}`; }
  }
  return { success: false, error: last || "Vision failed." };
}

async function runImage(req: any, env: Env): Promise<any> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  const tier = req.hi ? "pro" : "standard", models = req.hi ? IMAGE_MODELS_PRO : IMAGE_MODELS_STANDARD;
  const attempts = req.attachments?.length ? [req.attachments.slice(0, 4), []] : [[]];
  let last = "";
  for (const refs of attempts) {
    for (const m of models) {
      if (refs.length > 0 && (m.includes("flux-1-schnell") || m.includes("lucid-origin"))) continue;
      try {
        let rawResp: any;
        if (m.includes("flux-1-schnell")) rawResp = await env.AI.run(m, { prompt: String(req.prompt || "High quality artwork").slice(0, 2000), num_steps: 4 });
        else if (m.includes("lucid-origin")) rawResp = await env.AI.run(m, { prompt: String(req.prompt || "Professional artwork").slice(0, 2000), width: 1024, height: 1024, guidance: 4.5, steps: 25 });
        else {
          const form = new FormData();
          form.append("prompt", String(req.prompt || "High quality artwork").slice(0, 4000));
          form.append("width", "1024");
          form.append("height", req.hi ? "1024" : "768");
          if (m.includes("flux-2-dev")) form.append("steps", "25");
          refs.forEach((ref: any, idx: number) => {
            if (!ref?.base64Data) return;
            const b = decodeB64(ref.base64Data);
            if (b.length && b.byteLength <= 5 * 1024 * 1024) form.append(`input_image_${idx}`, new Blob([b], { type: normMime(ref.mimeType) }), `ref-${idx}.jpg`);
          });
          const fr = new Response(form);
          rawResp = await env.AI.run(m, { multipart: { body: fr.body, contentType: fr.headers.get("content-type") || "multipart/form-data" } });
        }
        const art = await normImg(rawResp);
        if (art) return { success: true, tier, model: m, img: { attachmentId: `gen_${crypto.randomUUID()}`, fileName: "sai-image.png", base64Data: art.b64, mimeType: art.mime, revisedPrompt: req.prompt, parentAttachmentId: req.parentRefId || refs[0]?.attachmentId || null } };
      } catch (e: any) { last = `${m}: ${e?.message || "failed"}`; }
    }
  }
  return { success: false, error: last || "Image generation failed." };
}

async function runWhisper(att: any, env: Env): Promise<any> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  const b64 = String(att.base64Data || att.audioBase64 || "").replace(/^data:[^;]+;base64,/i, "").replace(/\s+/g, "");
  if (!b64) return { success: false, error: "Missing audio data." };
  const rawHint = String(att.languageHint || "").trim().toLowerCase(), isAr = rawHint === "ar" || rawHint.startsWith("ar-") || rawHint.startsWith("ar_");
  let r: any = await env.AI.run("@cf/openai/whisper-large-v3-turbo", { audio: b64, task: "transcribe", ...(rawHint ? { language: isAr ? "ar" : rawHint } : {}), ...(isAr ? { initial_prompt: "تفريغ صوتي دقيق باللغة العربية الفصحى واللهجات العربية مع علامات الترقيم." } : {}) });
  let text = String(r?.text || r?.result?.text || "").trim();
  if (!text && !rawHint) {
    r = await env.AI.run("@cf/openai/whisper-large-v3-turbo", { audio: b64, task: "transcribe", language: "ar", initial_prompt: "السلام عليكم مرحبا كلام عربي واضح." });
    text = String(r?.text || r?.result?.text || "").trim();
  }
  return { success: true, text, lang: r?.transcription_info?.language || (isAr ? "ar" : (rawHint || null)) };
}

async function handleTranscribe(request: Request, env: Env, uid: string | null = null, sbUrl = "", authUser: { id: string; email: string } | null = null, appConfig: any = null, ctx?: ExecutionContext): Promise<Response> {
  if (normalizeAppConfig(appConfig).allow_voice === false) return bad(403, "ميزة الإدخال الصوتي معطّلة مؤقتاً من الإدارة.");
  const b: any = await request.json(), startedAt = Date.now();
  if (!b.audioBase64) return bad(400, "Missing audioBase64");
  const r = await runWhisper({ base64Data: b.audioBase64, languageHint: b.languageHint }, env);
  logRequestRun(env, sbUrl, { owner_id: uid, user_email: authUser?.email, status: r.success ? "COMPLETED" : "FAILED", error_message: r.error || null, endpoint: "/v1/transcribe", task_summary: r.success ? "تفريغ صوتي" : (r.error || "فشل التفريغ"), models_used: ["@cf/openai/whisper-large-v3-turbo"], auto_routes: ["voice"], elapsed_ms: Date.now() - startedAt }, ctx);
  return r.success ? ok({ success: true, text: r.text, detectedLanguage: r.lang }) : bad(502, r.error);
}

async function handleInspect(request: Request, env: Env): Promise<Response> {
  const b: any = await request.json();
  if (!b.base64Data) return bad(400, "Missing base64Data");
  const id = b.attachmentId || `file_${crypto.randomUUID()}`;
  const er = await extractDocs([{ attachmentId: id, fileName: b.fileName || "file", mimeType: b.mimeType || "application/octet-stream", base64Data: b.base64Data }], env);
  const first = er.files[0]?.text || "";
  return ok({ success: er.files.length > 0 || er.entries.length > 0, attachmentId: id, extractedTextPreview: first ? first.slice(0, 8000) : (er.errors[0] || null), archiveEntries: er.entries.slice(0, 200), error: er.files.length ? null : (er.errors[0] || "Unable to inspect file") });
}

async function extractDocs(atts: any[], env: Env): Promise<{ files: any[]; errors: string[]; entries: string[]; combined: string }> {
  const files: any[] = [], errors: string[] = [], entries: string[] = [];
  for (const a of atts) {
    if (!a?.base64Data) continue;
    const ext = extOf(a.fileName, a.mimeType);
    let bytes: Uint8Array;
    try { bytes = decodeB64(a.base64Data); } catch { errors.push(`${a.fileName || "file"}: invalid base64`); continue; }
    if (ext === "zip") { const z = listZip(bytes); entries.push(...z); files.push({ attachmentId: a.attachmentId, fileName: a.fileName, text: `Archive (${z.length}):\n${z.join("\n")}` }); continue; }
    if (TEXT_EXTS.has(ext) || String(a.mimeType || "").toLowerCase().startsWith("text/")) { files.push({ attachmentId: a.attachmentId, fileName: a.fileName, text: new TextDecoder("utf-8", { fatal: false }).decode(bytes).slice(0, 90000) }); continue; }
    let txt = "";
    if (env.AI && typeof env.AI.toMarkdown === "function") {
      try {
        const res = await env.AI.toMarkdown([{ name: a.fileName || `file.${ext || "bin"}`, blob: new Blob([bytes], { type: a.mimeType || "application/octet-stream" }) }]);
        const item = Array.isArray(res) ? res[0] : res;
        if (item && item.format !== "error" && item.data) txt = String(item.data).slice(0, 90000);
        else if (item?.error) errors.push(`${a.fileName || "file"}: ${item.error}`);
      } catch (e: any) { errors.push(`${a.fileName || "file"}: ${e?.message || "failed"}`); }
    }
    if (!txt && ["docx", "xlsx", "pptx"].includes(ext)) {
      const xmlTxt = await extractOfficeXmlText(bytes, ext);
      if (xmlTxt) txt = xmlTxt.slice(0, 90000);
      else { const z = listZip(bytes); entries.push(...z); if (z.length) txt = z.join("\n"); }
    }
    if (txt) files.push({ attachmentId: a.attachmentId, fileName: a.fileName, text: txt });
  }
  return { files, errors, entries, combined: files.map((f) => `FILE: ${f.fileName}\n${f.text}`).join("\n\n---\n\n") };
}

function scanZipCd(bytes: Uint8Array): Array<{ name: string; method: number; compSize: number; locOff: number }> {
  const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  let eo = -1;
  for (let i = bytes.length - 22; i >= Math.max(0, bytes.length - 65558); i--) if (v.getUint32(i, true) === 0x06054b50) { eo = i; break; }
  if (eo < 0) return [];
  const tot = v.getUint16(eo + 10, true), dec = new TextDecoder("utf-8", { fatal: false }), rows: Array<{ name: string; method: number; compSize: number; locOff: number }> = [];
  for (let i = 0, cdOff = v.getUint32(eo + 16, true); i < tot && cdOff + 46 <= bytes.length; i++) {
    if (v.getUint32(cdOff, true) !== 0x02014b50) break;
    const method = v.getUint16(cdOff + 10, true), compSize = v.getUint32(cdOff + 20, true);
    const nL = v.getUint16(cdOff + 28, true), eL = v.getUint16(cdOff + 30, true), cL = v.getUint16(cdOff + 32, true), locOff = v.getUint32(cdOff + 42, true);
    rows.push({ name: dec.decode(bytes.subarray(cdOff + 46, cdOff + 46 + nL)), method, compSize, locOff });
    cdOff += 46 + nL + eL + cL;
  }
  return rows;
}

function listZip(bytes: Uint8Array): string[] { try { return scanZipCd(bytes).map((r) => r.name); } catch { return []; } }

async function extractOfficeXmlText(bytes: Uint8Array, ext: string): Promise<string> {
  try {
    const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength), dec = new TextDecoder("utf-8", { fatal: false }), parts: string[] = [];
    const re = ext === "docx" ? /^word\/(document|header\d+|footer\d+)\.xml$/i : ext === "xlsx" ? /^xl\/(sharedStrings|worksheets\/sheet\d+)\.xml$/i : ext === "pptx" ? /^ppt\/slides\/slide\d+\.xml$/i : null;
    if (!re) return "";
    for (const e of scanZipCd(bytes)) {
      if (!re.test(e.name) || e.locOff + 30 > bytes.length || v.getUint32(e.locOff, true) !== 0x04034b50) continue;
      const start = e.locOff + 30 + v.getUint16(e.locOff + 26, true) + v.getUint16(e.locOff + 28, true);
      const raw = bytes.subarray(start, Math.min(bytes.length, start + e.compSize));
      let data: Uint8Array | null = null;
      if (e.method === 0) data = raw;
      else if (e.method === 8 && typeof DecompressionStream !== "undefined") {
        try { data = new Uint8Array(await new Response(new Blob([raw]).stream().pipeThrough(new DecompressionStream("deflate-raw"))).arrayBuffer()); } catch {}
      }
      if (!data) continue;
      const stripped = decodeXmlEntities(dec.decode(data).replace(/<\/(w:p|w:tr|a:p|row|si)>/gi, "\n").replace(/<[^>]+>/g, " ").replace(/[ \t]+/g, " ").replace(/\n\s+/g, "\n").trim());
      if (stripped) parts.push(stripped);
    }
    return parts.join("\n\n").trim();
  } catch { return ""; }
}

async function runFileGen(instruction: string, fmt: string, deps: any[], env: Env): Promise<any> {
  if (CODE_EXTS.has(fmt)) {
    let codeText = String(instruction || "// S Ai Code\n");
    if (env.AI) {
      const codeRes = await runModelChain(CODE_MODELS, [{ role: "system", content: `You are S Ai's Senior Code Exporter. Output ONLY raw valid ${fmt.toUpperCase()} source code with no markdown fences and no prose.` }, { role: "user", content: `Task: ${instruction}\nContext: ${JSON.stringify(deps).slice(0, 12000)}` }], env, false, 2400);
      if (codeRes.success && codeRes.text) codeText = codeRes.text.replace(/^```[a-z0-9_-]*\s*/i, "").replace(/```$/i, "").trim() + "\n";
    }
    const rawTitle = (deps[0]?.title ? String(deps[0].title) : "s-ai-code").replace(/\.[a-z0-9]{1,6}$/i, "").replace(/[\\/:*?"<>|\r\n\t]/g, "_").trim().slice(0, 80) || "s-ai-code";
    const fileName = `${rawTitle}.${fmt}`, bytes = utf8(codeText);
    return { success: true, text: `💻✅ تم تصدير ملف الكود ${fileName} بنجاح.`, file: { attachmentId: `gen_file_${crypto.randomUUID()}`, fileName, mimeType: "text/plain; charset=utf-8", extension: fmt, sizeBytes: bytes.length, base64Data: toB64(bytes) } };
  }

  const verifiedSpec = deps[0]?.verifiedDocSpec || null;
  let spec: any;
  if (verifiedSpec) {
    const extraComment = String(deps[0]?.extraComment || "").trim();
    spec = normSpec({ ...verifiedSpec, sections: extraComment ? [...(verifiedSpec.sections || []), { heading: "توضيح وتفسير موجز", paragraphs: [extraComment], bullets: [] }] : (verifiedSpec.sections || []) });
  } else {
    const fallbackBody = String(deps[0]?.editedText || deps[0]?.docs || deps[0]?.vision || instruction || "S Ai Document");
    spec = normSpec({ title: deps[0]?.title || `S Ai ${fmt.toUpperCase()}`, paragraphs: fallbackBody.split(/\r?\n/).filter(Boolean) });
    if (env.AI) {
      const sysPrompt = `${IDENTITY_PROMPT}\nYou are S Ai's Structured Document Builder. Output ONLY one valid JSON object matching the schema. Write clean, non-repetitive content. NEVER repeat sentences, paragraphs, or bullet points. Refuse any religious content because it is sensitive.`;
      const prompt = `Output ONLY a valid JSON object (no markdown) for a ${fmt} file.\nInstruction: ${instruction}\nContext: ${JSON.stringify(deps).slice(0, 14000)}\nSchema: {"title":"string","subtitle":"string","paragraphs":["string"],"sections":[{"heading":"string","paragraphs":["string"],"bullets":["string"]}],"tables":[{"headers":["string"],"rows":[["string"]]}],"slides":[{"title":"string","body":"string","bullets":["string"]}]}`;
      const docRes = await runModelChain(DOC_MODELS, [{ role: "system", content: sysPrompt }, { role: "user", content: prompt }], env, true, 2048, { repetition_penalty: 1.15 });
      if (docRes.success && docRes.text) { const parsed = parsePlanJson(docRes.text); if (parsed) spec = normSpec(parsed); }
    }
  }
  const base = (spec.title || `s-ai-${fmt}`).replace(/\.[a-z0-9]{2,5}$/i, "").replace(/[\\/:*?"<>|\r\n\t]/g, "_").trim().slice(0, 120) || "s-ai-output";
  const fileName = base.toLowerCase().endsWith(`.${fmt}`) ? base : `${base}.${fmt}`;
  let bytes: Uint8Array, mimeType: string, pdfArabicWarn = false;
  if (fmt === "pdf") {
    if (env.BROWSER && typeof env.BROWSER.quickAction === "function") {
      const h = [spec.title ? `<h1>${escHtml(spec.title)}</h1>` : "", spec.subtitle ? `<p style="color:#555">${escHtml(spec.subtitle)}</p>` : "", ...(spec.paragraphs || []).map((p: string) => `<p>${escHtml(p)}</p>`), ...(spec.sections || []).flatMap((sec: any) => [sec.heading ? `<h2>${escHtml(sec.heading)}</h2>` : "", ...(sec.paragraphs || []).map((p: string) => `<p>${escHtml(p)}</p>`), ...(sec.bullets || []).length ? `<ul>${sec.bullets.map((b: string) => `<li>${escHtml(b)}</li>`).join("")}</ul>` : ""])].join("");
      const resp = await env.BROWSER.quickAction("pdf", { html: `<!doctype html><html lang="ar" dir="rtl"><meta charset="utf-8"><body style="font-family:Arial,sans-serif;direction:rtl;padding:24px;line-height:1.8">${h}</body></html>`, pdfOptions: { format: "A4", printBackground: true } });
      if (!resp.ok) return { success: false, error: `PDF error (${resp.status})` };
      bytes = new Uint8Array(await resp.arrayBuffer());
    } else { bytes = buildPdf(spec); pdfArabicWarn = /[\u0600-\u06FF]/.test(plainTxt(spec)); }
    mimeType = "application/pdf";
  } else {
    const out = buildOffice(fmt, spec); bytes = out.bytes; mimeType = out.mime;
  }
  if (!bytes?.length || bytes.length > 12 * 1024 * 1024) return { success: false, error: "Invalid file size." };
  const statusText = pdfArabicWarn ? `📄✅ تم إنشاء الملف ${fileName}.\n⚠️ ملاحظة: لملفات عربية منسقة بدون قيود الخطوط في PDF، يُفضّل طلب صيغة Word (docx).` : `📄✅ تم إنشاء الملف ${fileName} بنجاح.`;
  return { success: true, text: statusText, file: { attachmentId: `gen_file_${crypto.randomUUID()}`, fileName, mimeType, extension: fmt, sizeBytes: bytes.length, base64Data: toB64(bytes) } };
}

async function handlePersonalization(req: Request, env: Env, uid: string, jwt: string, sbUrl: string, sbKey: string): Promise<Response> {
  const db = createDb(env, uid, jwt, sbUrl, sbKey);
  if (!db.enabled) return req.method === "GET" ? ok({ success: true, memories: [], customInstructions: "", aboutMeEnabled: true, aboutMe: "" }) : bad(503, "Personalization unavailable.");
  if (req.method === "GET") return ok({ success: true, ...(await db.loadPers(uid)) });
  if (req.method !== "POST") return bad(405, "Method not allowed");
  const b: any = await req.json(), act = String(b.action || "");
  if (act === "save_memory") {
    const content = String(b.content || "").trim().slice(0, 2000);
    if (!content) return bad(400, "Memory content required");
    await db.upsertMem(uid, String(b.memoryKey || `manual_${crypto.randomUUID()}`).slice(0, 120), content, String(b.category || "general").slice(0, 40), Number(b.importance ?? 3), "user");
  } else if (act === "delete_memory") await db.delMem(uid, b.memoryId || "");
  else if (act === "save_instructions") await db.upsertInstr(uid, String(b.instructions || "").slice(0, 8000));
  else if (act === "set_about_me") await db.upsertAbout(uid, Boolean(b.enabled));
  else return bad(400, "Unknown action");
  return ok({ success: true, ...(await db.loadPers(uid)) });
}

function createDb(env: Env, uid: string, jwt: string, base: string, pubKey: string) {
  const srv = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim(), apiKey = srv || pubKey, auth = srv || jwt;
  const enabled = Boolean(base && apiKey && auth && /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(uid));
  const req = (method: string, path: string, body?: any, prefer?: string) => fetch(`${base}${path}`, { method, headers: { apikey: apiKey, Authorization: `Bearer ${auth}`, ...(body !== undefined ? { "content-type": "application/json" } : {}), ...(prefer ? { Prefer: prefer } : {}) }, body: body === undefined ? undefined : JSON.stringify(body) });
  const get = async (p: string) => { try { const r = await req("GET", p); return r.ok ? await r.json() : null; } catch { return null; } };
  const post = async (p: string, b: any, pref = "return=minimal") => { try { await req("POST", p, b, pref); } catch {} };
  const upsert = (table: string, row: any) => post(`/rest/v1/${table}?on_conflict=owner_id`, row, "resolution=merge-duplicates,return=minimal");
  return {
    enabled, req, post,
    upsertMem: (owner_id: string, memory_key: string, content: string, category: string, importance: number, source: string) => post("/rest/v1/sai_memories?on_conflict=owner_id,memory_key", { owner_id, memory_key, content, category, importance, source, enabled: true }, "resolution=merge-duplicates,return=minimal"),
    delMem: (ownerId: string, id: any) => req("DELETE", `/rest/v1/sai_memories?id=eq.${encodeURIComponent(String(id))}&owner_id=eq.${encodeURIComponent(ownerId)}`),
    upsertInstr: (owner_id: string, instructions: string, enabledFlag = Boolean(instructions.trim())) => upsert("sai_custom_instructions", { owner_id, instructions, enabled: enabledFlag }),
    upsertAbout: (owner_id: string, about_me_enabled: boolean, profile_text?: string) => upsert("sai_user_profiles", { owner_id, about_me_enabled, ...(profile_text !== undefined ? { profile_text } : {}) }),
    async loadHistory(cid: string, ownerId: string, limit: number, exReq: string) {
      const rows = await get(`/rest/v1/messages?owner_id=eq.${encodeURIComponent(ownerId)}&conversation_id=eq.${encodeURIComponent(cid)}&select=role,content,request_id&order=created_at.desc&limit=${limit + 4}`);
      return Array.isArray(rows) ? rows.filter((x: any) => !exReq || x.request_id !== exReq).slice(0, limit).reverse().map((x: any) => ({ role: x.role === "assistant" ? "assistant" : "user", content: String(x.content || "") })) : [];
    },
    async loadPers(ownerId: string) {
      const [mems, ins, prof]: any[] = await Promise.all([
        get(`/rest/v1/sai_memories?owner_id=eq.${encodeURIComponent(ownerId)}&enabled=eq.true&select=id,memory_key,content,category,importance,source,created_at,updated_at&limit=30`),
        get(`/rest/v1/sai_custom_instructions?owner_id=eq.${encodeURIComponent(ownerId)}&select=instructions,enabled&limit=1`),
        get(`/rest/v1/sai_user_profiles?owner_id=eq.${encodeURIComponent(ownerId)}&select=about_me_enabled,profile_text&limit=1`)
      ]);
      const ir = Array.isArray(ins) ? ins[0] : null, pr = Array.isArray(prof) ? prof[0] : null;
      return {
        memories: (Array.isArray(mems) ? mems : []).map((x: any) => ({ id: x.id, memoryKey: x.memory_key, content: x.content, category: x.category, importance: x.importance, source: x.source, createdAt: x.created_at || null, updatedAt: x.updated_at || null })),
        customInstructions: ir && ir.enabled === false ? "" : String(ir?.instructions || ""),
        aboutMeEnabled: !(pr && pr.about_me_enabled === false),
        aboutMe: pr && pr.about_me_enabled === false ? "" : String(pr?.profile_text || "")
      };
    }
  };
}

function buildOffice(fmt: string, s: any): { bytes: Uint8Array; mime: string } {
  const xmlHdr = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>';
  const relsXml = (t: string) => `${xmlHdr}<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">${t}</Relationships>`;
  if (fmt === "csv") {
    const t = s.tables[0], rows = t ? [t.headers || [], ...(t.rows || [])] : [[s.title], ...s.paragraphs.map((p: string) => [p])];
    return { bytes: utf8("\uFEFF" + rows.map((r: any[]) => r.map((v) => /[",\r\n]/.test(String(v ?? "")) ? `"${String(v ?? "").replace(/"/g, '""')}"` : String(v ?? "")).join(",")).join("\r\n") + "\r\n"), mime: "text/csv; charset=utf-8" };
  }
  if (fmt === "txt") return { bytes: utf8(plainTxt(s)), mime: "text/plain; charset=utf-8" };
  if (fmt === "docx") {
    const docRtl = hasRtl(`${s.title || ""} ${s.subtitle || ""} ${(s.paragraphs || []).join(" ")} ${(s.sections || []).map((c: any) => `${c.heading || ""} ${(c.paragraphs || []).join(" ")}`).join(" ")}`);
    const runPr = (text: any, opts: any = {}) => {
      const rtl = docRtl || hasRtl(text);
      return `<w:rPr>${rtl ? '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>' : '<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/>'}${opts.bold ? "<w:b/><w:bCs/>" : ""}${opts.color ? `<w:color w:val="${opts.color}"/>` : ""}<w:sz w:val="${opts.sz || 24}"/><w:szCs w:val="${opts.sz || 24}"/>${rtl ? "<w:rtl/>" : ""}</w:rPr>`;
    };
    const para = (text: any, opts: any = {}) => {
      const t = String(text || "").trim();
      if (!t) return "";
      const rtl = docRtl || hasRtl(t);
      return `<w:p><w:pPr>${rtl ? "<w:bidi/>" : ""}<w:spacing w:before="${opts.before ?? 60}" w:after="${opts.after ?? 140}" w:line="320" w:lineRule="auto"/><w:jc w:val="${opts.center ? "center" : (rtl ? "right" : "left")}"/></w:pPr><w:r>${runPr(t, opts)}<w:t xml:space="preserve">${escXml(t)}</w:t></w:r></w:p>`;
    };
    const p = [
      s.title ? para(s.title, { bold: true, sz: 34, color: "1B365D", before: 80, after: s.subtitle ? 60 : 180 }) : "",
      s.subtitle ? para(s.subtitle, { sz: 22, color: "555555", before: 0, after: 180 }) : "",
      ...s.paragraphs.map((t: string) => para(t, { sz: 24 })),
      ...s.sections.flatMap((c: any) => [c.heading ? para(c.heading, { bold: true, sz: 28, color: "1B365D", before: 160, after: 100 }) : "", ...(c.paragraphs || []).map((t: string) => para(t, { sz: 24 })), ...(c.bullets || []).map((t: string) => para(`• ${t}`, { sz: 24, after: 80 }))]),
      ...s.tables.map((tb: any) => {
        const a = tb.headers?.length ? [tb.headers, ...(tb.rows || [])] : (tb.rows || []);
        if (!a.length) return "";
        const tblPr = `<w:tblPr>${docRtl ? "<w:bidiVisual/>" : ""}<w:tblBorders><w:top w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:left w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:bottom w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:right w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:insideH w:val="single" w:sz="4" w:space="0" w:color="E0E0E0"/><w:insideV w:val="single" w:sz="4" w:space="0" w:color="E0E0E0"/></w:tblBorders></w:tblPr>`;
        return `<w:tbl>${tblPr}${a.map((r: any[], rIdx: number) => `<w:tr>${(r || []).map((v) => `<w:tc><w:p><w:pPr>${docRtl || hasRtl(v) ? '<w:bidi/><w:jc w:val="right"/>' : ""}</w:pPr><w:r>${runPr(v, { bold: Boolean(tb.headers?.length && rIdx === 0), sz: 22 })}<w:t xml:space="preserve">${escXml(v)}</w:t></w:r></w:p></w:tc>`).join("")}</w:tr>`).join("")}</w:tbl>`;
      })
    ].filter(Boolean).join("");
    const sectPr = `<w:sectPr>${docRtl ? "<w:bidi/>" : ""}<w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/></w:sectPr>`;
    const stylesXml = `${xmlHdr}<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/><w:sz w:val="24"/><w:szCs w:val="24"/></w:rPr></w:rPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style></w:styles>`;
    return {
      mime: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      bytes: zipStore([
        { name: "[Content_Types].xml", data: utf8(`${xmlHdr}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/></Types>`) },
        { name: "_rels/.rels", data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>')) },
        { name: "word/_rels/document.xml.rels", data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>')) },
        { name: "word/styles.xml", data: utf8(stylesXml) },
        { name: "word/document.xml", data: utf8(`${xmlHdr}<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>${p || para("S Ai")}${sectPr}</w:body></w:document>`) }
      ])
    };
  }
  if (fmt === "xlsx") {
    const tbl = s.tables[0], sheets = s.sheets.length ? s.sheets : [{ name: "Sheet1", rows: tbl ? [tbl.headers || [], ...(tbl.rows || [])] : [[s.title], ...s.paragraphs.map((x: string) => [x])] }];
    const se = sheets.slice(0, 12).map((sh: any, i: number) => {
      const sheetViewXml = hasRtl(JSON.stringify(sh.rows || [])) || hasRtl(sh.name || "") ? '<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>' : "";
      return { name: `xl/worksheets/sheet${i + 1}.xml`, data: utf8(`${xmlHdr}<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">${sheetViewXml}<sheetData>${(sh.rows || []).slice(0, 2000).map((row: any, r: number) => `<row r="${r + 1}">${(Array.isArray(row) ? row : []).slice(0, 80).map((cell: any, c: number) => { const ref = `${colName(c + 1)}${r + 1}`, v = String(cell ?? "").trim(); return v !== "" && /^-?\d+(\.\d+)?$/.test(v) ? `<c r="${ref}"><v>${escXml(v)}</v></c>` : `<c r="${ref}" t="inlineStr"><is><t xml:space="preserve">${escXml(cell)}</t></is></c>`; }).join("")}</row>`).join("")}</sheetData></worksheet>`) };
    });
    return {
      mime: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      bytes: zipStore([
        { name: "[Content_Types].xml", data: utf8(`${xmlHdr}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>${se.map((_: any, i: number) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join("")}</Types>`) },
        { name: "_rels/.rels", data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>')) },
        { name: "xl/workbook.xml", data: utf8(`${xmlHdr}<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>${sheets.slice(0, 12).map((sh: any, i: number) => `<sheet name="${escXml((sh.name || `Sheet${i + 1}`).replace(/[\\/*?:[\]]/g, "_").slice(0, 31))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join("")}</sheets></workbook>`) },
        { name: "xl/_rels/workbook.xml.rels", data: utf8(relsXml(se.map((_: any, i: number) => `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join(""))) },
        ...se
      ])
    };
  }
  const slides = s.slides.length ? s.slides.slice(0, 40) : [{ title: s.title, body: s.subtitle || "", bullets: s.paragraphs }];
  const pml = 'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"';
  const ent = [
    { name: "[Content_Types].xml", data: utf8(`${xmlHdr}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/><Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/><Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>${slides.map((_: any, i: number) => `<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>`).join("")}</Types>`) },
    { name: "_rels/.rels", data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>')) },
    { name: "ppt/presentation.xml", data: utf8(`${xmlHdr}<p:presentation ${pml}><p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst><p:sldIdLst>${slides.map((_: any, i: number) => `<p:sldId id="${256 + i}" r:id="rId${i + 2}"/>`).join("")}</p:sldIdLst><p:sldSz cx="12192000" cy="6858000"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>`) },
    { name: "ppt/_rels/presentation.xml.rels", data: utf8(relsXml(`<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>${slides.map((_: any, i: number) => `<Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>`).join("")}`)) },
    { name: "ppt/slideMasters/slideMaster1.xml", data: utf8(`${xmlHdr}<p:sldMaster ${pml}><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld><p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst></p:sldMaster>`) },
    { name: "ppt/slideMasters/_rels/slideMaster1.xml.rels", data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>')) },
    { name: "ppt/slideLayouts/slideLayout1.xml", data: utf8(`${xmlHdr}<p:sldLayout ${pml} type="blank"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld></p:sldLayout>`) },
    { name: "ppt/slideLayouts/_rels/slideLayout1.xml.rels", data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>')) }
  ];
  slides.forEach((sl: any, i: number) => {
    const lines = [sl.body || "", ...(sl.bullets || []).map((b: string) => `• ${b}`)].filter(Boolean), titleStr = sl.title || `Slide ${i + 1}`;
    const bodyXml = (lines.length ? lines : [" "]).map((l) => `<a:p>${hasRtl(l) ? '<a:pPr algn="r" rtl="1"/>' : ""}<a:r><a:rPr sz="1800"/><a:t>${escXml(l)}</a:t></a:r></a:p>`).join("");
    ent.push({ name: `ppt/slides/slide${i + 1}.xml`, data: utf8(`${xmlHdr}<p:sld ${pml}><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/><p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="550000" y="350000"/><a:ext cx="11000000" cy="850000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/><a:p>${hasRtl(titleStr) ? '<a:pPr algn="r" rtl="1"/>' : ""}<a:r><a:rPr sz="2800" b="1"/><a:t>${escXml(titleStr)}</a:t></a:r></a:p></p:txBody></p:sp><p:sp><p:nvSpPr><p:cNvPr id="3" name="Body"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="550000" y="1350000"/><a:ext cx="11000000" cy="5000000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/>${bodyXml}</p:txBody></p:sp></p:spTree></p:cSld></p:sld>`) });
    ent.push({ name: `ppt/slides/_rels/slide${i + 1}.xml.rels`, data: utf8(relsXml('<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>')) });
  });
  return { mime: "application/vnd.openxmlformats-officedocument.presentationml.presentation", bytes: zipStore(ent) };
}

function buildPdf(s: any): Uint8Array {
  const safe = (t: string) => String(t).replace(/[^\x20-\x7E]/g, "?").replace(/\\/g, "\\\\").replace(/\(/g, "\\(").replace(/\)/g, "\\)");
  const st = ["BT", "/F1 12 Tf", "50 770 Td", "16 TL", ...plainTxt(s).split(/\r?\n/).slice(0, 45).map((l) => `(${safe(l)}) Tj T*`), "ET"].join("\n");
  const objs = ["1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj", "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj", "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj", `4 0 obj << /Length ${utf8(st).length} >> stream\n${st}\nendstream endobj`, "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj"];
  let pdf = "%PDF-1.4\n"; const off = [0]; for (const o of objs) { off.push(utf8(pdf).length); pdf += o + "\n"; }
  const xref = utf8(pdf).length;
  return utf8(pdf + `xref\n0 ${objs.length + 1}\n0000000000 65535 f \n` + off.slice(1).map((o) => `${String(o).padStart(10, "0")} 00000 n \n`).join("") + `trailer << /Size ${objs.length + 1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF`);
}

function zipStore(entries: Array<{ name: string; data: Uint8Array }>): Uint8Array {
  const lp: Uint8Array[] = [], cp: Uint8Array[] = []; let off = 0;
  for (const e of entries) {
    const n = utf8(e.name), d = e.data, c = crc32(d), l = new Uint8Array(30 + n.length + d.length), lv = new DataView(l.buffer);
    lv.setUint32(0, 0x04034b50, true); lv.setUint16(4, 20, true); lv.setUint16(6, 0x0800, true); lv.setUint32(14, c, true); lv.setUint32(18, d.length, true); lv.setUint32(22, d.length, true); lv.setUint16(26, n.length, true); l.set(n, 30); l.set(d, 30 + n.length); lp.push(l);
    const ch = new Uint8Array(46 + n.length), cv = new DataView(ch.buffer);
    cv.setUint32(0, 0x02014b50, true); cv.setUint16(4, 20, true); cv.setUint16(6, 20, true); cv.setUint16(8, 0x0800, true); cv.setUint32(16, c, true); cv.setUint32(20, d.length, true); cv.setUint32(24, d.length, true); cv.setUint16(28, n.length, true); cv.setUint32(42, off, true); ch.set(n, 46); cp.push(ch); off += l.length;
  }
  const cs = cp.reduce((n, x) => n + x.length, 0), eo = new Uint8Array(22), ev = new DataView(eo.buffer); ev.setUint32(0, 0x06054b50, true); ev.setUint16(8, entries.length, true); ev.setUint16(10, entries.length, true); ev.setUint32(12, cs, true); ev.setUint32(16, off, true);
  const out = new Uint8Array(off + cs + 22); let p = 0; for (const x of lp) { out.set(x, p); p += x.length; } for (const x of cp) { out.set(x, p); p += x.length; } out.set(eo, p); return out;
}

const cleanUrl = (v: any) => String(v || "").trim().replace(/\/+$/, "");
const extractBearer = (h: string | null) => { const m = typeof h === "string" ? h.trim().match(/^Bearer\s+(.+)$/i) : null; const t = m ? m[1].trim() : ""; return t && t !== "null" && t !== "undefined" && !/\s/.test(t) && t.split(".").length === 3 ? t : null; };
const isImgEditCue = (t: string) => !(isTextEditIntent(t) && !/(?:صور[ةه]|image|photo|picture|شعار|خلفية)/iu.test(String(t || ""))) && /(?:^|[^\p{L}\p{N}_])و?(edit this image|similar image|recolor|change background|modify|صور[ةه] مشابه[ةه]|صور[ةه] شبيه[ةه]|وحد[ةه] مثلها|مثلها|مثل هذه|مثل هذي|نفس الصور[ةه]|تعديل الصور[ةه]|عدل الصور[ةه]|عدّل الصور[ةه]|غيّر الصور[ةه]|غير الصور[ةه]|عدّل|عدل|غيّر|غير|بدّل|بدل|لوّن|لون|ادمج|امزج)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isImgIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])و?(generate image|create image|draw|make a picture|poster|logo|wallpaper|design|أنشئ صور[ةه]|انشئ صور[ةه]|أنشأ صور[ةه]|انشأ صور[ةه]|إنشاء صور[ةه]|انشاء صور[ةه]|اصنع صور[ةه]|اعمل صور[ةه]|سوّ? صور[ةه]|سويلي صور[ةه]|صمملي|ارسملي|نسخ[ةه] مشابه[ةه]|اصنع شعار|صمم صور[ةه]|صمم شعار|صمم إعلان|لوقو|شعار|خلفية|بوستر|تخيل لي|ارسم|توليد صور[ةه])(?=$|[^\p{L}\p{N}_])/iu.test(String(t || "")) || isImgEditCue(t);
const hasRefCue = (t: string) => /(?:^|[^\p{L}\p{N}_])و?(الصور[ةه]|صورتين|الأولى|الاولى|الثانية|الثانيه|مشابه[ةه]|شبيه[ةه]|مثلها|نفسها|نفسه|هذه|هذي|السابق[ةه]|عدّل|عدل|غيّر|غير|بدّل|بدل|لوّن|لون|الخلفية|أضف|اضف|احذف|أزل|ازل|حوّل|حول|ادمج|امزج|اشرحها|صفها|image|photo|picture|first|second|similar|same|like it|edit|change|modify|recolor|background|previous|combine|merge)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isOcrIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])و?(ocr|extract text|read text|transcribe|copy text|what does it say|استخرج النص|استخراج النص|استخرج النصوص|استخر النص|استخراج الكتابة|تحويل الصور[ةه] لنص|انسخ النص|نسخ النص|انسخ الكلام|اقرأ النص|اقرا النص|طلع النص|اقرأ المكتوب|قراءة النص|وش مكتوب|ايش مكتوب|إيه مكتوب|تفريغ النص|حوّل النص|حول النص)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isDescribeCue = (t: string) => /(?:^|[^\p{L}\p{N}_])و?(افهم|أفهم|اشرح|حلل|صف|وصف|ما هي|ايش فيها|وش فيها|ماذا في|تفاصيل الصور[ةه]|understand|describe|analyze|explain|what is in)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isHighImg = (t: string) => /(?:^|[^\p{L}\p{N}_])(4k|8k|2k|uhd|hd|pro|professional|studio|ultra|photorealistic|cinematic|high quality|high resolution|advertisement|poster|banner|typography|احترافي[ةه]?|فائق[ةه]?|دق[ةه] عالي[ةه]|جود[ةه] عالي[ةه]|واقعي[ةه]? جداً|استوديو|اعلان|إعلان|بوستر|بنر|نموذج قوي|قوي[ةه]?)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isCodeIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(code|program|script|function|class|algorithm|debug|fix bug|refactor|python|javascript|typescript|kotlin|java|html|css|sql|c\+\+|dart|flutter|react|api|كود|برمج[ةه]|مبرمج|سكريبت|دال[ةه]|كلاس|خوارزمي[ةه]|بايثون|جافا|كوتلن|فلاتر|قاعد[ةه] بيانات|خطأ برمجي|صحح الكود|اكتب كود|صدّ?ر(?:ه|ها)?\s+الكود)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isTextEditIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(rewrite|rephrase|paraphrase|proofread|fix grammar|polish text|edit text|summarize text|formalize|عدّل النص|عدل النص|تعديل النص|إعادة صياغ[ةه]|اعادة صياغ[ةه]|صغ النص|صحح النص|تدقيق إملائي|صحح الأخطاء|لخّ?ص النص|اختصر النص|حسّ?ن النص|أعد كتاب[ةه]|اعد كتاب[ةه]|ترجم النص)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isTrivialChat = (t: string) => { const s = String(t || "").trim(); return Boolean(s && s.length <= 42 && !/[؟?]/.test(s) && /^(?:السلام عليكم(?: ورحمة الله(?: وبركاته)?)?|وعليكم السلام|مرحبا+|أهلا+|اهلا+|هلا+|هلو|يا هلا|صباح الخير|مساء الخير|كيف حالك|كيفك|أخبارك|شكرا+|شكراً|مشكور|يعطيك العافيه|يعطيك العافية|جزاك الله خيرا?|تمام|حسنا+|طيب|أوكي|اوكي|ممتاز|جميل|رائع|hi+|hello+|hey+|thanks?|thank you|ok(?:ay)?|good(?: morning| evening| night)?)[\s!.,✨🙏👍]*$/iu.test(s)); };
const isComplexIntent = (t: string) => { const s = String(t || "").trim(); return Boolean(s && (isDetailedIntent(s) || s.length >= 140 || (s.match(/[؟?]/g) || []).length >= 2 || /(?:^|[^\p{L}\p{N}_])(لماذا|ليش|قارن|الفرق بين|حلل|تحليل|خط[ةه]|استراتيجي[ةه]|ما حكم|حكم الشرع|فتوى|حلال|حرام|مذهب|دليل|برهان|تفسير|فوائد|أضرار|عيوب|مميزات|مشروع|مشكلة|أفضل طريقة|كيف يعمل|كيف أبدأ|احسب|معادل[ةه]|why|compare|difference between|analyze|analysis|strategy|roadmap|pros and cons|explain why|how does)(?=$|[^\p{L}\p{N}_])/iu.test(s))); };
const isDetailedIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(detailed|in detail|full explanation|comprehensive|elaborate|long|بالتفصيل|مفصّ?ل|شرح كامل|تفاصيل أكثر|اشرح أكثر|توسّ?ع|موسّ?ع|طويل)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isReligionIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(القرآن|قرآن|قران|مصحف|المصحف|سور[ةه]|آي[ةه]|اي[ةه]|آيات|ايات|الكوثر|الإخلاص|الكرسي|الفاتح[ةه]|البقر[ةه]|ياسين|الكهف|تفسير القرآن|حديث نبوي|أحاديث|احاديث|صحيح البخاري|صحيح مسلم|الفقه|فقه|فتوى|فتاوى|حكم الشرع|ما حكم|حكم الإسلام|حكم الدين|شريع[ةه]|شرعي[ةه]?|حلال|حرام|مكروه|صلا[ةه]|الصلا[ةه]|صيام|الصيام|زكا[ةه]|الزكا[ةه]|حج|الحج|عمر[ةه]|العمر[ةه]|وضوء|الوضوء|تيمم|عقيد[ةه]|توحيد|السنة النبوية|أهل السنة|شيع[ةه]|شيعي|سني|صوفي|سلفي|مذهب|مذاهب|النبي محمد|الأنبياء|الرسل|الصحابة|الإسلام|إسلام|المسلمين|مسلم|المسيحي[ةه]|مسيحي|المسيح|الإنجيل|انجيل|الكتاب المقدس|كنيس[ةه]|قسيس|اليهودي[ةه]|يهودي|التورا[ةه]|تورا[ةه]|تلمود|كنيس|حاخام|البوذي[ةه]|بوذا|بوذي|الهندوسي[ةه]|هندوسي|السيخي[ةه]|زرادشتي[ةه]|إلحاد|الحاد|ملحد|الأديان|أديان|ديان[ةه]|الدين|ديني[ةه]?|طائف[ةه]|طوائف|religions?|religious|islam|islamic|muslim|quran|koran|surah|ayah|hadith|sunnah|sharia|fatwa|fiqh|halal|haram|salah|salat|ramadan|zakat|hajj|umrah|prophet|christianity|christian|bible|gospel|jesus|church|judaism|jewish|torah|talmud|synagogue|rabbi|hinduism|hindu|buddhism|buddhist|sikhism|atheism|theology|scripture)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isPersCue = (t: string) => /(?:^|[^\p{L}\p{N}_])(TEST_PERS_TAG|تذكر|احفظ|خزّن|خزن|انسى|امسح|احذف|تفضيل|تفضيلات|أفضل|اسلوبي|أسلوبي|تعليمات|معلوماتي|نبذة|عني|اسمي|عملي|مهنتي|أنا|remember|forget|prefer|preference|always|never|instruction|custom|about me|my name|i am|i'm)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isDocFileIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(pdf|docx|xlsx|pptx|csv|txt|excel|word|powerpoint|اكسل|إكسل|وورد|بوربوينت|عرض تقديمي|عرض شرائح|بي دي اف|جدول|مستند|تقرير|سيرة ذاتية|ملف نصي)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || "")) && /(?:^|[^\p{L}\p{N}_])(create|generate|export|make|convert|write|save|build|أنشئ|انشئ|إنشاء|اصنع|اعمل|سوي|سولي|سوّ?لي|سو|اكتب|حوّل|حول|تصدير|صدّ?ر(?:ه|ها)?|احفظ(?:ه|ها)?|ضع(?:ه|ها)?|حط(?:ه|ها)?|جهّ?ز|أرسل|ارسل|أعطني|اعطني|رتّ?ب|نسّ?ق|أبغى|ابغى|ابغي|أريد|اريد|أحتاج|احتاج|هات|طلع|[كبل]?ملف(?:ات)?|لخص في)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isCodeExportIntent = (t: string) => (/\.(py|js|jsx|ts|tsx|kt|kts|java|html|htm|css|sql|json|xml|sh|bat|c|cpp|h|go|rs|php|rb|dart|yaml|yml|md)\b/i.test(String(t || "")) || /(?:^|[^\p{L}\p{N}_])(ملف كود|كود في ملف|[كبل]?ملف|تصدير|صدّ?ر(?:ه|ها)?|export|save as file|to file|file)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""))) && /(?:^|[^\p{L}\p{N}_])(code|script|py|js|ts|kt|java|html|css|sql|json|xml|yaml|yml|md|dart|cpp|php|كود|بايثون|جافا|كوتلن|ملف كود)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isFileIntent = (t: string) => isDocFileIntent(t) || isCodeExportIntent(t);
const isMemoryCue = (t: string) => /(?:^|[^\p{L}\p{N}_])(remember|don't forget|forget that|save memory|delete memory|تذكر|احفظ أن|احفظ ان|خزّن|انسى|امسح من الذاكرة|احذف من الذاكرة)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const hasToolChainCue = (t: string) => /(?:^|[^\p{L}\p{N}_])(ثم|وبعدين|وأيضاً|وايضا|وأنشئ|وانشئ|وأنشأ|وانشأ|واستخرج|واكتب|وحول|وحوّل|وصدّ?ر(?:ه|ها)?|then|and then|also create|and make|and export)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isWebSearchIntent = (t: string) => { const s = String(t || "").trim(); return Boolean(s && (extractUrls(s).length > 0 || /(?:^|[^\p{L}\p{N}_])و?(ابحث|بحث في الويب|بحث في النت|في الانترنت|في الإنترنت|في الويب|من الإنترنت|من الانترنت|من الويب|قوقل|جوجل|أخبار|آخر الأخبار|اخبار اليوم|سعر|أسعار|سعر الصرف|سعر الدولار|سعر الذهب|بيتكوين|الطقس|حالة الطقس|درجة الحرارة|مباراة|جدول مباريات|نتيجة مباراة|العملات|أحدث إصدار|اخر اصدار|تحديثات|اليوم|حاليا|حالياً|2025|2026|2027|search web|search online|search the internet|look up|latest news|current price|weather today|exchange rate|release date|documentation|changelog|who won)(?=$|[^\p{L}\p{N}_])/iu.test(s))); };
const needsToolAgent = (t: string) => isImgIntent(t) || isFileIntent(t) || isMemoryCue(t) || isOcrIntent(t) || hasToolChainCue(t) || isWebSearchIntent(t);

function buildAutoRoute(msg: string, imgs: any[], docs: any[], forceImg: boolean, forceWeb: boolean) {
  const s = String(msg || "");
  const wantsOcr = isOcrIntent(s), wantsImgEdit = isImgEditCue(s), wantsImg = Boolean(forceImg || isImgIntent(s));
  const wantsDescribe = imgs.length > 0 && (isDescribeCue(s) || wantsImgEdit || (!wantsOcr && !wantsImg));
  const wantsWeb = Boolean(forceWeb || isWebSearchIntent(s)), wantsFile = isFileIntent(s), wantsTextEdit = isTextEditIntent(s), wantsCode = isCodeIntent(s);
  const visionMode: "dual" | "ocr" | "describe" = wantsOcr && (wantsDescribe || wantsImg) ? "dual" : (wantsOcr ? "ocr" : "describe");
  const autoDetected: string[] = [];
  if (imgs.length && wantsDescribe) autoDetected.push("vision");
  if (imgs.length && wantsOcr) autoDetected.push("ocr");
  if (wantsImg) autoDetected.push(imgs.length && (wantsImgEdit || hasRefCue(s)) ? "edit_image" : "generate_image");
  if (wantsWeb) autoDetected.push("web_search");
  if (wantsFile) autoDetected.push("create_file");
  if (docs.length) autoDetected.push("read_docs");
  if (wantsTextEdit) autoDetected.push("edit_text");
  if (wantsCode && !wantsFile) autoDetected.push("code");
  return { wantsDescribe, wantsOcr, wantsImgEdit, wantsImg, wantsWeb, wantsFile, wantsTextEdit, wantsCode, visionMode, autoDetected };
}

function extractUrls(text: string): string[] {
  const out: string[] = [], seen = new Set<string>();
  for (const raw of (String(text || "").match(/https?:\/\/[^\s<>"')\]،؛]+/gi) || [])) {
    const cleaned = raw.replace(/[.,;:!?،؛]+$/g, "");
    if (isSafePublicUrl(cleaned) && !seen.has(cleaned)) { seen.add(cleaned); out.push(cleaned); if (out.length >= 3) break; }
  }
  return out;
}

function isSafePublicUrl(rawUrl: string): boolean {
  try {
    const u = new URL(String(rawUrl || "").trim()), host = u.hostname.toLowerCase().replace(/^\[|\]$/g, "");
    if ((u.protocol !== "http:" && u.protocol !== "https:") || u.username || u.password || !host) return false;
    if (host === "localhost" || /\.(localhost|local|internal|home|arpa)$/.test(host)) return false;
    if (host === "::1" || host === "::" || /^(fe80:|fc00:|fd|::ffff:)/.test(host) || /^\d+$/.test(host) || /^0x[0-9a-f]+$/i.test(host)) return false;
    const m = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
    if (m) {
      const a = Number(m[1]), b = Number(m[2]);
      if (a === 10 || a === 127 || a === 0 || (a === 169 && b === 254) || (a === 192 && b === 168) || (a === 172 && b >= 16 && b <= 31) || (a === 100 && b >= 64 && b <= 127) || a >= 224) return false;
    }
    return true;
  } catch { return false; }
}

const cleanSearchQuery = (raw: string) => String(raw || "").replace(/https?:\/\/\S+/gi, " ").replace(/(?:ابحث لي عن|ابحث عن|ابحث في الويب عن|ابحث في الإنترنت عن|ابحث في الانترنت عن|search the web for|search online for|look up)\s*/gi, " ").replace(/\s+/g, " ").trim().slice(0, 220);
const decodeHtmlEntities = (s: string) => String(s || "").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'").replace(/&nbsp;/g, " ").replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n))).replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCharCode(parseInt(h, 16)));
const stripHtmlToText = (html: string) => decodeHtmlEntities(String(html || "").replace(/<(script|style|noscript|svg)[\s\S]*?<\/\1>/gi, " ").replace(/<\/(p|div|li|h[1-6]|tr|br|section|article)>/gi, "\n").replace(/<[^>]+>/g, " ")).replace(/[ \t]+/g, " ").replace(/\n\s+/g, "\n").replace(/\n{3,}/g, "\n\n").trim();

function unwrapDdgHref(rawHref: string): string {
  let href = decodeHtmlEntities(String(rawHref || "").trim());
  if (href.startsWith("//")) href = `https:${href}`;
  try { if (href.includes("duckduckgo.com/l/")) { const u = new URL(href.startsWith("http") ? href : `https://duckduckgo.com${href}`).searchParams.get("uddg"); if (u) return decodeURIComponent(u); } } catch {}
  return href;
}

function dedupeWebSources(list: any[]): any[] {
  const seen = new Set<string>(), out: any[] = [];
  for (const item of Array.isArray(list) ? list : []) {
    if (!item?.url || !isSafePublicUrl(item.url)) continue;
    const key = item.url.replace(/\/+$/, "");
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({ title: String(item.title || item.url).trim().slice(0, 180), url: String(item.url).trim(), snippet: item.snippet ? String(item.snippet).trim().slice(0, 320) : null });
    if (out.length >= 6) break;
  }
  return out;
}

async function fetchTimed(url: string, init: RequestInit = {}, timeoutMs = 4000): Promise<Response> {
  const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null, timer = ctrl ? setTimeout(() => ctrl.abort(), timeoutMs) : null;
  try { return await fetch(url, { ...init, ...(ctrl ? { signal: ctrl.signal } : {}) }); } finally { if (timer) clearTimeout(timer); }
}

async function searchDuckDuckGoHtml(q: string): Promise<any[]> {
  const headers = { "user-agent": "Mozilla/5.0 (compatible; SAiBot/2.0)", accept: "text/html" };
  const fromHtml = async () => {
    const r = await fetchTimed(`https://html.duckduckgo.com/html/?q=${encodeURIComponent(q)}`, { headers }, 3200);
    if (!r.ok) throw new Error(`ddg-html ${r.status}`);
    const out: any[] = [];
    for (const blk of (await r.text()).split(/class="result\b/i).slice(1, 10)) {
      const a = blk.match(/class="result__a"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/i), url = a ? unwrapDdgHref(a[1]) : "";
      if (!a || !isSafePublicUrl(url)) continue;
      const sn = blk.match(/class="result__snippet"[^>]*>([\s\S]*?)<\/(?:a|div)>/i);
      out.push({ title: stripHtmlToText(a[2]) || url, url, snippet: sn ? stripHtmlToText(sn[1]) : "" });
    }
    if (!out.length) throw new Error("ddg-html empty");
    return out;
  };
  const fromLite = async () => {
    const r2 = await fetchTimed(`https://lite.duckduckgo.com/lite/?q=${encodeURIComponent(q)}`, { headers }, 3200);
    if (!r2.ok) throw new Error(`ddg-lite ${r2.status}`);
    const out: any[] = [], html2 = await r2.text(), re = /<a[^>]*class="result-link"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi;
    for (let m: RegExpExecArray | null; (m = re.exec(html2)) !== null && out.length < 6;) { const url = unwrapDdgHref(m[1]); if (isSafePublicUrl(url)) out.push({ title: stripHtmlToText(m[2]) || url, url, snippet: "" }); }
    if (!out.length) throw new Error("ddg-lite empty");
    return out;
  };
  try { return await Promise.any([fromHtml(), fromLite()]); } catch { return []; }
}

async function searchDdgInstantAndWiki(q: string): Promise<any[]> {
  const wikiHost = /[\u0600-\u06FF]/.test(q) ? "ar.wikipedia.org" : "en.wikipedia.org";
  const [iaRes, wikiRes]: any[] = await Promise.all([
    fetchTimed(`https://api.duckduckgo.com/?q=${encodeURIComponent(q)}&format=json&no_html=1&skip_disambig=1`, {}, 3200).then((r) => (r.ok ? r.json() : null)).catch(() => null),
    fetchTimed(`https://${wikiHost}/w/api.php?action=opensearch&search=${encodeURIComponent(q)}&limit=4&namespace=0&format=json`, { headers: { "user-agent": "SAiBot/2.0" } }, 3200).then((r) => (r.ok ? r.json() : null)).catch(() => null)
  ]);
  const out: any[] = [];
  if (iaRes && typeof iaRes === "object") {
    if (iaRes.AbstractText && iaRes.AbstractURL && isSafePublicUrl(iaRes.AbstractURL)) out.push({ title: iaRes.Heading || q, url: iaRes.AbstractURL, snippet: String(iaRes.AbstractText) });
    for (const t of (Array.isArray(iaRes.RelatedTopics) ? iaRes.RelatedTopics : []).slice(0, 4)) if (t?.FirstURL && t.Text && isSafePublicUrl(t.FirstURL)) out.push({ title: String(t.Text).split(" - ")[0].slice(0, 120), url: t.FirstURL, snippet: String(t.Text) });
  }
  if (Array.isArray(wikiRes?.[1]) && Array.isArray(wikiRes[3])) {
    for (let i = 0; i < wikiRes[1].length && i < 4; i++) if (isSafePublicUrl(wikiRes[3][i])) out.push({ title: String(wikiRes[1][i] || wikiRes[3][i]), url: wikiRes[3][i], snippet: String(wikiRes[2]?.[i] || "") });
  }
  return out;
}

async function runWebSearch(query: string, opts: any, env: Env): Promise<any> {
  const q = cleanSearchQuery(query) || String(query || "").trim();
  if (!q) return { success: false, query: "", provider: "none", results: [], error: "Empty search query" };
  const tryProvider = async (name: string, url: string, init: RequestInit, mapFn: (j: any) => any[]) => {
    const r = await fetchTimed(url, init, 3500);
    if (!r.ok) throw new Error(`${name} HTTP ${r.status}`);
    const res = dedupeWebSources(mapFn(await r.json()));
    if (!res.length) throw new Error(`${name} empty`);
    return { success: true, query: q, provider: name, results: res };
  };
  const paid: Promise<any>[] = [];
  if (env.TAVILY_API_KEY) paid.push(tryProvider("tavily", "https://api.tavily.com/search", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ api_key: env.TAVILY_API_KEY, query: q, max_results: 6, include_answer: false }) }, (j) => (j?.results || []).map((x: any) => ({ title: x.title, url: x.url, snippet: x.content }))));
  if (env.BRAVE_SEARCH_API_KEY) paid.push(tryProvider("brave", `https://api.search.brave.com/res/v1/web/search?q=${encodeURIComponent(q)}&count=6`, { headers: { Accept: "application/json", "X-Subscription-Token": env.BRAVE_SEARCH_API_KEY } }, (j) => (j?.web?.results || []).map((x: any) => ({ title: x.title, url: x.url, snippet: x.description }))));
  if (env.SERPER_API_KEY) paid.push(tryProvider("serper", "https://google.serper.dev/search", { method: "POST", headers: { "content-type": "application/json", "X-API-KEY": env.SERPER_API_KEY }, body: JSON.stringify({ q, num: 6 }) }, (j) => (j?.organic || []).map((x: any) => ({ title: x.title, url: x.link, snippet: x.snippet }))));
  if (paid.length) {
    try { return await Promise.any(paid); } catch {}
  }

  const [ddgRes, iaWikiRes] = await Promise.all([searchDuckDuckGoHtml(q), searchDdgInstantAndWiki(q)]);
  const combined = dedupeWebSources([...ddgRes, ...iaWikiRes]);
  return { success: combined.length > 0, query: q, provider: ddgRes.length ? "duckduckgo" : (iaWikiRes.length ? "wikipedia-instant" : "none"), results: combined, error: combined.length ? null : "No public web search results found" };
}

async function fetchWebpage(rawUrl: string, env: Env): Promise<any> {
  if (!isSafePublicUrl(rawUrl)) return { success: false, url: String(rawUrl || ""), title: "", text: "", error: "Blocked unsafe or private URL." };
  try {
    const r = await fetchTimed(rawUrl, { headers: { "user-agent": "Mozilla/5.0 (compatible; SAiBot/2.0)", accept: "text/html,application/xhtml+xml,text/plain,application/json" } }, 4500);
    if (!r.ok) return { success: false, url: rawUrl, title: "", text: "", error: `HTTP ${r.status}` };
    const ct = String(r.headers.get("content-type") || "").toLowerCase(), rawBody = await r.text();
    if (ct.includes("application/json")) return { success: true, url: rawUrl, title: rawUrl, text: rawBody.slice(0, 6500) };
    const tm = rawBody.match(/<title[^>]*>([\s\S]*?)<\/title>/i), title = tm ? stripHtmlToText(tm[1]).slice(0, 180) : rawUrl, text = stripHtmlToText(rawBody).slice(0, 6500);
    if (text.length < 80 && env?.BROWSER && typeof env.BROWSER.quickAction === "function") {
      try { const br = await env.BROWSER.quickAction("markdown", { url: rawUrl }); if (br?.ok) { const md = await br.text(); if (md?.trim().length > text.length) return { success: true, url: rawUrl, title, text: md.trim().slice(0, 6500) }; } } catch {}
    }
    return { success: Boolean(text), url: rawUrl, title, text, error: text ? null : "Empty page content" };
  } catch (e: any) { return { success: false, url: rawUrl, title: "", text: "", error: e?.message || "Fetch failed" }; }
}

const inferFmt = (t: string) => /\.(py)\b|ملف بايثون|كود بايثون|بايثون|export python/i.test(t) ? "py" : /\.(kt)\b|كوتلن|kotlin/i.test(t) ? "kt" : /\.(js)\b|javascript|جافا سكربت/i.test(t) ? "js" : /\.(ts)\b|typescript/i.test(t) ? "ts" : /\.(html)\b|صفح[ةه] ويب|html/i.test(t) ? "html" : /\.(css)\b|\bcss\b/i.test(t) ? "css" : /\.(sql)\b|\bsql\b/i.test(t) ? "sql" : /\.(json)\b|\bjson\b/i.test(t) ? "json" : /\.(java)\b|\bjava\b|جافا/i.test(t) ? "java" : /\.(dart)\b|\bdart\b/i.test(t) ? "dart" : /\.(cpp)\b|c\+\+/i.test(t) ? "cpp" : /\.(php)\b|\bphp\b/i.test(t) ? "php" : /\.(xml)\b|\bxml\b/i.test(t) ? "xml" : /\.(yml|yaml)\b|\byaml\b/i.test(t) ? "yaml" : /\.(md)\b|markdown/i.test(t) ? "md" : /pptx|powerpoint|عرض تقديمي|شرائح|بوربوينت/i.test(t) ? "pptx" : /xlsx|excel|اكسل|إكسل|جدول/i.test(t) ? "xlsx" : /pdf|بي دي اف/i.test(t) ? "pdf" : /csv/i.test(t) ? "csv" : /txt|ملف نصي/i.test(t) ? "txt" : "docx";
const taskRec = (taskId: string, role: string, okFlag: boolean, s: any, inputAttachmentIds: string[] = [], outputAttachmentIds: string[] = []) => ({ taskId, role, executionMode: "SEQUENTIAL", status: okFlag ? "COMPLETED" : "FAILED", dependsOnTaskIds: [], inputAttachmentIds, outputAttachmentIds, summary: s ? String(s).slice(0, 1000) : null });
const isKind = (a: any, k: string) => Boolean(a && typeof a === "object" && (String(a.kind || "").toUpperCase() === k || (k === "IMAGE" && String(a.mimeType || "").toLowerCase().startsWith("image/")) || (k === "AUDIO" && String(a.mimeType || "").toLowerCase().startsWith("audio/"))));
const sanitizeHistory = (raw: any, max: number) => Array.isArray(raw) ? raw.slice(-max).map((m) => { const r = String(m?.role || "").toLowerCase().trim(), role = r === "assistant" || r === "model" ? "assistant" : (r === "user" ? "user" : null), content = String(m?.content || "").trim(); return role && content ? { role, content: content.slice(0, 6000) } : null; }).filter(Boolean) : [];
const stripThinkTags = (s: string) => { let raw = String(s || "").replace(/<(think|thought)>[\s\S]*?<\/\1>/gi, "").trim(); const m = raw.match(/<(think|thought)>/i); if (m?.index !== undefined) { const before = raw.slice(0, m.index).trim(); if (before) return before; } return raw.replace(/<\/?(think|thought)>/gi, "").trim(); };

function extractText(x: any): string {
  if (!x) return "";
  if (typeof x === "string") return x;
  if (typeof x.output_text === "string" && x.output_text.trim()) return x.output_text;
  if (Array.isArray(x.output)) {
    const p = x.output.flatMap((it: any) => !it ? [] : Array.isArray(it.content) ? it.content.map((c: any) => c?.text ?? c?.value ?? c?.output_text) : [it.text ?? it.output_text]).filter((v: any) => typeof v === "string" && v.length > 0);
    if (p.length) return p.join("\n");
  }
  const msg = x.choices?.[0]?.message || x.choices?.[0]?.delta;
  if (msg) {
    if (typeof msg.content === "string" && msg.content.length > 0) return msg.content;
    if (Array.isArray(msg.content)) return msg.content.map((p: any) => typeof (p?.text ?? p?.value) === "string" ? (p.text ?? p.value) : "").join("");
  }
  if (typeof x.choices?.[0]?.text === "string" && x.choices[0].text.length > 0) return x.choices[0].text;
  const c = x.response ?? x.text ?? (x.result && (x.result.response ?? x.result.text ?? x.result.output_text ?? x.result.choices?.[0]?.message?.content));
  return typeof c === "string" ? c : (c && typeof c === "object" ? JSON.stringify(c) : "");
}

async function normImg(resp: any): Promise<{ b64: string; mime: string } | null> {
  if (!resp) return null;
  if ((typeof ReadableStream !== "undefined" && resp instanceof ReadableStream) || resp instanceof Uint8Array || resp instanceof ArrayBuffer) {
    const b = resp instanceof Uint8Array ? resp : resp instanceof ArrayBuffer ? new Uint8Array(resp) : new Uint8Array(await new Response(resp).arrayBuffer());
    return b.length ? { b64: toB64(b), mime: "image/png" } : null;
  }
  const v = String(resp.image ?? resp.result?.image ?? resp.result?.sample ?? "").trim();
  if (!v) return null;
  const m = v.match(/^data:([^;]+);base64,(.+)$/i);
  return m ? { b64: m[2], mime: m[1] } : { b64: v.replace(/\s+/g, ""), mime: "image/png" };
}

const dedupeLines = (arr: any) => { const seen = new Set<string>(), out: string[] = []; for (const raw of Array.isArray(arr) ? arr : []) { const t = String(raw ?? "").trim(), k = t.replace(/\s+/g, " "); if (t && !seen.has(k)) { seen.add(k); out.push(t); } } return out; };
const normSpec = (v: any) => { const s = v && typeof v === "object" ? v : {}; return { title: String(s.title || "S Ai Document").trim().slice(0, 300), subtitle: s.subtitle ? String(s.subtitle).trim().slice(0, 500) : undefined, paragraphs: dedupeLines(s.paragraphs).slice(0, 350), sections: (Array.isArray(s.sections) ? s.sections : []).slice(0, 60).map((sec: any) => ({ heading: sec?.heading ? String(sec.heading).trim().slice(0, 200) : "", paragraphs: dedupeLines(sec?.paragraphs).slice(0, 100), bullets: dedupeLines(sec?.bullets).slice(0, 100) })).filter((sec: any) => sec.heading || sec.paragraphs.length || sec.bullets.length), tables: Array.isArray(s.tables) ? s.tables.slice(0, 30) : [], sheets: Array.isArray(s.sheets) ? s.sheets.slice(0, 12) : [], slides: (Array.isArray(s.slides) ? s.slides : []).slice(0, 40).map((sl: any) => ({ title: sl?.title ? String(sl.title).trim().slice(0, 200) : "", body: sl?.body ? String(sl.body).trim().slice(0, 2000) : "", bullets: dedupeLines(sl?.bullets).slice(0, 40) })) }; };
const plainTxt = (s: any) => [s.title || "", s.subtitle || "", ...(s.paragraphs || []), ...(s.sections || []).flatMap((x: any) => [x.heading || "", ...(x.paragraphs || []), ...(x.bullets || []).map((b: string) => `• ${b}`)])].filter(Boolean).join("\n").trim() + "\n";
const extOf = (n: string, m: string) => { const c = String(n || "").toLowerCase().split("?")[0], i = c.lastIndexOf("."); return i >= 0 ? c.slice(i + 1) : (String(m || "").includes("pdf") ? "pdf" : String(m || "").includes("zip") ? "zip" : String(m || "").includes("plain") ? "txt" : ""); };
const normMime = (v: any) => ["image/jpeg", "image/png", "image/webp"].includes(String(v || "").toLowerCase().trim()) ? String(v).toLowerCase().trim() : "image/jpeg";
const decodeB64 = (v: string) => Uint8Array.from(atob(String(v).replace(/^data:[^;]+;base64,/i, "").replace(/\s+/g, "")), (c) => c.charCodeAt(0));
const toB64 = (b: Uint8Array) => { let s = ""; for (let i = 0; i < b.length; i += 0x8000) s += String.fromCharCode(...b.subarray(i, Math.min(i + 0x8000, b.length))); return btoa(s); };
const utf8 = (v: string) => new TextEncoder().encode(v);
const escXml = (v: any) => String(v ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&apos;");
const escHtml = (v: any) => String(v ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
const decodeXmlEntities = (v: any) => String(v ?? "").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&apos;/g, "'");
const crc32 = (d: Uint8Array) => { let c = 0xffffffff; for (let i = 0; i < d.length; i++) { c ^= d[i]; for (let k = 0; k < 8; k++) c = (c >>> 1) ^ ((c & 1) ? 0xedb88320 : 0); } return (c ^ 0xffffffff) >>> 0; };
const colName = (n: number) => { let o = ""; for (; n > 0; n = Math.floor((n - 1) / 26)) o = String.fromCharCode(65 + ((n - 1) % 26)) + o; return o; };
const cleanReplyFormatting = (raw: string) => { let input = String(raw || ""); if (((input.match(/```/g) || []).length % 2) === 1) input += "\n```"; return !input.includes("**") ? input : input.split(/(```[\s\S]*?```)/g).map((part, idx) => (idx % 2 === 1 ? part : part.replace(/\*{2,3}/g, ""))).join(""); };
const persControlPrompt = (pers: any) => `If updating memory/instructions/bio, append <sai_pers>{"save_memory":[],"delete_memory":[],"custom_instructions":null,"about_me":null}</sai_pers> (AboutMe=${pers && pers.aboutMeEnabled !== false}; no secrets).`;

async function extractAndApplyPersDirective(rawText: string, db: any, uid: string, pers: any): Promise<string> {
  const raw = String(rawText || ""), match = raw.match(/<sai_pers>([\s\S]*?)<\/sai_pers>/i), cleaned = raw.replace(/<sai_pers>[\s\S]*?<\/sai_pers>/gi, "").trim();
  if (!match || !db?.enabled) return cleaned;
  const parsed = parsePlanJson(match[1]);
  if (!parsed) return cleaned;
  const jobs: Promise<any>[] = [];
  if (Array.isArray(parsed.save_memory)) {
    for (const item of parsed.save_memory.slice(0, 4)) {
      const content = typeof item === "string" ? item.trim() : String(item?.content || "").trim();
      if (content && !/(?:password|api[_ -]?key|otp|token|كلمة المرور)/i.test(content)) jobs.push(db.upsertMem(uid, `model_${crypto.randomUUID()}`, content.slice(0, 2000), item?.category ? String(item.category).slice(0, 40) : "general", 3, "model"));
    }
  }
  if (Array.isArray(parsed.delete_memory) && Array.isArray(pers?.memories)) {
    for (const item of parsed.delete_memory.slice(0, 4)) {
      const q = String(item || "").toLowerCase().trim();
      const found = q ? pers.memories.find((m: any) => String(m.content || "").toLowerCase().includes(q) || String(m.id || "") === q) : null;
      if (found?.id) jobs.push(db.delMem(uid, found.id));
    }
  }
  if (typeof parsed.custom_instructions === "string") { const ins = parsed.custom_instructions.trim().slice(0, 8000); jobs.push(db.upsertInstr(uid, ins, Boolean(ins))); }
  if (typeof parsed.about_me === "string" && parsed.about_me.trim() && (!pers || pers.aboutMeEnabled !== false)) jobs.push(db.upsertAbout(uid, true, parsed.about_me.trim().slice(0, 5000)));
  if (jobs.length) await Promise.all(jobs);
  return cleaned;
}

async function handleAdmin(request: Request, url: URL, env: Env, authUser: { id: string; email: string }, sbUrl: string): Promise<Response> {
  const adminEmail = String(env.ADMIN_EMAIL || "m70856991@gmail.com").trim().toLowerCase();
  if (!authUser.email || authUser.email !== adminEmail) return bad(403, "Forbidden: Admin access restricted to owner account.");
  const srvKey = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();
  if (!srvKey) return bad(503, "Admin operations require SUPABASE_SERVICE_ROLE_KEY on the worker.");
  const srvHeaders = (extra: Record<string, string> = {}) => ({ apikey: srvKey, Authorization: `Bearer ${srvKey}`, ...extra });
  const sb = (p: string, init: RequestInit = {}) => fetch(`${sbUrl}${p}`, { ...init, headers: srvHeaders((init.headers as Record<string, string>) || {}) });
  const unwrapSingle = (val: any) => (Array.isArray(val) ? val[0] || null : val);
  const sbJson = async (p: string, init: RequestInit, outKey?: string, single = false) => {
    const r = await sb(p, init);
    if (!r.ok) return bad(r.status, await r.text());
    const data = await r.json().catch(() => null);
    return ok({ success: true, ...(outKey ? { [outKey]: single ? unwrapSingle(data) : data } : {}) });
  };
  const path = url.pathname, m = request.method;

  if (m === "GET" && path === "/v1/admin/overview") {
    const [sR, wR, dR, cfgR, uR, aR, rR] = await Promise.all([
      sb("/rest/v1/rpc/admin_get_overview_stats", { method: "POST", headers: { "content-type": "application/json" }, body: "{}" }),
      sb("/rest/v1/sai_worker_nodes?select=*&order=ecosystem_id.asc,created_at.asc"),
      sb("/rest/v1/sai_distribution_config?id=eq.1&limit=1"),
      sb("/rest/v1/sai_app_config?id=eq.1&limit=1"),
      sb("/rest/v1/rpc/admin_list_users", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ p_limit: 200 }) }),
      sb("/rest/v1/rpc/admin_list_activity", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ p_limit: 60 }) }),
      sb("/rest/v1/sai_content_reports?select=*&order=created_at.desc&limit=60")
    ]);
    const [stats, workers, distArr, cfgArr, users, activity, reports]: any[] = await Promise.all([
      sR.ok ? sR.json().catch(() => ({})) : {},
      wR.ok ? wR.json().catch(() => []) : [],
      dR.ok ? dR.json().catch(() => []) : [],
      cfgR.ok ? cfgR.json().catch(() => []) : [],
      uR.ok ? uR.json().catch(() => []) : [],
      aR.ok ? aR.json().catch(() => []) : [],
      rR.ok ? rR.json().catch(() => []) : []
    ]);
    return ok({
      success: true,
      ownerEmail: adminEmail,
      stats: stats || {},
      workers: Array.isArray(workers) ? workers : [],
      distribution: Array.isArray(distArr) && distArr[0] ? distArr[0] : { routing_mode: "user_quota_slot", default_max_users_per_worker: 30, ecosystem_count: 3 },
      appConfig: normalizeAppConfig(Array.isArray(cfgArr) ? cfgArr[0] : null),
      users: Array.isArray(users) ? users : [],
      recentActivity: Array.isArray(activity) ? activity : [],
      reports: Array.isArray(reports) ? reports : [],
      modelArchitecture: {
        routerModel: CHAT_MODELS_FAST[0],
        textAndDocumentModel: DOC_MODELS[0],
        visionModel: VISION_MODELS[0],
        imageStandardModel: IMAGE_MODELS_STANDARD[0],
        imageHighQualityModel: IMAGE_MODELS_PRO[0],
        speechModel: "@cf/openai/whisper-large-v3-turbo",
        ecosystemsCount: 3
      },
      ecosystemModels: { router: CHAT_MODELS_FAST[0], ocrDocs: DOC_MODELS[0], imagePro: IMAGE_MODELS_PRO[0], imageStandard: IMAGE_MODELS_STANDARD[0], vision: VISION_MODELS[0], code: CODE_MODELS[0] }
    });
  }
  if (path === "/v1/admin/workers" && m === "GET") {
    const r = await sb("/rest/v1/sai_worker_nodes?select=*&order=ecosystem_id.asc,created_at.asc");
    return r.ok ? ok({ success: true, workers: await r.json() }) : bad(r.status, "Failed to load workers");
  }
  if (path === "/v1/admin/workers" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), workerUrl = cleanUrl(b.workerUrl);
    if (!/^https?:\/\/.+/i.test(workerUrl)) return bad(400, "Valid workerUrl starting with https:// is required.");
    const ecoId = Math.max(1, Math.min(3, Number(b.ecosystemId || 1) || 1)), maxUsers = Math.max(1, Math.min(10000, Number(b.maxUsers || 30) || 30));
    return sbJson("/rest/v1/sai_worker_nodes?on_conflict=worker_url", { method: "POST", headers: { "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" }, body: JSON.stringify({ name: String(b.name || `Worker Eco-${ecoId}`).trim().slice(0, 100), worker_url: workerUrl, ecosystem_id: ecoId, max_users: maxUsers, is_active: b.isActive !== false, notes: String(b.notes || "").slice(0, 300), updated_at: new Date().toISOString() }) }, "worker", true);
  }
  if (path === "/v1/admin/workers/toggle" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), id = String(b.workerId || "").trim();
    if (!id) return bad(400, "workerId is required.");
    return sbJson(`/rest/v1/sai_worker_nodes?id=eq.${encodeURIComponent(id)}`, { method: "PATCH", headers: { "content-type": "application/json", Prefer: "return=representation" }, body: JSON.stringify({ is_active: Boolean(b.isActive), updated_at: new Date().toISOString() }) }, "worker", true);
  }
  if (path.startsWith("/v1/admin/workers/") && m === "DELETE") {
    const id = decodeURIComponent(path.slice("/v1/admin/workers/".length)).trim();
    if (!id) return bad(400, "Worker id required.");
    const r = await sb(`/rest/v1/sai_worker_nodes?id=eq.${encodeURIComponent(id)}`, { method: "DELETE" });
    return r.ok ? ok({ success: true, deletedId: id }) : bad(r.status, await r.text());
  }
  if (path === "/v1/admin/workers/test" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), target = cleanUrl(b.workerUrl);
    if (!/^https?:\/\/.+/i.test(target)) return bad(400, "Invalid workerUrl");
    const started = Date.now();
    try {
      const r = await fetchTimed(`${target}/health`, {}, 6000);
      return ok({ success: true, online: r.ok, status: r.status, statusCode: r.status, latencyMs: Date.now() - started, health: await r.json().catch(() => null), error: r.ok ? null : `HTTP ${r.status}` });
    } catch (e: any) {
      return ok({ success: true, online: false, status: 0, statusCode: 0, latencyMs: Date.now() - started, error: e?.message || "Health check failed" });
    }
  }
  if (path === "/v1/admin/users" && m === "GET") {
    const limit = Math.max(1, Math.min(1000, Number(url.searchParams.get("limit") || 200) || 200));
    return sbJson("/rest/v1/rpc/admin_list_users", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ p_limit: limit }) }, "users");
  }
  if (path === "/v1/admin/users/assign" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), targetUid = String(b.userId || "").trim(), ecoId = Math.max(1, Math.min(3, Number(b.ecosystemId || 1) || 1));
    if (!targetUid) return bad(400, "userId is required");
    const r = await sb("/rest/v1/rpc/admin_set_user_ecosystem", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ p_user_id: targetUid, p_ecosystem_id: ecoId }) });
    return r.ok ? ok({ success: true, userId: targetUid, ecosystemId: ecoId }) : bad(r.status, await r.text());
  }
  if (path === "/v1/admin/users/ban" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), targetUid = String(b.userId || "").trim(), reason = String(b.reason || "").trim().slice(0, 300);
    if (!targetUid) return bad(400, "userId is required");
    if (targetUid === authUser.id) return bad(400, "لا يمكن حظر حساب المالك.");
    const nowIso = new Date().toISOString();
    const [authR, dbR] = await Promise.all([
      sb(`/auth/v1/admin/users/${encodeURIComponent(targetUid)}`, { method: "PUT", headers: { "content-type": "application/json" }, body: JSON.stringify({ ban_duration: "876000h" }) }),
      sb("/rest/v1/sai_banned_users?on_conflict=user_id", { method: "POST", headers: { "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=minimal" }, body: JSON.stringify({ user_id: targetUid, email: String(b.email || "").slice(0, 200), reason, banned_by: authUser.email, is_banned: true, banned_at: nowIso, updated_at: nowIso }) })
    ]);
    if (!authR.ok && !dbR.ok) return bad(authR.status || 500, await authR.text());
    return ok({ success: true, userId: targetUid, banned: true });
  }
  if (path === "/v1/admin/users/unban" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), targetUid = String(b.userId || "").trim();
    if (!targetUid) return bad(400, "userId is required");
    const nowIso = new Date().toISOString();
    const [authR, dbR] = await Promise.all([
      sb(`/auth/v1/admin/users/${encodeURIComponent(targetUid)}`, { method: "PUT", headers: { "content-type": "application/json" }, body: JSON.stringify({ ban_duration: "none" }) }),
      sb(`/rest/v1/sai_banned_users?user_id=eq.${encodeURIComponent(targetUid)}`, { method: "PATCH", headers: { "content-type": "application/json", Prefer: "return=minimal" }, body: JSON.stringify({ is_banned: false, updated_at: nowIso }) })
    ]);
    if (!authR.ok && !dbR.ok) return bad(authR.status || 500, await authR.text());
    return ok({ success: true, userId: targetUid, banned: false });
  }
  if (m === "GET" && /^\/v1\/admin\/users\/[^/]+\/conversations$/.test(path)) {
    const targetUid = decodeURIComponent(path.split("/")[4] || "").trim();
    if (!targetUid) return bad(400, "userId is required");
    return sbJson("/rest/v1/rpc/admin_get_user_conversations", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ p_user_id: targetUid, p_limit: 25 }) }, "conversations");
  }
  if (path.startsWith("/v1/admin/users/") && m === "DELETE") {
    const targetUid = decodeURIComponent(path.slice("/v1/admin/users/".length)).trim();
    if (!targetUid) return bad(400, "userId is required");
    if (targetUid === authUser.id) return bad(400, "Cannot delete the owner account.");
    const r = await sb(`/auth/v1/admin/users/${encodeURIComponent(targetUid)}`, { method: "DELETE" });
    return r.ok ? ok({ success: true, deletedUserId: targetUid }) : bad(r.status, await r.text());
  }
  if (path === "/v1/admin/distribution" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), routingMode = ["user_quota_slot", "round_robin", "failover_only"].includes(String(b.routingMode)) ? String(b.routingMode) : "user_quota_slot";
    return sbJson("/rest/v1/sai_distribution_config?on_conflict=id", { method: "POST", headers: { "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" }, body: JSON.stringify({ id: 1, routing_mode: routingMode, default_max_users_per_worker: Math.max(1, Math.min(10000, Number(b.defaultMaxUsersPerWorker || 30) || 30)), ecosystem_count: Math.max(1, Math.min(3, Number(b.ecosystemCount || 3) || 3)), updated_at: new Date().toISOString() }) }, "distribution", true);
  }
  if (path === "/v1/admin/app-config" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), cfg = normalizeAppConfig(b);
    return sbJson("/rest/v1/sai_app_config?on_conflict=id", { method: "POST", headers: { "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" }, body: JSON.stringify({ id: 1, ...cfg, maintenance_message: cfg.maintenance_message.slice(0, 300), global_notice: cfg.global_notice.slice(0, 400), updated_at: new Date().toISOString() }) }, "appConfig", true);
  }
  if (path === "/v1/admin/reports/resolve" && m === "POST") {
    const b: any = await request.json().catch(() => ({})), reportId = String(b.reportId || "").trim();
    if (!reportId) return bad(400, "reportId is required");
    const status = ["open", "resolved", "dismissed"].includes(String(b.status)) ? String(b.status) : "resolved";
    return sbJson(`/rest/v1/sai_content_reports?id=eq.${encodeURIComponent(reportId)}`, { method: "PATCH", headers: { "content-type": "application/json", Prefer: "return=representation" }, body: JSON.stringify({ status, resolved_by: authUser.email, resolved_at: new Date().toISOString() }) }, "report", true);
  }
  return bad(404, "Admin route not found");
}

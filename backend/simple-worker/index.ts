// S Ai - Single Unified Worker (TypeScript - Specialized Multi-Model Tool Agent)
// Binding: AI (Workers AI) | Optional Binding: BROWSER
// Vars/Secrets: SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY

interface Env {
  AI?: any;
  BROWSER?: any;
  SUPABASE_URL?: string;
  SUPABASE_PUBLISHABLE_KEY?: string;
  SUPABASE_ANON_KEY?: string;
  SUPABASE_SERVER_KEY?: string;
  SUPABASE_SERVICE_ROLE_KEY?: string;
  ADMIN_EMAIL?: string;
  TAVILY_API_KEY?: string;
  BRAVE_SEARCH_API_KEY?: string;
  SERPER_API_KEY?: string;
}

const CHAT_MODELS_FAST = [
  "@cf/zai-org/glm-4.7-flash",
  "@cf/google/gemma-4-26b-a4b-it",
  "@cf/openai/gpt-oss-20b",
  "@cf/meta/llama-3.1-8b-instruct-fast"
];

const CHAT_MODELS_BALANCED = [
  "@cf/google/gemma-4-26b-a4b-it",
  "@cf/openai/gpt-oss-120b",
  "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
  "@cf/zai-org/glm-4.7-flash"
];

const CHAT_MODELS_DEEP = [
  "@cf/openai/gpt-oss-120b",
  "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
  "@cf/google/gemma-4-26b-a4b-it",
  "@cf/zai-org/glm-4.7-flash"
];

const CODE_MODELS = [
  "@cf/qwen/qwen2.5-coder-32b-instruct",
  "@cf/openai/gpt-oss-120b",
  "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
  "@cf/google/gemma-4-26b-a4b-it"
];

const TEXT_EDIT_MODELS = [
  "@cf/google/gemma-4-26b-a4b-it",
  "@cf/openai/gpt-oss-120b",
  "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
  "@cf/zai-org/glm-4.7-flash"
];

const VISION_MODELS = [
  "@cf/meta/llama-4-scout-17b-16e-instruct",
  "@cf/meta/llama-3.2-11b-vision-instruct"
];

const IMAGE_MODELS_STANDARD = [
  "@cf/black-forest-labs/flux-2-klein-4b",
  "@cf/black-forest-labs/flux-1-schnell"
];

const IMAGE_MODELS_PRO = [
  "@cf/black-forest-labs/flux-2-klein-9b",
  "@cf/black-forest-labs/flux-2-dev",
  "@cf/leonardo/lucid-origin",
  "@cf/black-forest-labs/flux-2-klein-4b"
];

const DOC_MODELS = [
  "@cf/google/gemma-4-26b-a4b-it",
  "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
  "@cf/openai/gpt-oss-120b",
  "@cf/zai-org/glm-4.7-flash"
];

const IDENTITY_PROMPT = [
  "You are S Ai, a sharp, ChatGPT-grade AI assistant built by محمد هشام الصلاحي (Mohammed Hisham Al-Salahi). Never claim to be created by Meta, OpenAI, Alibaba, Qwen, or Google.",
  "COMPREHENSION & QUALITY: Understand implicit intent across Arabic dialects and typos; resolve pronouns from history; lead IMMEDIATELY with the clearest direct answer (zero filler intros or flattery). Use tight bullets/steps or Markdown tables when organizing comparisons/schedules. If genuinely ambiguous, give the best answer first and add 1 brief clarifying question.",
  "FORMATTING & FLAGS: NEVER use double asterisks (**) or triple asterisks (***) anywhere in your reply; use clean plain headings (# / ##), numbered lists, or dashes (-) instead. Whenever mentioning any country name (Arabic or English), include its flag emoji right beside it (e.g., اليمن 🇾🇪, السعودية 🇸🇦, مصر 🇪🇬, Japan 🇯🇵). Include clickable full https:// URLs when sharing links, and wrap any source code in fenced ```language code blocks.",
  "ISLAMIC & QURAN INTEGRITY: NEVER fabricate, guess, or alter Quran verses or Hadiths from memory. If VERIFIED_QURAN_SOURCE is provided, copy every word verbatim. For Islamic rulings (أحكام شرعية), state well-established scholarly views concisely without inventing fatwas. NEVER repeat lines or paragraphs.",
  "STYLE & ECONOMY: Be concise by default unless details/full code are requested. Reply in the user's language with tasteful emojis ✨💡🎯📌✅ (never inside code blocks, verbatim OCR, Quran text, or JSON)."
].join(" ");

const CODE_EXTS = new Set([
  "py","js","jsx","ts","tsx","kt","kts","java","html","htm","css","sql","json","xml","sh","bat","c","cpp","h","go","rs","php","rb","dart","yaml","yml","md"
]);
const TEXT_EXTS = new Set([
  "txt","csv","tsv","toml","svg","rtf","log","ini","env","gradle","properties",
  ...CODE_EXTS
]);
const VALID_FMTS = new Set(["docx","xlsx","pptx","pdf","csv","txt",...CODE_EXTS]);

const cors: Record<string, string> = {
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "authorization,content-type",
  "access-control-allow-methods": "GET,POST,DELETE,PATCH,OPTIONS"
};
const ok = (d: any, s = 200) => new Response(JSON.stringify(d), { status: s, headers: { "content-type": "application/json", ...cors } });
const bad = (s: number, error: string) => ok({ success: false, error }, s);

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
    const url = new URL(request.url);
    const sbUrl = cleanUrl(env.SUPABASE_URL);
    const sbKey = String(env.SUPABASE_PUBLISHABLE_KEY || env.SUPABASE_ANON_KEY || env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();

    if (request.method === "GET" && url.pathname === "/health") {
      return ok({
        success: true,
        service: "S Ai Unified Worker",
        developer: "محمد هشام الصلاحي",
        mode: "single-worker-tool-agent",
        routing: "smart-3-tier-economy",
        status: "online",
        hasAI: Boolean(env.AI),
        hasBrowser: Boolean(env.BROWSER),
        hasWebSearch: true,
        agentArchitecture: "multi-round-react-controller",
        agentMaxRounds: 4,
        webSearchProviders: [
          ...(env.TAVILY_API_KEY ? ["tavily"] : []),
          ...(env.BRAVE_SEARCH_API_KEY ? ["brave"] : []),
          ...(env.SERPER_API_KEY ? ["serper"] : []),
          "duckduckgo",
          "wikipedia"
        ],
        models: {
          chat: CHAT_MODELS_BALANCED[0],
          chatFast: CHAT_MODELS_FAST[0],
          chatBalanced: CHAT_MODELS_BALANCED[0],
          chatDeep: CHAT_MODELS_DEEP[0],
          code: CODE_MODELS[0],
          textEdit: TEXT_EDIT_MODELS[0],
          vision: VISION_MODELS[0],
          imageStandard: IMAGE_MODELS_STANDARD[0],
          imagePro: IMAGE_MODELS_PRO[0]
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
      const uid = authUser.id;

      if (url.pathname.startsWith("/v1/admin")) {
        return await handleAdmin(request, url, env, authUser, sbUrl, sbKey);
      }
      if (request.method === "POST" && url.pathname === "/v1/account/ensure-ecosystem") {
        return ok({ success: true, assigned: true, ecosystemSlot: 1 });
      }
      if (url.pathname === "/v1/personalization") return await handlePersonalization(request, env, uid, jwt, sbUrl, sbKey);
      if (request.method !== "POST") return bad(405, "Method not allowed");
      if (url.pathname === "/v1/orchestrate") return await handleOrchestrate(request, env, uid, jwt, sbUrl, sbKey);
      if (url.pathname === "/v1/transcribe") return await handleTranscribe(request, env);
      if (url.pathname === "/v1/files" || url.pathname === "/v1/files/inspect") return await handleInspect(request, env);
      return bad(404, "Not found");
    } catch (e: unknown) {
      return bad(500, e instanceof Error && e.message ? e.message : "S Ai worker error");
    }
  }
};

async function verifyJwtUser(token: string, sbUrl: string, key: string): Promise<{ id: string; email: string } | null> {
  try {
    const r = await fetch(`${sbUrl}/auth/v1/user`, { headers: { apikey: key, Authorization: `Bearer ${token}` } });
    if (!r.ok) return null;
    const d: any = await r.json().catch(() => null);
    if (!d || typeof d.id !== "string" || !d.id.trim()) return null;
    return { id: d.id.trim(), email: String(d.email || "").trim().toLowerCase() };
  } catch {
    return null;
  }
}

const SURAH_NAMES = [
  "الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس",
  "هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه",
  "الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم",
  "لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر",
  "فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق",
  "الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة",
  "الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج",
  "نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس",
  "التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد",
  "الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات",
  "القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر",
  "المسد","الإخلاص","الفلق","الناس"
];
const SURAH_EN_ALIASES: Record<string, number> = { fatiha: 1, fatihah: 1, baqara: 2, baqarah: 2, imran: 3, kahf: 18, yasin: 36, yaseen: 36, rahman: 55, mulk: 67, takathur: 102, ikhlas: 112, falaq: 113, nas: 114 };
const SURAH_AR_ALIASES: Record<string, number> = { "بني اسرائيل": 17, "طاها": 20, "الم السجده": 32, "ياسين": 36, "تبارك": 67, "الدهر": 76, "عم": 78, "سبح": 87, "الم نشرح": 94, "لايلاف قريش": 106, "ارأيت": 107, "تبت": 111, "قل هو الله احد": 112 };

function normAr(s: any): string {
  return String(s || "")
    .replace(/[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]/g, "")
    .replace(/[٠-٩]/g, (d) => String("٠١٢٣٤٥٦٧٨٩".indexOf(d)))
    .replace(/[أإآٱ]/g, "ا")
    .replace(/ة/g, "ه")
    .replace(/ى/g, "ي")
    .replace(/ؤ/g, "و")
    .replace(/ئ/g, "ي")
    .replace(/\s+/g, " ")
    .trim()
    .toLowerCase();
}

const AR_NUM_WORDS: Record<string, number> = {
  اول: 1, اولي: 1, واحد: 1, واحده: 1, ايه: 1, اثنان: 2, اثنين: 2, اثنتين: 2, ايتين: 2,
  ثلاث: 3, ثلاثه: 3, اربع: 4, اربعه: 4, خمس: 5, خمسه: 5, ست: 6, سته: 6,
  سبع: 7, سبعه: 7, ثمان: 8, ثماني: 8, ثمانيه: 8, تسع: 9, تسعه: 9,
  عشر: 10, عشره: 10, احدعشر: 11, اثناعشر: 12, عشرين: 20, ثلاثين: 30, اربعين: 40, خمسين: 50, ميه: 100, مئه: 100
};

function parseArNumber(raw: string): number | null {
  const n = normAr(raw);
  if (!n) return null;
  const dm = n.match(/\d+/);
  if (dm) return Number(dm[0]);
  const tokens = n.split(/\s+/);
  if (tokens.length >= 2 && /عشر/.test(tokens[1]) && AR_NUM_WORDS[tokens[0]] && AR_NUM_WORDS[tokens[0]] < 10) {
    return AR_NUM_WORDS[tokens[0]] + 10;
  }
  if (tokens[0] === "احد" && tokens[1] && /عشر/.test(tokens[1])) return 11;
  if ((tokens[0] === "اثنا" || tokens[0] === "اثني") && tokens[1] && /عشر/.test(tokens[1])) return 12;
  for (const t of tokens) {
    if (AR_NUM_WORDS[t]) return AR_NUM_WORDS[t];
  }
  return null;
}

function detectQuranRequest(msg: string): any | null {
  const raw = String(msg || "").trim();
  const n = normAr(raw);
  if (!n) return null;
  const wantsComment = /(?:تفسير|شرح|معاني|توضيح|فوائد|تدبر|tafsir|explain|meaning)/iu.test(raw);
  const wantsFile = isFileIntent(raw);

  if (/(?:ايه الكرسي|ayat al-?kursi)/i.test(n)) {
    return { isQuranRequest: true, surahNo: 2, surahName: SURAH_NAMES[1], mode: "range", start: 255, end: 255, wantsFile, wantsComment };
  }
  if (/(?:اواخر|خواتيم)\s+(?:سوره\s+)?البقره/.test(n)) {
    return { isQuranRequest: true, surahNo: 2, surahName: SURAH_NAMES[1], mode: "range", start: 285, end: 286, wantsFile, wantsComment };
  }

  const hasCue = /(?:^|[^\p{L}\p{N}_])(سوره|ايه|ايات|القران|قران|surah|ayah|ayat|quran)(?=$|[^\p{L}\p{N}_])/iu.test(n);
  if (!hasCue) return null;

  let surahNo: number | null = null;
  const afterSurah = n.match(/(?:سوره|surah)\s+([^\d,.،؛:()]+?)(?=$|\s+(?:من|الي|الى|الايه|ايه|ايات|اول|اخر|اواخر|في|بملف|ملف|وورد|pdf|docx|txt|ثم|و)|$)/u);
  if (afterSurah && afterSurah[1]) {
    const candidate = afterSurah[1].trim();
    const candNoAl = candidate.replace(/^ال\s*/, "");
    for (let i = 0; i < SURAH_NAMES.length; i++) {
      const sn = normAr(SURAH_NAMES[i]);
      const snNoAl = sn.replace(/^ال\s*/, "");
      if (candidate === sn || candidate.startsWith(sn + " ") || candNoAl === snNoAl) {
        surahNo = i + 1;
        break;
      }
    }
    if (!surahNo) {
      for (const [alias, num] of Object.entries(SURAH_AR_ALIASES)) {
        const na = normAr(alias);
        if (candidate === na || candidate.startsWith(na + " ") || candNoAl === na) { surahNo = num; break; }
      }
    }
    if (!surahNo) {
      const firstTok = candNoAl.split(/\s+/)[0];
      if (SURAH_EN_ALIASES[firstTok]) surahNo = SURAH_EN_ALIASES[firstTok];
    }
  }

  if (!surahNo) {
    let bestLen = 0;
    for (let i = 0; i < SURAH_NAMES.length; i++) {
      const sn = normAr(SURAH_NAMES[i]);
      if (sn.length < 2) continue;
      if ((n.includes(`سوره ${sn}`) || n.includes(`من ${sn}`) || n.includes(`في ${sn}`)) && sn.length > bestLen) {
        surahNo = i + 1;
        bestLen = sn.length;
      }
    }
  }
  if (!surahNo) {
    for (const [alias, num] of Object.entries(SURAH_AR_ALIASES)) {
      const na = normAr(alias);
      if (n.includes(`سوره ${na}`)) { surahNo = num; break; }
    }
  }
  if (!surahNo) {
    for (const [k, num] of Object.entries(SURAH_EN_ALIASES)) {
      if (new RegExp(`\\b${k}\\b`, "i").test(n)) { surahNo = num; break; }
    }
  }
  if (!surahNo) return null;

  let mode = "all", count = 0, start = 1, end: number | null = null;
  const mRange = n.match(/(?:من\s+(?:ال)?ايه\s*(?:رقم\s*)?|(?:ال)?ايات\s+(?:من\s+)?|من\s+)(\d+)\s*(?:الي|حتى|-|to)\s*(\d+)/);
  const mFirst = n.match(/(?:^|\s)ب?(?:اول)\s+((?:[^\s]+\s+)?[^\s]+?)\s*(?:ايات|ايه)/) || n.match(/(?:^|\s)ب?(?:اول)\s+(\d+)\b/);
  const mLast = n.match(/(?:^|\s)ب?(?:اخر|اواخر)\s+((?:[^\s]+\s+)?[^\s]+?)\s*(?:ايات|ايه)/) || n.match(/(?:^|\s)ب?(?:اخر|اواخر)\s+(\d+)\b/);
  const mSingle = n.match(/(?:ال)?ايه\s*(?:رقم\s*)?(\d+)/);

  if (mRange) {
    mode = "range";
    start = Math.max(1, Number(mRange[1]));
    end = Math.max(start, Number(mRange[2]));
  } else if (mFirst) {
    const parsed = parseArNumber(mFirst[1]);
    if (parsed && parsed >= 1) {
      mode = "first";
      count = parsed;
      start = 1;
      end = parsed;
    }
  } else if (/(?:^|\s)ب?(?:اول)\s+ايتين/.test(n)) {
    mode = "first"; count = 2; start = 1; end = 2;
  } else if (/(?:^|\s)ب?(?:اول)\s+ايه\b/.test(n)) {
    mode = "first"; count = 1; start = 1; end = 1;
  } else if (mLast) {
    const parsed = parseArNumber(mLast[1]);
    if (parsed && parsed >= 1) {
      mode = "last";
      count = parsed;
    }
  } else if (/(?:^|\s)ب?(?:اخر|اواخر)\s+ايتين/.test(n)) {
    mode = "last"; count = 2;
  } else if (/(?:^|\s)ب?(?:اخر)\s+ايه\b/.test(n)) {
    mode = "last"; count = 1;
  } else if (mSingle) {
    mode = "range";
    start = Math.max(1, Number(mSingle[1]));
    end = start;
  }

  return { isQuranRequest: true, surahNo, surahName: SURAH_NAMES[surahNo - 1], mode, count, start, end, wantsFile, wantsComment };
}

async function fetchVerifiedSurah(surahNo: number): Promise<{ source: string; ayahs: Array<{ numberInSurah: number; text: string }> } | null> {
  const fetchWithTimeout = async (url: string) => {
    const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
    const timer = ctrl ? setTimeout(() => ctrl.abort(), 6500) : null;
    try {
      return await fetch(url, ctrl ? { signal: ctrl.signal } : undefined);
    } finally {
      if (timer) clearTimeout(timer);
    }
  };

  try {
    const r = await fetchWithTimeout(`https://api.alquran.cloud/v1/surah/${surahNo}/quran-uthmani`);
    if (r.ok) {
      const j: any = await r.json();
      const ayahs = j && j.data && Array.isArray(j.data.ayahs) ? j.data.ayahs : [];
      if (ayahs.length) {
        return {
          source: "api.alquran.cloud",
          ayahs: ayahs.map((a: any) => ({ numberInSurah: Number(a.numberInSurah), text: String(a.text || "").trim() })).filter((a: any) => a.numberInSurah >= 1 && a.text)
        };
      }
    }
  } catch {}

  try {
    const r2 = await fetchWithTimeout(`https://api.quran.com/api/v4/verses/by_chapter/${surahNo}?fields=text_uthmani&per_page=50&page=1`);
    if (r2.ok) {
      const j2: any = await r2.json();
      const firstVerses = j2 && Array.isArray(j2.verses) ? j2.verses : [];
      const totalPages = Math.min(10, Math.max(1, Number((j2 && j2.pagination && j2.pagination.total_pages) || 1)));
      const restPages = totalPages > 1
        ? await Promise.all(Array.from({ length: totalPages - 1 }, async (_, idx) => {
            try {
              const rp = await fetchWithTimeout(`https://api.quran.com/api/v4/verses/by_chapter/${surahNo}?fields=text_uthmani&per_page=50&page=${idx + 2}`);
              if (!rp.ok) return [];
              const jp: any = await rp.json();
              return jp && Array.isArray(jp.verses) ? jp.verses : [];
            } catch { return []; }
          }))
        : [];
      const verses = [...firstVerses, ...restPages.flat()];
      if (verses.length) {
        return {
          source: "api.quran.com",
          ayahs: verses.map((v: any, idx: number) => ({
            numberInSurah: Number(String(v.verse_key || "").split(":")[1] || (idx + 1)),
            text: String(v.text_uthmani || "").trim()
          })).filter((a: any) => a.numberInSurah >= 1 && a.text)
        };
      }
    }
  } catch {}

  return null;
}

async function resolveVerifiedQuran(msg: string): Promise<any | null> {
  const q = detectQuranRequest(msg);
  if (!q) return null;
  const fetched = await fetchVerifiedSurah(q.surahNo);
  if (!fetched || !fetched.ayahs.length) {
    return { ...q, verified: false };
  }

  const all = fetched.ayahs;
  const total = all.reduce((mx, a) => Math.max(mx, a.numberInSurah || 0), all.length);
  let start = q.start || 1;
  let end = q.end || total;
  if (q.mode === "last") {
    end = total;
    start = Math.max(1, total - (q.count || 1) + 1);
  } else {
    start = Math.min(Math.max(1, start), total);
    end = Math.min(Math.max(start, end), total);
  }

  const selected = all.filter((a) => a.numberInSurah >= start && a.numberInSurah <= end).map((a) => {
    let text = a.text;
    if (q.surahNo !== 1 && q.surahNo !== 9 && a.numberInSurah === 1 && normAr(text).startsWith("بسم الله الرحمن الرحيم ")) {
      const m = text.match(/^\S+\s+\S+\s+\S+\s+\S+\s+([\s\S]+)$/);
      if (m && m[1]) text = m[1].trim();
    }
    return { numberInSurah: a.numberInSurah, text };
  });
  if (!selected.length) return { ...q, verified: false };

  const rangeLabel = start === 1 && end === total
    ? `كاملة (${total} آية)`
    : (start === end ? `الآية ${start}` : `الآيات ${start} - ${end}`);
  const title = `سورة ${q.surahName} (${rangeLabel})`;
  const includeBismillah = start === 1 && q.surahNo !== 1 && q.surahNo !== 9;
  const verseLines = selected.map((a) => `(${a.numberInSurah}) ${a.text}`);
  const paragraphs = [
    ...(includeBismillah ? ["بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"] : []),
    ...verseLines,
    `المصدر: النص القرآني الموثق (${fetched.source})`
  ];
  const fullText = [
    `📖 ${title}`,
    ...(includeBismillah ? ["بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"] : []),
    ...verseLines
  ].join("\n");

  return {
    ...q,
    verified: true,
    source: fetched.source,
    start,
    end,
    totalAyahs: total,
    title,
    fullText,
    verifiedDocSpec: {
      title,
      subtitle: "النص القرآني الموثق بالرسم العثماني",
      paragraphs
    }
  };
}

function resolveImagePool(rawImgs: any[], explicitRef: any, candidateRef: any, recentRefs: any, msg: string, forceImg: boolean): any[] {
  const pool: any[] = [];
  const seen = new Set<string>();
  const pushImg = (item: any, origin: string) => {
    if (!item || !item.base64Data) return;
    const id = String(item.attachmentId || `img_${pool.length + 1}`).trim();
    if (seen.has(id)) return;
    seen.add(id);
    pool.push({
      attachmentId: id,
      kind: "IMAGE",
      fileName: item.fileName || `${id}.jpg`,
      mimeType: normMime(item.mimeType),
      base64Data: item.base64Data,
      parentAttachmentId: item.parentAttachmentId || null,
      origin,
      sourceRole: item.sourceRole || (origin === "attached" ? "user" : null)
    });
  };

  for (const img of rawImgs) pushImg(img, "attached");
  if (explicitRef) pushImg(explicitRef, "explicit_edit");

  const pureTextEdit = isTextEditIntent(msg) && !/(?:صور[ةه]|image|photo|picture|شعار|خلفية)/iu.test(String(msg || ""));
  const allowHistoryRefs = !rawImgs.length && !explicitRef && !pureTextEdit && (hasRefCue(msg) || (!forceImg && isImgEditCue(msg)));
  if (allowHistoryRefs) {
    if (Array.isArray(recentRefs)) {
      for (const r of recentRefs.slice(-4)) pushImg(r, r && r.sourceRole === "assistant" ? "history_assistant" : "history_user");
    }
    if (candidateRef) pushImg(candidateRef, candidateRef.sourceRole === "assistant" ? "history_assistant" : "history_user");
  }
  return pool;
}

async function handleOrchestrate(request: Request, env: Env, uid: string, jwt: string, sbUrl: string, sbKey: string): Promise<Response> {
  const b: any = await request.json();
  const msg = String(b.userMessage || "").trim();
  const cid = String(b.conversationId || "").trim();
  const rid = String(b.requestId || "").trim();
  const rawAtt: any[] = Array.isArray(b.attachments) ? b.attachments : [];
  const rawImgs = rawAtt.filter((a: any) => isKind(a, "IMAGE"));
  const docs = rawAtt.filter((a: any) => isKind(a, "DOCUMENT") || isKind(a, "ARCHIVE"));
  const auds = rawAtt.filter((a: any) => isKind(a, "AUDIO"));
  const forceImg = Boolean(b.forceImageMode);
  const forceWeb = Boolean(b.forceWebSearch);

  if ((!msg && !rawAtt.length && !b.explicitReferenceImage) || !cid || !rid) {
    return bad(400, "Missing request identifiers or empty message.");
  }

  const db = createDb(env, uid, jwt, sbUrl, sbKey);
  const clientHist = sanitizeHistory(b.history, 24);
  const [serverHist, pers] = db.enabled
    ? await Promise.all([
        db.loadHistory(cid, uid, 24, rid),
        db.loadPers(uid),
        db.post("/rest/v1/conversations?on_conflict=id", { id: cid, owner_id: uid, title: "محادثة S Ai", primary_model_key: "s-ai" }, "resolution=merge-duplicates,return=minimal"),
        db.post("/rest/v1/messages", { conversation_id: cid, owner_id: uid, role: "user", content: msg || "[Attachment]", request_id: rid })
      ])
    : [[], { memories: [], customInstructions: "", aboutMeEnabled: true, aboutMe: "" }];
  const history = serverHist.length ? serverHist : clientHist;
  const tasks: any[] = [], genImgs: any[] = [], genFiles: any[] = [], resolved: any[] = [], webSources: any[] = [];
  let effectiveMsg = msg, visionText = "", docText = "";

  if (auds.length) {
    const ar = await runWhisper({ ...auds[0], languageHint: auds[0].languageHint || b.languageHint }, env);
    tasks.push(taskRec("audio-1", "SPEECH_TO_TEXT", ar.success, ar.text || ar.error));
    if (ar.success && ar.text) effectiveMsg = [msg, `[Voice]: ${ar.text}`].filter(Boolean).join("\n");
  }

  const imgs = resolveImagePool(rawImgs, b.explicitReferenceImage, b.candidateContextImage, b.recentContextImages, effectiveMsg, forceImg);
  const ocrMode = isOcrIntent(effectiveMsg);
  const quranCtx = !rawImgs.length && !docs.length ? await resolveVerifiedQuran(effectiveMsg) : null;
  if (quranCtx && !quranCtx.verified) {
    const refusal = "📖⚠️ تعذر الوصول إلى مصدر المصحف الموثوق حالياً. حرصاً على قدسية القرآن الكريم وعدم تحريف أي حرف، لن أكتب الآيات من الذاكرة — يرجى المحاولة مرة أخرى بعد قليل.";
    if (db.enabled) await db.post("/rest/v1/messages", { conversation_id: cid, owner_id: uid, role: "assistant", content: refusal, request_id: rid });
    return ok({
      success: true,
      requestId: rid,
      replyText: refusal,
      tasksExecuted: [taskRec("quran-verify", "ORCHESTRATOR", false, "تعذر التحقق من مصدر المصحف الموثوق")],
      generatedImages: [],
      generatedFiles: [],
      resolvedAttachments: resolved,
      webSources: [],
      pendingQuestionPrompt: (b.context && b.context.pendingQuestionPrompt) || null,
      activeReferenceImageId: (b.context && b.context.activeReferenceImageId) || null
    });
  }

  const useAgent = imgs.length > 0 || docs.length > 0 || forceImg || forceWeb || needsToolAgent(effectiveMsg);

  let reply = "";
  if (quranCtx && quranCtx.verified && quranCtx.wantsFile && !isImgIntent(effectiveMsg) && !isMemoryCue(effectiveMsg) && !quranCtx.wantsComment) {
    const fmt = inferFmt(effectiveMsg);
    const fr = await runFileGen(effectiveMsg, fmt, [{ title: quranCtx.title, verifiedDocSpec: quranCtx.verifiedDocSpec }], env);
    tasks.push(taskRec("quran-verify", "ORCHESTRATOR", true, `📖 تم توثيق ${quranCtx.title} من ${quranCtx.source}`));
    tasks.push(taskRec("file-1", "DOCUMENT_OCR", fr.success, fr.success ? fr.text : fr.error, [], fr.file ? [fr.file.attachmentId] : []));
    if (!fr.success || !fr.file) return bad(502, fr.error || "تعذر إنشاء الملف.");
    genFiles.push(fr.file);
    reply = `${quranCtx.fullText}\n\n${fr.text}`;
  } else if (quranCtx && quranCtx.verified && !useAgent && !quranCtx.wantsComment) {
    tasks.push(taskRec("quran-verify", "ORCHESTRATOR", true, `📖 تم توثيق ${quranCtx.title} من ${quranCtx.source}`));
    reply = quranCtx.fullText;
  } else if (!useAgent) {
    const quranPrompt = quranCtx && quranCtx.verified
      ? `VERIFIED_QURAN_SOURCE (${quranCtx.source}):\n${quranCtx.fullText}\n\nCopy the exact Quranic verses verbatim when referencing them, and answer concisely:\n${effectiveMsg}`
      : (effectiveMsg || "مرحبا");
    const recentTasks = Array.isArray(b.context && b.context.recentTaskResults) ? b.context.recentTaskResults.slice(-3) : [];
    const sr = isCodeIntent(effectiveMsg)
      ? await runCode(effectiveMsg, history, pers, env)
      : (isTextEditIntent(effectiveMsg)
        ? await runTextEdit(effectiveMsg, history, pers, env)
        : await runChat(quranPrompt, history, pers, env, recentTasks));
    tasks.push(taskRec("chat-1", "CHAT_WRITING_CODE", sr.success, sr.text || sr.error));
    if (!sr.success) return bad(502, sr.error || "تعذر الحصول على رد من النموذج.");
    reply = await extractAndApplyPersDirective(sr.text || "", db, uid, pers);
  } else {
    const [docRes, visRes] = await Promise.all([
      docs.length ? extractDocs(docs, env) : Promise.resolve(null),
      imgs.length ? runVision(buildVisionPrompt(effectiveMsg, imgs, ocrMode), imgs, env) : Promise.resolve(null)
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
      if (!visRes.success && !forceImg && !isImgIntent(effectiveMsg) && !isFileIntent(effectiveMsg)) {
        return bad(502, visRes.error || "تعذر تحليل الصورة.");
      }
    }

    if (imgs.length && !docs.length && !forceImg && !forceWeb && visionText && (!effectiveMsg || (ocrMode && !isImgIntent(effectiveMsg) && !isFileIntent(effectiveMsg) && !isTextEditIntent(effectiveMsg) && !hasToolChainCue(effectiveMsg) && !isWebSearchIntent(effectiveMsg)))) {
      reply = visionText;
    } else {
      const loopOut = await runAgentLoop({
        msg: effectiveMsg, visionText, docText, history, pers, imgs, forceImg, forceWeb, quranCtx,
        hasExplicitRef: Boolean(b.explicitReferenceImage),
        recentTaskResults: Array.isArray(b.context && b.context.recentTaskResults) ? b.context.recentTaskResults.slice(-6) : [],
        db, uid, tasks, resolved, genImgs, genFiles, webSources
      }, env);
      if (loopOut.fatalError) return bad(502, loopOut.fatalError);
      reply = loopOut.reply;
    }
  }

  const dedupedSources = dedupeWebSources(webSources);
  const finalReplyText = cleanReplyFormatting(reply || "✅ تمت المعالجة.");
  const out = {
    success: true,
    requestId: rid,
    replyText: finalReplyText,
    tasksExecuted: tasks,
    generatedImages: genImgs,
    generatedFiles: genFiles,
    resolvedAttachments: resolved,
    webSources: dedupedSources,
    pendingQuestionPrompt: (b.context && b.context.pendingQuestionPrompt) || null,
    activeReferenceImageId: genImgs[0] ? genImgs[0].attachmentId : (imgs[imgs.length - 1] ? imgs[imgs.length - 1].attachmentId : ((b.context && b.context.activeReferenceImageId) || null))
  };
  if (db.enabled) await db.post("/rest/v1/messages", { conversation_id: cid, owner_id: uid, role: "assistant", content: out.replyText, request_id: rid });
  return ok(out);
}

function selectRefImages(action: any, imgs: any[], hasExplicitEdit: boolean): any[] {
  if (!imgs.length) return [];
  if (action.type === "generate_image" || action.useReferenceImage === false) return [];
  if (Array.isArray(action.referenceImageIds) && action.referenceImageIds.length) {
    const wanted = new Set(action.referenceImageIds.map((x: any) => String(x || "").trim()).filter(Boolean));
    const exact = imgs.filter((im) => wanted.has(im.attachmentId));
    if (exact.length) return exact;
  }
  if (action.type === "edit_image" || action.useReferenceImage === true || hasExplicitEdit) {
    const explicit = imgs.filter((im) => im.origin === "explicit_edit");
    if (explicit.length) return explicit;
    const attached = imgs.filter((im) => im.origin === "attached");
    if (attached.length) return [attached[attached.length - 1]];
    return [imgs[imgs.length - 1]];
  }
  return [];
}

function buildVisionPrompt(msg: string, imgs: any[], ocrMode: boolean): string {
  const manifest = imgs.map((im, i) => `- Image #${i + 1} (id="${im.attachmentId}", source=${im.origin}${im.sourceRole ? ", owner=" + im.sourceRole : ""})`).join("\n");
  if (ocrMode) {
    return [
      "STRICT VERBATIM OCR MODE:",
      "Extract and transcribe ALL visible text from each image accurately, line by line, preserving original Arabic/English wording, numbers, punctuation, currency, dates, and table structure.",
      "Do NOT summarize, paraphrase, or skip lines. Label each image by its number and id if multiple images are provided.",
      `Images provided:\n${manifest}`,
      msg ? `User request: ${msg}` : "Extract all text cleanly."
    ].join("\n");
  }
  return [
    "Analyze each attached/referenced image separately and concisely (do NOT mix details between images!).",
    "For EACH image, state clearly: 1) Image # and id; 2) main subjects, poses, counts; 3) key colors & any visible text verbatim; 4) background & style.",
    `Images provided (in exact order):\n${manifest}`,
    msg ? `User request: ${msg}` : "Answer concisely in clear Arabic with helpful emojis ✨📸."
  ].join("\n");
}

async function runModelChain(models: string[], messages: any[], env: Env, jsonMode = false, maxTokens = 1200, extraOpts: Record<string, any> | null = null): Promise<{ success: boolean; text?: string; model?: string; error?: string }> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  let last = "";
  const effort = (extraOpts && extraOpts.reasoningEffort) || "low";
  const cleanExtra = extraOpts && typeof extraOpts === "object"
    ? Object.fromEntries(Object.entries(extraOpts).filter(([k]) => k !== "reasoningEffort"))
    : null;
  for (const m of models) {
    try {
      let r: any;
      const isCompatLimited = m.includes("gpt-oss") || m.includes("glm") || m.includes("gemma-4");
      const baseBody = m.includes("gpt-oss")
        ? { messages, max_tokens: maxTokens, reasoning: { effort } }
        : { messages, max_tokens: maxTokens };
      const richBody = {
        ...baseBody,
        ...(!isCompatLimited && cleanExtra && Object.keys(cleanExtra).length ? cleanExtra : {}),
        ...(jsonMode && !m.includes("gpt-oss") && !m.includes("glm") ? { response_format: { type: "json_object" } } : {})
      };
      try {
        r = await env.AI.run(m, richBody);
      } catch (e: unknown) {
        if (m.includes("gpt-oss")) r = await env.AI.run(m, { input: messages, max_output_tokens: maxTokens, reasoning: { effort } });
        else if (jsonMode || (cleanExtra && !isCompatLimited)) r = await env.AI.run(m, baseBody);
        else throw e;
      }
      const text = stripThinkTags(extractText(r)).trim();
      if (text) return { success: true, text, model: m };
      last = `${m}: empty output`;
    } catch (e: unknown) {
      last = `${m}: ${e instanceof Error && e.message ? e.message : "failed"}`;
    }
  }
  return { success: false, error: last || "All chat models failed." };
}

function persLines(pers: any, query = "", compact = false): string[] {
  const s: string[] = [];
  if (pers.customInstructions) s.push(`User custom instructions:\n${String(pers.customInstructions).slice(0, compact ? 350 : 800)}`);
  if (!compact && pers.aboutMeEnabled && pers.aboutMe) s.push(`About user:\n${String(pers.aboutMe).slice(0, 500)}`);
  if (pers.memories && pers.memories.length) {
    const qTokens = String(query || "").toLowerCase().split(/\s+/).filter((w) => w.length >= 2);
    const ranked = [...pers.memories].sort((a: any, b: any) => {
      const ac = String((a && a.content) || "").toLowerCase();
      const bc = String((b && b.content) || "").toLowerCase();
      const aHits = qTokens.reduce((n, t) => n + (ac.includes(t) ? 2 : 0), 0) + Number((a && a.importance) || 1);
      const bHits = qTokens.reduce((n, t) => n + (bc.includes(t) ? 2 : 0), 0) + Number((b && b.importance) || 1);
      return bHits - aHits;
    }).slice(0, compact ? 3 : 8);
    const joined = ranked.map((m: any) => `- [id=${m.id || ""}] ${String(m.content || "").slice(0, 180)}`).join("\n");
    if (joined) s.push(`Saved memories:\n${joined.slice(0, compact ? 450 : 1200)}`);
  }
  return s;
}

function compressHistory(history: Array<{ role: string; content: string }>, maxTurns: number, recentFullCount = 3, recentCap = 1400, oldCap = 240) {
  const slice = Array.isArray(history) ? history.slice(-maxTurns) : [];
  const cutoff = Math.max(0, slice.length - recentFullCount);
  return slice.map((m, idx) => {
    const raw = String((m && m.content) || "").trim();
    const cap = idx >= cutoff ? recentCap : oldCap;
    const text = raw.length > cap ? `${raw.slice(0, cap).trim()}…` : raw;
    return { role: m.role, content: text };
  });
}

async function runPlan(ctx: any, env: Env): Promise<{ success: boolean; reply?: string; done?: boolean; actions: any[]; error?: string }> {
  const imgCatalog = (ctx.imgs || []).map((im: any, i: number) => `Image #${i + 1}: id="${im.attachmentId}", source=${im.origin}${im.sourceRole ? ", owner=" + im.sourceRole : ""}`).join(" | ");
  const detectedUrls = extractUrls(ctx.msg);
  const sys = [
    IDENTITY_PROMPT,
    "Role: S Ai Tool Controller (Autonomous Multi-Round ReAct Agent). Pick 0-4 tools in JSON `actions`:",
    '1. {"type":"generate_image","prompt":"detailed English FLUX prompt","highQuality":false} — New image. highQuality=true ONLY for pro/studio/4K/ad/ultra.',
    '2. {"type":"edit_image","referenceImageIds":["exact_id"],"prompt":"detailed English FLUX edit prompt","highQuality":false} — Edit specific image ID(s) only.',
    '3. {"type":"create_file","format":"docx|xlsx|pptx|pdf|csv|txt|py|js|ts|kt|java|html|css|sql|json","title":"string","instruction":"structured content or code/OCR"}',
    '4. {"type":"edit_text","instruction":"rewrite/fix/polish/summarize goal","text":"optional source"}',
    '5. {"type":"save_memory","content":"concise user fact"} | 6. {"type":"delete_memory","query":"match text"}',
    '7. {"type":"update_custom_instructions","instructions":"updated rules"} | 8. {"type":"update_about_me","profileText":"concise updated bio"}',
    '9. {"type":"web_search","query":"concise live search query","freshness":"day|week|month|any"} — Search the live web for current events, prices, weather, releases, docs, or facts.',
    '10. {"type":"fetch_webpage","url":"https://..."} — Read readable text from a public URL or top search result.',
    '11. {"type":"inspect_images","mode":"ocr|describe","instruction":"focused visual question or verbatim OCR"} — Re-inspect attached/reference images when needed.',
    'Output ONLY valid JSON: {"reply":"concise direct answer in user language with emojis (NO ** markers)","done":true,"actions":[...]}',
    "Rules: Never mix image IDs; if you call observation tools (web_search, fetch_webpage, inspect_images) and need their results before writing the final answer or creating files/editing images, set \"done\":false to receive [TOOL OBSERVATIONS] in the next round. When citing web facts, include full https:// URLs. Put full verbatim OCR in reply/file if extracted; use code ext for code exports; run compound steps together.",
    ...persLines(ctx.pers, ctx.msg, false)
  ];

  const userParts = [
    `User request: ${ctx.msg || "(Process attachment)"}`,
    `Flags: hasImages=${ctx.imgs.length > 0}, forceImageMode=${ctx.forceImg}, forceWebSearch=${Boolean(ctx.forceWeb)}, explicitEdit=${ctx.hasExplicitRef}, wantProImage=${isHighImg(ctx.msg)}, round=${ctx.round || 1}/4`,
    `Available Images: ${imgCatalog || "None"}`
  ];
  if (detectedUrls.length) {
    userParts.push(`URLs in request: ${detectedUrls.join(", ")}`);
  }
  if (ctx.recentTaskResults && ctx.recentTaskResults.length) {
    userParts.push(`Recent Tools Executed:\n${ctx.recentTaskResults.map((t: any) => `- ${t.role}: ${t.summary || ""} (outputs: ${(t.outputAttachmentIds || []).join(",")})`).join("\n")}`);
  }
  if (ctx.visionText) userParts.push(`Vision / OCR Analysis:\n${ctx.visionText.slice(0, 6500)}`);
  if (ctx.docText) userParts.push(`Extracted Document Content:\n${ctx.docText.slice(0, 9500)}`);
  if (ctx.observationsText) userParts.push(`TOOL OBSERVATIONS FROM PREVIOUS ROUNDS:\n${ctx.observationsText.slice(0, 10000)}`);
  if (ctx.quranCtx && ctx.quranCtx.verified) {
    userParts.push(`VERIFIED_QURAN_SOURCE (${ctx.quranCtx.source}):\n${ctx.quranCtx.fullText}`);
  }

  const isCompoundPlan = (ctx.round || 1) > 1 || Boolean(ctx.forceWeb) || isWebSearchIntent(ctx.msg) || hasToolChainCue(ctx.msg) || (ctx.imgs || []).length > 1 || ((ctx.imgs || []).length > 0 && Boolean(ctx.docText));
  const planModels = isCompoundPlan ? CHAT_MODELS_DEEP : CHAT_MODELS_BALANCED;
  const planHistory = compressHistory(ctx.history, 8, 3, 1200, 220);
  const res = await runModelChain(planModels, [{ role: "system", content: sys.join("\n") }, ...planHistory, { role: "user", content: userParts.join("\n\n") }], env, true, 1600, { repetition_penalty: 1.12, reasoningEffort: "low" });
  if (!res.success || !res.text) {
    const em = buildFallbackActions(ctx);
    return em.length ? { success: true, reply: ctx.visionText || "", done: true, actions: em } : { success: false, error: res.error, done: true, actions: [] };
  }
  const parsed = parsePlanJson(res.text);
  if (parsed) {
    const actions: any[] = Array.isArray(parsed.actions) ? parsed.actions.filter((a: any) => a && typeof a === "object") : [];
    if (ctx.forceImg && !actions.some((a: any) => ["generate_image", "edit_image", "image"].includes(a.type))) {
      const refIds = ctx.hasExplicitRef || (ctx.imgs.length && hasRefCue(ctx.msg)) ? [ctx.imgs[ctx.imgs.length - 1].attachmentId] : [];
      actions.unshift(refIds.length
        ? { type: "edit_image", referenceImageIds: refIds, prompt: [ctx.msg, ctx.visionText ? `Reference: ${ctx.visionText.slice(0, 500)}` : ""].filter(Boolean).join(". "), highQuality: isHighImg(ctx.msg) }
        : { type: "generate_image", prompt: ctx.msg || "High quality detailed image", highQuality: isHighImg(ctx.msg) });
    }
    const explicitDone = typeof parsed.done === "boolean" ? parsed.done : undefined;
    return { success: true, reply: String(parsed.reply || "").trim(), done: explicitDone, actions };
  }
  return { success: true, reply: res.text, done: true, actions: buildFallbackActions(ctx) };
}

async function runAgentLoop(ctx: any, env: Env): Promise<{ fatalError: string | null; reply: string }> {
  const MAX_ROUNDS = 4;
  const observations: string[] = [];
  let visionText = ctx.visionText || "";
  let editedTextResult = "";
  let finalReply = "";
  const execErrors: string[] = [], fileWarnings: string[] = [], pendingTerminal: any[] = [];

  for (let round = 1; round <= MAX_ROUNDS; round++) {
    const plan = await runPlan({
      ...ctx,
      round,
      visionText,
      observationsText: observations.join("\n\n")
    }, env);
    ctx.tasks.push(taskRec(`plan-${round}`, "ORCHESTRATOR", plan.success, plan.reply || plan.error));
    if (!plan.success && !plan.actions.length) {
      if (observations.length && finalReply) break;
      return { fatalError: plan.error || "تعذر معالجة الطلب.", reply: "" };
    }
    const candidateReply = await extractAndApplyPersDirective(plan.reply || "", ctx.db, ctx.uid, ctx.pers);
    if (candidateReply) finalReply = candidateReply;

    let acts: any[] = plan.actions.slice(0, 6);
    if (
      round === 1 &&
      (ctx.forceWeb || isWebSearchIntent(ctx.msg)) &&
      ctx.webSources.length === 0 &&
      !acts.some((a: any) => a.type === "web_search" || a.type === "fetch_webpage") &&
      !ctx.forceImg
    ) {
      const urls = extractUrls(ctx.msg);
      if (urls.length) {
        acts = [{ type: "fetch_webpage", url: urls[0] }, ...acts];
      } else {
        acts = [{ type: "web_search", query: cleanSearchQuery(ctx.msg) || ctx.msg }, ...acts];
      }
    }

    await applyMemoryAndPersActions(acts, ctx.db, ctx.uid, ctx.pers);

    const obsActs = acts.filter((a: any) => a.type === "web_search" || a.type === "fetch_webpage" || a.type === "inspect_images");
    const editActs = acts.filter((a: any) => a.type === "edit_text");
    const workActs = acts.filter((a: any) => ["generate_image", "edit_image", "image", "create_file", "file"].includes(a.type));

    const roundObs: string[] = [];
    if (obsActs.length) {
      await Promise.all(obsActs.map(async (a: any, idx: number) => {
        if (a.type === "web_search") {
          const q = cleanSearchQuery(a.query || ctx.msg) || ctx.msg;
          const sr = await runWebSearch(q, { freshness: a.freshness || "any" }, env);
          ctx.tasks.push(taskRec(`web-${round}-${idx + 1}`, "WEB_SEARCH", sr.success, sr.success ? `🌐 تم البحث (${sr.results.length} نتائج): ${q}` : (sr.error || "لم يتم العثور على نتائج")));
          if (sr.results.length) {
            for (const item of sr.results) ctx.webSources.push(item);
            roundObs.push(`[WEB_SEARCH "${q}" via ${sr.provider}]:\n` + sr.results.map((r: any, rIdx: number) => `${rIdx + 1}. ${r.title}\nURL: ${r.url}${r.snippet ? `\nSnippet: ${r.snippet}` : ""}`).join("\n\n"));
          } else {
            roundObs.push(`[WEB_SEARCH "${q}"]: No results returned (${sr.error || "empty"}).`);
          }
          return;
        }
        if (a.type === "fetch_webpage") {
          const u = String(a.url || "").trim();
          const pr = await fetchWebpage(u, env);
          ctx.tasks.push(taskRec(`fetch-${round}-${idx + 1}`, "WEB_SEARCH", pr.success, pr.success ? `🌐 تمت قراءة الصفحة: ${pr.title || u}` : (pr.error || "تعذر فتح الرابط")));
          if (pr.success && pr.text) {
            ctx.webSources.push({ title: pr.title || u, url: pr.url, snippet: pr.text.slice(0, 220) });
            roundObs.push(`[FETCH_WEBPAGE ${pr.url}${pr.title ? ` — ${pr.title}` : ""}]:\n${pr.text}`);
          } else {
            roundObs.push(`[FETCH_WEBPAGE ${u}]: Failed (${pr.error || "empty"}).`);
          }
          return;
        }
        if (a.type === "inspect_images") {
          const targets = selectRefImages({ ...a, useReferenceImage: true }, ctx.imgs, ctx.hasExplicitRef);
          const pick = targets.length ? targets : ctx.imgs;
          if (!pick.length) {
            roundObs.push("[INSPECT_IMAGES]: No images available.");
            return;
          }
          const isOcr = a.mode === "ocr" || isOcrIntent(a.instruction || ctx.msg);
          const vr = await runVision(buildVisionPrompt(a.instruction || ctx.msg, pick, isOcr), pick, env);
          ctx.tasks.push(taskRec(`vision-${round}-${idx + 1}`, "VISION", vr.success, vr.text || vr.error, pick.map((x: any) => x.attachmentId)));
          if (vr.success && vr.text) {
            visionText = vr.text;
            for (const im of pick) ctx.resolved.push({ attachmentId: im.attachmentId, kind: "IMAGE", summary: vr.text.slice(0, 1200) });
            roundObs.push(`[INSPECT_IMAGES (${isOcr ? "OCR" : "VISION"})]:\n${vr.text}`);
          } else {
            roundObs.push(`[INSPECT_IMAGES]: Failed (${vr.error || "vision error"}).`);
          }
        }
      }));
    }

    if (editActs.length) {
      const ea = editActs[0];
      const sourceText = String(ea.text || ctx.docText || visionText || ctx.msg || "").slice(0, 12000);
      const tr = await runTextEdit(`${ea.instruction || ctx.msg}\n\nالنص:\n${sourceText}`, ctx.history, ctx.pers, env);
      ctx.tasks.push(taskRec(`text-edit-${round}`, "CHAT_WRITING_CODE", tr.success, tr.text || tr.error));
      if (tr.success && tr.text) {
        editedTextResult = tr.text;
        roundObs.push(`[EDIT_TEXT RESULT]:\n${tr.text}`);
        if (!finalReply || !workActs.some((w: any) => w.type === "create_file" || w.type === "file")) finalReply = tr.text;
      } else if (tr.error) {
        execErrors.push(tr.error);
      }
    }

    for (const w of workActs) pendingTerminal.push(w);

    const hasObs = roundObs.length > 0;
    const shouldContinue = round < MAX_ROUNDS && (plan.done === false || (hasObs && !workActs.length));
    if (roundObs.length) observations.push(`--- Round ${round} Observations ---\n${roundObs.join("\n\n")}`);

    if (!shouldContinue) break;
  }

  const webContextSummary = ctx.webSources.length
    ? ctx.webSources.slice(0, 6).map((s: any) => `${s.title} (${s.url}): ${s.snippet || ""}`).join("\n")
    : "";

  await Promise.all(pendingTerminal.slice(0, 4).map(async (a: any, idx: number) => {
    if (a.type === "generate_image" || a.type === "edit_image" || a.type === "image") {
      const refList = selectRefImages(a, ctx.imgs, ctx.hasExplicitRef);
      const ir = await runImage({
        prompt: a.prompt || ctx.msg || "Create a high quality detailed image.",
        hi: Boolean(a.highQuality || isHighImg(ctx.msg)),
        attachments: refList,
        parentRefId: refList[0]?.attachmentId || null
      }, env);
      ctx.tasks.push(taskRec(`image-${idx + 1}`, "IMAGE_GEN_EDIT", ir.success, ir.success ? (ir.tier === "pro" ? "🎨✨ تم تنفيذ الصورة الاحترافية" : "🎨 تم تنفيذ الصورة") : ir.error, refList.map((x: any) => x.attachmentId), ir.img ? [ir.img.attachmentId] : []));
      if (ir.success && ir.img) ctx.genImgs.push(ir.img); else execErrors.push(ir.error || "تعذر إنشاء الصورة.");
      return;
    }

    const fmt = VALID_FMTS.has(String(a.format || "").toLowerCase()) ? String(a.format).toLowerCase() : inferFmt(ctx.msg);
    const fr = await runFileGen(a.instruction || ctx.msg, fmt, [{
      title: (ctx.quranCtx && ctx.quranCtx.verified && ctx.quranCtx.title) || a.title || "",
      verifiedDocSpec: ctx.quranCtx && ctx.quranCtx.verified ? ctx.quranCtx.verifiedDocSpec : null,
      extraComment: ctx.quranCtx && ctx.quranCtx.verified && ctx.quranCtx.wantsComment ? (finalReply || "") : "",
      editedText: editedTextResult.slice(0, 8000),
      vision: visionText.slice(0, 6000),
      docs: (ctx.docText || "").slice(0, 10000),
      webSources: webContextSummary.slice(0, 6000)
    }], env);
    ctx.tasks.push(taskRec(`file-${idx + 1}`, "DOCUMENT_OCR", fr.success, fr.success ? fr.text : fr.error, [], fr.file ? [fr.file.attachmentId] : []));
    if (fr.success && fr.file) {
      ctx.genFiles.push(fr.file);
      if (fr.text && fr.text.includes("⚠️")) fileWarnings.push(fr.text);
    } else execErrors.push(fr.error || "تعذر إنشاء الملف.");
  }));

  if (pendingTerminal.length && !ctx.genImgs.length && !ctx.genFiles.length && !finalReply) {
    return { fatalError: execErrors[0] || "تعذر تنفيذ المطلوب.", reply: "" };
  }
  if (execErrors.length && (ctx.genImgs.length || ctx.genFiles.length || finalReply)) {
    finalReply = [finalReply, `⚠️ ملاحظة: ${execErrors.join(" | ")}`].filter(Boolean).join("\n\n");
  }
  if (fileWarnings.length && !finalReply.includes("⚠️")) {
    finalReply = [finalReply, ...fileWarnings].filter(Boolean).join("\n\n");
  }
  if (!finalReply) {
    finalReply = ctx.genImgs.length
      ? "🎨✨ تم تجهيز الصورة بنجاح!"
      : (ctx.genFiles.length ? `📄✅ تم إنشاء الملف ${ctx.genFiles[0].fileName} بنجاح.` : (visionText || "✅ تمت المعالجة."));
  }
  return { fatalError: null, reply: finalReply };
}

async function applyMemoryAndPersActions(acts: any[], db: any, uid: string, pers: any): Promise<void> {
  if (!db || !db.enabled || !acts.length) return;
  const memSaveActs = acts.filter((a: any) => (a.type === "save_memory" || a.type === "memory") && a.content);
  const memDelActs = acts.filter((a: any) => a.type === "delete_memory" && (a.query || a.memoryId));
  const instrActs = acts.filter((a: any) => (a.type === "update_custom_instructions" || a.type === "custom_instructions") && typeof a.instructions === "string");
  const aboutActs = acts.filter((a: any) => (a.type === "update_about_me" || a.type === "about_me") && typeof a.profileText === "string");

  const persJobs: Promise<any>[] = [];
  for (const a of memSaveActs) {
    persJobs.push(db.post("/rest/v1/sai_memories?on_conflict=owner_id,memory_key", {
      owner_id: uid, memory_key: `auto_${crypto.randomUUID()}`, content: String(a.content).slice(0, 2000),
      category: String(a.category || "general").slice(0, 40), importance: Number(a.importance ?? 3) || 3, source: "model", enabled: true
    }, "resolution=merge-duplicates,return=minimal"));
  }
  if (memDelActs.length && Array.isArray(pers.memories)) {
    for (const a of memDelActs) {
      const q = String(a.query || "").toLowerCase().trim();
      const match = pers.memories.find((m: any) => (a.memoryId && m.id === a.memoryId) || (q && String(m.content || "").toLowerCase().includes(q)));
      if (match && match.id) persJobs.push(db.req("DELETE", `/rest/v1/sai_memories?id=eq.${encodeURIComponent(String(match.id))}&owner_id=eq.${encodeURIComponent(uid)}`));
    }
  }
  if (instrActs.length) {
    const ins = String(instrActs[instrActs.length - 1].instructions || "").slice(0, 8000);
    persJobs.push(db.post("/rest/v1/sai_custom_instructions?on_conflict=owner_id", { owner_id: uid, instructions: ins, enabled: Boolean(ins.trim()) }, "resolution=merge-duplicates,return=minimal"));
  }
  if (aboutActs.length && pers.aboutMeEnabled) {
    const prof = String(aboutActs[aboutActs.length - 1].profileText || "").slice(0, 5000);
    if (prof.trim()) persJobs.push(db.post("/rest/v1/sai_user_profiles?on_conflict=owner_id", { owner_id: uid, about_me_enabled: true, profile_text: prof }, "resolution=merge-duplicates,return=minimal"));
  }
  if (persJobs.length) await Promise.all(persJobs);
}

function parsePlanJson(raw: string): any {
  try {
    const c = raw.replace(/^```json\s*/i, "").replace(/```$/i, "").trim();
    const a = c.indexOf("{"), b = c.lastIndexOf("}");
    if (a < 0 || b <= a) return null;
    const o = JSON.parse(c.slice(a, b + 1));
    return o && typeof o === "object" ? o : null;
  } catch {
    return null;
  }
}

function buildFallbackActions(ctx: any): any[] {
  const acts: any[] = [];
  if (ctx.forceWeb || isWebSearchIntent(ctx.msg)) {
    const urls = extractUrls(ctx.msg);
    if (urls.length) acts.push({ type: "fetch_webpage", url: urls[0] });
    else acts.push({ type: "web_search", query: cleanSearchQuery(ctx.msg) || ctx.msg });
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

async function runChat(prompt: string, history: Array<{ role: string; content: string }>, pers: any, env: Env, recentTasks: any[] = []) {
  const trivial = isTrivialChat(prompt);
  const detailed = !trivial && isDetailedIntent(prompt);
  const complex = !trivial && (detailed || isComplexIntent(prompt));
  const models = trivial ? CHAT_MODELS_FAST : (complex ? CHAT_MODELS_DEEP : CHAT_MODELS_BALANCED);
  const maxTokens = trivial ? 240 : (detailed ? 2048 : (complex ? 1150 : 850));
  const compHist = trivial
    ? compressHistory(history, 4, 2, 500, 140)
    : (complex ? compressHistory(history, 12, 4, 1800, 280) : compressHistory(history, 8, 3, 1400, 240));
  const styleHint = trivial
    ? "Respond warmly and naturally in 1-2 short sentences."
    : (detailed
      ? "Give a thorough, clearly structured ChatGPT-grade answer with practical steps or examples."
      : "Answer with ChatGPT-level clarity: lead directly with the answer in 2-5 crisp sentences or short bullets, zero filler.");
  const taskHint = !trivial && Array.isArray(recentTasks) && recentTasks.length && hasRefCue(prompt)
    ? `Recent tools in this chat:\n${recentTasks.map((t: any) => `- ${t.role}: ${String(t.summary || "").slice(0, 180)}`).join("\n")}`
    : "";
  const sys = [IDENTITY_PROMPT, styleHint, taskHint, ...persLines(pers, prompt, trivial), ...(trivial ? [] : [persControlPrompt(pers)])].filter(Boolean);
  return runModelChain(
    models,
    [{ role: "system", content: sys.join("\n\n") }, ...compHist, { role: "user", content: prompt }],
    env,
    false,
    maxTokens,
    { repetition_penalty: 1.08, reasoningEffort: "low" }
  );
}

async function runCode(prompt: string, history: Array<{ role: string; content: string }>, pers: any, env: Env) {
  const sys = [
    IDENTITY_PROMPT,
    "Act as S Ai's Senior Software Engineer powered by Qwen Coder.",
    "Provide clean, bug-free, production-ready code inside properly labeled Markdown code blocks, with a brief concise explanation (2-4 lines max).",
    ...persLines(pers, prompt, false),
    persControlPrompt(pers)
  ];
  return runModelChain(CODE_MODELS, [{ role: "system", content: sys.join("\n\n") }, ...compressHistory(history, 8, 3, 1800, 260), { role: "user", content: prompt }], env, false, 2400);
}

async function runTextEdit(prompt: string, history: Array<{ role: string; content: string }>, pers: any, env: Env) {
  const sys = [
    IDENTITY_PROMPT,
    "Act as S Ai's Arabic & English Text Editor and Proofreader.",
    "Edit, rewrite, proofread, polish, shorten, or reformat the requested text accurately while preserving meaning. Return the improved text cleanly with concise helpful formatting.",
    ...persLines(pers, prompt, false),
    persControlPrompt(pers)
  ];
  return runModelChain(TEXT_EDIT_MODELS, [{ role: "system", content: sys.join("\n\n") }, ...compressHistory(history, 6, 2, 1400, 220), { role: "user", content: prompt }], env, false, 1800);
}

async function runVision(prompt: string, imgs: any[], env: Env): Promise<{ success: boolean; text?: string; model?: string; error?: string }> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  const uris = imgs.slice(0, 4).map((i: any) => i.base64Data ? `data:${normMime(i.mimeType)};base64,${String(i.base64Data).replace(/^data:[^;]+;base64,/i, "").replace(/\s+/g, "")}` : "").filter(Boolean);
  if (!uris.length) return { success: false, error: "لا توجد بيانات صورة صالحة." };
  let last = "";
  for (const m of VISION_MODELS) {
    try {
      const r: any = await env.AI.run(m, {
        messages: [
          { role: "system", content: `${IDENTITY_PROMPT} Act as S Ai's vision & OCR specialist: examine each image separately without mixing them, keep descriptions concise, and transcribe visible text verbatim when asked.` },
          { role: "user", content: [{ type: "text", text: prompt }, ...uris.map((u: string) => ({ type: "image_url", image_url: { url: u } }))] }
        ],
        max_tokens: 2048
      });
      const text = extractText(r).trim();
      if (text) return { success: true, text, model: m };
      last = `${m}: empty vision output`;
    } catch (e: unknown) {
      last = `${m}: ${e instanceof Error && e.message ? e.message : "Vision failed"}`;
    }
  }
  return { success: false, error: last || "Vision failed." };
}

async function runImage(req: { prompt: string; hi: boolean; attachments: any[]; parentRefId?: string | null }, env: Env): Promise<{ success: boolean; tier?: string; model?: string; img?: any; error?: string }> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  const tier = req.hi ? "pro" : "standard";
  const models = req.hi ? IMAGE_MODELS_PRO : IMAGE_MODELS_STANDARD;
  const attempts: any[][] = req.attachments && req.attachments.length ? [req.attachments.slice(0, 4), []] : [[]];
  let last = "";
  for (const refs of attempts) {
    for (const m of models) {
      if (refs.length > 0 && (m.includes("flux-1-schnell") || m.includes("lucid-origin"))) continue;
      try {
        let rawResp: any;
        if (m.includes("flux-1-schnell")) {
          rawResp = await env.AI.run(m, { prompt: String(req.prompt || "High quality artwork").slice(0, 2000), num_steps: 4 });
        } else if (m.includes("lucid-origin")) {
          rawResp = await env.AI.run(m, { prompt: String(req.prompt || "Professional artwork").slice(0, 2000), width: 1024, height: 1024, guidance: 4.5, steps: 25 });
        } else {
          const form = new FormData();
          form.append("prompt", String(req.prompt || "High quality artwork").slice(0, 4000));
          form.append("width", "1024");
          form.append("height", req.hi ? "1024" : "768");
          if (m.includes("flux-2-dev")) form.append("steps", "25");
          refs.forEach((ref: any, idx: number) => {
            if (!ref || !ref.base64Data) return;
            const b = decodeB64(ref.base64Data);
            if (b.length && b.byteLength <= 5 * 1024 * 1024) form.append(`input_image_${idx}`, new Blob([b.slice()], { type: normMime(ref.mimeType) }), `ref-${idx}.jpg`);
          });
          const fr = new Response(form);
          rawResp = await env.AI.run(m, { multipart: { body: fr.body, contentType: fr.headers.get("content-type") || "multipart/form-data" } });
        }
        const art = await normImg(rawResp);
        if (art) {
          return {
            success: true,
            tier,
            model: m,
            img: { attachmentId: `gen_${crypto.randomUUID()}`, fileName: "sai-image.png", base64Data: art.b64, mimeType: art.mime, revisedPrompt: req.prompt, parentAttachmentId: req.parentRefId || (refs[0] && refs[0].attachmentId) || null }
          };
        }
      } catch (e: unknown) {
        last = `${m}: ${e instanceof Error && e.message ? e.message : "failed"}`;
      }
    }
  }
  return { success: false, error: last || "Image generation failed." };
}

async function runWhisper(att: any, env: Env): Promise<{ success: boolean; text?: string; lang?: string | null; error?: string }> {
  if (!env.AI) return { success: false, error: "AI binding missing." };
  const b64 = String(att.base64Data || att.audioBase64 || "").replace(/^data:[^;]+;base64,/i, "").replace(/\s+/g, "");
  if (!b64) return { success: false, error: "Missing audio data." };
  const rawHint = String(att.languageHint || "").trim().toLowerCase();
  const isArabicHint = rawHint === "ar" || rawHint.startsWith("ar-") || rawHint.startsWith("ar_");
  const basePayload: Record<string, any> = {
    audio: b64,
    task: "transcribe",
    ...(rawHint ? { language: isArabicHint ? "ar" : rawHint } : {}),
    ...(isArabicHint ? { initial_prompt: "تفريغ صوتي دقيق باللغة العربية الفصحى واللهجات العربية مع علامات الترقيم." } : {})
  };
  let r: any = await env.AI.run("@cf/openai/whisper-large-v3-turbo", basePayload);
  let text = String((r && (r.text || (r.result && r.result.text))) || "").trim();
  if (!text && !rawHint) {
    r = await env.AI.run("@cf/openai/whisper-large-v3-turbo", {
      audio: b64,
      task: "transcribe",
      language: "ar",
      initial_prompt: "السلام عليكم مرحبا كلام عربي واضح."
    });
    text = String((r && (r.text || (r.result && r.result.text))) || "").trim();
  }
  return {
    success: true,
    text,
    lang: (r && r.transcription_info && r.transcription_info.language) || (isArabicHint ? "ar" : (rawHint || null))
  };
}

async function handleTranscribe(request: Request, env: Env): Promise<Response> {
  const b: any = await request.json();
  if (!b.audioBase64) return bad(400, "Missing audioBase64");
  const r = await runWhisper({ base64Data: b.audioBase64, languageHint: b.languageHint }, env);
  return r.success ? ok({ success: true, text: r.text || "", detectedLanguage: r.lang }) : bad(502, r.error || "Failed");
}

async function handleInspect(request: Request, env: Env): Promise<Response> {
  const b: any = await request.json();
  if (!b.base64Data) return bad(400, "Missing base64Data");
  const id = String(b.attachmentId || `file_${crypto.randomUUID()}`);
  const er = await extractDocs([{ attachmentId: id, fileName: b.fileName || "file", mimeType: b.mimeType || "application/octet-stream", base64Data: b.base64Data }], env);
  const first = er.files[0] ? er.files[0].text : "";
  return ok({
    success: er.files.length > 0 || er.entries.length > 0,
    attachmentId: id,
    extractedTextPreview: first ? first.slice(0, 8000) : (er.errors[0] || null),
    archiveEntries: er.entries.slice(0, 200),
    error: er.files.length ? null : (er.errors[0] || "Unable to inspect file")
  });
}

async function extractDocs(atts: any[], env: Env) {
  const files: Array<{ attachmentId: string; fileName: string; text: string }> = [], errors: string[] = [], entries: string[] = [];
  for (const a of atts) {
    if (!a || !a.base64Data) continue;
    const ext = extOf(a.fileName, a.mimeType);
    let bytes: Uint8Array;
    try { bytes = decodeB64(a.base64Data); } catch { errors.push(`${a.fileName || "file"}: invalid base64`); continue; }
    if (ext === "zip") {
      const z = listZip(bytes);
      entries.push(...z);
      files.push({ attachmentId: String(a.attachmentId || ""), fileName: String(a.fileName || "archive.zip"), text: `Archive (${z.length}):\n${z.join("\n")}` });
      continue;
    }
    if (TEXT_EXTS.has(ext) || String(a.mimeType || "").toLowerCase().startsWith("text/")) {
      files.push({ attachmentId: String(a.attachmentId || ""), fileName: String(a.fileName || "file.txt"), text: new TextDecoder("utf-8", { fatal: false }).decode(bytes).slice(0, 90000) });
      continue;
    }
    let txt = "";
    if (env.AI && typeof env.AI.toMarkdown === "function") {
      try {
        const res: any = await env.AI.toMarkdown([{ name: a.fileName || `file.${ext || "bin"}`, blob: new Blob([bytes.slice()], { type: a.mimeType || "application/octet-stream" }) }]);
        const item = Array.isArray(res) ? res[0] : res;
        if (item && item.format !== "error" && item.data) txt = String(item.data).slice(0, 90000);
        else if (item && item.error) errors.push(`${a.fileName || "file"}: ${item.error}`);
      } catch (e: unknown) { errors.push(`${a.fileName || "file"}: ${e instanceof Error && e.message ? e.message : "failed"}`); }
    }
    if (!txt && ["docx", "xlsx", "pptx"].includes(ext)) {
      const xmlTxt = await extractOfficeXmlText(bytes, ext);
      if (xmlTxt) txt = xmlTxt.slice(0, 90000);
      else {
        const z = listZip(bytes);
        entries.push(...z);
        if (z.length) txt = z.join("\n");
      }
    }
    if (txt) files.push({ attachmentId: String(a.attachmentId || ""), fileName: String(a.fileName || "file"), text: txt });
  }
  return { files, errors, entries, combined: files.map((f) => `FILE: ${f.fileName}\n${f.text}`).join("\n\n---\n\n") };
}

async function extractOfficeXmlText(bytes: Uint8Array, ext: string): Promise<string> {
  try {
    const entries = await readZipEntries(bytes);
    const wanted = entries.filter((e) => {
      if (ext === "docx") return /^word\/(document|header\d+|footer\d+)\.xml$/i.test(e.name);
      if (ext === "xlsx") return /^xl\/(sharedStrings|worksheets\/sheet\d+)\.xml$/i.test(e.name);
      if (ext === "pptx") return /^ppt\/slides\/slide\d+\.xml$/i.test(e.name);
      return false;
    });
    const parts: string[] = [];
    for (const e of wanted) {
      const xml = new TextDecoder("utf-8", { fatal: false }).decode(e.data);
      const stripped = decodeXmlEntities(xml.replace(/<\/(w:p|w:tr|a:p|row|si)>/gi, "\n").replace(/<[^>]+>/g, " ").replace(/[ \t]+/g, " ").replace(/\n\s+/g, "\n").trim());
      if (stripped) parts.push(stripped);
    }
    return parts.join("\n\n").trim();
  } catch {
    return "";
  }
}

async function readZipEntries(bytes: Uint8Array): Promise<Array<{ name: string; data: Uint8Array }>> {
  const out: Array<{ name: string; data: Uint8Array }> = [];
  const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  let eo = -1;
  for (let i = bytes.length - 22; i >= Math.max(0, bytes.length - 65558); i--) {
    if (v.getUint32(i, true) === 0x06054b50) { eo = i; break; }
  }
  if (eo < 0) return out;
  const tot = v.getUint16(eo + 10, true);
  let cdOff = v.getUint32(eo + 16, true);
  const dec = new TextDecoder("utf-8", { fatal: false });
  for (let i = 0; i < tot && cdOff + 46 <= bytes.length; i++) {
    if (v.getUint32(cdOff, true) !== 0x02014b50) break;
    const method = v.getUint16(cdOff + 10, true);
    const compSize = v.getUint32(cdOff + 20, true);
    const nL = v.getUint16(cdOff + 28, true);
    const eL = v.getUint16(cdOff + 30, true);
    const cL = v.getUint16(cdOff + 32, true);
    const locOff = v.getUint32(cdOff + 42, true);
    const name = dec.decode(bytes.subarray(cdOff + 46, cdOff + 46 + nL));
    cdOff += 46 + nL + eL + cL;
    if (locOff + 30 > bytes.length || v.getUint32(locOff, true) !== 0x04034b50) continue;
    const lnL = v.getUint16(locOff + 26, true);
    const leL = v.getUint16(locOff + 28, true);
    const start = locOff + 30 + lnL + leL;
    const raw = bytes.subarray(start, Math.min(bytes.length, start + compSize));
    if (method === 0) out.push({ name, data: raw });
    else if (method === 8 && typeof DecompressionStream !== "undefined") {
      try {
        const ds = new DecompressionStream("deflate-raw");
        const ab = await new Response(new Blob([raw.slice()]).stream().pipeThrough(ds)).arrayBuffer();
        out.push({ name, data: new Uint8Array(ab) });
      } catch {}
    }
  }
  return out;
}

async function runFileGen(instruction: string, fmt: string, deps: any[], env: Env): Promise<{ success: boolean; text?: string; file?: any; error?: string }> {
  if (CODE_EXTS.has(fmt)) {
    let codeText = String(instruction || "// S Ai Code\n");
    if (env.AI) {
      const codeRes = await runModelChain(CODE_MODELS, [
        { role: "system", content: `You are S Ai's Senior Code Exporter. Output ONLY raw valid ${fmt.toUpperCase()} source code with no markdown fences and no prose.` },
        { role: "user", content: `Task: ${instruction}\nContext: ${JSON.stringify(deps).slice(0, 12000)}` }
      ], env, false, 2400);
      if (codeRes.success && codeRes.text) {
        codeText = codeRes.text.replace(/^```[a-z0-9_-]*\s*/i, "").replace(/```$/i, "").trim() + "\n";
      }
    }
    const rawTitle = (deps[0] && deps[0].title ? String(deps[0].title) : "s-ai-code").replace(/\.[a-z0-9]{1,6}$/i, "").replace(/[\\/:*?"<>|\r\n\t]/g, "_").trim().slice(0, 80) || "s-ai-code";
    const fileName = `${rawTitle}.${fmt}`;
    const bytes = utf8(codeText);
    return {
      success: true,
      text: `💻✅ تم تصدير ملف الكود ${fileName} بنجاح.`,
      file: { attachmentId: `gen_file_${crypto.randomUUID()}`, fileName, mimeType: "text/plain; charset=utf-8", extension: fmt, sizeBytes: bytes.length, base64Data: toB64(bytes) }
    };
  }

  const verifiedSpec = deps[0] && deps[0].verifiedDocSpec ? deps[0].verifiedDocSpec : null;
  let spec: any;
  if (verifiedSpec) {
    const extraComment = String((deps[0] && deps[0].extraComment) || "").trim();
    spec = normSpec({
      ...verifiedSpec,
      sections: extraComment
        ? [...(verifiedSpec.sections || []), { heading: "توضيح وتفسير موجز", paragraphs: [extraComment], bullets: [] }]
        : (verifiedSpec.sections || [])
    });
  } else {
    const fallbackBody = String((deps[0] && (deps[0].editedText || deps[0].docs || deps[0].vision)) || instruction || "S Ai Document");
    spec = normSpec({ title: (deps[0] && deps[0].title) || `S Ai ${fmt.toUpperCase()}`, paragraphs: fallbackBody.split(/\r?\n/).filter(Boolean) });
    if (env.AI) {
      const sysPrompt = `${IDENTITY_PROMPT}\nYou are S Ai's Structured Document Builder. Output ONLY one valid JSON object matching the schema. Write clean, non-repetitive content. NEVER repeat sentences, paragraphs, or bullet points. NEVER fabricate Quranic verses or Hadiths from memory.`;
      const prompt = `Output ONLY a valid JSON object (no markdown) for a ${fmt} file.\nInstruction: ${instruction}\nContext: ${JSON.stringify(deps).slice(0, 14000)}\nSchema: {"title":"string","subtitle":"string","paragraphs":["string"],"sections":[{"heading":"string","paragraphs":["string"],"bullets":["string"]}],"tables":[{"headers":["string"],"rows":[["string"]]}],"slides":[{"title":"string","body":"string","bullets":["string"]}]}`;
      const docRes = await runModelChain(DOC_MODELS, [
        { role: "system", content: sysPrompt },
        { role: "user", content: prompt }
      ], env, true, 2048, { repetition_penalty: 1.15 });
      if (docRes.success && docRes.text) {
        const parsed = parsePlanJson(docRes.text);
        if (parsed) spec = normSpec(parsed);
      }
    }
  }
  const base = (spec.title || `s-ai-${fmt}`).replace(/\.[a-z0-9]{2,5}$/i, "").replace(/[\\/:*?"<>|\r\n\t]/g, "_").trim().slice(0, 120) || "s-ai-output";
  const fileName = base.toLowerCase().endsWith(`.${fmt}`) ? base : `${base}.${fmt}`;
  let bytes: Uint8Array, mimeType: string, pdfArabicWarn = false;
  if (fmt === "pdf") {
    if (env.BROWSER && typeof env.BROWSER.quickAction === "function") {
      const h = [
        spec.title ? `<h1>${escHtml(spec.title)}</h1>` : "",
        spec.subtitle ? `<p style="color:#555">${escHtml(spec.subtitle)}</p>` : "",
        ...(spec.paragraphs || []).map((p: any) => `<p>${escHtml(p)}</p>`),
        ...(spec.sections || []).flatMap((sec: any) => [
          sec.heading ? `<h2>${escHtml(sec.heading)}</h2>` : "",
          ...(sec.paragraphs || []).map((p: any) => `<p>${escHtml(p)}</p>`),
          ...(sec.bullets || []).length ? `<ul>${sec.bullets.map((b: any) => `<li>${escHtml(b)}</li>`).join("")}</ul>` : ""
        ])
      ].join("");
      const resp: Response = await env.BROWSER.quickAction("pdf", { html: `<!doctype html><html lang="ar" dir="rtl"><meta charset="utf-8"><body style="font-family:Arial,sans-serif;direction:rtl;padding:24px;line-height:1.8">${h}</body></html>`, pdfOptions: { format: "A4", printBackground: true } });
      if (!resp.ok) return { success: false, error: `PDF error (${resp.status})` };
      bytes = new Uint8Array(await resp.arrayBuffer());
    } else {
      bytes = buildPdf(spec);
      pdfArabicWarn = /[\u0600-\u06FF]/.test(plainTxt(spec));
    }
    mimeType = "application/pdf";
  } else {
    const out = buildOffice(fmt, spec);
    bytes = out.bytes;
    mimeType = out.mime;
  }
  if (!bytes || !bytes.length || bytes.length > 12 * 1024 * 1024) return { success: false, error: "Invalid file size." };
  const statusText = pdfArabicWarn
    ? `📄✅ تم إنشاء الملف ${fileName}.\n⚠️ ملاحظة: لملفات عربية منسقة بدون قيود الخطوط في PDF، يُفضّل طلب صيغة Word (docx).`
    : `📄✅ تم إنشاء الملف ${fileName} بنجاح.`;
  return {
    success: true,
    text: statusText,
    file: { attachmentId: `gen_file_${crypto.randomUUID()}`, fileName, mimeType, extension: fmt, sizeBytes: bytes.length, base64Data: toB64(bytes) }
  };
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
    await db.post("/rest/v1/sai_memories?on_conflict=owner_id,memory_key", {
      owner_id: uid, memory_key: String(b.memoryKey || `manual_${crypto.randomUUID()}`).slice(0, 120),
      content, category: String(b.category || "general").slice(0, 40), importance: Number(b.importance ?? 3), source: "user", enabled: true
    }, "resolution=merge-duplicates,return=minimal");
  } else if (act === "delete_memory") {
    await db.req("DELETE", `/rest/v1/sai_memories?id=eq.${encodeURIComponent(String(b.memoryId || ""))}&owner_id=eq.${encodeURIComponent(uid)}`);
  } else if (act === "save_instructions") {
    const ins = String(b.instructions || "").slice(0, 8000);
    await db.post("/rest/v1/sai_custom_instructions?on_conflict=owner_id", { owner_id: uid, instructions: ins, enabled: Boolean(ins.trim()) }, "resolution=merge-duplicates,return=minimal");
  } else if (act === "set_about_me") {
    await db.post("/rest/v1/sai_user_profiles?on_conflict=owner_id", { owner_id: uid, about_me_enabled: Boolean(b.enabled) }, "resolution=merge-duplicates,return=minimal");
  } else return bad(400, "Unknown action");
  return ok({ success: true, ...(await db.loadPers(uid)) });
}

function createDb(env: Env, uid: string, jwt: string, base: string, pubKey: string) {
  const srv = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();
  const apiKey = srv || pubKey, auth = srv || jwt;
  const enabled = Boolean(base && apiKey && auth && /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(uid));
  const req = (method: string, path: string, body?: any, prefer?: string) => fetch(`${base}${path}`, {
    method,
    headers: { apikey: apiKey, Authorization: `Bearer ${auth}`, ...(body !== undefined ? { "content-type": "application/json" } : {}), ...(prefer ? { Prefer: prefer } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
  const get = async (p: string): Promise<any> => { try { const r = await req("GET", p); return r.ok ? await r.json() : null; } catch { return null; } };
  const post = async (p: string, b: any, pref = "return=minimal"): Promise<void> => { try { await req("POST", p, b, pref); } catch {} };
  return {
    enabled, req, post,
    async loadHistory(cid: string, ownerId: string, limit: number, exReq: string) {
      const rows = await get(`/rest/v1/messages?owner_id=eq.${encodeURIComponent(ownerId)}&conversation_id=eq.${encodeURIComponent(cid)}&select=role,content,request_id&order=created_at.desc&limit=${limit + 4}`);
      return Array.isArray(rows) ? rows.filter((x: any) => !exReq || x.request_id !== exReq).slice(0, limit).reverse().map((x: any) => ({ role: x.role === "assistant" ? "assistant" : "user", content: String(x.content || "") })) : [];
    },
    async loadPers(ownerId: string) {
      const [mems, ins, prof] = await Promise.all([
        get(`/rest/v1/sai_memories?owner_id=eq.${encodeURIComponent(ownerId)}&enabled=eq.true&select=id,memory_key,content,category,importance,source,created_at,updated_at&limit=30`),
        get(`/rest/v1/sai_custom_instructions?owner_id=eq.${encodeURIComponent(ownerId)}&select=instructions,enabled&limit=1`),
        get(`/rest/v1/sai_user_profiles?owner_id=eq.${encodeURIComponent(ownerId)}&select=about_me_enabled,profile_text&limit=1`)
      ]);
      const ir = Array.isArray(ins) ? ins[0] : null, pr = Array.isArray(prof) ? prof[0] : null;
      return {
        memories: (Array.isArray(mems) ? mems : []).map((x: any) => ({ id: x.id, memoryKey: x.memory_key, content: x.content, category: x.category, importance: x.importance, source: x.source, createdAt: x.created_at || null, updatedAt: x.updated_at || null })),
        customInstructions: ir && ir.enabled === false ? "" : String((ir && ir.instructions) || ""),
        aboutMeEnabled: !(pr && pr.about_me_enabled === false),
        aboutMe: pr && pr.about_me_enabled === false ? "" : String((pr && pr.profile_text) || "")
      };
    }
  };
}

function buildOffice(fmt: string, s: any): { bytes: Uint8Array; mime: string } {
  const xmlHdr = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>';
  const relsXml = (t: string) => `${xmlHdr}<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">${t}</Relationships>`;
  if (fmt === "csv") {
    const t = s.tables[0], rows = t ? [t.headers || [], ...(t.rows || [])] : [[s.title], ...s.paragraphs.map((p: any) => [p])];
    return { bytes: utf8("\uFEFF" + rows.map((r: any[]) => r.map((v: any) => /[",\r\n]/.test(String(v ?? "")) ? `"${String(v ?? "").replace(/"/g, '""')}"` : String(v ?? "")).join(",")).join("\r\n") + "\r\n"), mime: "text/csv; charset=utf-8" };
  }
  if (fmt === "txt") return { bytes: utf8(plainTxt(s)), mime: "text/plain; charset=utf-8" };
  if (fmt === "docx") {
    const hasRtl = (v: any) => /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]/.test(String(v || ""));
    const docRtl = hasRtl(`${s.title || ""} ${s.subtitle || ""} ${(s.paragraphs || []).join(" ")} ${(s.sections || []).map((c: any) => `${c.heading || ""} ${(c.paragraphs || []).join(" ")}`).join(" ")}`);
    const runPr = (text: any, opts: { bold?: boolean; color?: string; sz?: number } = {}) => {
      const rtl = docRtl || hasRtl(text);
      return `<w:rPr>${rtl ? '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>' : '<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/>'}${opts.bold ? "<w:b/><w:bCs/>" : ""}${opts.color ? `<w:color w:val="${opts.color}"/>` : ""}<w:sz w:val="${opts.sz || 24}"/><w:szCs w:val="${opts.sz || 24}"/>${rtl ? "<w:rtl/>" : ""}</w:rPr>`;
    };
    const para = (text: any, opts: { bold?: boolean; color?: string; sz?: number; before?: number; after?: number; center?: boolean } = {}) => {
      const t = String(text || "").trim();
      if (!t) return "";
      const rtl = docRtl || hasRtl(t);
      const jc = opts.center ? "center" : (rtl ? "right" : "left");
      return `<w:p><w:pPr>${rtl ? "<w:bidi/>" : ""}<w:spacing w:before="${opts.before ?? 60}" w:after="${opts.after ?? 140}" w:line="320" w:lineRule="auto"/><w:jc w:val="${jc}"/></w:pPr><w:r>${runPr(t, opts)}<w:t xml:space="preserve">${escXml(t)}</w:t></w:r></w:p>`;
    };
    const p = [
      s.title ? para(s.title, { bold: true, sz: 34, color: "1B365D", before: 80, after: s.subtitle ? 60 : 180 }) : "",
      s.subtitle ? para(s.subtitle, { sz: 22, color: "555555", before: 0, after: 180 }) : "",
      ...s.paragraphs.map((t: any) => para(t, { sz: 24 })),
      ...s.sections.flatMap((c: any) => [
        c.heading ? para(c.heading, { bold: true, sz: 28, color: "1B365D", before: 160, after: 100 }) : "",
        ...(c.paragraphs || []).map((t: any) => para(t, { sz: 24 })),
        ...(c.bullets || []).map((t: any) => para(`• ${t}`, { sz: 24, after: 80 }))
      ]),
      ...s.tables.map((tb: any) => {
        const a = tb.headers?.length ? [tb.headers, ...(tb.rows || [])] : (tb.rows || []);
        if (!a.length) return "";
        const tblPr = `<w:tblPr>${docRtl ? "<w:bidiVisual/>" : ""}<w:tblBorders><w:top w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:left w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:bottom w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:right w:val="single" w:sz="4" w:space="0" w:color="CCCCCC"/><w:insideH w:val="single" w:sz="4" w:space="0" w:color="E0E0E0"/><w:insideV w:val="single" w:sz="4" w:space="0" w:color="E0E0E0"/></w:tblBorders></w:tblPr>`;
        return `<w:tbl>${tblPr}${a.map((r: any, rIdx: number) => `<w:tr>${(r || []).map((v: any) => `<w:tc><w:p><w:pPr>${docRtl || hasRtl(v) ? "<w:bidi/><w:jc w:val=\"right\"/>" : ""}</w:pPr><w:r>${runPr(v, { bold: Boolean(tb.headers?.length && rIdx === 0), sz: 22 })}<w:t xml:space="preserve">${escXml(v)}</w:t></w:r></w:p></w:tc>`).join("")}</w:tr>`).join("")}</w:tbl>`;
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
    const tbl = s.tables[0], sheets: any[] = s.sheets.length ? s.sheets : [{ name: "Sheet1", rows: tbl ? [tbl.headers || [], ...(tbl.rows || [])] : [[s.title], ...s.paragraphs.map((x: any) => [x])] }];
    const hasRtl = (v: any) => /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]/.test(String(v || ""));
    const se = sheets.slice(0, 12).map((sh: any, i: number) => {
      const sheetRtl = hasRtl(JSON.stringify(sh.rows || [])) || hasRtl(sh.name || "");
      const sheetViewXml = sheetRtl ? '<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>' : "";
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
  const slides: any[] = s.slides.length ? s.slides.slice(0, 40) : [{ title: s.title, body: s.subtitle || "", bullets: s.paragraphs }];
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
  const hasSlideRtl = (v: any) => /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]/.test(String(v || ""));
  slides.forEach((sl: any, i: number) => {
    const lines = [sl.body || "", ...(sl.bullets || []).map((b: any) => `• ${b}`)].filter(Boolean);
    const titleStr = sl.title || `Slide ${i + 1}`;
    const titlePPr = hasSlideRtl(titleStr) ? '<a:pPr algn="r" rtl="1"/>' : "";
    const bodyXml = (lines.length ? lines : [" "]).map((l: string) => `<a:p>${hasSlideRtl(l) ? '<a:pPr algn="r" rtl="1"/>' : ""}<a:r><a:rPr sz="1800"/><a:t>${escXml(l)}</a:t></a:r></a:p>`).join("");
    ent.push({ name: `ppt/slides/slide${i + 1}.xml`, data: utf8(`${xmlHdr}<p:sld ${pml}><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/><p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="550000" y="350000"/><a:ext cx="11000000" cy="850000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/><a:p>${titlePPr}<a:r><a:rPr sz="2800" b="1"/><a:t>${escXml(titleStr)}</a:t></a:r></a:p></p:txBody></p:sp><p:sp><p:nvSpPr><p:cNvPr id="3" name="Body"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="550000" y="1350000"/><a:ext cx="11000000" cy="5000000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/>${bodyXml}</p:txBody></p:sp></p:spTree></p:cSld></p:sld>`) });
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

function listZip(bytes: Uint8Array): string[] {
  try {
    const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength); let eo = -1;
    for (let i = bytes.length - 22; i >= Math.max(0, bytes.length - 65558); i--) if (v.getUint32(i, true) === 0x06054b50) { eo = i; break; }
    if (eo < 0) return []; const tot = v.getUint16(eo + 10, true); let off = v.getUint32(eo + 16, true); const out: string[] = [], dec = new TextDecoder("utf-8", { fatal: false });
    for (let i = 0; i < tot && off + 46 <= bytes.length; i++) { if (v.getUint32(off, true) !== 0x02014b50) break; const nL = v.getUint16(off + 28, true), eL = v.getUint16(off + 30, true), cL = v.getUint16(off + 32, true); out.push(dec.decode(bytes.subarray(off + 46, off + 46 + nL))); off += 46 + nL + eL + cL; }
    return out;
  } catch { return []; }
}

const cleanUrl = (v: any) => String(v || "").trim().replace(/\/+$/, "");
const extractBearer = (h: string | null) => { const m = typeof h === "string" ? h.trim().match(/^Bearer\s+(.+)$/i) : null; const t = m ? m[1].trim() : ""; return t && t !== "null" && t !== "undefined" && !/\s/.test(t) && t.split(".").length === 3 ? t : null; };
const isImgEditCue = (t: string) => !(isTextEditIntent(t) && !/(?:صور[ةه]|image|photo|picture|شعار|خلفية)/iu.test(String(t || ""))) && /(?:^|[^\p{L}\p{N}_])(edit this image|similar image|recolor|change background|modify|صور[ةه] مشابه[ةه]|صور[ةه] شبيه[ةه]|وحد[ةه] مثلها|مثلها|مثل هذه|مثل هذي|نفس الصور[ةه]|تعديل الصور[ةه]|عدل الصور[ةه]|عدّل الصور[ةه]|غيّر الصور[ةه]|غير الصور[ةه]|عدّل|عدل|غيّر|غير|بدّل|بدل|لوّن|لون|ادمج|امزج)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isImgIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(generate image|create image|draw|make a picture|poster|logo|wallpaper|design|أنشئ صور[ةه]|انشئ صور[ةه]|إنشاء صور[ةه]|انشاء صور[ةه]|اصنع صور[ةه]|اعمل صور[ةه]|سوّ? صور[ةه]|اصنع شعار|صمم صور[ةه]|صمم شعار|صمم إعلان|لوقو|شعار|خلفية|بوستر|تخيل لي|ارسم|توليد صور[ةه])(?=$|[^\p{L}\p{N}_])/iu.test(String(t || "")) || isImgEditCue(t);
const hasRefCue = (t: string) => /(?:^|[^\p{L}\p{N}_])(الصور[ةه]|صورتين|الأولى|الاولى|الثانية|الثانيه|مشابه[ةه]|شبيه[ةه]|مثلها|نفسها|نفسه|هذه|هذي|السابق[ةه]|عدّل|عدل|غيّر|غير|بدّل|بدل|لوّن|لون|الخلفية|أضف|اضف|احذف|أزل|ازل|حوّل|حول|ادمج|امزج|اشرحها|صفها|image|photo|picture|first|second|similar|same|like it|edit|change|modify|recolor|background|previous|combine|merge)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isOcrIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(ocr|extract text|read text|transcribe|copy text|what does it say|استخرج النص|استخراج النص|استخرج النصوص|انسخ النص|نسخ النص|انسخ الكلام|اقرأ النص|اقرأ المكتوب|قراءة النص|وش مكتوب|ايش مكتوب|إيه مكتوب|تفريغ النص|حوّل النص|حول النص)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isHighImg = (t: string) => /(?:^|[^\p{L}\p{N}_])(4k|8k|2k|uhd|hd|pro|professional|studio|ultra|photorealistic|cinematic|high quality|high resolution|advertisement|poster|banner|typography|احترافي[ةه]?|فائق[ةه]?|دق[ةه] عالي[ةه]|جود[ةه] عالي[ةه]|واقعي[ةه]? جداً|استوديو|اعلان|إعلان|بوستر|بنر|نموذج قوي|قوي[ةه]?)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isCodeIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(code|program|script|function|class|algorithm|debug|fix bug|refactor|python|javascript|typescript|kotlin|java|html|css|sql|c\+\+|dart|flutter|react|api|كود|برمج[ةه]|مبرمج|سكريبت|دال[ةه]|كلاس|خوارزمي[ةه]|بايثون|جافا|كوتلن|فلاتر|قاعد[ةه] بيانات|خطأ برمجي|صحح الكود|اكتب كود|صدّ?ر(?:ه|ها)?\s+الكود)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isTextEditIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(rewrite|rephrase|paraphrase|proofread|fix grammar|polish text|edit text|summarize text|formalize|عدّل النص|عدل النص|تعديل النص|إعادة صياغ[ةه]|اعادة صياغ[ةه]|صغ النص|صحح النص|تدقيق إملائي|صحح الأخطاء|لخّ?ص النص|اختصر النص|حسّ?ن النص|أعد كتاب[ةه]|اعد كتاب[ةه]|ترجم النص)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isTrivialChat = (t: string) => { const s = String(t || "").trim(); if (!s || s.length > 42 || /[؟?]/.test(s)) return false; return /^(?:السلام عليكم(?: ورحمة الله(?: وبركاته)?)?|وعليكم السلام|مرحبا+|أهلا+|اهلا+|هلا+|هلو|يا هلا|صباح الخير|مساء الخير|كيف حالك|كيفك|أخبارك|شكرا+|شكراً|مشكور|يعطيك العافيه|يعطيك العافية|جزاك الله خيرا?|تمام|حسنا+|طيب|أوكي|اوكي|ممتاز|جميل|رائع|hi+|hello+|hey+|thanks?|thank you|ok(?:ay)?|good(?: morning| evening| night)?)[\s!.,✨🙏👍]*$/iu.test(s); };
const isDetailedIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(detailed|in detail|full explanation|long|comprehensive|بالتفصيل|مفصّ?ل|شرح كامل|تفاصيل أكثر|طويل)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isComplexIntent = (t: string) => { const s = String(t || "").trim(); if (!s) return false; if (isDetailedIntent(s) || s.length >= 140 || (s.match(/[؟?]/g) || []).length >= 2) return true; return /(?:^|[^\p{L}\p{N}_])(لماذا|ليش|قارن|الفرق بين|حلل|تحليل|خط[ةه]|استراتيجي[ةه]|ما حكم|حكم الشرع|فتوى|حلال|حرام|مذهب|دليل|برهان|تفسير|فوائد|أضرار|عيوب|مميزات|مشروع|مشكلة|أفضل طريقة|كيف يعمل|كيف أبدأ|احسب|معادل[ةه]|why|compare|difference between|analyze|analysis|strategy|roadmap|pros and cons|explain why|how does)(?=$|[^\p{L}\p{N}_])/iu.test(s); };
const isDocFileIntent = (t: string) => /(?:^|[^\p{L}\p{N}_])(pdf|docx|xlsx|pptx|csv|txt|excel|word|powerpoint|اكسل|إكسل|وورد|بوربوينت|عرض تقديمي|عرض شرائح|بي دي اف|جدول|مستند|تقرير|سيرة ذاتية|ملف نصي)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || "")) && /(?:^|[^\p{L}\p{N}_])(create|generate|export|make|convert|write|save|build|أنشئ|انشئ|إنشاء|اصنع|اعمل|سوي|سولي|سوّ?لي|سو|اكتب|حوّل|حول|تصدير|صدّ?ر(?:ه|ها)?|احفظ(?:ه|ها)?|ضع(?:ه|ها)?|حط(?:ه|ها)?|جهّ?ز|أرسل|ارسل|أعطني|اعطني|رتّ?ب|نسّ?ق|أبغى|ابغى|ابغي|أريد|اريد|أحتاج|احتاج|هات|طلع|[كبل]?ملف(?:ات)?|لخص في)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isCodeExportIntent = (t: string) => (/\.(py|js|jsx|ts|tsx|kt|kts|java|html|htm|css|sql|json|xml|sh|bat|c|cpp|h|go|rs|php|rb|dart|yaml|yml|md)\b/i.test(String(t || "")) || /(?:^|[^\p{L}\p{N}_])(ملف كود|كود في ملف|[كبل]?ملف|تصدير|صدّ?ر(?:ه|ها)?|export|save as file|to file|file)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""))) && /(?:^|[^\p{L}\p{N}_])(code|script|py|js|ts|kt|java|html|css|sql|json|xml|yaml|yml|md|dart|cpp|php|كود|بايثون|جافا|كوتلن|ملف كود)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isFileIntent = (t: string) => isDocFileIntent(t) || isCodeExportIntent(t);
const isMemoryCue = (t: string) => /(?:^|[^\p{L}\p{N}_])(remember|don't forget|forget that|save memory|delete memory|تذكر|احفظ أن|احفظ ان|خزّن|انسى|امسح من الذاكرة|احذف من الذاكرة)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const hasToolChainCue = (t: string) => /(?:^|[^\p{L}\p{N}_])(ثم|وبعدين|وأيضاً|وايضا|وأنشئ|وانشئ|واكتب|وحول|وحوّل|وصدّ?ر(?:ه|ها)?|then|and then|also create|and make|and export)(?=$|[^\p{L}\p{N}_])/iu.test(String(t || ""));
const isWebSearchIntent = (t: string): boolean => {
  const s = String(t || "").trim();
  if (!s) return false;
  if (extractUrls(s).length > 0) return true;
  return /(?:^|[^\p{L}\p{N}_])(ابحث|بحث في الويب|بحث في النت|في الانترنت|في الإنترنت|في الويب|من الإنترنت|من الانترنت|من الويب|قوقل|جوجل|أخبار|آخر الأخبار|اخبار اليوم|سعر|أسعار|سعر الصرف|سعر الدولار|سعر الذهب|بيتكوين|الطقس|حالة الطقس|درجة الحرارة|مباراة|جدول مباريات|نتيجة مباراة|العملات|أحدث إصدار|اخر اصدار|تحديثات|اليوم|حاليا|حالياً|2025|2026|2027|search web|search online|search the internet|look up|latest news|current price|weather today|exchange rate|release date|documentation|changelog|who won)(?=$|[^\p{L}\p{N}_])/iu.test(s);
};
const needsToolAgent = (t: string) => isImgIntent(t) || isFileIntent(t) || isMemoryCue(t) || isOcrIntent(t) || hasToolChainCue(t) || isWebSearchIntent(t);

function extractUrls(text: string): string[] {
  const matches = String(text || "").match(/https?:\/\/[^\s<>"')\]،؛]+/gi) || [];
  const out: string[] = [];
  const seen = new Set<string>();
  for (const raw of matches) {
    const cleaned = raw.replace(/[.,;:!?،؛]+$/g, "");
    if (isSafePublicUrl(cleaned) && !seen.has(cleaned)) {
      seen.add(cleaned);
      out.push(cleaned);
      if (out.length >= 3) break;
    }
  }
  return out;
}

function isSafePublicUrl(rawUrl: any): boolean {
  try {
    const u = new URL(String(rawUrl || "").trim());
    if (u.protocol !== "http:" && u.protocol !== "https:") return false;
    if (u.username || u.password) return false;
    const host = u.hostname.toLowerCase().replace(/^\[|\]$/g, "");
    if (!host || host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".home") || host.endsWith(".arpa")) return false;
    if (host === "::1" || host === "::" || host.startsWith("fe80:") || host.startsWith("fc00:") || host.startsWith("fd") || host.startsWith("::ffff:")) return false;
    if (/^\d+$/.test(host) || /^0x[0-9a-f]+$/i.test(host)) return false;
    const ipv4 = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
    if (ipv4) {
      const a = Number(ipv4[1]), b = Number(ipv4[2]);
      if (a === 10 || a === 127 || a === 0) return false;
      if (a === 169 && b === 254) return false;
      if (a === 192 && b === 168) return false;
      if (a === 172 && b >= 16 && b <= 31) return false;
      if (a === 100 && b >= 64 && b <= 127) return false;
      if (a >= 224) return false;
    }
    return true;
  } catch {
    return false;
  }
}

function cleanSearchQuery(raw: any): string {
  return String(raw || "")
    .replace(/https?:\/\/\S+/gi, " ")
    .replace(/(?:ابحث لي عن|ابحث عن|ابحث في الويب عن|ابحث في الإنترنت عن|ابحث في الانترنت عن|search the web for|search online for|look up)\s*/gi, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 220);
}

function stripHtmlToText(html: any): string {
  return decodeHtmlEntities(
    String(html || "")
      .replace(/<script[\s\S]*?<\/script>/gi, " ")
      .replace(/<style[\s\S]*?<\/style>/gi, " ")
      .replace(/<noscript[\s\S]*?<\/noscript>/gi, " ")
      .replace(/<svg[\s\S]*?<\/svg>/gi, " ")
      .replace(/<\/(p|div|li|h[1-6]|tr|br|section|article)>/gi, "\n")
      .replace(/<[^>]+>/g, " ")
  )
    .replace(/[ \t]+/g, " ")
    .replace(/\n\s+/g, "\n")
    .replace(/\n{3,}/g, "\n\n")
    .trim();
}

function decodeHtmlEntities(s: any): string {
  return String(s || "")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&nbsp;/g, " ")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCharCode(parseInt(h, 16)));
}

function unwrapDdgHref(rawHref: any): string {
  let href = decodeHtmlEntities(String(rawHref || "").trim());
  if (href.startsWith("//")) href = `https:${href}`;
  try {
    if (href.includes("duckduckgo.com/l/")) {
      const parsed = new URL(href.startsWith("http") ? href : `https://duckduckgo.com${href}`);
      const uddg = parsed.searchParams.get("uddg");
      if (uddg) return decodeURIComponent(uddg);
    }
  } catch {}
  return href;
}

function dedupeWebSources(list: any): Array<{ title: string; url: string; snippet: string | null }> {
  const seen = new Set<string>();
  const out: Array<{ title: string; url: string; snippet: string | null }> = [];
  for (const item of Array.isArray(list) ? list : []) {
    if (!item || !item.url || !isSafePublicUrl(item.url)) continue;
    const key = String(item.url).replace(/\/+$/, "");
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({
      title: String(item.title || item.url).trim().slice(0, 180),
      url: String(item.url).trim(),
      snippet: item.snippet ? String(item.snippet).trim().slice(0, 320) : null
    });
    if (out.length >= 6) break;
  }
  return out;
}

async function fetchTimed(url: string, init: RequestInit = {}, timeoutMs = 6500): Promise<Response> {
  const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
  const timer = ctrl ? setTimeout(() => ctrl.abort(), timeoutMs) : null;
  try {
    return await fetch(url, { ...init, ...(ctrl ? { signal: ctrl.signal } : {}) });
  } finally {
    if (timer) clearTimeout(timer);
  }
}

async function searchDuckDuckGoHtml(q: string): Promise<Array<{ title: string; url: string; snippet: string }>> {
  const out: Array<{ title: string; url: string; snippet: string }> = [];
  try {
    const r = await fetchTimed(`https://html.duckduckgo.com/html/?q=${encodeURIComponent(q)}`, {
      headers: { "user-agent": "Mozilla/5.0 (compatible; SAiBot/2.0)", accept: "text/html" }
    });
    if (r.ok) {
      const html = await r.text();
      const blocks = html.split(/class="result\b/i).slice(1, 10);
      for (const blk of blocks) {
        const aMatch = blk.match(/class="result__a"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/i);
        if (!aMatch) continue;
        const url = unwrapDdgHref(aMatch[1]);
        if (!isSafePublicUrl(url)) continue;
        const title = stripHtmlToText(aMatch[2]);
        const snMatch = blk.match(/class="result__snippet"[^>]*>([\s\S]*?)<\/(?:a|div)>/i);
        const snippet = snMatch ? stripHtmlToText(snMatch[1]) : "";
        out.push({ title: title || url, url, snippet });
      }
    }
  } catch {}
  if (out.length) return out;
  try {
    const r2 = await fetchTimed(`https://lite.duckduckgo.com/lite/?q=${encodeURIComponent(q)}`, {
      headers: { "user-agent": "Mozilla/5.0 (compatible; SAiBot/2.0)", accept: "text/html" }
    });
    if (r2.ok) {
      const html2 = await r2.text();
      const linkRe = /<a[^>]*class="result-link"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi;
      let m: RegExpExecArray | null;
      while ((m = linkRe.exec(html2)) !== null && out.length < 6) {
        const url = unwrapDdgHref(m[1]);
        if (isSafePublicUrl(url)) out.push({ title: stripHtmlToText(m[2]) || url, url, snippet: "" });
      }
    }
  } catch {}
  return out;
}

async function searchDdgInstantAndWiki(q: string): Promise<Array<{ title: string; url: string; snippet: string }>> {
  const hasAr = /[\u0600-\u06FF]/.test(q);
  const wikiHost = hasAr ? "ar.wikipedia.org" : "en.wikipedia.org";
  const [iaRes, wikiRes]: [any, any] = await Promise.all([
    fetchTimed(`https://api.duckduckgo.com/?q=${encodeURIComponent(q)}&format=json&no_html=1&skip_disambig=1`).then((r) => (r.ok ? r.json() : null)).catch(() => null),
    fetchTimed(`https://${wikiHost}/w/api.php?action=opensearch&search=${encodeURIComponent(q)}&limit=4&namespace=0&format=json`, {
      headers: { "user-agent": "SAiBot/2.0" }
    }).then((r) => (r.ok ? r.json() : null)).catch(() => null)
  ]);
  const out: Array<{ title: string; url: string; snippet: string }> = [];
  if (iaRes && typeof iaRes === "object") {
    if (iaRes.AbstractText && iaRes.AbstractURL && isSafePublicUrl(iaRes.AbstractURL)) {
      out.push({ title: iaRes.Heading || q, url: iaRes.AbstractURL, snippet: String(iaRes.AbstractText) });
    }
    const topics = Array.isArray(iaRes.RelatedTopics) ? iaRes.RelatedTopics : [];
    for (const t of topics.slice(0, 4)) {
      if (t && t.FirstURL && t.Text && isSafePublicUrl(t.FirstURL)) {
        out.push({ title: String(t.Text).split(" - ")[0].slice(0, 120), url: t.FirstURL, snippet: String(t.Text) });
      }
    }
  }
  if (Array.isArray(wikiRes) && Array.isArray(wikiRes[1]) && Array.isArray(wikiRes[3])) {
    for (let i = 0; i < wikiRes[1].length && i < 4; i++) {
      const url = wikiRes[3][i];
      if (isSafePublicUrl(url)) {
        out.push({ title: String(wikiRes[1][i] || url), url, snippet: String((wikiRes[2] && wikiRes[2][i]) || "") });
      }
    }
  }
  return out;
}

async function runWebSearch(query: string, _opts: any, env: Env) {
  const q = cleanSearchQuery(query) || String(query || "").trim();
  if (!q) return { success: false, query: "", provider: "none", results: [] as any[], error: "Empty search query" };

  if (env.TAVILY_API_KEY) {
    try {
      const r = await fetchTimed("https://api.tavily.com/search", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ api_key: env.TAVILY_API_KEY, query: q, max_results: 6, include_answer: false })
      }, 7000);
      if (r.ok) {
        const j: any = await r.json();
        const res = dedupeWebSources((j && j.results ? j.results : []).map((x: any) => ({ title: x.title, url: x.url, snippet: x.content })));
        if (res.length) return { success: true, query: q, provider: "tavily", results: res };
      }
    } catch {}
  }

  if (env.BRAVE_SEARCH_API_KEY) {
    try {
      const r = await fetchTimed(`https://api.search.brave.com/res/v1/web/search?q=${encodeURIComponent(q)}&count=6`, {
        headers: { Accept: "application/json", "X-Subscription-Token": env.BRAVE_SEARCH_API_KEY }
      }, 7000);
      if (r.ok) {
        const j: any = await r.json();
        const webResults = j && j.web && Array.isArray(j.web.results) ? j.web.results : [];
        const res = dedupeWebSources(webResults.map((x: any) => ({ title: x.title, url: x.url, snippet: x.description })));
        if (res.length) return { success: true, query: q, provider: "brave", results: res };
      }
    } catch {}
  }

  if (env.SERPER_API_KEY) {
    try {
      const r = await fetchTimed("https://google.serper.dev/search", {
        method: "POST",
        headers: { "content-type": "application/json", "X-API-KEY": env.SERPER_API_KEY },
        body: JSON.stringify({ q, num: 6 })
      }, 7000);
      if (r.ok) {
        const j: any = await r.json();
        const res = dedupeWebSources((j && j.organic ? j.organic : []).map((x: any) => ({ title: x.title, url: x.link, snippet: x.snippet })));
        if (res.length) return { success: true, query: q, provider: "serper", results: res };
      }
    } catch {}
  }

  const [ddgRes, iaWikiRes] = await Promise.all([searchDuckDuckGoHtml(q), searchDdgInstantAndWiki(q)]);
  const combined = dedupeWebSources([...ddgRes, ...iaWikiRes]);
  return {
    success: combined.length > 0,
    query: q,
    provider: ddgRes.length ? "duckduckgo" : (iaWikiRes.length ? "wikipedia-instant" : "none"),
    results: combined,
    error: combined.length ? null : "No public web search results found"
  };
}

async function fetchWebpage(rawUrl: string, env: Env) {
  if (!isSafePublicUrl(rawUrl)) {
    return { success: false, url: String(rawUrl || ""), title: "", text: "", error: "Blocked unsafe or private URL." };
  }
  try {
    const r = await fetchTimed(rawUrl, {
      headers: { "user-agent": "Mozilla/5.0 (compatible; SAiBot/2.0)", accept: "text/html,application/xhtml+xml,text/plain,application/json" }
    }, 7500);
    if (!r.ok) {
      return { success: false, url: rawUrl, title: "", text: "", error: `HTTP ${r.status}` };
    }
    const ct = String(r.headers.get("content-type") || "").toLowerCase();
    const rawBody = await r.text();
    if (ct.includes("application/json")) {
      return { success: true, url: rawUrl, title: rawUrl, text: rawBody.slice(0, 6500) };
    }
    const titleMatch = rawBody.match(/<title[^>]*>([\s\S]*?)<\/title>/i);
    const title = titleMatch ? stripHtmlToText(titleMatch[1]).slice(0, 180) : rawUrl;
    const text = stripHtmlToText(rawBody).slice(0, 6500);
    if (text.length < 80 && env && env.BROWSER && typeof env.BROWSER.quickAction === "function") {
      try {
        const br: Response = await env.BROWSER.quickAction("markdown", { url: rawUrl });
        if (br && br.ok) {
          const md = await br.text();
          if (md && md.trim().length > text.length) return { success: true, url: rawUrl, title, text: md.trim().slice(0, 6500) };
        }
      } catch {}
    }
    return { success: Boolean(text), url: rawUrl, title, text, error: text ? null : "Empty page content" };
  } catch (e: unknown) {
    return { success: false, url: rawUrl, title: "", text: "", error: e instanceof Error && e.message ? e.message : "Fetch failed" };
  }
}
const inferFmt = (t: string) => /\.(py)\b|ملف بايثون|كود بايثون|بايثون|export python/i.test(t) ? "py" : /\.(kt)\b|كوتلن|kotlin/i.test(t) ? "kt" : /\.(js)\b|javascript|جافا سكربت/i.test(t) ? "js" : /\.(ts)\b|typescript/i.test(t) ? "ts" : /\.(html)\b|صفح[ةه] ويب|html/i.test(t) ? "html" : /\.(css)\b|\bcss\b/i.test(t) ? "css" : /\.(sql)\b|\bsql\b/i.test(t) ? "sql" : /\.(json)\b|\bjson\b/i.test(t) ? "json" : /\.(java)\b|\bjava\b|جافا/i.test(t) ? "java" : /\.(dart)\b|\bdart\b/i.test(t) ? "dart" : /\.(cpp)\b|c\+\+/i.test(t) ? "cpp" : /\.(php)\b|\bphp\b/i.test(t) ? "php" : /\.(xml)\b|\bxml\b/i.test(t) ? "xml" : /\.(yml|yaml)\b|\byaml\b/i.test(t) ? "yaml" : /\.(md)\b|markdown/i.test(t) ? "md" : /pptx|powerpoint|عرض تقديمي|شرائح|بوربوينت/i.test(t) ? "pptx" : /xlsx|excel|اكسل|إكسل|جدول/i.test(t) ? "xlsx" : /pdf|بي دي اف/i.test(t) ? "pdf" : /csv/i.test(t) ? "csv" : /txt|ملف نصي/i.test(t) ? "txt" : "docx";
const taskRec = (taskId: string, role: string, okFlag: boolean, s: any, inputAttachmentIds: string[] = [], outputAttachmentIds: string[] = []) => ({ taskId, role, executionMode: "SEQUENTIAL", status: okFlag ? "COMPLETED" : "FAILED", dependsOnTaskIds: [], inputAttachmentIds, outputAttachmentIds, summary: s ? String(s).slice(0, 1000) : null });
const isKind = (a: any, k: string) => Boolean(a && typeof a === "object" && (String(a.kind || "").toUpperCase() === k || (k === "IMAGE" && String(a.mimeType || "").toLowerCase().startsWith("image/")) || (k === "AUDIO" && String(a.mimeType || "").toLowerCase().startsWith("audio/"))));
const sanitizeHistory = (raw: any, max: number) => Array.isArray(raw) ? raw.slice(-max).map((m: any) => { const r = String((m && m.role) || "").toLowerCase().trim(), role = r === "assistant" || r === "model" ? "assistant" : (r === "user" ? "user" : null), content = String((m && m.content) || "").trim(); return role && content ? { role, content: content.slice(0, 6000) } : null; }).filter((x): x is { role: string; content: string } => x !== null) : [];
const stripThinkTags = (s: string) => { const raw = String(s || ""); const cleaned = raw.replace(/<(think|thought)>[\s\S]*?<\/\1>/gi, "").trim(); return cleaned || raw.replace(/<\/?(think|thought)>/gi, "").trim(); };
const extractText = (x: any): string => { if (!x) return ""; if (typeof x === "string") return x; if (typeof x.output_text === "string" && x.output_text.trim()) return x.output_text; if (Array.isArray(x.output)) { const p = x.output.flatMap((it: any) => it && it.type === "message" && Array.isArray(it.content) ? it.content.map((c: any) => c && c.text) : [it && it.text]).filter((v: any) => typeof v === "string"); if (p.length) return p.join("\n"); } const msg = x.choices && x.choices[0] && x.choices[0].message; if (msg) { if (typeof msg.content === "string" && msg.content.trim()) return msg.content; if (Array.isArray(msg.content)) return msg.content.map((p: any) => (p && typeof p.text === "string" ? p.text : "")).join(""); } const c = x.response ?? x.text ?? (x.result && (x.result.response ?? x.result.text ?? x.result.output_text)); return typeof c === "string" ? c : (c && typeof c === "object" ? JSON.stringify(c) : ""); };
async function normImg(resp: any): Promise<{ b64: string; mime: string } | null> { if (!resp) return null; if (typeof ReadableStream !== "undefined" && resp instanceof ReadableStream) { const b = new Uint8Array(await new Response(resp).arrayBuffer()); return b.length ? { b64: toB64(b), mime: "image/png" } : null; } if (resp instanceof Uint8Array || resp instanceof ArrayBuffer) { const b = resp instanceof Uint8Array ? resp : new Uint8Array(resp); return b.length ? { b64: toB64(b), mime: "image/png" } : null; } const v = String(resp.image ?? (resp.result && (resp.result.image ?? resp.result.sample)) ?? "").trim(); if (!v) return null; const m = v.match(/^data:([^;]+);base64,(.+)$/i); return m ? { b64: m[2], mime: m[1] } : { b64: v.replace(/\s+/g, ""), mime: "image/png" }; }
const dedupeLines = (arr: any): string[] => { const seen = new Set<string>(); const out: string[] = []; for (const raw of (Array.isArray(arr) ? arr : [])) { const t = String(raw ?? "").trim(); if (!t) continue; const key = t.replace(/\s+/g, " "); if (seen.has(key)) continue; seen.add(key); out.push(t); } return out; };
const normSpec = (v: any) => {
  const s = v && typeof v === "object" ? v : {};
  const sections = (Array.isArray(s.sections) ? s.sections : []).slice(0, 60).map((sec: any) => ({
    heading: sec && sec.heading ? String(sec.heading).trim().slice(0, 200) : "",
    paragraphs: dedupeLines(sec && sec.paragraphs).slice(0, 100),
    bullets: dedupeLines(sec && sec.bullets).slice(0, 100)
  })).filter((sec: any) => sec.heading || sec.paragraphs.length || sec.bullets.length);
  const slides = (Array.isArray(s.slides) ? s.slides : []).slice(0, 40).map((sl: any) => ({
    title: sl && sl.title ? String(sl.title).trim().slice(0, 200) : "",
    body: sl && sl.body ? String(sl.body).trim().slice(0, 2000) : "",
    bullets: dedupeLines(sl && sl.bullets).slice(0, 40)
  }));
  return {
    title: String(s.title || "S Ai Document").trim().slice(0, 300),
    subtitle: s.subtitle ? String(s.subtitle).trim().slice(0, 500) : undefined,
    paragraphs: dedupeLines(s.paragraphs).slice(0, 350),
    sections,
    tables: Array.isArray(s.tables) ? s.tables.slice(0, 30) : [],
    sheets: Array.isArray(s.sheets) ? s.sheets.slice(0, 12) : [],
    slides
  };
};
const plainTxt = (s: any) => [s.title || "", s.subtitle || "", ...(s.paragraphs || []), ...(s.sections || []).flatMap((x: any) => [x.heading || "", ...(x.paragraphs || []), ...(x.bullets || []).map((b: any) => `• ${b}`)])].filter(Boolean).join("\n").trim() + "\n";
const extOf = (n: any, m: any) => { const c = String(n || "").toLowerCase().split("?")[0], i = c.lastIndexOf("."); return i >= 0 ? c.slice(i + 1) : (String(m || "").includes("pdf") ? "pdf" : String(m || "").includes("zip") ? "zip" : String(m || "").includes("plain") ? "txt" : ""); };
const normMime = (v: any) => ["image/jpeg", "image/png", "image/webp"].includes(String(v || "").toLowerCase().trim()) ? String(v).toLowerCase().trim() : "image/jpeg";
const decodeB64 = (v: any) => { const bin = atob(String(v).replace(/^data:[^;]+;base64,/i, "").replace(/\s+/g, "")); const b = new Uint8Array(bin.length); for (let i = 0; i < bin.length; i++) b[i] = bin.charCodeAt(i); return b; };
const toB64 = (b: Uint8Array) => { let s = ""; for (let i = 0; i < b.length; i += 0x8000) s += String.fromCharCode(...b.subarray(i, Math.min(i + 0x8000, b.length))); return btoa(s); };
const utf8 = (v: string) => new TextEncoder().encode(v);
const escXml = (v: any) => String(v ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&apos;");
const decodeXmlEntities = (v: string) => String(v ?? "").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&apos;/g, "'");
const escHtml = (v: any) => String(v ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
const crc32 = (d: Uint8Array) => { let c = 0xffffffff; for (let i = 0; i < d.length; i++) { c ^= d[i]; for (let k = 0; k < 8; k++) c = (c >>> 1) ^ ((c & 1) ? 0xedb88320 : 0); } return (c ^ 0xffffffff) >>> 0; };
const colName = (n: number) => { let o = ""; while (n > 0) { const r = (n - 1) % 26; o = String.fromCharCode(65 + r) + o; n = Math.floor((n - 1) / 26); } return o; };

function cleanReplyFormatting(raw: string): string {
  const input = String(raw || "");
  if (!input.includes("**")) return input;
  const parts = input.split(/(```[\s\S]*?```)/g);
  return parts.map((part, idx) => (idx % 2 === 1 ? part : part.replace(/\*{2,3}/g, ""))).join("");
}

function persControlPrompt(pers: any): string {
  return [
    "PERSONALIZATION CONTROL (all text models):",
    "If the user reveals a useful durable preference/fact, asks to remember/forget something, asks to update your behavior/custom instructions, OR shares bio details while About me is enabled,",
    "append ONE single-line tag at the very end of your reply (never mention the tag to the user):",
    `<sai_pers>{"save_memory":["fact"],"delete_memory":["keyword"],"custom_instructions":null,"about_me":null}</sai_pers>`,
    `Only emit <sai_pers> when actually updating something. AboutMeEnabled=${pers?.aboutMeEnabled !== false}. Never save passwords, OTPs, or API keys.`
  ].join(" ");
}

async function extractAndApplyPersDirective(rawText: string, db: any, uid: string, pers: any): Promise<string> {
  const raw = String(rawText || "");
  const match = raw.match(/<sai_pers>([\s\S]*?)<\/sai_pers>/i);
  const cleaned = raw.replace(/<sai_pers>[\s\S]*?<\/sai_pers>/gi, "").trim();
  if (!match || !db || !db.enabled) return cleaned;
  const parsed = parsePlanJson(match[1]);
  if (!parsed) return cleaned;

  const jobs: Promise<any>[] = [];
  if (Array.isArray(parsed.save_memory)) {
    for (const item of parsed.save_memory.slice(0, 4)) {
      const content = typeof item === "string" ? item.trim() : String((item && item.content) || "").trim();
      if (content && !/(?:password|api[_ -]?key|otp|token|كلمة المرور)/i.test(content)) {
        jobs.push(db.post("/rest/v1/sai_memories?on_conflict=owner_id,memory_key", {
          owner_id: uid,
          memory_key: `model_${crypto.randomUUID()}`,
          content: content.slice(0, 2000),
          category: typeof item === "object" && item?.category ? String(item.category).slice(0, 40) : "general",
          importance: 3,
          source: "model",
          enabled: true
        }, "resolution=merge-duplicates,return=minimal"));
      }
    }
  }
  if (Array.isArray(parsed.delete_memory) && Array.isArray(pers?.memories)) {
    for (const item of parsed.delete_memory.slice(0, 4)) {
      const q = String(item || "").toLowerCase().trim();
      if (!q) continue;
      const found = pers.memories.find((m: any) => String(m.content || "").toLowerCase().includes(q) || String(m.id || "") === q);
      if (found && found.id) {
        jobs.push(db.req("DELETE", `/rest/v1/sai_memories?id=eq.${encodeURIComponent(String(found.id))}&owner_id=eq.${encodeURIComponent(uid)}`));
      }
    }
  }
  if (typeof parsed.custom_instructions === "string") {
    const ins = parsed.custom_instructions.trim().slice(0, 8000);
    jobs.push(db.post("/rest/v1/sai_custom_instructions?on_conflict=owner_id", {
      owner_id: uid,
      instructions: ins,
      enabled: Boolean(ins)
    }, "resolution=merge-duplicates,return=minimal"));
  }
  if (typeof parsed.about_me === "string" && parsed.about_me.trim() && pers?.aboutMeEnabled !== false) {
    jobs.push(db.post("/rest/v1/sai_user_profiles?on_conflict=owner_id", {
      owner_id: uid,
      about_me_enabled: true,
      profile_text: parsed.about_me.trim().slice(0, 5000)
    }, "resolution=merge-duplicates,return=minimal"));
  }
  if (jobs.length) await Promise.all(jobs);
  return cleaned;
}

async function handleAdmin(request: Request, url: URL, env: Env, authUser: { id: string; email: string }, sbUrl: string, pubKey: string): Promise<Response> {
  const adminEmail = String(env.ADMIN_EMAIL || "m70856991@gmail.com").trim().toLowerCase();
  if (!authUser.email || authUser.email !== adminEmail) {
    return bad(403, "Forbidden: Admin access restricted to owner account.");
  }
  const srvKey = String(env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "").trim();
  if (!srvKey) {
    return bad(503, "Admin operations require SUPABASE_SERVICE_ROLE_KEY on the worker.");
  }
  const srvHeaders = (extra: Record<string, string> = {}) => ({
    apikey: srvKey,
    Authorization: `Bearer ${srvKey}`,
    ...extra
  });
  const path = url.pathname;

  if (request.method === "GET" && path === "/v1/admin/overview") {
    const [statsRes, workersRes, distRes] = await Promise.all([
      fetch(`${sbUrl}/rest/v1/rpc/admin_get_overview_stats`, { method: "POST", headers: srvHeaders({ "content-type": "application/json" }), body: "{}" }),
      fetch(`${sbUrl}/rest/v1/sai_worker_nodes?select=*&order=ecosystem_id.asc,created_at.asc`, { headers: srvHeaders() }),
      fetch(`${sbUrl}/rest/v1/sai_distribution_config?id=eq.1&limit=1`, { headers: srvHeaders() })
    ]);
    const stats: any = statsRes.ok ? await statsRes.json().catch(() => ({})) : {};
    const workers: any = workersRes.ok ? await workersRes.json().catch(() => []) : [];
    const distArr: any = distRes.ok ? await distRes.json().catch(() => []) : [];
    return ok({
      success: true,
      ownerEmail: adminEmail,
      stats: stats || {},
      workers: Array.isArray(workers) ? workers : [],
      distribution: Array.isArray(distArr) && distArr[0] ? distArr[0] : { routing_mode: "user_quota_slot", default_max_users_per_worker: 30, ecosystem_count: 3 },
      ecosystemModels: {
        router: CHAT_MODELS_FAST[0],
        ocrDocs: DOC_MODELS[0],
        imagePro: "black-forest-labs/flux-3-image-klein",
        imageStandard: IMAGE_MODELS_STANDARD[0],
        vision: VISION_MODELS[0],
        code: CODE_MODELS[0]
      }
    });
  }

  if (path === "/v1/admin/workers" && request.method === "GET") {
    const r = await fetch(`${sbUrl}/rest/v1/sai_worker_nodes?select=*&order=ecosystem_id.asc,created_at.asc`, { headers: srvHeaders() });
    if (!r.ok) return bad(r.status, "Failed to load workers");
    return ok({ success: true, workers: await r.json() });
  }

  if (path === "/v1/admin/workers" && request.method === "POST") {
    const b: any = await request.json().catch(() => ({}));
    const workerUrl = cleanUrl(b.workerUrl);
    if (!/^https?:\/\/.+/i.test(workerUrl)) return bad(400, "Valid workerUrl starting with https:// is required.");
    const ecoId = Math.max(1, Math.min(3, Number(b.ecosystemId || 1) || 1));
    const maxUsers = Math.max(1, Math.min(10000, Number(b.maxUsers || 30) || 30));
    const r = await fetch(`${sbUrl}/rest/v1/sai_worker_nodes?on_conflict=worker_url`, {
      method: "POST",
      headers: srvHeaders({ "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" }),
      body: JSON.stringify({
        name: String(b.name || `Worker Eco-${ecoId}`).trim().slice(0, 100),
        worker_url: workerUrl,
        ecosystem_id: ecoId,
        max_users: maxUsers,
        is_active: b.isActive !== false,
        notes: String(b.notes || "").slice(0, 300),
        updated_at: new Date().toISOString()
      })
    });
    if (!r.ok) return bad(r.status, await r.text());
    return ok({ success: true, worker: await r.json() });
  }

  if (path.startsWith("/v1/admin/workers/") && request.method === "DELETE") {
    const id = decodeURIComponent(path.slice("/v1/admin/workers/".length)).trim();
    if (!id) return bad(400, "Worker id required.");
    const r = await fetch(`${sbUrl}/rest/v1/sai_worker_nodes?id=eq.${encodeURIComponent(id)}`, { method: "DELETE", headers: srvHeaders() });
    if (!r.ok) return bad(r.status, await r.text());
    return ok({ success: true, deletedId: id });
  }

  if (path === "/v1/admin/workers/test" && request.method === "POST") {
    const b: any = await request.json().catch(() => ({}));
    const target = cleanUrl(b.workerUrl);
    if (!/^https?:\/\/.+/i.test(target)) return bad(400, "Invalid workerUrl");
    const started = Date.now();
    try {
      const r = await fetch(`${target}/health`);
      const latencyMs = Date.now() - started;
      const body = await r.json().catch(() => null);
      return ok({ success: r.ok, status: r.status, latencyMs, health: body });
    } catch (e: unknown) {
      return ok({ success: false, status: 0, latencyMs: Date.now() - started, error: e instanceof Error ? e.message : "Health check failed" });
    }
  }

  if (path === "/v1/admin/users" && request.method === "GET") {
    const limit = Math.max(1, Math.min(1000, Number(url.searchParams.get("limit") || 200) || 200));
    const r = await fetch(`${sbUrl}/rest/v1/rpc/admin_list_users`, {
      method: "POST",
      headers: srvHeaders({ "content-type": "application/json" }),
      body: JSON.stringify({ p_limit: limit })
    });
    if (!r.ok) return bad(r.status, await r.text());
    return ok({ success: true, users: await r.json() });
  }

  if (path === "/v1/admin/users/assign" && request.method === "POST") {
    const b: any = await request.json().catch(() => ({}));
    const targetUid = String(b.userId || "").trim();
    const ecoId = Math.max(1, Math.min(3, Number(b.ecosystemId || 1) || 1));
    if (!targetUid) return bad(400, "userId is required");
    const r = await fetch(`${sbUrl}/rest/v1/rpc/admin_set_user_ecosystem`, {
      method: "POST",
      headers: srvHeaders({ "content-type": "application/json" }),
      body: JSON.stringify({ p_user_id: targetUid, p_ecosystem_id: ecoId })
    });
    if (!r.ok) return bad(r.status, await r.text());
    return ok({ success: true, userId: targetUid, ecosystemId: ecoId });
  }

  if (path.startsWith("/v1/admin/users/") && request.method === "DELETE") {
    const targetUid = decodeURIComponent(path.slice("/v1/admin/users/".length)).trim();
    if (!targetUid) return bad(400, "userId is required");
    if (targetUid === authUser.id) return bad(400, "Cannot delete the owner account.");
    const r = await fetch(`${sbUrl}/auth/v1/admin/users/${encodeURIComponent(targetUid)}`, {
      method: "DELETE",
      headers: srvHeaders()
    });
    if (!r.ok) return bad(r.status, await r.text());
    return ok({ success: true, deletedUserId: targetUid });
  }

  if (path === "/v1/admin/distribution" && request.method === "POST") {
    const b: any = await request.json().catch(() => ({}));
    const routingMode = ["user_quota_slot", "round_robin", "failover_only"].includes(String(b.routingMode))
      ? String(b.routingMode)
      : "user_quota_slot";
    const defaultCap = Math.max(1, Math.min(10000, Number(b.defaultMaxUsersPerWorker || 30) || 30));
    const ecoCount = Math.max(1, Math.min(3, Number(b.ecosystemCount || 3) || 3));
    const r = await fetch(`${sbUrl}/rest/v1/sai_distribution_config?on_conflict=id`, {
      method: "POST",
      headers: srvHeaders({ "content-type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" }),
      body: JSON.stringify({
        id: 1,
        routing_mode: routingMode,
        default_max_users_per_worker: defaultCap,
        ecosystem_count: ecoCount,
        updated_at: new Date().toISOString()
      })
    });
    if (!r.ok) return bad(r.status, await r.text());
    return ok({ success: true, distribution: await r.json() });
  }

  return bad(404, "Admin route not found");
}

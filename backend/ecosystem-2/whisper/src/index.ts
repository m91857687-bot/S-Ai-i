interface Ai { run(model: string, payload: any): Promise<any>; }
interface Env { AI: Ai; INTERNAL_TOKEN: string; }
const MODEL = "@cf/openai/whisper-large-v3-turbo";

export default {
  async fetch(request: Request, env: Env) {
    if (!(await verifyInternal(request, env))) return bad(403, "Forbidden");
    if (request.method !== "POST") return bad(405, "Method not allowed");
    try {
      const b = await request.json() as any;
      const audioBase64 = b.audioBase64 || b.attachments?.find((a: any) => a.kind === "AUDIO")?.base64Data;
      if (!audioBase64) return bad(400, "Missing audio data");

      const hint = String(b.languageHint || "").trim().toLowerCase().split(/[-_]/)[0];
      const lang = /^[a-z]{2,3}$/.test(hint) ? hint : undefined;
      const defaultPrompt = lang === "ar"
        ? "تفريغ صوتي باللغة العربية الفصحى واللهجات العربية بدقة مع علامات الترقيم."
        : (b.instruction || "Transcribe accurately in the spoken language (Arabic or English).");

      let r = await env.AI.run(MODEL, {
        audio: audioBase64,
        task: "transcribe",
        language: lang,
        initial_prompt: defaultPrompt
      });

      let text = String(r?.text ?? r?.result?.text ?? "").trim();
      if (!text && lang !== "ar") {
        r = await env.AI.run(MODEL, {
          audio: audioBase64,
          task: "transcribe",
          language: "ar",
          initial_prompt: "تفريغ صوتي باللغة العربية الفصحى واللهجات العربية."
        });
        text = String(r?.text ?? r?.result?.text ?? "").trim();
      }

      return ok({
        success: true,
        text,
        wordCount: r?.word_count ?? null,
        segments: r?.segments ?? []
      });
    } catch (e) {
      return bad(500, e instanceof Error ? e.message : "Transcription error");
    }
  }
};

function ok(data: unknown): Response { return new Response(JSON.stringify(data), { status: 200, headers: { "content-type": "application/json" } }); }
function bad(status: number, error: string): Response { return new Response(JSON.stringify({ success: false, error }), { status, headers: { "content-type": "application/json" } }); }
function verifyInternal(request: Request, env: Env): boolean { return Boolean(env.INTERNAL_TOKEN) && request.headers.get("x-sai-internal-token") === env.INTERNAL_TOKEN; }

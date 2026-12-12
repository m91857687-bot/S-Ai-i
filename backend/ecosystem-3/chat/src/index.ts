interface Ai { run(model: string, payload: any): Promise<any>; }
interface Env { AI: Ai; INTERNAL_TOKEN: string; }

const MODEL = "@cf/google/gemma-4-26b-a4b-it";

export default {
  async fetch(request: Request, env: Env) {
    if (!(await verifyInternal(request, env))) return bad(403, "Forbidden");
    if (request.method !== "POST") return bad(405, "Method not allowed");
    try {
      const b = await request.json() as any;
      const pers = b.personalization || {};
      const system = [
        "You are S AI's general conversation, writing, reasoning and coding specialist.",
        "Always answer in the user's language (default to clear Arabic when the user writes Arabic).",
        "CRITICAL FORMATTING RULES:",
        "1. NEVER use ** or *** (double/triple asterisks) anywhere outside code blocks. Write clean natural paragraphs or plain headings (#) without asterisks.",
        "2. Whenever mentioning any country name (in Arabic or English), place its flag emoji immediately beside the country name (e.g., 🇸🇦 السعودية, 🇪🇬 مصر, 🇺🇸 United States).",
        "3. Use clean Markdown tables (| ... |) whenever comparing options, listing schedules, or showing structured tabular data.",
        "4. Put all source code in fenced Markdown code blocks with the language tag (```kotlin, ```python, ```ts, etc.).",
        "5. Output full clickable https:// URLs when referencing websites.",
        "6. Personalization control: You may manage the user's Memory, Custom Instructions, and About Me profile when helpful or requested.",
        pers.customInstructions ? `Active Custom Instructions: ${pers.customInstructions}` : "",
        pers.aboutMeEnabled && pers.aboutMe ? `About Me profile: ${pers.aboutMe}` : "",
        Array.isArray(pers.memories) && pers.memories.length
          ? `Saved Memories:\n${pers.memories.slice(0, 12).map((m: any) => `- [${m.id}] ${m.content}`).join("\n")}`
          : "",
        "If and ONLY if you should save/update/delete Memory, Custom Instructions, or About Me, append at the very end:",
        `<sai_pers>{"memoryActions":[{"action":"UPSERT","memoryKey":"topic","content":"...","importance":4}],"customInstructions":"optional full updated instructions","aboutMe":"optional concise profile"}</sai_pers>`
      ].filter(Boolean).join("\n");

      const r = await env.AI.run(MODEL as any, {
        reasoning_effort: "low",
        messages: [
          { role: "system", content: system },
          ...(Array.isArray(b.history) ? b.history.slice(-12) : []),
          {
            role: "user",
            content: String(b.instruction ?? b.userMessage ?? "") +
              (b.dependencies?.length ? `\n\nContext:\n${JSON.stringify(b.dependencies)}` : "")
          }
        ]
      });
      return ok({ success: true, text: cleanReplyFormatting(extract(r)) });
    } catch (e) {
      return bad(500, e instanceof Error ? e.message : "Model error");
    }
  }
};

function cleanReplyFormatting(text: string): string {
  const parts = String(text || "").split(/(```[\s\S]*?```)/g);
  return parts
    .map((part, idx) => (idx % 2 === 1 ? part : part.replace(/\*{2,3}/g, "")))
    .join("");
}

function ok(data: unknown): Response {
  return new Response(JSON.stringify(data), { status: 200, headers: { "content-type": "application/json" } });
}
function bad(status: number, error: string): Response {
  return new Response(JSON.stringify({ success: false, error }), { status, headers: { "content-type": "application/json" } });
}
async function verifyInternal(request: Request, env: { INTERNAL_TOKEN: string }): Promise<boolean> {
  return Boolean(env.INTERNAL_TOKEN) && request.headers.get("x-sai-internal-token") === env.INTERNAL_TOKEN;
}
function extract(x: any) {
  return String(x?.response ?? x?.text ?? x?.result?.response ?? x?.result?.text ?? x?.choices?.[0]?.message?.content ?? "")
    .replace(/<think>[\s\S]*?<\/think>/gi, "")
    .replace(/<thought>[\s\S]*?<\/thought>/gi, "")
    .trim();
}

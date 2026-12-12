import { generateOfficeFile, normalizeFormat, type DocumentSpec } from "./file-generators";

interface MarkdownAI {
  run(model: string, payload: any): Promise<any>;
  toMarkdown(files: any, options?: any): Promise<any>;
}
interface BrowserRun {
  quickAction(action: string, options: any): Promise<Response>;
}
interface Env {
  AI: MarkdownAI;
  INTERNAL_TOKEN: string;
  BROWSER?: BrowserRun;
}

const MODEL = "@cf/google/gemma-4-26b-a4b-it";
const MAX_FILE_TEXT = 90000;
const MAX_GENERATED_BYTES = 12 * 1024 * 1024;
const MAX_GENERATION_INPUT = 50000;

export default {
  async fetch(request: Request, env: Env) {
    if (!(await verify(request, env))) return bad(403, "Forbidden");
    if (request.method !== "POST") return bad(405, "Method not allowed");
    try {
      const b = await request.json() as any;
      const outputFormat = normalizeFormat(String(b.outputFormat || inferOutputFormat(b.fileName, b.instruction, b.userMessage)));
      const generationRequested = Boolean(b.generateFile || b.operation === "GENERATE_FILE" || b.operation === "generate_file" || b.outputFormat || b.fileName?.match(/\.(docx|xlsx|pptx|pdf|csv|txt)$/i));
      if (generationRequested) {
        return await generateFileResponse(b, env, outputFormat);
      }
      return await analyzeFiles(b, env);
    } catch (e) {
      return bad(500, e instanceof Error ? e.message : "Document error");
    }
  }
};

async function analyzeFiles(b: any, env: Env): Promise<Response> {
  const attachments = Array.isArray(b.attachments) ? b.attachments : [];
  if (!attachments.length) return bad(400, "No attachments supplied");

  const prepared = [] as any[];
  const conversionErrors: string[] = [];

  for (const a of attachments) {
    if (!a?.base64Data) {
      prepared.push({ fileName: a?.fileName, mimeType: a?.mimeType, text: a?.text || a?.extractedText || a?.localPreviewSummary || "" });
      continue;
    }

    const ext = extension(a.fileName);
    if (!SUPPORTED_EXTENSIONS.has(ext)) {
      conversionErrors.push(`${a.fileName || "file"}: unsupported binary format for server extraction (${ext || a.mimeType || "unknown"})`);
      continue;
    }

    try {
      const bytes = decodeBase64(a.base64Data);
      const result = await env.AI.toMarkdown(
        {
          name: a.fileName || `attachment${ext ? `.${ext}` : ""}`,
          blob: new Blob([bytes], { type: a.mimeType || "application/octet-stream" })
        },
        { conversionOptions: { output: { format: "text" }, pdf: { metadata: true } } }
      );
      const converted = Array.isArray(result) ? result[0] : result;
      if (!converted || converted.format === "error") {
        conversionErrors.push(`${a.fileName || "file"}: ${converted?.error || "conversion failed"}`);
        continue;
      }
      prepared.push({
        attachmentId: a.attachmentId,
        fileName: a.fileName,
        mimeType: converted.mimetype || a.mimeType,
        text: String(converted.data || "").slice(0, MAX_FILE_TEXT),
        estimatedTokens: converted.tokens ?? null,
        extractedBy: "cloudflare-markdown-conversion"
      });
    } catch (e) {
      conversionErrors.push(`${a.fileName || "file"}: ${e instanceof Error ? e.message : "conversion failed"}`);
    }
  }

  const sourceText = prepared.map((p: any) =>
    `FILE: ${p.fileName}\nMIME: ${p.mimeType}\nCONTENT:\n${p.text || "[no extracted text]"}`
  ).join("\n\n--- FILE SEPARATOR ---\n\n");

  const dependencyText = Array.isArray(b.dependencies)
    ? JSON.stringify(b.dependencies).slice(0, 30000)
    : "[]";

  const prompt = `Instruction: ${b.instruction || b.userMessage || "Analyze the files"}\n\nExtracted files:\n${sourceText.slice(0, 220000)}\n\nPrevious specialist results:\n${dependencyText}`;
  const r = await env.AI.run(MODEL, {
    messages: [
      {
        role: "system",
        content: "You are S AI's document and data specialist. The server has actually converted supported binary files into text before this step. Analyze only the supplied extracted content. Do not claim to have seen content that is absent. If extraction failed for a file, clearly say so. Preserve tables and factual values when possible."
      },
      { role: "user", content: prompt }
    ]
  });

  return ok({
    success: true,
    text: extract(r),
    extractedFiles: prepared.map((p: any) => ({
      attachmentId: p.attachmentId,
      fileName: p.fileName,
      mimeType: p.mimeType,
      extractedText: p.text,
      estimatedTokens: p.estimatedTokens ?? null
    })),
    conversionErrors
  });
}

async function generateFileResponse(b: any, env: Env, format: string): Promise<Response> {
  if (!["docx", "xlsx", "pptx", "pdf", "csv", "txt"].includes(format)) {
    return bad(400, `Unsupported generated format: ${format}`);
  }

  const spec = await buildDocumentSpec(b, env, format);
  const baseName = sanitizeBaseName(
    String(b.fileName || spec.title || `s-ai-${format}-${new Date().toISOString().slice(0, 10)}`)
  );
  const fileName = baseName.toLowerCase().endsWith(`.${format}`) ? baseName : `${baseName}.${format}`;

  let bytes: Uint8Array;
  let mimeType: string;

  if (format === "pdf") {
    if (!env.BROWSER) {
      return bad(503, "PDF generation requires the Cloudflare Browser Run binding on the Documents Worker");
    }
    const response = await env.BROWSER.quickAction("pdf", {
      html: documentHtml(spec),
      pdfOptions: {
        format: "A4",
        printBackground: true,
        preferCSSPageSize: true,
        margin: { top: "16mm", right: "14mm", bottom: "16mm", left: "14mm" },
        displayHeaderFooter: true,
        footerTemplate: `<div style="font-size:9px;width:100%;text-align:center;color:#777">S AI · <span class="pageNumber"></span> / <span class="totalPages"></span></div>`
      }
    });
    if (!response.ok) return bad(502, `PDF renderer failed with HTTP ${response.status}`);
    bytes = new Uint8Array(await response.arrayBuffer());
    mimeType = "application/pdf";
  } else {
    const generated = await generateOfficeFile(format, spec);
    bytes = generated.bytes;
    mimeType = generated.mimeType;
  }

  if (!bytes.length) return bad(500, "Generated file is empty");
  if (bytes.length > MAX_GENERATED_BYTES) return bad(413, "Generated file exceeds the server output limit");

  return ok({
    success: true,
    text: `تم إنشاء الملف ${fileName} بنجاح.`,
    generatedFile: {
      attachmentId: `gen_file_${crypto.randomUUID()}`,
      fileName,
      mimeType,
      extension: format,
      sizeBytes: bytes.length,
      base64Data: bytesToBase64(bytes),
      generator: "s-ai-document-generator-v7"
    }
  });
}

async function buildDocumentSpec(b: any, env: Env, format: string): Promise<DocumentSpec> {
  const supplied = b.documentSpec ?? b.document ?? b.content;
  if (supplied && typeof supplied === "object") return normalizeSpec(supplied);

  const instruction = String(b.instruction || b.userMessage || "Create a useful document").trim();
  const dependencies = Array.isArray(b.dependencies) ? JSON.stringify(b.dependencies).slice(0, 30000) : "[]";
  const prompt = `Create a document specification for S AI. Output ONLY valid JSON. Do not use markdown fences.
Format: ${format}
User instruction: ${instruction}
Previous specialist results: ${dependencies}

JSON shape:
{
  "title":"string",
  "subtitle":"string",
  "paragraphs":["string"],
  "sections":[{"heading":"string","paragraphs":["string"],"bullets":["string"]}],
  "tables":[{"name":"string","headers":["string"],"rows":[["string"]]}],
  "sheets":[{"name":"string","rows":[["string"]]}],
  "slides":[{"title":"string","body":"string","bullets":["string"]}]
}
Use only information supported by the instruction and previous results. Never invent factual data. For spreadsheets prefer tables/sheets. For presentations prefer concise slides.`;

  const r = await env.AI.run(MODEL, {
    messages: [
      { role: "system", content: "You produce strict JSON document specifications for a file generator. Keep output focused and valid JSON." },
      { role: "user", content: prompt.slice(0, MAX_GENERATION_INPUT) }
    ]
  });
  const raw = extract(r);
  try {
    return normalizeSpec(JSON.parse(extractJsonObject(raw)));
  } catch {
    return {
      title: String(b.fileName || `S AI ${format.toUpperCase()}`),
      paragraphs: [instruction]
    };
  }
}

function normalizeSpec(value: any): DocumentSpec {
  const spec = value && typeof value === "object" ? value : {};
  return {
    title: String(spec.title || "S AI Document").slice(0, 300),
    subtitle: spec.subtitle ? String(spec.subtitle).slice(0, 500) : undefined,
    paragraphs: Array.isArray(spec.paragraphs) ? spec.paragraphs.map((x: any) => String(x)).slice(0, 300) : [],
    sections: Array.isArray(spec.sections) ? spec.sections.slice(0, 60).map((s: any) => ({
      heading: s?.heading ? String(s.heading).slice(0, 300) : undefined,
      paragraphs: Array.isArray(s?.paragraphs) ? s.paragraphs.map((x: any) => String(x)).slice(0, 100) : [],
      bullets: Array.isArray(s?.bullets) ? s.bullets.map((x: any) => String(x)).slice(0, 100) : []
    })) : [],
    tables: Array.isArray(spec.tables) ? spec.tables.slice(0, 30).map((t: any) => ({
      name: t?.name ? String(t.name).slice(0, 100) : undefined,
      headers: Array.isArray(t?.headers) ? t.headers.map((x: any) => String(x)).slice(0, 80) : [],
      rows: Array.isArray(t?.rows) ? t.rows.slice(0, 2000).map((r: any) => Array.isArray(r) ? r.map((x: any) => String(x)).slice(0, 80) : []) : []
    })) : [],
    sheets: Array.isArray(spec.sheets) ? spec.sheets.slice(0, 12).map((s: any) => ({
      name: s?.name ? String(s.name).slice(0, 31) : undefined,
      rows: Array.isArray(s?.rows) ? s.rows.slice(0, 2000).map((r: any) => Array.isArray(r) ? r.map((x: any) => String(x)).slice(0, 80) : []) : []
    })) : [],
    slides: Array.isArray(spec.slides) ? spec.slides.slice(0, 40).map((s: any) => ({
      title: s?.title ? String(s.title).slice(0, 300) : undefined,
      body: s?.body ? String(s.body).slice(0, 3000) : undefined,
      bullets: Array.isArray(s?.bullets) ? s.bullets.map((x: any) => String(x)).slice(0, 30) : []
    })) : []
  };
}

function documentHtml(spec: DocumentSpec): string {
  const sections = [
    spec.title ? `<h1>${html(spec.title)}</h1>` : "",
    spec.subtitle ? `<p class="subtitle">${html(spec.subtitle)}</p>` : "",
    ...(spec.paragraphs || []).map(p => `<p>${html(p)}</p>`),
    ...(spec.sections || []).map(s => `<section>${s.heading ? `<h2>${html(s.heading)}</h2>` : ""}${(s.paragraphs || []).map(p => `<p>${html(p)}</p>`).join("")}${(s.bullets || []).length ? `<ul>${(s.bullets || []).map(b => `<li>${html(b)}</li>`).join("")}</ul>` : ""}</section>`),
    ...(spec.tables || []).map(t => `<table><thead><tr>${(t.headers || []).map(h => `<th>${html(h)}</th>`).join("")}</tr></thead><tbody>${(t.rows || []).map(r => `<tr>${r.map(c => `<td>${html(c)}</td>`).join("")}</tr>`).join("")}</tbody></table>`)
  ].filter(Boolean).join("\n");
  return `<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><style>
@page{size:A4;margin:16mm 14mm}body{font-family:"Noto Naskh Arabic","Noto Sans Arabic",Arial,sans-serif;direction:rtl;color:#1f2937;line-height:1.75;font-size:14px}h1{font-size:28px;text-align:center;margin:0 0 8px}h2{font-size:20px;margin-top:24px;border-bottom:1px solid #ddd;padding-bottom:4px}.subtitle{text-align:center;color:#666}table{width:100%;border-collapse:collapse;margin:18px 0;page-break-inside:auto}th,td{border:1px solid #bbb;padding:7px;text-align:right;vertical-align:top}th{font-weight:700;background:#f1f5f9}section{break-inside:auto}li{margin:4px 0}
</style></head><body>${sections || "<p>S AI</p>"}</body></html>`;
}

function inferOutputFormat(fileName?: string, instruction?: string, userMessage?: string): string {
  const name = String(fileName || "").toLowerCase();
  const match = name.match(/\.(docx|xlsx|pptx|pdf|csv|txt)$/);
  if (match) return match[1];
  const text = `${instruction || ""} ${userMessage || ""}`.toLowerCase();
  if (/powerpoint|عرض تقديمي|شرائح|presentation|pptx/.test(text)) return "pptx";
  if (/excel|إكسل|اكسل|جدول بيانات|spreadsheet|xlsx/.test(text)) return "xlsx";
  if (/pdf|بي دي اف/.test(text)) return "pdf";
  if (/csv/.test(text)) return "csv";
  if (/txt|نص/.test(text)) return "txt";
  return "docx";
}

function sanitizeBaseName(value: string): string {
  return value.replace(/\.[a-z0-9]{2,5}$/i, "").replace(/[\\/:*?"<>|\r\n\t]/g, "_").trim().slice(0, 120) || "s-ai-output";
}

const SUPPORTED_EXTENSIONS = new Set([
  "pdf", "docx", "xlsx", "xlsm", "xlsb", "xls", "csv", "html", "htm", "xml", "txt", "md", "json", "yaml", "yml", "toml", "odt", "ods", "numbers", "jpg", "jpeg", "png", "webp", "svg", "gif", "bmp"
]);

function extension(name: string | undefined): string {
  const clean = String(name || "").toLowerCase().split("?")[0];
  const i = clean.lastIndexOf(".");
  return i >= 0 ? clean.slice(i + 1) : "";
}

function decodeBase64(value: string): Uint8Array {
  const raw = String(value).replace(/^data:[^;]+;base64,/, "").replace(/\s+/g, "");
  const binary = atob(raw);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = "";
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, Math.min(i + chunk, bytes.length)));
  }
  return btoa(binary);
}

function html(value: unknown): string {
  return String(value ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
}

function verify(request: Request, env: Env): boolean {
  return Boolean(env.INTERNAL_TOKEN) && request.headers.get("x-sai-internal-token") === env.INTERNAL_TOKEN;
}
function ok(data: unknown): Response { return new Response(JSON.stringify(data), { status: 200, headers: { "content-type": "application/json" } }); }
function bad(status: number, error: string): Response { return new Response(JSON.stringify({ success: false, error }), { status, headers: { "content-type": "application/json" } }); }
function extract(x: any): string { return String(x?.response ?? x?.text ?? x?.result?.response ?? x?.result?.text ?? x?.choices?.[0]?.message?.content ?? ""); }
function extractJsonObject(text: string): string {
  const fenced = text.match(/```(?:json)?\s*([\s\S]*?)```/i);
  const source = fenced ? fenced[1] : text;
  const start = source.indexOf("{");
  const end = source.lastIndexOf("}");
  if (start < 0 || end <= start) throw new Error("Model did not return a JSON object");
  return source.slice(start, end + 1);
}

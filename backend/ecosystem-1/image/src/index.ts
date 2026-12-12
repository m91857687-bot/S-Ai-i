interface AiBinding {
  run(model: string, payload: any): Promise<any>;
}

interface Env {
  AI: AiBinding;
  INTERNAL_TOKEN: string;
}

const STANDARD_MODEL = "@cf/black-forest-labs/flux-2-klein-4b";
const HIGH_QUALITY_MODEL = "black-forest-labs/flux-3-image-klein";
const MAX_REFERENCES_STANDARD = 4;
const MAX_REFERENCES_HIGH = 10;
const MAX_REFERENCE_BYTES = 4 * 1024 * 1024;
const MAX_PROMPT_CHARS = 8000;

interface ImageAttachment {
  attachmentId?: string;
  kind?: string;
  mimeType?: string;
  fileName?: string;
  base64Data?: string;
  url?: string;
  downloadUrl?: string;
}

interface ImageRequest {
  instruction?: string;
  userMessage?: string;
  prompt?: string;
  attachments?: ImageAttachment[];
  referenceImages?: ImageAttachment[];
  width?: number;
  height?: number;
  guidance?: number;
  seed?: number;
  imageModel?: "STANDARD" | "HIGH_TEXT";
  resolution?: "768sq" | "1k" | "1.5k" | "2k" | "4k";
  aspectRatio?: string;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors() });
    if (!(await verifyInternal(request, env))) return bad(403, "Forbidden");
    if (request.method !== "POST") return bad(405, "Method not allowed");

    try {
      const body = await request.json() as ImageRequest;
      const prompt = String(body.prompt ?? body.instruction ?? body.userMessage ?? "").trim();
      if (!prompt) return bad(400, "Missing image prompt");
      if (prompt.length > MAX_PROMPT_CHARS) return bad(400, "Image prompt is too long");

      const mode = body.imageModel === "HIGH_TEXT" ? "HIGH_TEXT" : "STANDARD";
      const model = mode === "HIGH_TEXT" ? HIGH_QUALITY_MODEL : STANDARD_MODEL;
      const maxReferences = mode === "HIGH_TEXT" ? MAX_REFERENCES_HIGH : MAX_REFERENCES_STANDARD;
      const refs = [
        ...(Array.isArray(body.referenceImages) ? body.referenceImages : []),
        ...(Array.isArray(body.attachments) ? body.attachments.filter(x => x.kind === "IMAGE") : [])
      ].slice(0, maxReferences);

      let response: any;
      if (mode === "HIGH_TEXT") {
        const images = refs
          .map(x => {
            if (x.url || (x as any).downloadUrl) return String((x as any).url || (x as any).downloadUrl);
            if (x.base64Data) return toDataUri(x.base64Data, normalizeImageMime(x.mimeType));
            return null;
          })
          .filter((x): x is string => Boolean(x));
        const payload: any = {
          prompt,
          resolution: body.resolution || inferHighResolution(body),
          ...(images.length ? { images } : {})
        };
        if (body.seed != null && Number.isFinite(Number(body.seed))) {
          payload.seed = Math.max(0, Math.min(4294967295, Math.floor(Number(body.seed))));
        }
        if (body.aspectRatio) payload.aspect_ratio = String(body.aspectRatio).slice(0, 32);
        response = await env.AI.run(model, payload);
      } else {
        const form = new FormData();
        form.append("prompt", prompt);
        form.append("width", String(normalizeDimension(body.width, 1024)));
        form.append("height", String(normalizeDimension(body.height, 768)));
        if (body.guidance != null && Number.isFinite(Number(body.guidance))) {
          form.append("guidance", String(Math.max(0, Math.min(20, Number(body.guidance)))));
        }
        if (body.seed != null && Number.isFinite(Number(body.seed))) {
          form.append("seed", String(Math.max(0, Math.floor(Number(body.seed)))));
        }

      let referenceIndex = 0;
      if (mode === "STANDARD") for (const image of refs) {
        if (!image.base64Data) continue;
        const mimeType = normalizeImageMime(image.mimeType);
        const bytes = decodeBase64(image.base64Data);
        if (!bytes.length || bytes.byteLength > MAX_REFERENCE_BYTES) {
          return bad(413, "Reference image is too large");
        }
        form.append(
          `input_image_${referenceIndex}`,
          new Blob([bytes], { type: mimeType }),
          sanitizeFileName(image.fileName || `reference-${referenceIndex}.jpg`)
        );
        referenceIndex++;
        if (referenceIndex >= MAX_REFERENCES_STANDARD) break;
      }

        // FormData must be serialized through a Request so the generated multipart boundary
        // is passed to Workers AI together with the stream.
        const formRequest = new Request("https://s-ai.internal/image", {
          method: "POST",
          body: form
        });
        response = await env.AI.run(model, {
          multipart: {
            body: formRequest.body,
            contentType: formRequest.headers.get("content-type") || "multipart/form-data"
          }
        });
      }

      const imageValue = String(response?.image ?? response?.result?.image ?? response?.result?.sample ?? "");
      if (!imageValue) {
        return bad(502, "Image model returned no image");
      }

      const artifact = await normalizeGeneratedImage(imageValue, mode);
      if (!artifact) {
        return bad(502, "Unable to retrieve generated image");
      }

      return ok({
        success: true,
        generatedImage: {
          attachmentId: `gen_${crypto.randomUUID()}`,
          fileName: "sai-image.png",
          base64Data: artifact.base64Data,
          mimeType: artifact.mimeType,
          width: mode === "STANDARD" ? normalizeDimension(body.width, 1024) : null,
          height: mode === "STANDARD" ? normalizeDimension(body.height, 768) : null,
          revisedPrompt: prompt,
          modelKey: model,
          imageModel: mode,
          resolution: mode === "HIGH_TEXT" ? (body.resolution || inferHighResolution(body)) : null,
          parentAttachmentId: refs[0]?.attachmentId || null
        }
      });
    } catch (error) {
      return bad(500, error instanceof Error ? error.message : "Image generation error");
    }
  }
};

async function normalizeGeneratedImage(
  value: string,
  mode: "STANDARD" | "HIGH_TEXT"
): Promise<{ base64Data: string; mimeType: string } | null> {
  const trimmed = value.trim();
  if (!trimmed) return null;

  if (/^data:image\//i.test(trimmed)) {
    const match = trimmed.match(/^data:([^;]+);base64,(.+)$/i);
    if (!match) return null;
    return { base64Data: match[2], mimeType: match[1] || "image/png" };
  }

  if (!/^https?:\/\//i.test(trimmed)) {
    return { base64Data: trimmed, mimeType: "image/png" };
  }

  const r = await fetch(trimmed);
  if (!r.ok) return null;
  const contentType = String(r.headers.get("content-type") || "image/png").split(";")[0];
  const bytes = new Uint8Array(await r.arrayBuffer());
  if (!bytes.length || bytes.byteLength > 20 * 1024 * 1024) return null;
  return { base64Data: bytesToBase64(bytes), mimeType: contentType.startsWith("image/") ? contentType : (mode === "HIGH_TEXT" ? "image/jpeg" : "image/png") };
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = "";
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, Math.min(i + chunk, bytes.length)));
  }
  return btoa(binary);
}

function decodeBase64(value: string): Uint8Array {
  const raw = String(value).replace(/^data:[^;]+;base64,/, "").replace(/\s+/g, "");
  const binary = atob(raw);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function normalizeImageMime(value?: string): string {
  const mime = String(value || "image/jpeg").toLowerCase();
  return ["image/jpeg", "image/png", "image/webp"].includes(mime) ? mime : "image/jpeg";
}

function toDataUri(base64: string, mime: string): string {
  const raw = String(base64).replace(/^data:[^;]+;base64,/, "").replace(/\s+/g, "");
  return `data:${mime};base64,${raw}`;
}

function inferHighResolution(body: ImageRequest): "1k" | "1.5k" | "2k" | "4k" {
  const area = Number(body.width || 0) * Number(body.height || 0);
  if (area >= 3840 * 2160) return "4k";
  if (area >= 2560 * 1440) return "2k";
  if (area >= 1920 * 1080) return "1.5k";
  return "1k";
}

function normalizeDimension(value: unknown, fallback: number): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(256, Math.min(1920, Math.round(n)));
}

function sanitizeFileName(value: string): string {
  return String(value).replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 80) || "reference.jpg";
}

function cors(): Record<string, string> {
  return {
    "access-control-allow-origin": "*",
    "access-control-allow-headers": "content-type,x-sai-internal-token",
    "access-control-allow-methods": "POST,OPTIONS"
  };
}

function ok(data: unknown): Response {
  return new Response(JSON.stringify(data), { status: 200, headers: { "content-type": "application/json", ...cors() } });
}

function bad(status: number, error: string): Response {
  return new Response(JSON.stringify({ success: false, error }), { status, headers: { "content-type": "application/json", ...cors() } });
}

async function verifyInternal(request: Request, env: { INTERNAL_TOKEN: string }): Promise<boolean> {
  return Boolean(env.INTERNAL_TOKEN) && request.headers.get("x-sai-internal-token") === env.INTERNAL_TOKEN;
}

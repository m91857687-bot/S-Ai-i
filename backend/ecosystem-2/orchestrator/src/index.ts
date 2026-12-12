interface Ai {
  run(model: string, payload: any): Promise<any>;
}

interface Env {
  AI: Ai;
  INTERNAL_TOKEN: string;
  ECOSYSTEM_ID: string;
  CHAT_WORKER_URL: string;
  VISION_WORKER_URL: string;
  DOCUMENTS_WORKER_URL: string;
  IMAGE_WORKER_URL: string;
  WHISPER_WORKER_URL: string;
  CHAT_TOKEN: string;
  VISION_TOKEN: string;
  DOCUMENTS_TOKEN: string;
  IMAGE_TOKEN: string;
  WHISPER_TOKEN: string;
  SUPABASE_URL?: string;
  SUPABASE_SERVER_KEY?: string;
  SUPABASE_SERVICE_ROLE_KEY?: string;
}

const GLM = "@cf/zai-org/glm-4.7-flash";
const MAX_CONTROLLER_ROUNDS = 4;
const MAX_TOTAL_TASKS = 20;
const MAX_TASKS_PER_ROUND = 8;
const MAX_RESULT_CHARS = 12000;
const MAX_HISTORY_MESSAGES = 40;
const ARTIFACT_BUCKET = "sai-artifacts";
const MAX_ARTIFACT_BYTES_FOR_SERVER_STORAGE = 20 * 1024 * 1024;

type Role = "CHAT" | "VISION" | "DOCUMENTS" | "IMAGE" | "WHISPER";
type Task = {
  id: string;
  role: Role;
  instruction: string;
  operation?: string;
  outputFormat?: string;
  fileName?: string;
  imageModel?: "STANDARD" | "HIGH_TEXT";
  resolution?: "768sq" | "1k" | "1.5k" | "2k" | "4k";
  aspectRatio?: string;
  dependsOn?: string[];
  attachmentIds?: string[];
};
type TaskResult = {
  taskId: string;
  role: Role;
  success: boolean;
  text?: string;
  error?: string;
  raw?: any;
  generatedImage?: any;
  generatedFile?: any;
};
type MemoryAction = {
  action: "UPSERT" | "DELETE";
  memoryKey?: string;
  content?: string;
  category?: string;
  importance?: number;
  memoryId?: string;
};

type ControllerDecision = {
  action: "EXECUTE" | "FINAL";
  tasks?: Task[];
  finalText?: string;
  memoryActions?: MemoryAction[];
  profileUpdate?: string;
  customInstructions?: string;
};

type PersistedContext = {
  conversationId: string;
  pendingQuestionPrompt?: string | null;
  pendingQuestionMessageId?: number | null;
  activeReferenceImageId?: string | null;
  lastGeneratedImageId?: string | null;
  lastUserImageId?: string | null;
  imageEditLineage?: string[];
  knownAttachmentIds?: string[];
  recentTaskResults?: any[];
};

type PersistedRequestState = {
  completedResponse?: any;
  status?: string;
};

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return corsPreflight();
    if (!(await verifyInternal(request, env))) return bad(403, "Forbidden");
    const url = new URL(request.url);
    try {
      const userId = String(request.headers.get("x-sai-user-id") ?? "").trim();
      if (url.pathname === "/v1/personalization") return await personalization(request, env, userId);
      if (request.method !== "POST") return bad(405, "Method not allowed");
      if (url.pathname === "/v1/orchestrate") return await orchestrate(request, env);
      if (url.pathname === "/v1/transcribe") return await transcribe(request, env);
      if (url.pathname === "/v1/files") return await fileInspect(request, env);
      return bad(404, "Not found");
    } catch (e) {
      return bad(500, e instanceof Error ? e.message : "Internal error");
    }
  }
};

async function orchestrate(request: Request, env: Env): Promise<Response> {
  const body = await request.json() as any;
  const userMessage = String(body.userMessage ?? "").trim();
  const conversationId = String(body.conversationId ?? "").trim();
  const requestId = String(body.requestId ?? "").trim();
  const userId = String(request.headers.get("x-sai-user-id") ?? "").trim();

  if ((!userMessage && !body.attachments?.length) || !isUuid(conversationId) || !isUuid(requestId)) {
    return bad(400, "Missing or invalid request identifiers");
  }

  const clientHistory = Array.isArray(body.history) ? body.history.slice(-MAX_HISTORY_MESSAGES) : [];
  const attachments = Array.isArray(body.attachments) ? body.attachments : [];
  const persistence = createPersistence(env, userId);

  let serverHistory: any[] = [];
  let serverContext: any = null;
  let personalization: any = { memories: [], customInstructions: "", aboutMeEnabled: true, aboutMe: "" };

  if (persistence.enabled) {
    const prior = await persistence.beginRequest(requestId, userId, conversationId, env.ECOSYSTEM_ID);
    if (prior.completedResponse) return ok(prior.completedResponse);
    const [, hist, ctx, pers] = await Promise.all([
      persistence.ensureConversation(conversationId, userId, userMessage),
      persistence.loadHistory(conversationId, userId, MAX_HISTORY_MESSAGES, requestId),
      persistence.loadContext(conversationId, userId),
      persistence.loadPersonalization(userId, userMessage)
    ]);
    serverHistory = hist;
    serverContext = ctx;
    personalization = pers;
    const explicit = extractExplicitMemory(userMessage);
    await Promise.all([
      persistence.saveUserMessage(requestId, conversationId, userId, userMessage, attachments),
      persistence.saveInputAttachments(conversationId, userId, attachments),
      explicit ? persistence.upsertMemory(userId, explicit.memoryKey, explicit.content, "user_explicit", 5, "user") : Promise.resolve()
    ]);
  }

  const history = serverHistory.length ? serverHistory : clientHistory;
  const context = mergeContext(serverContext, body.context, conversationId, attachments);
  const allResults = new Map<string, TaskResult>();
  const executedTaskIds = new Set<string>();
  const taskMeta = new Map<string, Task>();
  const taskMode = new Map<string, "SEQUENTIAL" | "PARALLEL">();
  let finalText: string | null = null;

  for (let round = 1; round <= MAX_CONTROLLER_ROUNDS; round++) {
    const decision = await controllerDecision(
      userMessage,
      history,
      attachments,
      [...allResults.values()],
      round,
      context,
      personalization,
      env,
      persistence,
      requestId,
      userId
    );

    if (persistence.enabled) {
      await Promise.all([
        persistence.applyMemoryActions(userId, decision.memoryActions ?? []),
        (personalization.aboutMeEnabled && decision.profileUpdate?.trim())
          ? persistence.saveAboutMe(userId, decision.profileUpdate.trim())
          : Promise.resolve(),
        decision.customInstructions !== undefined && decision.customInstructions !== null
          ? persistence.saveInstructions(userId, String(decision.customInstructions))
          : Promise.resolve()
      ]);
    }

    if (decision.action === "FINAL") {
      finalText = decision.finalText?.trim() || null;
      break;
    }

    const tasks = validateTasks(decision.tasks ?? [], executedTaskIds, allResults, round);
    if (!tasks.length) {
      finalText = await synthesizeFinal(userMessage, history, attachments, context, personalization, [...allResults.values()], env, persistence, requestId, userId);
      break;
    }

    const pending = tasks.filter(t => !executedTaskIds.has(t.id));
    if (pending.length > MAX_TASKS_PER_ROUND) {
      return bad(500, "Controller requested too many tasks in one round");
    }

    while (pending.length) {
      const ready = pending.filter(t =>
        (t.dependsOn ?? []).every(dep => allResults.has(dep))
      );
      if (!ready.length) return bad(500, "Invalid task graph: unresolved dependency");

      const batchMode: "SEQUENTIAL" | "PARALLEL" = ready.length > 1 ? "PARALLEL" : "SEQUENTIAL";
      if (persistence.enabled) {
        await Promise.all(ready.map(task => persistence.saveTaskStart(
          requestId,
          conversationId,
          round,
          task,
          batchMode
        )));
      }

      const batch = await Promise.all(
        ready.map(async task => {
          const started = Date.now();
          const result = await dispatch(
            task,
            userMessage,
            history,
            attachments,
            (task.dependsOn ?? []).map(id => allResults.get(id)),
            personalization,
            env
          );
          if (result.text && result.role === "CHAT") {
            const { cleanText, persUpdate } = parsePersDirective(result.text);
            result.text = cleanText;
            if (persistence.enabled && persUpdate) {
              await Promise.all([
                Array.isArray(persUpdate.memoryActions) ? persistence.applyMemoryActions(userId, persUpdate.memoryActions) : Promise.resolve(),
                typeof persUpdate.customInstructions === "string" ? persistence.saveInstructions(userId, persUpdate.customInstructions) : Promise.resolve(),
                personalization.aboutMeEnabled && typeof persUpdate.aboutMe === "string" && persUpdate.aboutMe.trim()
                  ? persistence.saveAboutMe(userId, persUpdate.aboutMe.trim())
                  : Promise.resolve()
              ]);
            }
          }
          if (persistence.enabled) {
            await persistence.saveTaskResult(requestId, task, result, batchMode, Date.now() - started);
          }
          return [task, result] as const;
        })
      );

      for (const [task, result] of batch) {
        allResults.set(task.id, result);
        taskMeta.set(task.id, task);
        taskMode.set(task.id, batchMode);
        executedTaskIds.add(task.id);
        const index = pending.findIndex(x => x.id === task.id);
        if (index >= 0) pending.splice(index, 1);
      }

      if (round === 1 && !pending.length && batch.length === 1) {
        const [onlyTask, onlyResult] = batch[0];
        if (onlyTask.role === "CHAT" && onlyResult.success && onlyResult.text?.trim() && !onlyResult.generatedImage && !onlyResult.generatedFile) {
          finalText = onlyResult.text.trim();
        }
      }
    }
    if (finalText) break;
  }

  if (!finalText) {
    finalText = await synthesizeFinal(userMessage, history, attachments, context, personalization, [...allResults.values()], env, persistence, requestId, userId);
  }
  finalText = cleanReplyFormatting(finalText);

  const storedArtifacts = persistence.enabled
    ? await persistence.persistGeneratedArtifacts(
        conversationId,
        requestId,
        userId,
        [...allResults.values()]
      )
    : [];

  // Replace in-memory generated artifact metadata with durable storage URLs where available.
  for (const item of storedArtifacts) {
    const result = allResults.get(item.taskId);
    if (!result) continue;
    if (item.kind === "IMAGE" && result.generatedImage) {
      result.generatedImage = { ...result.generatedImage, base64Data: undefined, downloadUrl: item.downloadUrl };
    }
    if (item.kind === "FILE" && result.generatedFile) {
      result.generatedFile = { ...result.generatedFile, base64Data: undefined, downloadUrl: item.downloadUrl };
    }
  }

  const responsePayload = {
    success: true,
    requestId,
    replyText: finalText,
    tasksExecuted: [...allResults.values()].map(r => toPublicTaskRecord(r, taskMeta.get(r.taskId), taskMode.get(r.taskId))),
    generatedImages: [...allResults.values()].flatMap(x => x.generatedImage ? [publicGeneratedImage(x.generatedImage)] : []),
    generatedFiles: [...allResults.values()].flatMap(x => x.generatedFile ? [publicGeneratedFile(x.generatedFile)] : []),
    resolvedAttachments: attachments.map((a: any) => ({
      attachmentId: a.attachmentId,
      kind: a.kind,
      summary: findAttachmentSummary(a, [...allResults.values()])
    })),
    pendingQuestionPrompt: context.pendingQuestionPrompt ?? null,
    activeReferenceImageId: context.activeReferenceImageId ?? null
  };

  if (persistence.enabled) {
    await Promise.all([
      persistence.saveAssistantMessage(requestId, conversationId, userId, finalText, responsePayload),
      persistence.saveContext(conversationId, userId, buildPersistedContext(context, responsePayload, conversationId, attachments)),
      persistence.completeRequest(requestId, responsePayload)
    ]);
  }

  return ok(responsePayload);
}

async function controllerDecision(
  userMessage: string,
  history: any[],
  attachments: any[],
  results: TaskResult[],
  round: number,
  context: any,
  personalization: any,
  env: Env,
  persistence: ReturnType<typeof createPersistence>,
  requestId: string,
  userId: string
): Promise<ControllerDecision> {
  const compactResults = results.map(compactResult);
  const system = `You are the main S AI controller for this isolated ecosystem. You are the only decision-maker.
Your job is to understand the user's request, decide which specialist models must work, send them precise commands through structured tasks, inspect their returned results, and either request additional work or produce the final answer.

Available specialist roles:
- CHAT: general conversation, writing, reasoning support and programming.
- VISION: understanding images.
- DOCUMENTS: real file extraction/analysis AND real file generation.
- IMAGE: image generation/editing.
- WHISPER: audio transcription.

Rules:
1. You may issue multiple independent tasks in parallel.
2. Use dependsOn when one task needs another task's result.
3. A task is an instruction to a specialist, not a suggestion. Be explicit about exactly what output you need.
4. After seeing results, you may issue follow-up tasks that use those results.
5. Never invent specialist results. If information is missing, ask the appropriate specialist or state the limitation.
6. Do not expose internal worker names, model names, accounts, tokens, routing or ecosystem numbers to the user.
7. Do not use WHISPER for ordinary text. Use it only when audio needs transcription.
8. If the available results are sufficient, return FINAL with the user-facing answer.
9. If a generated image/file is already sufficient, preserve it and do not unnecessarily regenerate it.
9a. IMAGE routing: choose imageModel="HIGH_TEXT" when the user needs a high-quality advertisement, poster, banner, product creative, typography-heavy design, or specifically asks for 2K/4K/high-resolution output. Use imageModel="STANDARD" for ordinary images, illustrations, quick concepts, previews, or normal image generation.
9b. HIGH_TEXT uses FLUX 3 Image Klein and supports higher resolutions; STANDARD uses FLUX.2 Klein for speed. Do not expose these model names to the user.
10. When a specialist result contains an error, decide whether another specialist can recover the missing information.
11. When the user asks to create, export, convert, or deliver a real file, use DOCUMENTS with operation "GENERATE_FILE". Set outputFormat to one of docx, xlsx, pptx, pdf, csv, txt. Prefer docx for a normal written report, xlsx for structured tabular data, pptx for slides, and pdf when explicitly requested.
12. If a file must first be analyzed before generation, create an analysis task and then a GENERATE_FILE task that dependsOn the analysis task.
13. The file generator must receive enough factual source material through the task instruction/dependencies; do not invent unsupported facts.
14. Use the user's custom instructions when they are present. They describe how S AI should communicate, not which specialist to use.
15. Use relevant saved memories when they help answer the request. If the user explicitly asks to remember something, save it. You may also save durable, useful, non-sensitive facts/preferences from the conversation without waiting for an explicit command. Never save passwords, API keys, verification codes, payment card numbers, authentication secrets, or similarly sensitive secrets.
16. If About me is enabled, you may return a concise updated user profile based only on useful non-sensitive conversation context: interests, goals, recurring projects, preferences, communication style and useful context. Write it in the user's language. Do not infer sensitive traits. If it is disabled, do not use or update the profile.
16a. If the user asks to set, change, update, or clear Custom Instructions (how S AI talks/behaves), include "customInstructions":"..." in your JSON decision.
17. Write naturally like a polished ChatGPT-style assistant: clear, calm, readable, and direct. NEVER use ** or *** anywhere outside code blocks. Put each country's flag emoji immediately beside its name (e.g. 🇸🇦 السعودية, 🇪🇬 مصر). Use clean Markdown tables for structured comparisons, code blocks with language tags for code, and full clickable https:// URLs. Avoid emoji spam and avoid emojis in code unless requested.
18. Return ONLY one JSON object matching this schema:
{ "action":"EXECUTE", "tasks":[{"id":"t1","role":"CHAT|VISION|DOCUMENTS|IMAGE|WHISPER","instruction":"...","operation":"ANALYZE_FILES|GENERATE_FILE|TRANSCRIBE|GENERAL","outputFormat":"docx|xlsx|pptx|pdf|csv|txt","fileName":"optional-name","imageModel":"STANDARD|HIGH_TEXT","resolution":"768sq|1k|1.5k|2k|4k","aspectRatio":"optional","dependsOn":[],"attachmentIds":[]} ], "memoryActions":[{"action":"UPSERT|DELETE","memoryKey":"...","content":"...","category":"...","importance":1,"memoryId":"..."}], "profileUpdate":"optional concise profile", "customInstructions":"optional full custom instructions" }
or
{ "action":"FINAL", "finalText":"...", "memoryActions":[], "profileUpdate":"optional concise profile", "customInstructions":"optional full custom instructions" }

Current controller round: ${round}.`;

  const user = JSON.stringify({
    userMessage,
    history: history.slice(-MAX_HISTORY_MESSAGES),
    context,
    personalization,
    attachments: attachments.map((a: any) => ({
      attachmentId: a.attachmentId,
      kind: a.kind,
      fileName: a.fileName,
      mimeType: a.mimeType,
      sizeBytes: a.sizeBytes,
      localPreviewSummary: a.localPreviewSummary,
      parentAttachmentId: a.parentAttachmentId
    })),
    specialistResults: compactResults
  });

  const started = Date.now();
  const response = await callModel(GLM, {
    messages: [
      { role: "system", content: system },
      { role: "user", content: user }
    ]
  }, env.AI);
  if (persistence.enabled) {
    await persistence.logUsage(userId, requestId, "GLM_CONTROLLER", "ORCHESTRATION", Date.now() - started, response);
  }

  const raw = extractText(response);
  try {
    const parsed = JSON.parse(extractJsonObject(raw)) as ControllerDecision;
    if (parsed.action === "FINAL") return parsed;
    if (parsed.action === "EXECUTE" && Array.isArray(parsed.tasks)) return parsed;
  } catch {
    // Fall through to a deterministic safe plan.
  }

  return fallbackDecision(userMessage, attachments, results);
}

function fallbackDecision(userMessage: string, attachments: any[], results: TaskResult[]): ControllerDecision {
  const tasks: Task[] = [];
  const imageAttachments = attachments.filter(a => a.kind === "IMAGE");
  const documentAttachments = attachments.filter(a => ["DOCUMENT", "ARCHIVE"].includes(a.kind));
  const audioAttachments = attachments.filter(a => a.kind === "AUDIO");

  if (audioAttachments.length && !results.some(r => r.role === "WHISPER")) {
    tasks.push({ id: "whisper-1", role: "WHISPER", instruction: "Transcribe the supplied audio accurately. Return only the transcription and useful language metadata.", attachmentIds: audioAttachments.map(a => a.attachmentId) });
  }
  const wantsImage = /\b(generate|create|make|draw|design|image|picture|poster|banner|advertisement|ad|logo)\b|\b(أنشئ|انشئ|إنشاء|اصنع|صمم|تصميم|صورة|اعلان|إعلان|بوستر|ملصق|بنر|شعار)\b/i.test(userMessage);
  const wantsHighQualityImage = /\b(4k|2k|high[- ]?res|high resolution|advertisement|ad|poster|banner|product creative|typography|text in the image)\b|\b(اعلان|إعلان|بوستر|ملصق|بنر|دقة عالية|دقة 4k|دقة 2k|كتابة داخل الصورة|نص داخل الصورة)\b/i.test(userMessage);
  if (wantsImage && !results.some(r => r.role === "IMAGE")) {
    tasks.push({
      id: "image-1",
      role: "IMAGE",
      instruction: userMessage || "Generate the requested image.",
      imageModel: wantsHighQualityImage ? "HIGH_TEXT" : "STANDARD",
      resolution: wantsHighQualityImage ? "2k" : "1k",
      attachmentIds: imageAttachments.map(a => a.attachmentId)
    });
  }
  if (imageAttachments.length && !wantsImage && !results.some(r => r.role === "VISION")) {
    tasks.push({ id: "vision-1", role: "VISION", instruction: userMessage || "Analyze the supplied image(s) and extract the information needed to answer the user.", attachmentIds: imageAttachments.map(a => a.attachmentId) });
  }
  const wantsFile = /\b(pdf|docx|xlsx|pptx|csv|txt)\b|\b(export|create|generate|convert|download)\b|\b(أنشئ|انشئ|إنشاء|اصنع|سوي|سو|ملف|حوّل|حول|تصدير|اكسل|إكسل|وورد|بوربوينت|عرض تقديمي|بي دي اف)\b/i.test(userMessage);
  if (documentAttachments.length && !results.some(r => r.role === "DOCUMENTS") && !wantsFile) {
    tasks.push({ id: "docs-1", role: "DOCUMENTS", instruction: userMessage || "Inspect and extract the relevant information from the supplied file(s).", operation: "ANALYZE_FILES", attachmentIds: documentAttachments.map(a => a.attachmentId) });
  }
  if (wantsFile && !results.some(r => r.role === "DOCUMENTS")) {
    tasks.push({ id: "file-1", role: "DOCUMENTS", instruction: userMessage, operation: "GENERATE_FILE", outputFormat: inferRequestedFormat(userMessage), attachmentIds: documentAttachments.map(a => a.attachmentId) });
  }
  if (!tasks.length && !results.some(r => r.role === "CHAT")) {
    tasks.push({ id: "chat-1", role: "CHAT", instruction: userMessage });
  }
  return tasks.length ? { action: "EXECUTE", tasks } : { action: "FINAL", finalText: "" };
}

function inferRequestedFormat(text: string): string {
  if (/pptx|powerpoint|عرض تقديمي|شرائح|بوربوينت/i.test(text)) return "pptx";
  if (/xlsx|excel|اكسل|إكسل|جدول بيانات/i.test(text)) return "xlsx";
  if (/pdf|بي دي اف/i.test(text)) return "pdf";
  if (/csv/i.test(text)) return "csv";
  if (/txt|نص/i.test(text)) return "txt";
  return "docx";
}

function validateTasks(tasks: Task[], executed: Set<string>, results: Map<string, TaskResult>, round: number): Task[] {
  const seen = new Set<string>();
  const valid: Task[] = [];
  for (const raw of tasks) {
    if (!raw || typeof raw.id !== "string" || typeof raw.instruction !== "string") continue;
    if (seen.has(raw.id) || executed.has(raw.id)) continue;
    if (!["CHAT", "VISION", "DOCUMENTS", "IMAGE", "WHISPER"].includes(raw.role)) continue;
    const deps = Array.isArray(raw.dependsOn) ? raw.dependsOn.filter(x => typeof x === "string") : [];
    if (deps.some(dep => !results.has(dep) && !tasks.some(t => t.id === dep))) continue;
    seen.add(raw.id);
    valid.push({
      id: raw.id,
      role: raw.role,
      instruction: raw.instruction.slice(0, 10000),
      operation: typeof raw.operation === "string" ? raw.operation.slice(0, 64) : undefined,
      outputFormat: typeof raw.outputFormat === "string" ? raw.outputFormat.toLowerCase().replace(/^\./, "").slice(0, 12) : undefined,
      fileName: typeof raw.fileName === "string" ? raw.fileName.slice(0, 120) : undefined,
      imageModel: raw.imageModel === "HIGH_TEXT" ? "HIGH_TEXT" : raw.imageModel === "STANDARD" ? "STANDARD" : undefined,
      resolution: ["768sq", "1k", "1.5k", "2k", "4k"].includes(raw.resolution) ? raw.resolution : undefined,
      aspectRatio: typeof raw.aspectRatio === "string" ? raw.aspectRatio.slice(0, 32) : undefined,
      dependsOn: deps,
      attachmentIds: Array.isArray(raw.attachmentIds) ? raw.attachmentIds.filter(x => typeof x === "string").slice(0, 16) : []
    });
  }
  if (executed.size + valid.length > MAX_TOTAL_TASKS) {
    throw new Error(`Controller task budget exceeded in round ${round}`);
  }
  return valid.slice(0, MAX_TASKS_PER_ROUND);
}

async function dispatch(
  task: Task,
  userMessage: string,
  history: any[],
  attachments: any[],
  dependencies: Array<TaskResult | undefined>,
  personalization: any,
  env: Env
): Promise<TaskResult> {
  const map: Record<Role, [string, string]> = {
    CHAT: [env.CHAT_WORKER_URL, env.CHAT_TOKEN],
    VISION: [env.VISION_WORKER_URL, env.VISION_TOKEN],
    DOCUMENTS: [env.DOCUMENTS_WORKER_URL, env.DOCUMENTS_TOKEN],
    IMAGE: [env.IMAGE_WORKER_URL, env.IMAGE_TOKEN],
    WHISPER: [env.WHISPER_WORKER_URL, env.WHISPER_TOKEN]
  };
  const [target, token] = map[task.role];
  if (!target || !token) throw new Error(`Worker not configured: ${task.role}`);

  const selectedIds = new Set(task.attachmentIds ?? []);
  const selectedAttachments = selectedIds.size
    ? attachments.filter((a: any) => selectedIds.has(a.attachmentId))
    : attachments;
  const payload = {
    commandId: task.id,
    role: task.role,
    instruction: task.instruction,
    operation: task.operation,
    outputFormat: task.outputFormat,
    fileName: task.fileName,
    imageModel: task.imageModel,
    resolution: task.resolution,
    aspectRatio: task.aspectRatio,
    userMessage,
    history,
    personalization,
    attachments: selectedAttachments,
    dependencies: dependencies.filter(Boolean).map(compactResult)
  };

  const url = target.replace(/\/$/, "") + "/v1/execute";
  let lastError = "";
  for (let attempt = 1; attempt <= 2; attempt++) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 60000);
    try {
      const r = await fetch(url, {
        method: "POST",
        headers: { "content-type": "application/json", "x-sai-internal-token": token },
        body: JSON.stringify(payload),
        signal: controller.signal
      });
      const text = await r.text();
      if (r.ok) {
        const parsed = safeJson(text) ?? { success: true, text };
        return {
          taskId: task.id,
          role: task.role,
          success: parsed.success !== false,
          text: String(parsed.text ?? parsed.transcript ?? ""),
          raw: parsed,
          generatedImage: parsed.generatedImage,
          generatedFile: parsed.generatedFile
        };
      }
      lastError = `HTTP ${r.status}: ${text.slice(0, 500)}`;
      if (r.status < 500) break;
    } catch (e) {
      lastError = e instanceof Error ? e.message : "request failed";
    } finally {
      clearTimeout(timer);
    }
  }

  return {
    taskId: task.id,
    role: task.role,
    success: false,
    error: lastError || "Specialist failed"
  };
}

async function synthesizeFinal(
  userMessage: string,
  history: any[],
  attachments: any[],
  context: any,
  personalization: any,
  results: TaskResult[],
  env: Env,
  persistence: ReturnType<typeof createPersistence>,
  requestId: string,
  userId: string
): Promise<string> {
  const started = Date.now();
  const r = await callModel(GLM, {
    messages: [
      {
        role: "system",
        content: "You are the main S AI controller. You have received the user's request and the results of specialist work. Reconcile the results, resolve conflicts, and write ONE accurate final answer in the user's language. Do not mention internal workers, model names, accounts, tokens, routing or ecosystem numbers. Never invent missing information. If a specialist failed, explain the limitation only when it affects the answer. Preserve useful generated artifacts by referring to them naturally. Follow the user's custom instructions when present. Use relevant saved memories and About me only when enabled. NEVER use ** or *** outside code blocks. Put each country's flag emoji beside its name (e.g. 🇸🇦 السعودية). Use Markdown tables for structured comparisons, fenced code blocks for code, and full clickable https:// URLs."
      },
      ...history.slice(-MAX_HISTORY_MESSAGES).map((m: any) => ({ role: m.role, content: m.content })),
      {
        role: "user",
        content: JSON.stringify({ userMessage, context, personalization, attachments: attachments.map((a: any) => ({ attachmentId: a.attachmentId, fileName: a.fileName, kind: a.kind, mimeType: a.mimeType })), specialistResults: results.map(compactResult) })
      }
    ]
  }, env.AI);
  if (persistence.enabled) {
    await persistence.logUsage(userId, requestId, "GLM_CONTROLLER", "SYNTHESIS", Date.now() - started, r);
  }
  return cleanReplyFormatting(extractText(r).trim()) || "لم أتمكن من صياغة إجابة نهائية من النتائج المتاحة.";
}

async function personalization(request: Request, env: Env, userId: string): Promise<Response> {
  if (!isUuid(userId)) return bad(400, "Invalid user id");
  const persistence = createPersistence(env, userId);
  if (!persistence.enabled) return bad(503, "Personalization storage is not configured");

  if (request.method === "GET") {
    return ok({ success: true, ...(await persistence.loadPersonalization(userId, "")) });
  }
  if (request.method !== "POST") return bad(405, "Method not allowed");

  const body = await request.json() as any;
  const action = String(body.action ?? "");
  if (action === "save_memory") {
    const content = String(body.content ?? "").trim().slice(0, 2000);
    if (!content) return bad(400, "Memory content is required");
    if (looksLikeSecret(content)) return bad(400, "Sensitive secrets are not stored in S AI memory");
    const key = String(body.memoryKey ?? `manual_${crypto.randomUUID()}`).trim().slice(0, 120);
    await persistence.upsertMemory(userId, key, content, String(body.category ?? "general").slice(0, 40), Number(body.importance ?? 3), "user");
  } else if (action === "delete_memory") {
    const id = String(body.memoryId ?? "").trim();
    if (!id) return bad(400, "Memory id is required");
    await persistence.deleteMemory(userId, id);
  } else if (action === "save_instructions") {
    await persistence.saveInstructions(userId, String(body.instructions ?? "").slice(0, 8000));
  } else if (action === "set_about_me") {
    await persistence.setAboutMeEnabled(userId, Boolean(body.enabled));
  } else {
    return bad(400, "Unknown personalization action");
  }
  return ok({ success: true, ...(await persistence.loadPersonalization(userId, "")) });
}

async function transcribe(request: Request, env: Env): Promise<Response> {
  const body = await request.json() as any;
  if (!body.audioBase64) return bad(400, "Missing audioBase64");
  const r = await fetch(env.WHISPER_WORKER_URL.replace(/\/$/, "") + "/v1/execute", {
    method: "POST",
    headers: { "content-type": "application/json", "x-sai-internal-token": env.WHISPER_TOKEN },
    body: JSON.stringify({ commandId: `transcribe_${crypto.randomUUID()}`, role: "WHISPER", instruction: "Transcribe this audio.", audioBase64: body.audioBase64, languageHint: body.languageHint })
  });
  const data = await r.text();
  return new Response(data, { status: r.status, headers: { "content-type": "application/json", "access-control-allow-origin": "*" } });
}

async function fileInspect(request: Request, env: Env): Promise<Response> {
  const body = await request.json() as any;
  if (!body.base64Data) return bad(400, "Missing base64Data");
  const payload = {
    commandId: `file_${crypto.randomUUID()}`,
    role: "DOCUMENTS",
    instruction: body.operation || "Inspect and extract useful content from this file",
    userMessage: body.userMessage || "Inspect and extract useful content from this file",
    attachments: [{
      attachmentId: body.attachmentId || `file_${crypto.randomUUID()}`,
      kind: "DOCUMENT",
      fileName: body.fileName || "file",
      mimeType: body.mimeType || "application/octet-stream",
      base64Data: body.base64Data
    }],
    dependencies: []
  };
  const r = await fetch(env.DOCUMENTS_WORKER_URL.replace(/\/$/, "") + "/v1/execute", {
    method: "POST",
    headers: { "content-type": "application/json", "x-sai-internal-token": env.DOCUMENTS_TOKEN },
    body: JSON.stringify(payload)
  });
  const data = await r.text();
  return new Response(data, { status: r.status, headers: { "content-type": "application/json", "access-control-allow-origin": "*" } });
}

function compactResult(r: TaskResult | undefined): any {
  if (!r) return null;
  const raw = compactRaw(r.raw);
  return {
    taskId: r.taskId,
    role: r.role,
    success: r.success,
    text: String(r.text ?? "").slice(0, MAX_RESULT_CHARS),
    error: r.error,
    raw
  };
}

function compactRaw(raw: any): any {
  if (!raw || typeof raw !== "object") return raw;
  const copy = JSON.parse(JSON.stringify(raw));
  if (copy?.generatedImage?.base64Data) copy.generatedImage.base64Data = "[binary image omitted from controller context]";
  if (copy?.generatedFile?.base64Data) copy.generatedFile.base64Data = "[binary file omitted from controller context]";
  if (Array.isArray(copy?.extractedFiles)) {
    copy.extractedFiles = copy.extractedFiles.map((x: any) => ({
      attachmentId: x.attachmentId,
      fileName: x.fileName,
      mimeType: x.mimeType,
      estimatedTokens: x.estimatedTokens,
      extractedText: String(x.extractedText ?? "").slice(0, 8000)
    }));
  }
  const serialized = JSON.stringify(copy);
  return serialized.length <= 30000 ? copy : { summary: serialized.slice(0, 30000) };
}

function toPublicTaskRecord(r: TaskResult, task?: Task, mode: "SEQUENTIAL" | "PARALLEL" = "SEQUENTIAL"): any {
  const roleMap: Record<Role, string> = {
    CHAT: "CHAT_WRITING_CODE",
    VISION: "VISION",
    DOCUMENTS: "DOCUMENT_OCR",
    IMAGE: "IMAGE_GEN_EDIT",
    WHISPER: "SPEECH_TO_TEXT"
  };
  return {
    taskId: r.taskId,
    role: roleMap[r.role],
    executionMode: mode,
    status: r.success ? "COMPLETED" : "FAILED",
    operation: task?.operation ?? null,
    outputFormat: task?.outputFormat ?? null,
    fileName: task?.fileName ?? null,
    dependsOnTaskIds: task?.dependsOn ?? [],
    inputAttachmentIds: task?.attachmentIds ?? [],
    outputAttachmentIds: [r.generatedImage?.attachmentId, r.generatedFile?.attachmentId].filter(Boolean),
    summary: String(r.text ?? r.error ?? "").slice(0, 2000) || null
  };
}

function publicGeneratedImage(x: any): any {
  return {
    attachmentId: x.attachmentId,
    mimeType: x.mimeType || "image/png",
    base64Data: x.base64Data,
    downloadUrl: x.downloadUrl,
    revisedPrompt: x.revisedPrompt,
    parentAttachmentId: x.parentAttachmentId
  };
}

function publicGeneratedFile(x: any): any {
  return {
    attachmentId: x.attachmentId,
    fileName: x.fileName || "sai-output",
    mimeType: x.mimeType || "application/octet-stream",
    extension: x.extension || extension(x.fileName || ""),
    sizeBytes: x.sizeBytes || 0,
    base64Data: x.base64Data,
    downloadUrl: x.downloadUrl,
    archiveEntriesCount: x.archiveEntriesCount
  };
}

function findAttachmentSummary(a: any, results: TaskResult[]): string | null {
  const hit = results.find(r => r.raw?.attachmentId === a.attachmentId);
  return hit?.text?.slice(0, 1000) || null;
}

function mergeContext(serverContext: any, clientContext: any, conversationId: string, attachments: any[]): PersistedContext {
  const server = serverContext || {};
  const client = clientContext || {};
  const inputIds = attachments.map((a: any) => a.attachmentId).filter(Boolean);
  const userImageId = attachments.find((a: any) => a.kind === "IMAGE")?.attachmentId || null;
  return {
    conversationId,
    pendingQuestionPrompt: client.pendingQuestionPrompt ?? server.pending_question_prompt ?? null,
    pendingQuestionMessageId: client.pendingQuestionMessageId ?? server.pending_question_message_id ?? null,
    activeReferenceImageId: client.activeReferenceImageId ?? server.active_reference_image_id ?? null,
    lastGeneratedImageId: client.lastGeneratedImageId ?? server.last_generated_image_id ?? null,
    lastUserImageId: client.lastUserImageId ?? server.last_user_image_id ?? userImageId,
    imageEditLineage: [...new Set([...(server.image_edit_lineage ?? []), ...(client.imageEditLineage ?? [])])].slice(-32),
    knownAttachmentIds: [...new Set([...(server.known_attachment_ids ?? []), ...(client.knownAttachmentIds ?? []), ...inputIds])].slice(-128),
    recentTaskResults: [...(server.recent_task_results ?? []), ...(client.recentTaskResults ?? [])].slice(-12)
  };
}

function buildPersistedContext(input: any, response: any, conversationId: string, attachments: any[]): PersistedContext {
  const generatedIds = [
    ...(response.generatedImages ?? []).map((x: any) => x.attachmentId),
    ...(response.generatedFiles ?? []).map((x: any) => x.attachmentId)
  ].filter(Boolean);
  const taskResults = (response.tasksExecuted ?? []).map((x: any) => ({
    taskId: x.taskId,
    role: x.role,
    outputAttachmentIds: x.outputAttachmentIds ?? [],
    summary: x.summary ?? ""
  })).slice(-12);
  const inputIds = attachments.map((a: any) => a.attachmentId).filter(Boolean);
  return {
    conversationId,
    pendingQuestionPrompt: response.pendingQuestionPrompt ?? input?.pendingQuestionPrompt ?? null,
    pendingQuestionMessageId: input?.pendingQuestionMessageId ?? null,
    activeReferenceImageId: response.activeReferenceImageId ?? input?.activeReferenceImageId ?? null,
    lastGeneratedImageId: generatedIds.find((id: string) => response.generatedImages?.some((x: any) => x.attachmentId === id)) ?? input?.lastGeneratedImageId ?? null,
    lastUserImageId: attachments.find((a: any) => a.kind === "IMAGE")?.attachmentId ?? input?.lastUserImageId ?? null,
    imageEditLineage: [...new Set([...(input?.imageEditLineage ?? []), ...generatedIds])].slice(-32),
    knownAttachmentIds: [...new Set([...(input?.knownAttachmentIds ?? []), ...inputIds, ...generatedIds])].slice(-128),
    recentTaskResults: taskResults
  };
}

function createPersistence(env: Env, userId: string) {
  const key = env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "";
  const enabled = Boolean(env.SUPABASE_URL && key && isUuid(userId));
  return {
    enabled,
    async beginRequest(requestId: string, ownerId: string, conversationId: string, ecosystemId: string): Promise<PersistedRequestState> {
      if (!enabled) return {};
      const existing = await sbGet(env, `/rest/v1/sai_request_runs?request_id=eq.${encodeURIComponent(requestId)}&select=status,response_json&limit=1`);
      const row = Array.isArray(existing) ? existing[0] : null;
      if (row?.status === "COMPLETED" && row.response_json) {
        return { status: "COMPLETED", completedResponse: row.response_json };
      }
      await sbPost(env, "/rest/v1/sai_request_runs?on_conflict=request_id", {
        request_id: requestId,
        owner_id: ownerId,
        conversation_id: conversationId,
        ecosystem_id: Number(ecosystemId),
        status: "RUNNING",
        error_message: null,
        response_json: null,
        started_at: new Date().toISOString(),
        updated_at: new Date().toISOString(),
        completed_at: null
      }, "resolution=merge-duplicates,return=minimal");
      return { status: "RUNNING" };
    },
    async ensureConversation(conversationId: string, ownerId: string, userMessage: string) {
      const title = deriveTitle(userMessage);
      await sbPost(env, "/rest/v1/conversations?on_conflict=id", {
        id: conversationId,
        owner_id: ownerId,
        title,
        primary_model_key: "s-ai",
        updated_at: new Date().toISOString()
      }, "resolution=merge-duplicates,return=minimal");
    },
    async saveUserMessage(requestId: string, conversationId: string, ownerId: string, content: string, attachments: any[]) {
      await sbPost(env, "/rest/v1/messages?on_conflict=request_id,role", {
        conversation_id: conversationId,
        owner_id: ownerId,
        role: "user",
        content: content || "[Attachment request]",
        attachment_metadata: summarizeAttachments(attachments),
        request_id: requestId,
        intent_type: null,
        vision_summary: null
      }, "resolution=merge-duplicates,return=minimal");
    },
    async saveAssistantMessage(requestId: string, conversationId: string, ownerId: string, content: string, response: any) {
      await sbPost(env, "/rest/v1/messages?on_conflict=request_id,role", {
        conversation_id: conversationId,
        owner_id: ownerId,
        role: "assistant",
        content: content || "",
        attachment_metadata: summarizeResponseArtifacts(response),
        request_id: requestId,
        intent_type: null,
        vision_summary: null
      }, "resolution=merge-duplicates,return=minimal");
      await sbPatch(env, `/rest/v1/conversations?id=eq.${encodeURIComponent(conversationId)}`, { updated_at: new Date().toISOString() });
    },
    async loadHistory(conversationId: string, ownerId: string, limit: number, excludeRequestId?: string): Promise<any[]> {
      const rows = await sbGet(env, `/rest/v1/messages?owner_id=eq.${encodeURIComponent(ownerId)}&conversation_id=eq.${encodeURIComponent(conversationId)}&select=role,content,created_at,request_id&order=created_at.desc&limit=${Math.min(limit + 4, MAX_HISTORY_MESSAGES + 4)}`);
      if (!Array.isArray(rows)) return [];
      return rows
        .filter((x: any) => !excludeRequestId || x.request_id !== excludeRequestId)
        .slice(0, Math.min(limit, MAX_HISTORY_MESSAGES))
        .reverse()
        .map((x: any) => ({ role: x.role, content: String(x.content ?? "") }));
    },
    async loadContext(conversationId: string, ownerId: string): Promise<any | null> {
      const rows = await sbGet(env, `/rest/v1/sai_context_states?conversation_id=eq.${encodeURIComponent(conversationId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=*&limit=1`);
      return Array.isArray(rows) ? rows[0] ?? null : null;
    },
    async saveInputAttachments(conversationId: string, ownerId: string, attachments: any[]) {
      if (!attachments.length) return;
      const rows = attachments.slice(0, 32).map((a: any) => ({
        attachment_id: String(a.attachmentId),
        owner_id: ownerId,
        conversation_id: conversationId,
        kind: String(a.kind || "UNKNOWN"),
        file_name: String(a.fileName || "file"),
        mime_type: String(a.mimeType || "application/octet-stream"),
        size_bytes: Number(a.sizeBytes || 0),
        sha256: a.sha256 || null,
        parent_attachment_id: a.parentAttachmentId || null,
        storage_path: null,
        metadata: { source: "android", localPreviewSummary: a.localPreviewSummary || null },
        updated_at: new Date().toISOString()
      }));
      await sbPost(env, "/rest/v1/sai_attachments?on_conflict=attachment_id", rows, "resolution=merge-duplicates,return=minimal");
    },
    async saveTaskStart(requestId: string, conversationId: string, round: number, task: Task, mode: string) {
      await sbPost(env, "/rest/v1/sai_task_runs?on_conflict=request_id,task_id", {
        request_id: requestId,
        conversation_id: conversationId,
        round_number: round,
        task_id: task.id,
        role: task.role,
        execution_mode: mode,
        status: "RUNNING",
        operation: task.operation || null,
        output_format: task.outputFormat || null,
        output_file_name: task.fileName || null,
        depends_on: task.dependsOn ?? [],
        input_attachment_ids: task.attachmentIds ?? [],
        output_attachment_ids: [],
        result_summary: null,
        result_json: null,
        duration_ms: null,
        updated_at: new Date().toISOString()
      }, "resolution=merge-duplicates,return=minimal");
    },
    async saveTaskResult(requestId: string, task: Task, result: TaskResult, mode: string, durationMs: number) {
      await sbPatch(env, `/rest/v1/sai_task_runs?request_id=eq.${encodeURIComponent(requestId)}&task_id=eq.${encodeURIComponent(task.id)}`, {
        status: result.success ? "COMPLETED" : "FAILED",
        execution_mode: mode,
        output_attachment_ids: [result.generatedImage?.attachmentId, result.generatedFile?.attachmentId].filter(Boolean),
        result_summary: String(result.text ?? result.error ?? "").slice(0, 4000),
        result_json: compactResult(result),
        duration_ms: durationMs,
        updated_at: new Date().toISOString()
      });
    },
    async saveContext(conversationId: string, ownerId: string, context: PersistedContext) {
      await sbPost(env, "/rest/v1/sai_context_states?on_conflict=conversation_id", {
        conversation_id: conversationId,
        owner_id: ownerId,
        pending_question_prompt: context.pendingQuestionPrompt ?? null,
        pending_question_message_id: context.pendingQuestionMessageId ?? null,
        active_reference_image_id: context.activeReferenceImageId ?? null,
        last_generated_image_id: context.lastGeneratedImageId ?? null,
        last_user_image_id: context.lastUserImageId ?? null,
        image_edit_lineage: context.imageEditLineage ?? [],
        known_attachment_ids: context.knownAttachmentIds ?? [],
        recent_task_results: context.recentTaskResults ?? [],
        updated_at: new Date().toISOString()
      }, "resolution=merge-duplicates,return=minimal");
    },
    async completeRequest(requestId: string, response: any) {
      await sbPatch(env, `/rest/v1/sai_request_runs?request_id=eq.${encodeURIComponent(requestId)}`, {
        status: "COMPLETED",
        response_json: response,
        error_message: null,
        updated_at: new Date().toISOString(),
        completed_at: new Date().toISOString()
      });
    },
    async loadPersonalization(ownerId: string, query: string) {
      const [memories, instructionsRows, profileRows] = await Promise.all([
        sbGet(env, `/rest/v1/sai_memories?owner_id=eq.${encodeURIComponent(ownerId)}&enabled=eq.true&select=id,memory_key,content,category,importance,source,created_at,updated_at&order=importance.desc,updated_at.desc&limit=80`),
        sbGet(env, `/rest/v1/sai_custom_instructions?owner_id=eq.${encodeURIComponent(ownerId)}&select=instructions,enabled&limit=1`),
        sbGet(env, `/rest/v1/sai_user_profiles?owner_id=eq.${encodeURIComponent(ownerId)}&select=about_me_enabled,profile_text&limit=1`)
      ]);
      const all = Array.isArray(memories) ? memories : [];
      const relevant = rankMemories(all, query).slice(0, 24);
      const instructionRow = Array.isArray(instructionsRows) ? instructionsRows[0] : null;
      const profileRow = Array.isArray(profileRows) ? profileRows[0] : null;
      return {
        memories: relevant.map((x: any) => ({ id: x.id, memoryKey: x.memory_key, content: x.content, category: x.category, importance: x.importance, source: x.source })),
        customInstructions: instructionRow?.enabled === false ? "" : String(instructionRow?.instructions ?? ""),
        aboutMeEnabled: profileRow?.about_me_enabled !== false,
        aboutMe: profileRow?.about_me_enabled === false ? "" : String(profileRow?.profile_text ?? "")
      };
    },
    async upsertMemory(ownerId: string, memoryKey: string, content: string, category: string, importance: number, source: string) {
      await sbPost(env, "/rest/v1/sai_memories?on_conflict=owner_id,memory_key", {
        owner_id: ownerId, memory_key: memoryKey, content: content.slice(0, 2000), category: category.slice(0, 40), importance: Math.max(1, Math.min(5, Math.round(importance))), source, enabled: true, updated_at: new Date().toISOString()
      }, "resolution=merge-duplicates,return=minimal");
    },
    async deleteMemory(ownerId: string, memoryId: string) {
      await sbDelete(env, `/rest/v1/sai_memories?id=eq.${encodeURIComponent(memoryId)}&owner_id=eq.${encodeURIComponent(ownerId)}`);
    },
    async applyMemoryActions(ownerId: string, actions: MemoryAction[]) {
      for (const action of actions.slice(0, 8)) {
        if (action.action === "DELETE" && action.memoryId) {
          await this.deleteMemory(ownerId, action.memoryId);
          continue;
        }
        if (action.action === "UPSERT" && action.content?.trim() && !looksLikeSecret(action.content)) {
          const key = String(action.memoryKey ?? `model_${crypto.randomUUID()}`).slice(0, 120);
          await this.upsertMemory(ownerId, key, action.content.trim(), String(action.category ?? "general"), Number(action.importance ?? 3), "model");
        }
      }
    },
    async saveInstructions(ownerId: string, instructions: string) {
      await sbPost(env, "/rest/v1/sai_custom_instructions?on_conflict=owner_id", { owner_id: ownerId, instructions: instructions.slice(0, 8000), enabled: Boolean(instructions.trim()), updated_at: new Date().toISOString() }, "resolution=merge-duplicates,return=minimal");
    },
    async saveAboutMe(ownerId: string, profileText: string) {
      await sbPost(env, "/rest/v1/sai_user_profiles?on_conflict=owner_id", { owner_id: ownerId, about_me_enabled: true, profile_text: profileText.slice(0, 5000), updated_at: new Date().toISOString() }, "resolution=merge-duplicates,return=minimal");
    },
    async setAboutMeEnabled(ownerId: string, enabledValue: boolean) {
      await sbPost(env, "/rest/v1/sai_user_profiles?on_conflict=owner_id", { owner_id: ownerId, about_me_enabled: enabledValue, updated_at: new Date().toISOString() }, "resolution=merge-duplicates,return=minimal");
    },
    async logUsage(ownerId: string, requestId: string, modelKey: string, intentType: string, durationMs: number, response: any) {
      try {
        await sbPost(env, "/rest/v1/model_usage", {
          owner_id: ownerId,
          model_key: modelKey,
          intent_type: intentType,
          request_id: requestId,
          usage_metadata: {
            ecosystemId: env.ECOSYSTEM_ID,
            durationMs,
            providerUsage: extractUsage(response)
          }
        }, "return=minimal");
      } catch {
        // Telemetry must never prevent the controller from returning the AI result.
      }
    },
    async persistGeneratedArtifacts(conversationId: string, requestId: string, ownerId: string, results: TaskResult[]) {
      const stored: Array<{ taskId: string; kind: "IMAGE" | "FILE"; downloadUrl: string }> = [];
      for (const result of results) {
        if (result.generatedImage?.base64Data) {
          try {
            const x = result.generatedImage;
            const storedArtifact = await storeArtifact(env, ownerId, conversationId, requestId, result.taskId, "IMAGE", x.fileName || "sai-image.png", x.mimeType || "image/png", x.base64Data);
            if (storedArtifact) {
              stored.push({ taskId: result.taskId, kind: "IMAGE", downloadUrl: storedArtifact.downloadUrl });
              await this.saveArtifactMetadata(conversationId, requestId, ownerId, x, storedArtifact.path, "IMAGE");
            }
          } catch {
            // Binary fallback remains in the response when durable storage is unavailable.
          }
        }
        if (result.generatedFile?.base64Data) {
          try {
            const x = result.generatedFile;
            const storedArtifact = await storeArtifact(env, ownerId, conversationId, requestId, result.taskId, "FILE", x.fileName || "sai-output.bin", x.mimeType || "application/octet-stream", x.base64Data);
            if (storedArtifact) {
              stored.push({ taskId: result.taskId, kind: "FILE", downloadUrl: storedArtifact.downloadUrl });
              await this.saveArtifactMetadata(conversationId, requestId, ownerId, x, storedArtifact.path, "FILE");
            }
          } catch {
            // Binary fallback remains in the response when durable storage is unavailable.
          }
        }
      }
      return stored;
    },
    async saveArtifactMetadata(conversationId: string, requestId: string, ownerId: string, artifact: any, storagePath: string, kind: "IMAGE" | "FILE") {
      await sbPost(env, "/rest/v1/sai_attachments?on_conflict=attachment_id", {
        attachment_id: String(artifact.attachmentId),
        owner_id: ownerId,
        conversation_id: conversationId,
        kind,
        file_name: String(artifact.fileName || "output"),
        mime_type: String(artifact.mimeType || "application/octet-stream"),
        size_bytes: Number(artifact.sizeBytes || 0),
        sha256: null,
        parent_attachment_id: artifact.parentAttachmentId || null,
        storage_path: storagePath,
        metadata: { generated: true, revisedPrompt: artifact.revisedPrompt || null },
        updated_at: new Date().toISOString()
      }, "resolution=merge-duplicates,return=minimal");
      if (kind === "IMAGE") {
        await sbPost(env, "/rest/v1/generated_images", {
          owner_id: ownerId,
          request_id: requestId,
          conversation_id: conversationId,
          prompt: String(artifact.prompt || artifact.revisedPrompt || "S AI image"),
          revised_prompt: artifact.revisedPrompt || null,
          model_key: "image-generator",
          storage_path: storagePath,
          width: artifact.width || null,
          height: artifact.height || null
        }, "return=minimal");
      }
    }
  };
}

async function storeArtifact(
  env: Env,
  ownerId: string,
  conversationId: string,
  requestId: string,
  taskId: string,
  kind: "IMAGE" | "FILE",
  fileName: string,
  mimeType: string,
  base64Data: string
): Promise<{ path: string; downloadUrl: string } | null> {
  const bytes = decodeBase64(base64Data);
  if (!bytes.length || bytes.byteLength > MAX_ARTIFACT_BYTES_FOR_SERVER_STORAGE) return null;
  const safeName = safeFileName(fileName);
  const ext = extension(safeName) || (kind === "IMAGE" ? "png" : "bin");
  const safeTaskId = safeFileName(taskId);
  const path = `${ownerId}/${conversationId}/${requestId}/${safeTaskId}.${ext}`;
  const key = env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "";
  const base = String(env.SUPABASE_URL || "").replace(/\/$/, "");
  if (!base || !key) return null;

  const upload = await fetch(`${base}/storage/v1/object/${ARTIFACT_BUCKET}/${encodeStoragePath(path)}`, {
    method: "POST",
    headers: {
      apikey: key,
      Authorization: `Bearer ${key}`,
      "Content-Type": mimeType,
      "Cache-Control": "31536000",
      "x-upsert": "false"
    },
    body: bytes
  });
  if (!upload.ok && upload.status !== 409) return null;

  const sign = await fetch(`${base}/storage/v1/object/sign/${ARTIFACT_BUCKET}/${encodeStoragePath(path)}`, {
    method: "POST",
    headers: {
      apikey: key,
      Authorization: `Bearer ${key}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ expiresIn: 86400 })
  });
  if (!sign.ok) return null;
  const data = await sign.json() as any;
  const signed = String(data?.signedURL || data?.signedUrl || "");
  if (!signed) return null;
  const downloadUrl = signed.startsWith("http") ? signed : `${base}/storage/v1${signed.startsWith("/") ? signed : `/${signed}`}`;
  return { path, downloadUrl };
}

function summarizeAttachments(attachments: any[]): any[] {
  return attachments.slice(0, 32).map((a: any) => ({
    attachmentId: a.attachmentId,
    kind: a.kind,
    fileName: a.fileName,
    mimeType: a.mimeType,
    sizeBytes: a.sizeBytes,
    sha256: a.sha256,
    parentAttachmentId: a.parentAttachmentId
  }));
}

function summarizeResponseArtifacts(response: any): any[] {
  return [
    ...(response.generatedImages ?? []).map((x: any) => ({ attachmentId: x.attachmentId, kind: "IMAGE", downloadUrl: x.downloadUrl, parentAttachmentId: x.parentAttachmentId })),
    ...(response.generatedFiles ?? []).map((x: any) => ({ attachmentId: x.attachmentId, kind: "DOCUMENT", fileName: x.fileName, downloadUrl: x.downloadUrl }))
  ];
}

function deriveTitle(text: string): string {
  const one = text.replace(/\s+/g, " ").trim();
  if (!one) return "محادثة جديدة";
  return one.length <= 42 ? one : `${one.slice(0, 40)}…`;
}

function extractUsage(x: any): any {
  const u = x?.usage ?? x?.result?.usage ?? x?.metadata?.usage;
  if (!u || typeof u !== "object") return null;
  return {
    promptTokens: u.prompt_tokens ?? u.input_tokens ?? u.promptTokens ?? null,
    completionTokens: u.completion_tokens ?? u.output_tokens ?? u.completionTokens ?? null,
    totalTokens: u.total_tokens ?? u.totalTokens ?? null
  };
}

async function sbGet(env: Env, path: string): Promise<any> {
  const r = await sbFetch(env, "GET", path);
  if (!r.ok) return null;
  return r.json();
}

async function sbPost(env: Env, path: string, body: any, prefer = "return=minimal"): Promise<void> {
  const r = await sbFetch(env, "POST", path, body, prefer);
  if (!r.ok) throw new Error(`Supabase POST failed (${r.status})`);
}

async function sbPatch(env: Env, path: string, body: any): Promise<void> {
  const r = await sbFetch(env, "PATCH", path, body, "return=minimal");
  if (!r.ok) throw new Error(`Supabase PATCH failed (${r.status})`);
}
async function sbDelete(env: Env, path: string): Promise<void> {
  const r = await sbFetch(env, "DELETE", path, undefined, "return=minimal");
  if (!r.ok) throw new Error(`Supabase DELETE failed (${r.status})`);
}

async function sbFetch(env: Env, method: string, path: string, body?: any, prefer?: string): Promise<Response> {
  const key = env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "";
  const base = String(env.SUPABASE_URL || "").replace(/\/$/, "");
  if (!base || !key) throw new Error("Supabase persistence is not configured");
  return fetch(`${base}${path}`, {
    method,
    headers: {
      apikey: key,
      Authorization: `Bearer ${key}`,
      ...(body !== undefined ? { "content-type": "application/json" } : {}),
      ...(prefer ? { Prefer: prefer } : {})
    },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
}

function decodeBase64(value: string): Uint8Array {
  const raw = String(value).replace(/^data:[^;]+;base64,/, "").replace(/\s+/g, "");
  const binary = atob(raw);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function safeFileName(value: string): string {
  return String(value || "file").replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 120) || "file";
}

function encodeStoragePath(path: string): string {
  return path.split("/").map(encodeURIComponent).join("/");
}

function extension(name: string): string {
  const clean = String(name || "").toLowerCase().split("?")[0];
  const i = clean.lastIndexOf(".");
  return i >= 0 ? clean.slice(i + 1) : "";
}

function rankMemories(rows: any[], query: string): any[] {
  const q = String(query || "").toLowerCase();
  if (!q.trim()) return rows;
  const terms = q.split(/[^\p{L}\p{N}]+/u).filter(x => x.length >= 2).slice(0, 16);
  const scored = rows
    .map(row => {
      const hay = `${row.memory_key ?? ""} ${row.content ?? ""} ${row.category ?? ""}`.toLowerCase();
      const score = terms.reduce((n, term) => n + (hay.includes(term) ? 1 : 0), 0);
      return { row, score };
    })
    .sort((a, b) => (b.score - a.score) || (Number(b.row.importance ?? 0) - Number(a.row.importance ?? 0)));
  const matched = scored.filter(x => x.score > 0).map(x => x.row);
  return matched.length ? matched : scored.slice(0, 12).map(x => x.row);
}

function extractExplicitMemory(text: string): { memoryKey: string; content: string } | null {
  const patterns = [
    /^(?:.*?)(?:احفظ(?:ها|ه)?(?:\s+في)?\s+ذاكرتك|تذكر(?:\s+أن)?|تذكّر(?:\s+أن)?)[\s:،-]*(.+)$/iu,
    /^(?:.*?)(?:remember(?:\s+that)?|save this to memory|memorize)[\s:,:-]*(.+)$/iu,
    /^(?:.*?)(?:recuerda(?:\s+que)?|guarda esto en tu memoria)[\s:,:-]*(.+)$/iu,
    /^(?:.*?)(?:lembre-se(?:\s+de)?|guarde isto na memória)[\s:,:-]*(.+)$/iu,
    /^(?:.*?)(?:记住(?:这个|这件事)?|请记住)[\s:：，-]*(.+)$/iu
  ];
  for (const pattern of patterns) {
    const m = text.trim().match(pattern);
    if (m?.[1]?.trim()) return { memoryKey: `explicit_${crypto.randomUUID()}`, content: m[1].trim().slice(0, 2000) };
  }
  return null;
}

function looksLikeSecret(text: string): boolean {
  const value = String(text || "");
  return /(?:password|passwd|api[_ -]?key|secret|verification code|otp|كلمة المرور|رمز التحقق|مفتاح api|senha|senha da conta|验证码|密码)\s*[:=]/iu.test(value)
    || /(?:sk-|ghp_|AIza|xox[baprs]-)[A-Za-z0-9_-]{12,}/.test(value)
    || /\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14})\b/.test(value);
}

function isUuid(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);
}

function safeJson(s: string): any {
  try { return JSON.parse(s); } catch { return null; }
}

async function callModel(model: string, payload: any, ai: Ai): Promise<any> {
  return ai.run(model, payload);
}

function extractText(x: any): string {
  return String(x?.response ?? x?.text ?? x?.result?.response ?? x?.result?.text ?? x?.choices?.[0]?.message?.content ?? "");
}

function extractJsonObject(s: string): string {
  const a = s.indexOf("{");
  const b = s.lastIndexOf("}");
  return a >= 0 && b > a ? s.slice(a, b + 1) : s;
}

function cleanReplyFormatting(text: string): string {
  const parts = String(text || "").split(/(```[\s\S]*?```)/g);
  return parts
    .map((part, idx) => (idx % 2 === 1 ? part : part.replace(/\*{2,3}/g, "")))
    .join("");
}

function parsePersDirective(rawText: string): { cleanText: string; persUpdate: any | null } {
  const match = String(rawText || "").match(/<sai_pers>([\s\S]*?)<\/sai_pers>/i);
  if (!match) return { cleanText: rawText, persUpdate: null };
  let persUpdate: any = null;
  try { persUpdate = JSON.parse(match[1]); } catch { persUpdate = null; }
  const cleanText = rawText.replace(/<sai_pers>[\s\S]*?<\/sai_pers>/gi, "").trim();
  return { cleanText, persUpdate };
}

function corsPreflight(): Response {
  return new Response(null, { status: 204, headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "authorization,content-type,x-sai-internal-token,x-sai-user-id", "access-control-allow-methods": "POST,OPTIONS" } });
}
function ok(data: unknown): Response {
  return new Response(JSON.stringify(data), { status: 200, headers: { "content-type": "application/json", "access-control-allow-origin": "*" } });
}
function bad(status: number, error: string): Response {
  return new Response(JSON.stringify({ success: false, error }), { status, headers: { "content-type": "application/json" } });
}
async function verifyInternal(r: Request, e: Env) {
  return Boolean(e.INTERNAL_TOKEN) && r.headers.get("x-sai-internal-token") === e.INTERNAL_TOKEN;
}

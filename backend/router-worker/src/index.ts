interface Env {
  SUPABASE_URL: string;
  SUPABASE_SERVER_KEY?: string;
  SUPABASE_SERVICE_ROLE_KEY?: string;
  ADMIN_EMAIL?: string;
  ECOSYSTEM_1_ORCHESTRATOR_URL: string;
  ECOSYSTEM_2_ORCHESTRATOR_URL: string;
  ECOSYSTEM_3_ORCHESTRATOR_URL: string;
  ECOSYSTEM_1_TOKEN: string;
  ECOSYSTEM_2_TOKEN: string;
  ECOSYSTEM_3_TOKEN: string;
}

type Slot = 1 | 2 | 3;

interface VerifiedUser {
  id: string;
  email: string;
}

export default {
  async fetch(request: Request, env: Env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors() });
    const reqUrl = new URL(request.url);
    if (request.method === "GET" && reqUrl.pathname === "/health") {
      return json({
        success: true,
        service: "S AI Router",
        status: "online",
        ecosystemsConfigured: [
          Boolean(env.ECOSYSTEM_1_ORCHESTRATOR_URL && env.ECOSYSTEM_1_TOKEN),
          Boolean(env.ECOSYSTEM_2_ORCHESTRATOR_URL && env.ECOSYSTEM_2_TOKEN),
          Boolean(env.ECOSYSTEM_3_ORCHESTRATOR_URL && env.ECOSYSTEM_3_TOKEN)
        ].filter(Boolean).length
      }, 200);
    }
    try {
      const auth = request.headers.get("authorization");
      const user = await verify(auth, env);
      if (!user?.id) return json({ success: false, error: "Unauthorized" }, 401);

      if (reqUrl.pathname.startsWith("/v1/admin")) {
        return await handleAdmin(request, reqUrl, user, env);
      }

      const slot = await assign(user.id, env);
      if (request.method === "POST" && reqUrl.pathname === "/v1/account/ensure-ecosystem") {
        return json({ success: true, ecosystemId: slot }, 200);
      }

      const ecosystems: Array<{ url?: string; token?: string }> = [
        { url: env.ECOSYSTEM_1_ORCHESTRATOR_URL, token: env.ECOSYSTEM_1_TOKEN },
        { url: env.ECOSYSTEM_2_ORCHESTRATOR_URL, token: env.ECOSYSTEM_2_TOKEN },
        { url: env.ECOSYSTEM_3_ORCHESTRATOR_URL, token: env.ECOSYSTEM_3_TOKEN }
      ];

      const preferred = ecosystems[slot - 1];
      const active = (preferred?.url && preferred?.token)
        ? preferred
        : ecosystems.find(item => Boolean(item.url && item.token));
      const target = active?.url?.replace(/\/$/, "");
      const internalToken = active?.token;
      if (!target || !internalToken) return json({ success: false, error: "AI service unavailable" }, 503);

      const h = new Headers(request.headers);
      h.delete("host");
      h.set("x-sai-internal-token", internalToken);
      // This value is produced by Router after JWT verification. A client cannot override it.
      h.set("x-sai-user-id", user.id);

      const upstream = new URL(target + reqUrl.pathname + reqUrl.search);
      const r = await fetch(new Request(upstream, {
        method: request.method,
        headers: h,
        body: ["GET", "HEAD"].includes(request.method) ? undefined : request.body
      }));

      const out = new Response(r.body, r);
      Object.entries(cors()).forEach(([k, v]) => out.headers.set(k, v));
      return out;
    } catch (e) {
      return json({ success: false, error: e instanceof Error ? e.message : "Router error" }, 500);
    }
  }
};

function serverKey(env: Env): string {
  return env.SUPABASE_SERVER_KEY || env.SUPABASE_SERVICE_ROLE_KEY || "";
}

function configuredOwnerEmail(env: Env): string {
  return String(env.ADMIN_EMAIL || "m70856991@gmail.com").trim().toLowerCase();
}

async function verify(auth: string | null, env: Env): Promise<VerifiedUser | null> {
  const key = serverKey(env);
  if (!auth?.startsWith("Bearer ") || !key) return null;
  const r = await fetch(`${env.SUPABASE_URL.replace(/\/$/, "")}/auth/v1/user`, {
    headers: {
      apikey: key,
      Authorization: auth
    }
  });
  if (!r.ok) return null;
  const payload = await r.json() as any;
  const id = String(payload?.id || "").trim();
  if (!id) return null;
  return {
    id,
    email: String(payload?.email || payload?.user_metadata?.email || "").trim().toLowerCase()
  };
}

async function assign(uid: string, env: Env): Promise<Slot> {
  const key = serverKey(env);
  const r = await fetch(`${env.SUPABASE_URL.replace(/\/$/, "")}/rest/v1/rpc/assign_user_ecosystem_round_robin`, {
    method: "POST",
    headers: {
      apikey: key,
      Authorization: `Bearer ${key}`,
      "content-type": "application/json"
    },
    body: JSON.stringify({ p_user_id: uid })
  });
  if (!r.ok) throw new Error("Ecosystem assignment failed");
  const n = Number(await r.json());
  if (![1, 2, 3].includes(n)) throw new Error("Invalid ecosystem assignment");
  return n as Slot;
}

async function handleAdmin(request: Request, url: URL, user: VerifiedUser, env: Env): Promise<Response> {
  const ownerEmail = configuredOwnerEmail(env);
  if (!user.email || user.email !== ownerEmail) {
    return json({ success: false, error: "Forbidden: owner account required" }, 403);
  }
  const key = serverKey(env);
  const base = String(env.SUPABASE_URL || "").replace(/\/$/, "");
  if (!base || !key) return json({ success: false, error: "Admin database not configured" }, 503);

  const sb = async (method: string, path: string, body?: any, prefer?: string) => {
    const r = await fetch(`${base}${path}`, {
      method,
      headers: {
        apikey: key,
        Authorization: `Bearer ${key}`,
        ...(body !== undefined ? { "content-type": "application/json" } : {}),
        ...(prefer ? { Prefer: prefer } : {})
      },
      body: body === undefined ? undefined : JSON.stringify(body)
    });
    const text = await r.text();
    let parsed: any = null;
    try { parsed = text ? JSON.parse(text) : null; } catch { parsed = text; }
    if (!r.ok) throw new Error(parsed?.message || parsed?.error_description || parsed?.error || `Supabase HTTP ${r.status}`);
    return parsed;
  };

  if (request.method === "GET" && url.pathname === "/v1/admin/overview") {
    const [stats, workers, distRows, users] = await Promise.all([
      sb("POST", "/rest/v1/rpc/admin_get_overview_stats", {}),
      sb("GET", "/rest/v1/sai_worker_nodes?select=*&order=ecosystem_id.asc,created_at.asc"),
      sb("GET", "/rest/v1/sai_distribution_config?id=eq.1&select=*&limit=1"),
      sb("POST", "/rest/v1/rpc/admin_list_users", { p_limit: 200 })
    ]);
    return json({
      success: true,
      ownerEmail,
      stats: stats || {},
      workers: Array.isArray(workers) ? workers : [],
      distribution: Array.isArray(distRows) ? (distRows[0] ?? null) : null,
      users: Array.isArray(users) ? users : [],
      modelArchitecture: {
        routerModel: "@cf/zai-org/glm-4.7-flash",
        textAndDocumentModel: "@cf/google/gemma-4-26b-a4b-it",
        visionModel: "@cf/meta/llama-4-scout-17b-16e-instruct",
        imageStandardModel: "@cf/black-forest-labs/flux-2-klein-4b",
        imageHighQualityModel: "black-forest-labs/flux-3-image-klein",
        speechModel: "@cf/openai/whisper-large-v3-turbo",
        ecosystemsCount: 3
      }
    }, 200);
  }

  if (request.method === "GET" && url.pathname === "/v1/admin/workers") {
    const workers = await sb("GET", "/rest/v1/sai_worker_nodes?select=*&order=ecosystem_id.asc,created_at.asc");
    return json({ success: true, workers: Array.isArray(workers) ? workers : [] }, 200);
  }

  if (request.method === "POST" && url.pathname === "/v1/admin/workers") {
    const body = await request.json() as any;
    const workerUrl = String(body.workerUrl || body.worker_url || "").trim().replace(/\/$/, "");
    const workerName = String(body.name || body.workerName || body.worker_name || "").trim() || "Worker Node";
    const ecosystemId = Math.max(1, Math.min(3, Number(body.ecosystemId ?? body.ecosystem_id ?? 1)));
    const maxUsers = Math.max(1, Math.min(10000, Number(body.maxUsers ?? body.max_users ?? 30)));
    const isActive = body.isActive !== false && body.enabled !== false;
    const notes = String(body.notes || "").slice(0, 300);
    if (!/^https?:\/\/[a-z0-9.-]+/i.test(workerUrl)) {
      return json({ success: false, error: "Valid https:// workerUrl is required" }, 400);
    }
    const saved = await sb("POST", "/rest/v1/sai_worker_nodes?on_conflict=worker_url", {
      name: workerName.slice(0, 100),
      worker_url: workerUrl,
      ecosystem_id: ecosystemId,
      is_active: isActive,
      max_users: maxUsers,
      notes,
      updated_at: new Date().toISOString()
    }, "resolution=merge-duplicates,return=representation");
    return json({ success: true, worker: Array.isArray(saved) ? saved[0] : saved }, 200);
  }

  if (request.method === "POST" && url.pathname === "/v1/admin/workers/test") {
    const body = await request.json() as any;
    const workerUrl = String(body.workerUrl || "").trim().replace(/\/$/, "");
    if (!/^https?:\/\/[a-z0-9.-]+/i.test(workerUrl)) {
      return json({ success: false, error: "Valid https:// workerUrl is required" }, 400);
    }
    const started = Date.now();
    let okStatus = false;
    let statusCode = 0;
    let payload: any = null;
    try {
      const probe = await fetch(`${workerUrl}/health`, { method: "GET" });
      statusCode = probe.status;
      okStatus = probe.ok;
      try { payload = await probe.json(); } catch { payload = null; }
    } catch (err) {
      return json({ success: false, online: false, status: 0, statusCode: 0, latencyMs: Date.now() - started, error: err instanceof Error ? err.message : "Unreachable" }, 200);
    }
    const latencyMs = Date.now() - started;
    return json({ success: okStatus, online: okStatus, status: statusCode, statusCode, latencyMs, health: payload }, 200);
  }

  if (request.method === "DELETE" && url.pathname.startsWith("/v1/admin/workers/")) {
    const workerId = decodeURIComponent(url.pathname.slice("/v1/admin/workers/".length)).trim();
    if (!workerId) return json({ success: false, error: "Worker id required" }, 400);
    await sb("DELETE", `/rest/v1/sai_worker_nodes?id=eq.${encodeURIComponent(workerId)}`, undefined, "return=minimal");
    return json({ success: true, deletedId: workerId }, 200);
  }

  if (request.method === "GET" && url.pathname === "/v1/admin/users") {
    const limit = Math.max(1, Math.min(1000, Number(url.searchParams.get("limit") || 200)));
    const users = await sb("POST", "/rest/v1/rpc/admin_list_users", { p_limit: limit });
    return json({ success: true, users: Array.isArray(users) ? users : [] }, 200);
  }

  if (request.method === "POST" && url.pathname === "/v1/admin/users/assign") {
    const body = await request.json() as any;
    const targetUserId = String(body.userId || "").trim();
    const ecosystemId = Math.max(1, Math.min(3, Number(body.ecosystemId ?? 1)));
    if (!targetUserId) return json({ success: false, error: "userId is required" }, 400);
    await sb("POST", "/rest/v1/rpc/admin_set_user_ecosystem", { p_user_id: targetUserId, p_ecosystem_id: ecosystemId });
    return json({ success: true, userId: targetUserId, ecosystemId }, 200);
  }

  if (request.method === "DELETE" && url.pathname.startsWith("/v1/admin/users/")) {
    const targetUserId = decodeURIComponent(url.pathname.slice("/v1/admin/users/".length)).trim();
    if (!targetUserId) return json({ success: false, error: "userId is required" }, 400);
    if (targetUserId === user.id) return json({ success: false, error: "Cannot delete active owner account" }, 400);
    const delResp = await fetch(`${base}/auth/v1/admin/users/${encodeURIComponent(targetUserId)}`, {
      method: "DELETE",
      headers: { apikey: key, Authorization: `Bearer ${key}` }
    });
    if (!delResp.ok) {
      const errTxt = await delResp.text();
      return json({ success: false, error: `Auth delete failed (${delResp.status}): ${errTxt.slice(0, 200)}` }, 502);
    }
    return json({ success: true, deletedUserId: targetUserId }, 200);
  }

  if (request.method === "POST" && url.pathname === "/v1/admin/distribution") {
    const body = await request.json() as any;
    const routingMode = ["user_quota_slot", "round_robin", "failover_only"].includes(String(body.routingMode || ""))
      ? String(body.routingMode)
      : "user_quota_slot";
    const defaultMaxUsers = Math.max(1, Math.min(10000, Number(body.defaultMaxUsersPerWorker ?? 30)));
    const ecosystemCount = Math.max(1, Math.min(3, Number(body.ecosystemCount ?? 3)));
    const updated = await sb("POST", "/rest/v1/sai_distribution_config?on_conflict=id", {
      id: 1,
      routing_mode: routingMode,
      default_max_users_per_worker: defaultMaxUsers,
      ecosystem_count: ecosystemCount,
      updated_at: new Date().toISOString()
    }, "resolution=merge-duplicates,return=representation");
    return json({ success: true, distribution: Array.isArray(updated) ? updated[0] : updated }, 200);
  }

  return json({ success: false, error: "Admin endpoint not found" }, 404);
}

function cors() {
  return {
    "access-control-allow-origin": "*",
    "access-control-allow-headers": "authorization,content-type",
    "access-control-allow-methods": "GET,POST,DELETE,PATCH,OPTIONS"
  };
}

function json(x: any, s = 200) {
  return new Response(JSON.stringify(x), {
    status: s,
    headers: { "content-type": "application/json", ...cors() }
  });
}

import { verifyBearerToken } from "./auth";
import { getOpenRouterCredits } from "./openrouter";
import type { GeminiQuota, QuotaWindow, StatusResponse, StoredQuotaPayload } from "./types";

const QUOTA_KV_KEY = "quota:latest:v1";
const STALE_THRESHOLD_MS = 15 * 60 * 1000; // 15 minutes
const MAX_BODY_BYTES = 32 * 1024;

interface WorkerSecrets {
  PUSH_TOKEN?: string;
  READ_TOKEN?: string;
  OPENROUTER_API_KEY?: string;
}

type AppEnv = Env & WorkerSecrets;

function jsonResponse(body: unknown, status = 200): Response {
  return Response.json(body, {
    status,
    headers: {
      "Cache-Control": "no-store",
    },
  });
}

function parseQuotaWindow(raw: unknown): QuotaWindow | null {
  if (!raw || typeof raw !== "object") {
    return null;
  }
  const obj = raw as Record<string, unknown>;
  const pct = obj.remainingPct;
  if (typeof pct !== "number" || !Number.isFinite(pct)) {
    return null;
  }

  let resetAt: string | null = null;
  if (typeof obj.resetAt === "string" && obj.resetAt.trim().length > 0) {
    const parsed = Date.parse(obj.resetAt);
    if (!Number.isNaN(parsed)) {
      resetAt = new Date(parsed).toISOString();
    }
  }

  return {
    remainingPct: Math.max(0, Math.min(100, Math.round(pct * 10) / 10)),
    resetAt,
    label: typeof obj.label === "string" ? obj.label.slice(0, 64) : undefined,
  };
}

function parsePushPayload(raw: unknown): { gemini: GeminiQuota; sourceHost?: string } | null {
  if (!raw || typeof raw !== "object") {
    return null;
  }
  const body = raw as Record<string, unknown>;
  const geminiRaw = body.gemini;
  if (!geminiRaw || typeof geminiRaw !== "object") {
    return null;
  }
  const g = geminiRaw as Record<string, unknown>;
  const fiveHour = parseQuotaWindow(g.fiveHour);
  const weekly = parseQuotaWindow(g.weekly);

  if (!fiveHour || !weekly) {
    return null;
  }

  return {
    gemini: {
      fiveHour,
      weekly,
      plan: typeof g.plan === "string" ? g.plan.slice(0, 64) : null,
      accountLabel: typeof g.accountLabel === "string" ? g.accountLabel.slice(0, 64) : null,
    },
    sourceHost: typeof body.sourceHost === "string" ? body.sourceHost.slice(0, 64) : undefined,
  };
}

async function handlePush(request: Request, env: AppEnv): Promise<Response> {
  const authorized = await verifyBearerToken(request.headers.get("Authorization"), env.PUSH_TOKEN);
  if (!authorized) {
    console.log(JSON.stringify({ message: "push_unauthorized" }));
    return jsonResponse({ error: "Unauthorized" }, 401);
  }

  const contentLength = Number(request.headers.get("Content-Length") ?? "0");
  if (contentLength > MAX_BODY_BYTES) {
    return jsonResponse({ error: "Payload too large" }, 413);
  }

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return jsonResponse({ error: "Invalid JSON body" }, 400);
  }

  const parsed = parsePushPayload(body);
  if (!parsed) {
    return jsonResponse(
      { error: "Invalid payload: expected { gemini: { fiveHour: { remainingPct, resetAt }, weekly: { remainingPct, resetAt } } }" },
      400
    );
  }

  const stored: StoredQuotaPayload = {
    schemaVersion: 1,
    gemini: parsed.gemini,
    pushedAt: new Date().toISOString(),
    sourceHost: parsed.sourceHost,
  };

  await env.GEHIHI_KV.put(QUOTA_KV_KEY, JSON.stringify(stored));
  console.log(
    JSON.stringify({
      message: "quota_pushed",
      fiveHourPct: stored.gemini.fiveHour.remainingPct,
      weeklyPct: stored.gemini.weekly.remainingPct,
      sourceHost: stored.sourceHost ?? "unknown",
    })
  );

  return jsonResponse({ ok: true, pushedAt: stored.pushedAt }, 200);
}

async function handleStatus(request: Request, env: AppEnv): Promise<Response> {
  const authorized = await verifyBearerToken(request.headers.get("Authorization"), env.READ_TOKEN);
  if (!authorized) {
    console.log(JSON.stringify({ message: "status_unauthorized" }));
    return jsonResponse({ error: "Unauthorized" }, 401);
  }

  const url = new URL(request.url);
  const includeOpenRouter = url.searchParams.get("include_openrouter") === "1";
  const forceRefresh = url.searchParams.get("force") === "1";

  const stored = await env.GEHIHI_KV.get<StoredQuotaPayload>(QUOTA_KV_KEY, "json");
  const nowMs = Date.now();
  const pushedMs = stored?.pushedAt ? Date.parse(stored.pushedAt) : Number.NaN;
  const stale = !stored || Number.isNaN(pushedMs) || nowMs - pushedMs > STALE_THRESHOLD_MS;

  const response: StatusResponse = {
    schemaVersion: 1,
    gemini: stored?.gemini ?? null,
    pushedAt: stored?.pushedAt ?? null,
    serverTime: new Date(nowMs).toISOString(),
    stale,
  };

  if (includeOpenRouter) {
    const ttl = Number(env.OPENROUTER_CACHE_TTL_SECONDS ?? "60");
    response.openRouter = await getOpenRouterCredits(
      env.GEHIHI_KV,
      env.OPENROUTER_API_KEY,
      Number.isFinite(ttl) ? ttl : 60,
      forceRefresh
    );
  }

  console.log(
    JSON.stringify({
      message: "status_served",
      hasGemini: response.gemini !== null,
      stale,
      includeOpenRouter,
    })
  );

  return jsonResponse(response, 200);
}

export default {
  async fetch(request: Request, env: AppEnv, _ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    try {
      if (url.pathname === "/health" && request.method === "GET") {
        return jsonResponse({
          ok: true,
          service: "gehihi-tracker",
          serverTime: new Date().toISOString(),
        });
      }

      if (url.pathname === "/api/push" && request.method === "POST") {
        return await handlePush(request, env);
      }

      if (url.pathname === "/api/status" && request.method === "GET") {
        return await handleStatus(request, env);
      }

      return jsonResponse({ error: "Not found" }, 404);
    } catch (error) {
      console.error(
        JSON.stringify({
          message: "unhandled_error",
          path: url.pathname,
          method: request.method,
          error: error instanceof Error ? error.message : String(error),
        })
      );
      return jsonResponse({ error: "Internal server error" }, 500);
    }
  },
} satisfies ExportedHandler<AppEnv>;

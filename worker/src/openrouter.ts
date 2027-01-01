import type { OpenRouterCredits } from "./types";

const OPENROUTER_CACHE_KEY = "openrouter:credits:v1";

interface OpenRouterCreditsApiResponse {
  data?: {
    total_credits?: number;
    total_usage?: number;
  };
}

interface OpenRouterKeyApiResponse {
  data?: {
    limit?: number | null;
    limit_remaining?: number | null;
    usage?: number;
  };
}

function clampPct(value: number): number {
  return Math.max(0, Math.min(100, Math.round(value * 10) / 10));
}

function roundUsd(value: number): number {
  return Math.round(value * 100) / 100;
}

/**
 * Fetches OpenRouter account credits via GET /api/v1/credits (total_credits - total_usage),
 * with an automatic fallback to GET /api/v1/auth/key when using a scoped non-management key.
 * Results are cached in KV for `cacheTtlSeconds` to keep widget refreshes fast.
 */
export async function getOpenRouterCredits(
  kv: KVNamespace,
  apiKey: string | undefined,
  cacheTtlSeconds: number,
  forceRefresh: boolean
): Promise<OpenRouterCredits> {
  const nowIso = new Date().toISOString();

  if (!apiKey || !apiKey.trim()) {
    return {
      enabled: true,
      available: false,
      totalCreditsUsd: null,
      totalUsageUsd: null,
      remainingUsd: null,
      remainingPct: null,
      fetchedAt: nowIso,
      error: "OPENROUTER_API_KEY is not configured on the Cloudflare Worker",
    };
  }

  if (!forceRefresh) {
    const cached = await kv.get<OpenRouterCredits>(OPENROUTER_CACHE_KEY, "json");
    if (cached && cached.available) {
      return cached;
    }
  }

  const headers = {
    Authorization: `Bearer ${apiKey.trim()}`,
    Accept: "application/json",
  };

  try {
    const creditsRes = await fetch("https://openrouter.ai/api/v1/credits", { headers });
    if (creditsRes.ok) {
      const json = (await creditsRes.json()) as OpenRouterCreditsApiResponse;
      const totalCredits = json.data?.total_credits;
      const totalUsage = json.data?.total_usage;

      if (typeof totalCredits === "number" && typeof totalUsage === "number") {
        const remaining = Math.max(0, totalCredits - totalUsage);
        const pct = totalCredits > 0 ? clampPct((remaining / totalCredits) * 100) : 0;

        const payload: OpenRouterCredits = {
          enabled: true,
          available: true,
          totalCreditsUsd: roundUsd(totalCredits),
          totalUsageUsd: roundUsd(totalUsage),
          remainingUsd: roundUsd(remaining),
          remainingPct: pct,
          fetchedAt: nowIso,
        };

        const ttl = Math.max(60, cacheTtlSeconds);
        await kv.put(OPENROUTER_CACHE_KEY, JSON.stringify(payload), { expirationTtl: ttl });
        return payload;
      }
    }

    // Fallback for regular scoped API keys that cannot read account-wide /credits
    const keyRes = await fetch("https://openrouter.ai/api/v1/auth/key", { headers });
    if (keyRes.ok) {
      const json = (await keyRes.json()) as OpenRouterKeyApiResponse;
      const limit = json.data?.limit ?? null;
      const remaining = json.data?.limit_remaining ?? null;
      const usage = json.data?.usage ?? null;

      if (typeof remaining === "number" && typeof limit === "number" && limit > 0) {
        const payload: OpenRouterCredits = {
          enabled: true,
          available: true,
          totalCreditsUsd: roundUsd(limit),
          totalUsageUsd: roundUsd(usage ?? Math.max(0, limit - remaining)),
          remainingUsd: roundUsd(Math.max(0, remaining)),
          remainingPct: clampPct((remaining / limit) * 100),
          limitUsd: roundUsd(limit),
          fetchedAt: nowIso,
        };

        const ttl = Math.max(60, cacheTtlSeconds);
        await kv.put(OPENROUTER_CACHE_KEY, JSON.stringify(payload), { expirationTtl: ttl });
        return payload;
      }

      if (typeof usage === "number") {
        const payload: OpenRouterCredits = {
          enabled: true,
          available: true,
          totalCreditsUsd: null,
          totalUsageUsd: roundUsd(usage),
          remainingUsd: null,
          remainingPct: null,
          limitUsd: null,
          fetchedAt: nowIso,
        };
        const ttl = Math.max(60, cacheTtlSeconds);
        await kv.put(OPENROUTER_CACHE_KEY, JSON.stringify(payload), { expirationTtl: ttl });
        return payload;
      }
    }

    return {
      enabled: true,
      available: false,
      totalCreditsUsd: null,
      totalUsageUsd: null,
      remainingUsd: null,
      remainingPct: null,
      fetchedAt: nowIso,
      error: `OpenRouter API returned HTTP ${creditsRes.status}`,
    };
  } catch (err) {
    console.error(
      JSON.stringify({
        message: "openrouter_fetch_failed",
        error: err instanceof Error ? err.message : String(err),
      })
    );
    return {
      enabled: true,
      available: false,
      totalCreditsUsd: null,
      totalUsageUsd: null,
      remainingUsd: null,
      remainingPct: null,
      fetchedAt: nowIso,
      error: "Failed to reach OpenRouter API",
    };
  }
}

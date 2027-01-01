export interface QuotaWindow {
  /** Remaining quota percentage in [0, 100]. */
  remainingPct: number;
  /** ISO-8601 UTC timestamp when this quota window resets, or null if unknown. */
  resetAt: string | null;
  /** Optional raw label from agy CLI (e.g., "5-hour", "Weekly"). */
  label?: string;
}

export interface GeminiQuota {
  fiveHour: QuotaWindow;
  weekly: QuotaWindow;
  plan?: string | null;
  accountLabel?: string | null;
}

export interface StoredQuotaPayload {
  schemaVersion: 1;
  gemini: GeminiQuota;
  pushedAt: string;
  sourceHost?: string;
}

export interface OpenRouterCredits {
  enabled: boolean;
  available: boolean;
  totalCreditsUsd: number | null;
  totalUsageUsd: number | null;
  remainingUsd: number | null;
  remainingPct: number | null;
  limitUsd?: number | null;
  fetchedAt: string;
  error?: string;
}

export interface StatusResponse {
  schemaVersion: 1;
  gemini: GeminiQuota | null;
  pushedAt: string | null;
  serverTime: string;
  stale: boolean;
  openRouter?: OpenRouterCredits;
}

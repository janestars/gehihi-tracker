#!/usr/bin/env node
/**
 * Gehihi Tracker — Homeserver Quota Pusher
 * Runs `agy usage --json`, extracts Gemini 5-hour & weekly remaining quotas + reset timestamps,
 * and pushes them to the Gehihi Tracker Cloudflare Worker.
 */

import { execFile } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { hostname } from "node:os";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { promisify } from "node:util";

const execFileAsync = promisify(execFile);
const __dirname = dirname(fileURLToPath(import.meta.url));

function loadDotEnv(filePath) {
  if (!existsSync(filePath)) return;
  const content = readFileSync(filePath, "utf8");
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith("#")) continue;
    const eqIdx = line.indexOf("=");
    if (eqIdx <= 0) continue;
    const key = line.slice(0, eqIdx).trim();
    let val = line.slice(eqIdx + 1).trim();
    if (
      (val.startsWith('"') && val.endsWith('"')) ||
      (val.startsWith("'") && val.endsWith("'"))
    ) {
      val = val.slice(1, -1);
    }
    if (!(key in process.env)) {
      process.env[key] = val;
    }
  }
}

function normalizePercent(raw) {
  if (typeof raw === "number" && Number.isFinite(raw)) {
    const pct = raw > 0 && raw <= 1 ? raw * 100 : raw;
    return Math.max(0, Math.min(100, Math.round(pct * 10) / 10));
  }
  if (typeof raw === "string") {
    const num = Number.parseFloat(raw.replace("%", "").trim());
    if (Number.isFinite(num)) {
      return normalizePercent(num);
    }
  }
  return null;
}

function normalizeIso(raw) {
  if (!raw) return null;
  if (typeof raw === "number" && Number.isFinite(raw)) {
    const ms = raw < 1e12 ? raw * 1000 : raw;
    return new Date(ms).toISOString();
  }
  if (typeof raw === "string") {
    const trimmed = raw.trim();
    if (!trimmed) return null;
    const parsed = Date.parse(trimmed);
    if (!Number.isNaN(parsed)) {
      return new Date(parsed).toISOString();
    }
    // Parse relative strings like "2h 14m", "3d 18h", "45m"
    const relMatch = /(?:(\d+)\s*d)?\s*(?:(\d+)\s*h)?\s*(?:(\d+)\s*m)?/i.exec(trimmed);
    if (relMatch && (relMatch[1] || relMatch[2] || relMatch[3])) {
      const days = Number(relMatch[1] ?? 0);
      const hours = Number(relMatch[2] ?? 0);
      const mins = Number(relMatch[3] ?? 0);
      const deltaMs = ((days * 24 + hours) * 60 + mins) * 60 * 1000;
      if (deltaMs > 0) {
        return new Date(Date.now() + deltaMs).toISOString();
      }
    }
  }
  return null;
}

function extractWindowFromObject(obj) {
  if (!obj || typeof obj !== "object") return null;
  const pct =
    normalizePercent(obj.remainingPct) ??
    normalizePercent(obj.remainingPercent) ??
    normalizePercent(obj.remaining_percent) ??
    normalizePercent(obj.remainingFraction) ??
    normalizePercent(obj.remaining_fraction) ??
    normalizePercent(obj.remaining) ??
    normalizePercent(obj.fraction);

  if (pct === null) return null;

  const resetAt = normalizeIso(
    obj.resetAt ??
      obj.reset_at ??
      obj.resetTime ??
      obj.reset_time ??
      obj.resetsAt ??
      obj.resets_at ??
      obj.resetsIn ??
      obj.resets_in
  );

  return {
    remainingPct: pct,
    resetAt,
    label: typeof obj.label === "string" ? obj.label : undefined,
  };
}

/**
 * Recursively locates Gemini 5-hour and weekly quota entries across known `agy usage --json` shapes.
 */
export function parseAgyUsageJson(raw) {
  let fiveHour = null;
  let weekly = null;
  let plan = null;
  let accountLabel = null;

  const inspectNode = (node, contextLabel = "") => {
    if (!node || typeof node !== "object") return;

    if (Array.isArray(node)) {
      for (const item of node) {
        inspectNode(item, contextLabel);
      }
      return;
    }

    if (!plan && typeof node.plan === "string") plan = node.plan;
    if (!plan && typeof node.tier === "string") plan = node.tier;
    if (!accountLabel && typeof node.email === "string") accountLabel = node.email;

    const nameHint = String(
      node.group ?? node.modelGroup ?? node.model_group ?? node.model ?? node.name ?? node.id ?? ""
    ).toLowerCase();
    const fullContext = `${contextLabel} ${nameHint}`.toLowerCase();
    const isOtherVendor =
      (fullContext.includes("claude") || fullContext.includes("gpt") || fullContext.includes("openai")) &&
      !fullContext.includes("gemini");

    if (!isOtherVendor) {
      // Direct fiveHour / weekly keys
      for (const key of ["fiveHour", "five_hour", "5h", "5hr", "fiveHourLimit", "five_hour_limit"]) {
        if (!fiveHour && node[key]) {
          fiveHour = extractWindowFromObject(node[key]);
        }
      }
      for (const key of ["weekly", "week", "7d", "weeklyLimit", "weekly_limit"]) {
        if (!weekly && node[key]) {
          weekly = extractWindowFromObject(node[key]);
        }
      }

      // Row-based format: { group: "Gemini", window: "5-hour", remaining_fraction: 0.78, reset_time: ... }
      const windowHint = String(
        node.window ?? node.limit ?? node.period ?? node.type ?? node.label ?? ""
      ).toLowerCase();
      if (windowHint) {
        const candidate = extractWindowFromObject(node);
        if (candidate) {
          if (!fiveHour && (windowHint.includes("5") || windowHint.includes("five"))) {
            fiveHour = candidate;
          } else if (!weekly && (windowHint.includes("week") || windowHint.includes("7d"))) {
            weekly = candidate;
          }
        }
      }
    }

    for (const [k, v] of Object.entries(node)) {
      if (v && typeof v === "object") {
        inspectNode(v, `${fullContext} ${k}`);
      }
    }
  };

  inspectNode(raw);

  if (!fiveHour && !weekly) {
    throw new Error(
      "Could not extract Gemini 5-hour or weekly quota from `agy usage --json` output. Run with --dry-run to inspect."
    );
  }

  return {
    sourceHost: process.env.SOURCE_HOST || hostname(),
    gemini: {
      plan: plan ?? "Google Antigravity",
      accountLabel,
      fiveHour: fiveHour ?? { remainingPct: 100, resetAt: null, label: "5-Hour Limit" },
      weekly: weekly ?? { remainingPct: 100, resetAt: null, label: "Weekly Limit" },
    },
  };
}

async function runAgyUsage(agyBin) {
  const { stdout } = await execFileAsync(agyBin, ["usage", "--json"], {
    timeout: 30_000,
    maxBuffer: 1024 * 1024,
    env: {
      SSH_CONNECTION: "1",
      ...process.env,
    },
  });
  const trimmed = stdout.trim();
  const jsonStart = trimmed.search(/[\[{]/);
  if (jsonStart < 0) {
    throw new Error(`Unexpected non-JSON output from ${agyBin} usage --json`);
  }
  return JSON.parse(trimmed.slice(jsonStart));
}

async function main() {
  loadDotEnv(resolve(__dirname, ".env"));

  const args = process.argv.slice(2);
  const dryRun = args.includes("--dry-run");
  const inputIdx = args.indexOf("--input");
  const inputFile = inputIdx >= 0 ? args[inputIdx + 1] : null;

  const agyBin = process.env.AGY_BIN || "agy";
  const workerUrl = (process.env.WORKER_URL || "").replace(/\/+$/, "");
  const pushToken = process.env.PUSH_TOKEN || "";

  const rawJson = inputFile
    ? JSON.parse(readFileSync(resolve(inputFile), "utf8"))
    : await runAgyUsage(agyBin);

  const payload = parseAgyUsageJson(rawJson);

  if (dryRun) {
    console.log(JSON.stringify(payload, null, 2));
    return;
  }

  if (!workerUrl || !pushToken) {
    throw new Error("Missing WORKER_URL or PUSH_TOKEN in environment or homeserver/.env");
  }

  const res = await fetch(`${workerUrl}/api/push`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${pushToken}`,
      "Content-Type": "application/json",
      "User-Agent": "GehihiTracker-Homeserver/1.0",
    },
    body: JSON.stringify(payload),
  });

  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Worker /api/push failed with HTTP ${res.status}: ${errText}`);
  }

  const ack = await res.json();
  console.log(
    `[gehihi-tracker] Pushed OK at ${ack.pushedAt} — 5h: ${payload.gemini.fiveHour.remainingPct}%, Weekly: ${payload.gemini.weekly.remainingPct}%`
  );
}

const isDirectRun =
  process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url);

if (isDirectRun) {
  main().catch((err) => {
    console.error(`[gehihi-tracker] Error: ${err instanceof Error ? err.message : String(err)}`);
    process.exit(1);
  });
}

import { SELF } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import type { StatusResponse } from "../src/types";

describe("Gehihi Tracker Worker", () => {
  it("responds to /health without authentication", async () => {
    const res = await SELF.fetch("https://worker.local/health");
    expect(res.status).toBe(200);
    const body = (await res.json()) as { ok: boolean; service: string };
    expect(body.ok).toBe(true);
    expect(body.service).toBe("gehihi-tracker");
  });

  it("rejects unauthorized /api/push and /api/status requests", async () => {
    const pushRes = await SELF.fetch("https://worker.local/api/push", {
      method: "POST",
      headers: { Authorization: "Bearer wrong-token", "Content-Type": "application/json" },
      body: JSON.stringify({}),
    });
    expect(pushRes.status).toBe(401);

    const statusRes = await SELF.fetch("https://worker.local/api/status");
    expect(statusRes.status).toBe(401);
  });

  it("stores Gemini 5-hour and weekly quota on push and returns it on status", async () => {
    const pushPayload = {
      sourceHost: "homelab-ubuntu",
      gemini: {
        plan: "Google AI Pro",
        fiveHour: { remainingPct: 78.5, resetAt: "2027-01-01T07:30:00Z", label: "5-Hour Limit" },
        weekly: { remainingPct: 64.0, resetAt: "2027-01-05T00:00:00Z", label: "Weekly Limit" },
      },
    };

    const pushRes = await SELF.fetch("https://worker.local/api/push", {
      method: "POST",
      headers: {
        Authorization: "Bearer test-push-token",
        "Content-Type": "application/json",
      },
      body: JSON.stringify(pushPayload),
    });
    expect(pushRes.status).toBe(200);

    const statusRes = await SELF.fetch("https://worker.local/api/status", {
      headers: { Authorization: "Bearer test-read-token" },
    });
    expect(statusRes.status).toBe(200);

    const status = (await statusRes.json()) as StatusResponse;
    expect(status.stale).toBe(false);
    expect(status.gemini?.fiveHour.remainingPct).toBe(78.5);
    expect(status.gemini?.weekly.remainingPct).toBe(64);
    expect(status.gemini?.plan).toBe("Google AI Pro");
    expect(status.openRouter).toBeUndefined();
  });

  it("returns structured openRouter status when include_openrouter=1 and key is unset", async () => {
    const statusRes = await SELF.fetch(
      "https://worker.local/api/status?include_openrouter=1",
      {
        headers: { Authorization: "Bearer test-read-token" },
      }
    );
    expect(statusRes.status).toBe(200);
    const status = (await statusRes.json()) as StatusResponse;
    expect(status.openRouter?.enabled).toBe(true);
    expect(status.openRouter?.available).toBe(false);
  });
});

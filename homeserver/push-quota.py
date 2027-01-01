#!/usr/bin/env python3
"""
Gehihi Tracker — Zero-dependency Python 3 Homeserver Quota Pusher.
Runs `agy usage --json`, extracts Gemini 5-hour & weekly quotas + reset timestamps,
and POSTs them to the Gehihi Tracker Cloudflare Worker.
"""

from __future__ import annotations

import json
import os
import socket
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path


def load_dotenv(env_path: Path) -> None:
    if not env_path.is_file():
        return
    for raw_line in env_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, val = line.split("=", 1)
        key = key.strip()
        val = val.strip().strip('"').strip("'")
        os.environ.setdefault(key, val)


def to_pct(raw: object) -> float | None:
    if isinstance(raw, (int, float)):
        pct = raw * 100.0 if 0.0 < raw <= 1.0 else float(raw)
        return max(0.0, min(100.0, round(pct, 1)))
    return None


def parse_agy_usage(raw: dict) -> dict:
    five_hour = None
    weekly = None

    groups = raw.get("command", {}).get("data", {}).get("groups", [])
    for group in groups:
        g_name = str(group.get("name", "")).lower()
        if "gemini" not in g_name:
            continue
        for bucket in group.get("buckets", []):
            b_id = str(bucket.get("id", "")).lower()
            window = str(bucket.get("window", "")).lower()
            pct = to_pct(
                bucket.get("remaining_fraction")
                if bucket.get("remaining_fraction") is not None
                else bucket.get("remaining_percent")
            )
            if pct is None:
                continue
            entry = {
                "remainingPct": pct,
                "resetAt": bucket.get("reset_time") or None,
                "label": bucket.get("name") or None,
            }
            if window == "5h" or "5h" in b_id:
                five_hour = entry
            elif window == "weekly" or "weekly" in b_id:
                weekly = entry

    if not five_hour and not weekly:
        raise RuntimeError("Could not extract Gemini 5h/weekly quota from agy usage --json")

    return {
        "sourceHost": os.environ.get("SOURCE_HOST") or socket.gethostname(),
        "gemini": {
            "plan": "Google Antigravity",
            "accountLabel": None,
            "fiveHour": five_hour or {"remainingPct": 100.0, "resetAt": None},
            "weekly": weekly or {"remainingPct": 100.0, "resetAt": None},
        },
    }


def main() -> None:
    script_dir = Path(__file__).resolve().parent
    load_dotenv(script_dir / ".env")

    dry_run = "--dry-run" in sys.argv[1:]
    agy_bin = os.environ.get("AGY_BIN") or "agy"
    worker_url = (os.environ.get("WORKER_URL") or "").rstrip("/")
    push_token = os.environ.get("PUSH_TOKEN") or ""

    if "--input" in sys.argv[1:]:
        idx = sys.argv.index("--input")
        raw = json.loads(Path(sys.argv[idx + 1]).read_text(encoding="utf-8"))
    else:
        env = os.environ.copy()
        home_dir = env.get("HOME") or str(Path.home())
        env["HOME"] = home_dir
        local_bin = str(Path(home_dir) / ".local" / "bin")
        cur_path = env.get("PATH", "/usr/local/bin:/usr/bin:/bin")
        if local_bin not in cur_path.split(":"):
            env["PATH"] = f"{local_bin}:{cur_path}"
        env.setdefault("TERM", "xterm-256color")

        # Restore user D-Bus/XDG session in cron so agy can read Linux keyring if used
        uid = os.getuid()
        runtime_dir = Path(f"/run/user/{uid}")
        if runtime_dir.is_dir():
            env.setdefault("XDG_RUNTIME_DIR", str(runtime_dir))
            bus_sock = runtime_dir / "bus"
            if bus_sock.exists():
                env.setdefault("DBUS_SESSION_BUS_ADDRESS", f"unix:path={bus_sock}")

        proc = subprocess.run(
            [agy_bin, "usage", "--json"],
            capture_output=True,
            text=True,
            stdin=subprocess.DEVNULL,
            env=env,
            timeout=30,
            check=False,
        )
        if proc.returncode != 0:
            detail = (proc.stderr or proc.stdout or "").strip()
            raise RuntimeError(
                f"{agy_bin} usage --json failed (exit {proc.returncode}): {detail}"
            )
        stdout = proc.stdout.strip()
        start = stdout.find("{")
        if start < 0:
            raise RuntimeError(f"Unexpected output from {agy_bin} usage --json: {stdout[:200]}")
        raw = json.loads(stdout[start:])

    payload = parse_agy_usage(raw)
    if dry_run:
        print(json.dumps(payload, indent=2))
        return

    if not worker_url or not push_token:
        raise RuntimeError("Missing WORKER_URL or PUSH_TOKEN in homeserver/.env")

    req = urllib.request.Request(
        f"{worker_url}/api/push",
        data=json.dumps(payload).encode("utf-8"),
        method="POST",
        headers={
            "Authorization": f"Bearer {push_token}",
            "Content-Type": "application/json",
            "User-Agent": "GehihiTracker-Homeserver/1.0",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            ack = json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"Worker /api/push failed HTTP {e.code}: {body}") from e

    print(
        f"[gehihi-tracker] Pushed OK at {ack.get('pushedAt')} — "
        f"5h: {payload['gemini']['fiveHour']['remainingPct']}%, "
        f"Weekly: {payload['gemini']['weekly']['remainingPct']}%"
    )


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"[gehihi-tracker] Error: {exc}", file=sys.stderr)
        sys.exit(1)

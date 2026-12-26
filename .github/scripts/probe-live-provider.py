#!/usr/bin/env python3
"""Independent REST diagnostic for actual-live CI only, never an acceptance gate."""
import datetime as dt
import json
import math
import pathlib
import sys
import urllib.error
import urllib.request

URL = "https://biquote.io/api/XAUUSD?allowStale=false"
LIMIT = 65536
NO_FRESH_REST = {"NO_TICK", "CLOSED_REPORTED", "STALE_QUOTE", "HTTP_ERROR", "TRANSPORT_ERROR"}


def finite(value):
    return type(value) in (float, int) and math.isfinite(value)


def classify_payload(code, raw, received_ms):
    """Follow the application's symbol/price and bounded timestamp rules."""
    try:
        payload = json.loads(raw)
    except (ValueError, UnicodeError):
        payload = None
    if code == 404 and isinstance(payload, dict) and "no tick data available" in str(payload.get("message", "")).lower():
        return "NO_TICK"
    if not 200 <= code < 300:
        return "HTTP_ERROR"
    if not isinstance(payload, dict) or str(payload.get("symbol", "")).upper() != "XAUUSD":
        return "INVALID_PAYLOAD"
    if not finite(payload.get("mid")) or payload["mid"] <= 0:
        return "INVALID_PAYLOAD"
    for side in ("bid", "ask"):
        value = payload.get(side)
        if value is not None and (not finite(value) or value <= 0):
            return "INVALID_PAYLOAD"
    if str(payload.get("marketState", "")).lower() == "closed":
        return "CLOSED_REPORTED"
    age = payload.get("quoteAgeSeconds")
    if payload.get("stale") is True or (age is not None and (not finite(age) or not 0 <= age <= 15)):
        return "STALE_QUOTE"
    timestamp = payload.get("timestamp")
    if timestamp is None:
        timestamp = payload.get("time")
    try:
        if not isinstance(timestamp, str):
            return "STALE_QUOTE"
        source = dt.datetime.fromisoformat(timestamp.replace("Z", "+00:00"))
        if source.tzinfo is None:
            return "STALE_QUOTE"
        source_ms = int(source.timestamp() * 1000)
    except (ValueError, OverflowError, OSError):
        return "STALE_QUOTE"
    # Matches QuoteTimestampFreshness.isFresh, including the corroborated skew.
    delta = source_ms - received_ms
    if source_ms <= 0 or not (-15000 <= delta <= 2000 or (2000 < delta <= 10000 and age is not None)):
        return "STALE_QUOTE"
    return "FRESH_REST_QUOTE"


def observe():
    now = lambda: dt.datetime.now(dt.timezone.utc)
    code = None
    try:
        with urllib.request.urlopen(
            urllib.request.Request(URL, headers={"Accept": "application/json"}), timeout=10
        ) as response:
            code = response.status
            raw = response.read(LIMIT + 1)
        received = now()
        status = classify_payload(code, raw, int(received.timestamp() * 1000)) if len(raw) <= LIMIT else "INVALID_PAYLOAD"
    except urllib.error.HTTPError as error:
        code = error.code
        received = now()
        try:
            raw = error.read(LIMIT + 1)
        except OSError:
            raw = b""
        status = classify_payload(code, raw, int(received.timestamp() * 1000))
    except (OSError, ValueError):
        received = now()
        status = "TRANSPORT_ERROR"
    return {"checked_at_utc": received.isoformat(), "http_status": code, "status": status,
            "scope": "Independent REST only; cannot establish SignalR or market session state from an HTTP error."}


def read_status(path):
    try:
        return json.loads(pathlib.Path(path).read_text(encoding="utf-8")).get("status", "UNKNOWN")
    except (OSError, ValueError, AttributeError):
        return "UNKNOWN"


def baseline_failure(before, after):
    """Only classify the known on-device baseline assertion; failures stay red."""
    if before in NO_FRESH_REST and after in NO_FRESH_REST:
        return f"LIVE_BASELINE_FAILED_REST_UNAVAILABLE_UNVERIFIED: before={before} after={after}; no proof of market closure or application correctness."
    return f"LIVE_BASELINE_FAILED_UNVERIFIED: before={before} after={after}; investigate on-device transport/app evidence."


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "--classify":
        print(baseline_failure(read_status(sys.argv[2]), read_status(sys.argv[3])))
    elif len(sys.argv) == 2:
        result = observe()
        pathlib.Path(sys.argv[1]).write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
        print("PROVIDER_REST_DIAGNOSTIC", json.dumps(result, sort_keys=True))
    else:
        sys.exit("Usage: probe-live-provider.py OUTPUT_JSON | --classify BEFORE_JSON AFTER_JSON")

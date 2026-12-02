"""Offline candidate history gate. No downloads or production ingestion.
Inputs: normalized CSV with timestamp (UTC ISO-8601), open, high, low, close.
Use only authorized exports; candidate must already be documented mid-price XAUUSD.
"""
import argparse
import csv
import datetime as dt
import json
import math
import statistics

def load(path, seconds):
    rows = {}
    with open(path, newline="", encoding="utf-8-sig") as f:
        for row in csv.DictReader(f):
            t = dt.datetime.fromisoformat(row["timestamp"].replace("Z", "+00:00"))
            if t.utcoffset() != dt.timedelta(0):
                raise ValueError("Explicit UTC timestamp required")
            stamp = t.timestamp()
            if stamp % seconds or t.timestamp() + seconds > dt.datetime.now(dt.timezone.utc).timestamp():
                raise ValueError("Misaligned or unclosed candle")
            v = tuple(float(row[k]) for k in ("open", "high", "low", "close"))
            o,h,l,c = v
            if not all(math.isfinite(x) and x > 0 for x in v) or not l <= min(o,c) <= max(o,c) <= h:
                raise ValueError("Invalid OHLC")
            if stamp in rows:
                raise ValueError("Duplicate timestamp")
            rows[stamp] = v
    return rows

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--reference", required=True)
    p.add_argument("--candidate", required=True)
    p.add_argument("--interval-seconds", type=int, required=True, choices=[60,300,900,1800,3600,14400,86400])
    p.add_argument("--authorization-reference", required=True, help="Documented permission reference; not independently verified by script")
    a = p.parse_args()
    if not a.authorization_reference.strip():
        p.error("Authorization evidence required")
    ref = load(a.reference, a.interval_seconds)
    cand = load(a.candidate, a.interval_seconds)
    overlap = sorted(ref.keys() & cand.keys())
    older = sum(t < min(ref) for t in cand) if ref else 0
    result = {"reference_count":len(ref),"candidate_count":len(cand),"exact_overlap":len(overlap),
              "older_candidate_count":older,"status":"REVIEW_REQUIRED",
              "authorization_independently_verified":False,"production_approved":False}
    for i,k in enumerate(("open","high","low","close")):
        errors = sorted(abs(ref[t][i]-cand[t][i]) for t in overlap)
        result[k] = {"median_abs_usd":statistics.median(errors),"p95_abs_usd":errors[math.ceil(.95*len(errors))-1],"max_abs_usd":max(errors)} if errors else None
    print(json.dumps(result, indent=2))
    return 0 if overlap and older else 2

if __name__ == "__main__":
    raise SystemExit(main())

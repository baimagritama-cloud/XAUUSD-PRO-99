"""Compare original provider inputs locally; never upload raw price data."""
import argparse
import datetime as dt
import gzip
import hashlib
import json
import math
from pathlib import Path

def validate(values):
    o, h, l, c = values
    if not all(math.isfinite(v) and v > 0 for v in values) or not l <= min(o,c) <= max(o,c) <= h:
        raise ValueError("Invalid OHLC")
    return values

def main():
    p = argparse.ArgumentParser()
    p.add_argument("candidate", type=Path)
    p.add_argument("reference", type=Path)
    p.add_argument("--output", type=Path, required=True)
    args = p.parse_args()
    cb, rb = args.candidate.read_bytes(), args.reference.read_bytes()
    candidate, reference = {}, {}
    for row in json.loads(gzip.decompress(cb)):
        ts = row["ts"]
        if ts % 86400:
            raise ValueError("Candidate timestamp not UTC midnight")
        day = dt.datetime.fromtimestamp(ts, dt.timezone.utc).date().isoformat()
        if day in candidate:
            raise ValueError("Duplicate candidate date")
        candidate[day] = {side: validate([row[k] for k in keys]) for side, keys in (("bid", ("o","h","l","c")), ("ask", ("ao","ah","al","ac")))}
    data = json.loads(rb)
    if (data["symbol"], data["interval"]) != ("XAUUSD", "1d"):
        raise ValueError("Unexpected instrument or timeframe")
    for row in data["bars"]:
        day = dt.datetime.strptime(row["openTime"], "%Y-%m-%dT00:00:00Z").date().isoformat()
        if row["isOpen"] is not False or day in reference:
            raise ValueError("Open or duplicate reference bar")
        reference[day] = validate([row[k] for k in ("open","high","low","close")])
    overlap = sorted(candidate.keys() & reference.keys())
    if not overlap:
        raise ValueError("No overlap")
    report = {"candidate_sha256": hashlib.sha256(cb).hexdigest(), "reference_sha256": hashlib.sha256(rb).hexdigest(), "candidate_count": len(candidate), "reference_count": len(reference), "matched_dates": len(overlap), "candidate_only": sorted(candidate.keys()-reference.keys()), "reference_only": sorted(reference.keys()-candidate.keys()), "reference_quote_side": "unknown", "comparisons": []}
    for day in overlap:
        report["comparisons"].append({"date": day, **{side: dict(zip(("open","high","low","close"), [round(a-b, 8) for a,b in zip(candidate[day][side], reference[day])])) for side in ("bid","ask")}})
    args.output.write_text(json.dumps(report, indent=2))
    print(json.dumps({k:v for k,v in report.items() if k != "comparisons"}, indent=2))
    print("OHLC differences per side:", len(overlap)*4)
    print("No production acceptance implied.")

if __name__ == "__main__":
    main()

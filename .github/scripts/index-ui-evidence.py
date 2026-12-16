import pathlib
import re
import json

root = pathlib.Path("artifacts")
patterns = re.compile(r"RISK_REPLAY_(?:SUMMARY|TARGET_PROVENANCE|BLOCKED_GEOMETRY|WARMUP_COUNTS|INDICATOR_NUMERIC|ADX_SWING|STOP_CAP_COUNTS|STOP_ISOLATION|REJECTION)|VALID_THREE_TARGET_UI_COUNT|RISK_VIEWPORT|RISK_SCROLL_END_CAPTURED|STALE_WITHHELD|NOT_VERIFIED: actual risk plan not visible|PAGE_END_SWIPE_VERIFIED|PAGE_END_FITS_VIEWPORT|NEWS_SETTLED_CAPTURE|NEWS_REFRESH_SETTLED_BEFORE_SCROLL|CAPACITY_NOT_MET|LIVE GATES DEFERRED|STAGE [0-9]+ PASSED")
records = {}
ohlc_records = {}
alert_records = {}
for path in sorted((root / "diagnostics").rglob("*.txt")):
    if "logcat" not in path.name.lower():
        continue
    with path.open(encoding="utf-8", errors="replace") as stream:
        for line in stream:
            if re.search(r"\bOHLC_(?:FETCH_MS|REFRESH_LATENCY_MS)=\d+\b", line):
                ohlc_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r"\bALERT_QUOTE_TO_DISPATCH_MS=\d+\b", line):
                alert_records.setdefault(line.strip(), []).append(str(path))
            if patterns.search(line):
                records.setdefault(line.strip(), []).append(str(path))
screens = sorted(str(p) for p in root.rglob("*.png"))
report = {"status": "EVIDENCE_INDEX_ONLY_NOT_ACCEPTANCE", "unique_marker_count": len(records), "markers": [{"line": k, "files": sorted(set(v))} for k,v in records.items()], "png_files": screens}
out = root / "diagnostics" / "evidence-index.json"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(report, indent=2), encoding="utf-8")
print("EVIDENCE_INDEX_ONLY_NOT_ACCEPTANCE", len(records), "unique marker lines;", len(screens), "PNG files")
for line in records:
    print(line)

# Preserve raw timing evidence; absence is not a successful latency measurement.
ohlc_report = {"status": "RAW_EVIDENCE_ONLY" if ohlc_records else "NOT_MEASURED", "unique_lines": len(ohlc_records), "records": [{"line": k, "files": sorted(set(v))} for k, v in ohlc_records.items()]}
(root / "diagnostics" / "ohlc-timing-evidence.json").write_text(json.dumps(ohlc_report, indent=2), encoding="utf-8")
print("OHLC_TIMING_EVIDENCE", ohlc_report["status"], len(ohlc_records))
for line in ohlc_records:
    print(line)

# Deduplicate repeated logcat captures by full line; do not count UI search timeouts.
for metric in ("FETCH_MS", "REFRESH_LATENCY_MS"):
    samples = []
    for line in ohlc_records:
        match = re.search(r"\\bOHLC_" + metric + r"=(\\d+)\\b", line)
        if match and "result=ERROR" not in line and not re.search(r"failures=[1-9]\\d*", line):
            samples.append(int(match.group(1)))
    samples.sort()
    print("OHLC_MEASURED", metric, "count=", len(samples), "min_ms=", min(samples) if samples else None, "max_ms=", max(samples) if samples else None)

alert_report = {"status": "DISPATCH_ONLY" if alert_records else "NOT_MEASURED", "records": [{"line": k, "files": sorted(set(v))} for k,v in alert_records.items()]}
(root / "diagnostics" / "alert-timing-evidence.json").write_text(json.dumps(alert_report, indent=2), encoding="utf-8")
print("ALERT_TIMING_EVIDENCE", alert_report["status"], len(alert_records))
for line in alert_records:
    print(line)

import pathlib
import re
import json

root = pathlib.Path("artifacts")
patterns = re.compile(r"RISK_REPLAY_(?:SUMMARY|TARGET_PROVENANCE|BLOCKED_GEOMETRY|WARMUP_COUNTS|INDICATOR_NUMERIC|ADX_SWING|STOP_CAP_COUNTS|STOP_ISOLATION|REJECTION)|VALID_THREE_TARGET_UI_COUNT|RISK_VIEWPORT|RISK_SCROLL_END_CAPTURED|STALE_WITHHELD|NOT_VERIFIED: actual risk plan not visible|PAGE_END_SWIPE_VERIFIED|PAGE_END_FITS_VIEWPORT|NEWS_SETTLED_CAPTURE|NEWS_REFRESH_SETTLED_BEFORE_SCROLL|CAPACITY_NOT_MET|LIVE GATES DEFERRED|STAGE [0-9]+ PASSED")
records = {}
for path in sorted((root / "diagnostics").rglob("*.txt")):
    if "logcat" not in path.name.lower():
        continue
    with path.open(encoding="utf-8", errors="replace") as stream:
        for line in stream:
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

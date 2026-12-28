import pathlib
import re
import json

root = pathlib.Path("artifacts")
patterns = re.compile(r"(?:SCALP_CANDLE1_CONTEXT|SCALP_HORIZON_(?:SCOPE|OUTCOME|EXCURSION)|SCALP_REPLAY_SCOPE|POPUP_AUDIO_FALLBACK_CHANNEL_VERIFIED|ALERT_DIRECTION_REPLAY_CLOSE_PROXY|TARGET_REPLAY_30M_CLOSE_PROXY|BREAKOUT_REPLAY_THREE_BAR_PROXY|TREND_REPLAY_THREE_BAR_PROXY|DIRECTION_REPLAY_NEXT_BAR_PROXY)|RISK_REPLAY_(?:SUMMARY|TARGET_PROVENANCE|BLOCKED_GEOMETRY|WARMUP_COUNTS|INDICATOR_NUMERIC|ADX_SWING|STOP_CAP_COUNTS|STOP_ISOLATION|REJECTION)|VALID_THREE_TARGET_UI_COUNT|RISK_VIEWPORT|RISK_SCROLL_END_CAPTURED|STALE_WITHHELD|NOT_VERIFIED: actual risk plan not visible|PAGE_END_SWIPE_VERIFIED|PAGE_END_FITS_VIEWPORT|NEWS_SETTLED_CAPTURE|NEWS_REFRESH_SETTLED_BEFORE_SCROLL|CAPACITY_NOT_MET|LIVE GATES DEFERRED|STAGE [0-9]+ PASSED")
records = {}
ohlc_records = {}
alert_records = {}
phase_records = {}
technical_records = {}
withheld_records = {}
voice_records = {}
outcome_records = {}
for path in sorted((root / "diagnostics").rglob("*.txt")):
    if "logcat" not in path.name.lower():
        continue
    with path.open(encoding="utf-8", errors="replace") as stream:
        for line in stream:
            if re.search(r"\bOHLC_(?:FETCH_MS|REFRESH_LATENCY_MS)=\d+\b", line):
                ohlc_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r"\bALERT_(?:QUOTE_TO_DISPATCH_MS|EVALUATION_NS|ANALYSIS_PIPELINE_NS|CONFIRM_TO_NOTIFY_RETURN_NS)=\d+\b", line):
                alert_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r"\bTECHNICAL_TF_NS owner=service\b", line):
                technical_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r"\bANALYSIS_PHASES_NS owner=service\b", line):
                phase_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r"\bALERT_CLAIM_WITHHELD owner=(activity|service) id=\d+\b", line):
                withheld_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r'\b(?:VOICE_GROUP_QUEUE_TO_SPEECH_MS=|VOICE_GROUP_VALID_FRAMES=|VOICE_DIRECTION_GROUP |VOICE_QUEUE_PRUNED=|VOICE_NOT_QUEUED |VOICE_NOT_SUBMITTED |VOICE_CALLBACK_TIMEOUT |ROBOT_PRAYER_QUEUED\b|VOICE_LEASE_WAITING\b|TTS_START_CALLBACK\b|POPUP_AUDIO_FALLBACK_REQUESTED |TTS_REQUEST_TO_START_MS=)', line):
                voice_records.setdefault(line.strip(), []).append(str(path))
            if re.search(r'\bAlertOutcome\s*:\s*(?:EXPOSURE|OUTCOME|OUTCOME_INCOMPLETE|OUTCOME_HORIZON|OUTCOME_HORIZON_INCOMPLETE) key=', line):
                outcome_records.setdefault(line.strip(), []).append(str(path))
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
        match = re.search(r"\bOHLC_" + metric + r"=(\d+)\b", line)
        if match and "result=ERROR" not in line and not re.search(r"failures=[1-9]\d*", line):
            samples.append(int(match.group(1)))
    samples.sort()
    print("OHLC_MEASURED", metric, "count=", len(samples), "min_ms=", min(samples) if samples else None, "max_ms=", max(samples) if samples else None)

alert_report = {"status": "DISPATCH_ONLY" if alert_records else "NOT_MEASURED", "records": [{"line": k, "files": sorted(set(v))} for k,v in alert_records.items()]}
(root / "diagnostics" / "alert-timing-evidence.json").write_text(json.dumps(alert_report, indent=2), encoding="utf-8")
print("ALERT_TIMING_EVIDENCE", alert_report["status"], len(alert_records))
for line in alert_records:
    print(line)

# Separate owner and metric; no samples must never become PASS.
timing_summary = []
for metric, limit in (("ANALYSIS_PIPELINE_NS", 500_000_000), ("EVALUATION_NS", 500_000_000), ("CONFIRM_TO_NOTIFY_RETURN_NS", 1_000_000_000)):
    for owner in ("activity", "service"):
        samples = []
        for line in alert_records:
            match = re.search(r"\bALERT_" + metric + r"=(\d+)\s+owner=" + owner + r"\b", line)
            if match:
                samples.append(int(match.group(1)))
        samples.sort()
        exceeded = sum(n > limit for n in samples)
        row = {"metric": metric, "owner": owner, "count": len(samples),
               "limit_ms": limit / 1e6, "max_ms": max(samples) / 1e6 if samples else None,
               "exceeded": exceeded,
               "status": "NOT_MEASURED" if not samples else "LIMIT_EXCEEDED" if exceeded else "OBSERVED_WITHIN_LIMIT"}
        timing_summary.append(row)
        print("ALERT_LATENCY_SCOPE", json.dumps(row, sort_keys=True))
alert_report["status"] = "RAW_EVIDENCE_ONLY" if alert_records else "NOT_MEASURED"
alert_report["summary"] = timing_summary
alert_report["scope"] = "Analysis pipeline includes indicator, structure, zone, pattern, scoring, decision persistence and alert evaluation; activity also includes UI formatting. Notification API return is not physical delivery."
(root / "diagnostics" / "alert-timing-evidence.json").write_text(json.dumps(alert_report, indent=2), encoding="utf-8")

# Keep phase evidence separate from aggregate timing and never infer missing samples.
phase_pattern = re.compile(r"\bANALYSIS_PHASES_NS owner=service indicators=(\d+) technical=(\d+) scoring=(\d+) ledger=(\d+) alerts=(\d+)\b")
phase_samples = [dict(zip(("indicators", "technical", "scoring", "ledger", "alerts"), map(int, m.groups()))) for line in phase_records if (m := phase_pattern.search(line))]
phase_summary = {"status": "RAW_EVIDENCE_ONLY" if phase_samples else "NOT_MEASURED", "count": len(phase_samples), "max_ms": {k: max(v[k] for v in phase_samples)/1e6 for k in phase_samples[0]} if phase_samples else {}, "records": [{"line": k, "files": sorted(set(v))} for k,v in phase_records.items()]}
print("ANALYSIS_PHASE_SCOPE", json.dumps({k:v for k,v in phase_summary.items() if k != "records"}, sort_keys=True))
for line in phase_records:
    print(line)
(root / "diagnostics" / "analysis-phase-evidence.json").write_text(json.dumps(phase_summary, indent=2), encoding="utf-8")


# Attribute technical cost by timeframe; absent or malformed evidence is not PASS.
technical_pattern = re.compile(r"\bTECHNICAL_TF_NS owner=service tf=(\S+) structure=(\d+) zones=(\d+) context=(\d+) patterns=(\d+)\b")
technical_samples = {}
for line in technical_records:
    match = technical_pattern.search(line)
    if match:
        tf, *values = match.groups()
        technical_samples.setdefault(tf, []).append(tuple(map(int, values)))
technical_summary = {
    "status": "RAW_EVIDENCE_ONLY" if technical_samples else "NOT_MEASURED",
    "frames": {tf: {"count": len(samples), "max_ms": {
        key: max(sample[i] for sample in samples)/1e6
        for i, key in enumerate(("structure", "zones", "context", "patterns"))
    }} for tf, samples in sorted(technical_samples.items())},
    "unparsed_lines": len(technical_records) - sum(map(len, technical_samples.values())),
}
print("TECHNICAL_TF_SCOPE", json.dumps(technical_summary, sort_keys=True))
(root / "diagnostics" / "technical-tf-evidence.json").write_text(json.dumps({
    "summary": technical_summary,
    "records": [{"line": k, "files": sorted(set(v))} for k,v in technical_records.items()]
}, indent=2), encoding="utf-8")

# A withheld claim is not a delivered alert or proof of a recoverable event.
withheld_summary = []
for owner in ("activity", "service"):
    ids = set()
    for line in withheld_records:
        match = re.search(r"\bALERT_CLAIM_WITHHELD owner=" + owner + r" id=(\d+)\b", line)
        if match:
            ids.add(match.group(1))
    row = {"owner": owner, "unique_claim_ids": len(ids), "status": "WITHHELD_OBSERVED" if ids else "NO_WITHHELD_MARKER_OBSERVED"}
    withheld_summary.append(row)
    print("ALERT_CLAIM_SCOPE", json.dumps(row, sort_keys=True))
(root / "diagnostics" / "alert-withheld-evidence.json").write_text(json.dumps({"summary": withheld_summary, "records": [{"line": k, "files": sorted(set(v))} for k,v in withheld_records.items()], "scope": "Post-claim live gate only; absence is not proof of loss-free handoff."}, indent=2), encoding="utf-8")

# Grouping diagnostics are observed samples, not proof of loss-free delivery.
groups = []
validity = []
tts_samples = []
for line in voice_records:
    m = re.search(r"VOICE_GROUP_QUEUE_TO_SPEECH_MS=(\d+) members=(\d+) queue=(\d+)", line)
    if m:
        groups.append(dict(zip(("queue_to_request_ms", "members", "remaining_queue"), map(int, m.groups()))))
    m = re.search(r"VOICE_GROUP_VALID_FRAMES=\[([^\]]*)\] original=\[([^\]]*)\]", line)
    if m:
        valid, original = [set(x.strip() for x in part.split(",") if x.strip()) for part in m.groups()]
        validity.append({"valid": sorted(valid), "original": sorted(original), "excluded": sorted(original-valid)})
    m = re.search(r"TTS_REQUEST_TO_START_MS=(\d+)", line)
    if m:
        tts_samples.append(int(m.group(1)))
merged = [g for g in groups if g["members"] > 1]
summary = {"status": "GROUPING_OBSERVED" if merged else "NOT_MEASURED_GROUPING",
           "group_requests": len(groups), "merged_requests": len(merged),
           "members_in_merged_requests": sum(g["members"] for g in merged),
           "potential_separate_requests_avoided": sum(g["members"]-1 for g in merged),
           "max_queue_to_request_ms": max((g["queue_to_request_ms"] for g in groups), default=None),
           "max_remaining_queue": max((g["remaining_queue"] for g in groups), default=None),
           "tts_start_samples": len(tts_samples), "max_tts_request_to_start_ms": max(tts_samples, default=None),
           "observed_valid_frames": sorted(set(f for v in validity for f in v["valid"])),
           "validity_samples": len(validity)}
print("VOICE_GROUP_SCOPE", json.dumps(summary, sort_keys=True))
(root / "diagnostics" / "voice-group-evidence.json").write_text(json.dumps({
    "summary": summary, "groups": groups, "validity": validity,
    "records": [{"line": k, "files": sorted(set(v))} for k,v in voice_records.items()],
    "scope": "First-pass request timing includes bell and queue; TTS callback is not physical audio. Avoided requests are potential, not measured baseline savings. No loss-free or all-timeframe acceptance inferred."
}, indent=2), encoding="utf-8")

# Distinct receipt-time samples by channel, frame, direction and horizon. These
# are observed diagnostic proxies, not order fills, physical audio or acceptance.
from collections import Counter
outcome_counts = Counter()
exposure_counts = Counter()
incomplete_counts = Counter()
for line in outcome_records:
    key_match = re.search(r"\bkey=([^\s]+)", line)
    if not key_match:
        continue
    parts = key_match.group(1).split(":")
    if len(parts) != 5:
        continue
    channel, frame, kind, event_at, status = parts
    direction = re.search(r"\bdirection=(BULLISH|BEARISH)\b", line)
    scope = (channel, frame, kind, status)
    if "EXPOSURE key=" in line and direction:
        exposure_counts[scope + (direction.group(1),)] += 1
    elif "OUTCOME_INCOMPLETE key=" in line:
        incomplete = re.search(r"\bhorizon=([13,]+) reason=([A-Z_]+)", line)
        if incomplete:
            incomplete_counts[scope + incomplete.groups()] += 1
    elif "OUTCOME key=" in line and direction:
        observed = re.search(r"\bhorizon=([13])\b.*\bmidResult=(CORRECT|WRONG|FLAT)\s+executableResult=(CORRECT|WRONG|FLAT)", line)
        if observed:
            outcome_counts[scope + (direction.group(1),) + observed.groups()] += 1

def rows(counter, columns):
    return [dict(zip(columns, key), count=value) for key, value in sorted(counter.items())]

outcome_scope = ["channel", "timeframe", "event_type", "publication_status"]
outcome_summary = {
    "status": "RECEIPT_TIME_PROXY_OBSERVED_NOT_ACCEPTANCE" if outcome_counts else "EVIDENCE_INCOMPLETE_NO_ENDPOINT",
    "exposures": rows(exposure_counts, outcome_scope + ["direction"]),
    "outcomes": rows(outcome_counts, outcome_scope + ["direction", "horizon", "mid_result", "executable_result"]),
    "incomplete": rows(incomplete_counts, outcome_scope + ["horizon", "reason"]),
    "unique_marker_lines": len(outcome_records),
    "scope": "M3/M5/M15, first-pass TTS onStart or notify() return, receipt-time bid/ask proxy only. Neither physical hearing nor entry fills or win-rate. Process death may lose unresolved observations."
}
print("ALERT_DIRECTION_OUTCOME_SCOPE", json.dumps(outcome_summary, sort_keys=True))
(root / "diagnostics" / "alert-direction-outcomes.json").write_text(json.dumps({
    "summary": outcome_summary,
    "records": [{"line": k, "files": sorted(set(v))} for k,v in outcome_records.items()]
}, indent=2), encoding="utf-8")

#!/usr/bin/env python3
"""Read a Stage 14C CI ZIP without modifying prices, app state or acceptance gates.

Reports recorded capacity and the necessary EMA200 warmup prerequisite, separate
from actual indicator validity and BUY/SELL publication. Repeated logcat copies
are deduplicated; missing/truncated replay evidence is never reported as PASS.
"""
import argparse
import collections
import csv
import io
import json
import math
import re
import zipfile

FRAMES = ("M1", "M2", "M3", "M5", "M15", "M30", "H1", "H4", "H8", "H12", "D1", "W1")
CAPACITY = 300
EMA_WARMUP = 200
CAPACITY_MEMBER = "artifacts/diagnostics/actual-history-audit.tsv"
INDICATOR_MEMBER = "artifacts/diagnostics/actual-indicator-audit.tsv"
SUMMARY = re.compile(r"RISK_REPLAY_SUMMARY CLOSE_PROXY_ONLY attempts=(\d+) BUY=(\d+) SELL=(\d+) status=(\w+)")
WARMUP = re.compile(r"RISK_REPLAY_WARMUP_COUNTS insufficient=(\d+) live=(\d+)")
NUMERIC = re.compile(r"RISK_REPLAY_INDICATOR_NUMERIC checked=(\d+) byTf=\{([^}]+)\}")


def capacity_rows(raw):
    """Validate complete per-frame and total rows before reporting observations."""
    rows = list(csv.reader(io.StringIO(raw), delimiter="\t"))
    if not rows or rows[0][:4] != ["TF", "CLOSED", "DEFICIT", "STATUS"]:
        raise ValueError("Missing/mismatched capacity header")
    frames = {}
    total = None
    for row in rows[1:]:
        if not row:
            continue
        if len(row) < 4:
            raise ValueError("Malformed capacity row")
        tf, closed, deficit, status = row[:4]
        closed, deficit = int(closed), int(deficit)
        if tf == "TOTAL":
            if total is not None:
                raise ValueError("Duplicate total")
            total = (closed, deficit, status)
            continue
        if tf not in FRAMES or tf in frames:
            raise ValueError("Unknown or duplicate timeframe: " + tf)
        if not 0 <= closed <= CAPACITY or closed + deficit != CAPACITY:
            raise ValueError("Invalid count/deficit: " + tf)
        frames[tf] = {
            "closed": closed, "deficit_to_300": deficit, "source_status": status,
            "deficit_to_ema200_minimum": max(0, EMA_WARMUP - closed),
            "ema200_count_prerequisite": "MET_COUNT_ONLY" if closed >= EMA_WARMUP else "NOT_MET",
        }
    actual = sum(row["closed"] for row in frames.values())
    expected_total = CAPACITY * len(FRAMES)
    if set(frames) != set(FRAMES) or total is None or total[:2] != (actual, expected_total-actual):
        raise ValueError("Incomplete or inconsistent capacity audit")
    expected_status = "CAPACITY_MET" if actual == expected_total else "CAPACITY_NOT_MET"
    if total[2] != expected_status:
        raise ValueError("Inconsistent capacity status")
    return {tf: frames[tf] for tf in FRAMES}, total


def indicator_rows(raw, frames):
    """Cross-check recorded indicator status and counts, without exporting prices."""
    reader = csv.DictReader(io.StringIO(raw), delimiter="\t")
    required = {"TF", "STATUS", "BARS", "EMA200", "NUMERIC_VALUES", "CHECKED"}
    if reader.fieldnames is None or not required <= set(reader.fieldnames):
        raise ValueError("Missing indicator audit columns")
    data = {}
    for row in reader:
        tf = row["TF"]
        if tf not in FRAMES or tf in data:
            raise ValueError("Unknown or duplicate indicator timeframe: " + tf)
        bars = int(row["BARS"])
        value = row["EMA200"]
        has_ema = value not in ("", "null", "NaN", None) and math.isfinite(float(value)) and float(value) > 0
        status = row["STATUS"]
        if bars != frames[tf]["closed"]:
            raise ValueError("Capacity/indicator count mismatch: " + tf)
        if (status == "LIVE" and (bars < EMA_WARMUP or not has_ema)) or (bars < EMA_WARMUP and has_ema):
            raise ValueError("Inconsistent EMA200 validity: " + tf)
        numeric, checked = int(row["NUMERIC_VALUES"]), int(row["CHECKED"])
        if not 0 <= numeric <= checked:
            raise ValueError("Inconsistent numerical observations: " + tf)
        data[tf] = {"indicator_status": status, "bars": bars, "ema200_present": has_ema,
                    "numeric_values": numeric, "checked": checked}
    if set(data) != set(FRAMES):
        raise ValueError("Indicator audit missing timeframe")
    return data


def analyze(path):
    with zipfile.ZipFile(path) as z:
        broken = z.testzip()
        if broken is not None:
            raise ValueError("CRC failure: " + broken)
        frames, total = capacity_rows(z.read(CAPACITY_MEMBER).decode("utf-8"))
        if INDICATOR_MEMBER in z.namelist():
            indicator = indicator_rows(z.read(INDICATOR_MEMBER).decode("utf-8"), frames)
            for tf in FRAMES:
                frames[tf]["actual_indicator_audit"] = indicator[tf]
            indicator_summary = {"status": "OBSERVED_NOT_ACCEPTANCE",
                                 "live_frames": [tf for tf in FRAMES if indicator[tf]["indicator_status"] == "LIVE"],
                                 "non_live_frames": [tf for tf in FRAMES if indicator[tf]["indicator_status"] != "LIVE"],
                                 "reported_checks": sum(row["checked"] for row in indicator.values())}
        else:
            indicator_summary = {"status": "NOT_AVAILABLE"}
        summaries, warmups, numerics = set(), set(), set()
        coverage = collections.defaultdict(dict)
        for name in z.namelist():
            if "logcat" not in name.lower() or not name.endswith(".txt"):
                continue
            with z.open(name) as binary:
                for raw in binary:
                    line = raw.decode("utf-8", errors="replace")
                    m = SUMMARY.search(line)
                    if m:
                        summaries.add(m.groups())
                    m = WARMUP.search(line)
                    if m:
                        warmups.add(m.groups())
                    m = NUMERIC.search(line)
                    if m:
                        numerics.add(m.groups())
                    # Same marker can occur in several rolling captures, so
                    # deduplicate a bucket; contradictory counts stay unknown.
                    m = re.search(r"RISK_REPLAY_COVERAGE (\d+) (\w+) bars=(\d+) indicator=(\w+)", line)
                    if m:
                        count, tf, bars, validity = m.groups()
                        if tf in FRAMES:
                            coverage[tf].setdefault((int(bars), validity), set()).add(int(count))
        replay = {"status": "NOT_VERIFIED", "distinct_summaries": len(summaries)}
        expected_anchors = None
        if len(summaries) == 1:
            attempts, buy, sell, result = next(iter(summaries))
            attempts, buy, sell = int(attempts), int(buy), int(sell)
            if attempts > 0 and attempts % 2 == 0 and buy + sell <= attempts:
                expected_anchors = attempts // 2
                replay.update(status=result, attempts=attempts, accepted_buy=buy, accepted_sell=sell,
                              anchors=expected_anchors, scope="CLOSE_PROXY_ONLY_NOT_EXECUTABLE_QUOTE")
        if len(warmups) == 1:
            insufficient, live = map(int, next(iter(warmups)))
            replay["warmup_observations"] = {"insufficient": insufficient, "live": live}
        if len(numerics) == 1:
            total_checks, body = next(iter(numerics))
            by_tf = {tf: int(n) for tf, n in re.findall(r"(\w+)=(\d+)", body)}
            if set(by_tf) <= set(FRAMES) and sum(by_tf.values()) == int(total_checks):
                replay["numeric_observations"] = {"total": int(total_checks), "by_tf": by_tf,
                    "scope": "per-anchor observations; repeated higher-TF prefixes are not independent samples"}
        for tf in FRAMES:
            buckets = coverage.get(tf, {})
            if not buckets or any(len(counts) != 1 for counts in buckets.values()):
                frames[tf]["replay_coverage"] = {"status": "UNAVAILABLE_OR_CONFLICT"}
                continue
            counts = collections.Counter()
            for (_, validity), values in buckets.items():
                counts[validity] += next(iter(values))
            observations = sum(counts.values())
            complete = expected_anchors is not None and observations == expected_anchors
            frames[tf]["replay_coverage"] = {
                "status": "COMPLETE_MARKER_COUNT" if complete else "PARTIAL_MARKER_COUNT",
                "observations": observations, "validity_counts": dict(counts),
            }
        blocked = [tf for tf, row in frames.items() if row["ema200_count_prerequisite"] == "NOT_MET"]
        return {
            "scope": "ARCHIVED_CI_EVIDENCE_ONLY_NOT_REALTIME_OR_TRADE_ACCEPTANCE",
            "zip_entries": len(z.namelist()), "crc": "PASS",
            "capacity": {"closed": total[0], "deficit": total[1], "status": total[2],
                         "target": CAPACITY * len(FRAMES)},
            "ema200_minimum_unmet_frames": blocked,
            "ema200_count_met_frames": [tf for tf in FRAMES if tf not in blocked],
            "all_12_count_prerequisite": "NOT_MET" if blocked else "MET_COUNT_ONLY",
            "frames": frames, "replay": replay, "actual_indicator_audit": indicator_summary,
            "limitations": ["Capacity snapshot and causal replay can differ in collection time.",
                            "Count readiness is necessary, not sufficient for LIVE indicators.",
                            "Rolling logcat may omit coverage buckets. No gaps are filled or guessed.",
                            "Positive BUY/SELL requires unchanged scoring, structure, zones, freshness, RR and publication gates.",
                            "Historical close-proxy replay is not actual executable bid/ask or a win rate."],
        }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifact", help="Downloaded main emulator evidence ZIP")
    args = parser.parse_args()
    print(json.dumps(analyze(args.artifact), indent=2, ensure_ascii=False))

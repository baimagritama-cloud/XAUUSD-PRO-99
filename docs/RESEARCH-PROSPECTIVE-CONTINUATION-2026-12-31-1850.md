# Prospective native-market research continuation — 31 Dec 2026 18:50 WIB

Frozen research only; no change to Android production, notifications, or BUY/SELL gates. The verified technical baseline is Build #1123 / Emulator #1054. No candidate qualifies for promotion. Do not equate a sample hit rate with individual forecast probability.

## First standalone M30 capture
2026-12-31 11:30:19.606 UTC, expiry 12:00 UTC. Native 30m receipt 11:30:05.816; 5m initial timeout, retry succeeded at 11:30:15.982; quote source 11:30:16, mid 3557.286; observed opening print 3556.638. Prior native OHLC [3550.775,3557.575,3550.521,3556.983] agrees with exact lower aggregation. Frozen model SHA256 39037fd2e792e3b5607050d0c22212525239dee9a43554787e864a6a04204458, threshold .45, bearish 0.4598968201 / bullish 0.4477188280 / neutral 0.0923843519. This is a standalone research prediction, not app output. Incumbent NOT_OBSERVED, null. Outcome pending until native closed M30 and exact 6×5m aggregate agree. No new M30 accuracy result yet.

## Fresh settled chronological cases
- M5 opening endpoint 11:10 anchor 3552.994: actual 11:25 close 3555.820, 15m challenger bullish right, old bearish wrong. 11:40 close 3560.587, 30m both bearish wrong. 
- M5 11:35 anchor 3558.035: 10m bearish wrong (11:45 close 3559.929); 15m bullish right (11:50 close 3560.306); old MIXED, not a paired gain. 30m overlaps 11:10–11:40. 11:40 10m challenger bearish right vs old bullish wrong but overlaps 11:35–11:45 and is excluded from independent results. 11:40 30m both bullish pending 12:10.
- M1 11:36 incumbent bullish correct, reversal bearish wrong: issue-mid 3561.744, expiry close 3562.066. 11:40 reversal bullish right, incumbent bearish wrong: issue-mid 3560.308, expiry close 3560.419.
- M2 11:36 opening 3561.671 -> 3562.418, challenger and fade bearish wrong, old bullish right. 11:40 opening 3560.706 -> 3559.471, challenger and fade bullish wrong; old MIXED.
- M3 11:33 opening 3557.913 -> 3561.709: both research variants bearish wrong; old MIXED. 11:36 opening 3561.671 -> 3561.180: opening model bearish correct, old and follow bullish wrong. 11:45 opening 3560.165 -> 3560.305, neutral under predefined range threshold, bullish research wrong (old MIXED).
- M15 11:15 both MIXED, actual body bullish O3554.269 H3557.575 L3552.477 C3556.983. 11:45 candidate bearish vs old MIXED, pending 12:00. No directional old M15 duration lock.
- Exact receipt-time cutoffs maintained, no retrospectively issued predictions, no count from overlapped windows as independent. Pending source unavailable outcomes aren't successes or failures. All price observations from same native BiQuote source.

## Cumulative frozen research statistics (independent within each horizon)
| Model | Hits / settled | Paired comparator (candidate / incumbent) |
|---|---:|---|
| M1 opening fade | 7/12 | 7/12 vs 4/12 |
| M2 opening specialist | 4/16 | 2/6 vs 3/6 |
| M2 fade | 3/12 | 0/4 vs 2/4 |
| M3 opening specialist | 18/44 | 9/19 vs 4/19 |
| M3 opening follow | 3/13 | 2/8 vs 2/8 |
| M5 10 min | 4/11 | 1/2 vs 0/2 |
| M5 15 min | 6/11 | 1/2 vs 1/2 |
| M5 30 min | 6/8 | 1/2 vs 0/2 |
| M5 10 min quote fade | 3/7 | 0/2 vs 0/2 |
| M15 opening specialist | 0/1 | 0/1 vs 1/1 |

M5 30m remains provisional; M1 has 58.3% on only 12 paired cases, not established 57% or 60%. No model meets sample, coverage, paired-gain and interval criteria. No production promotion. Continue actual independent windows; verify M30 at 12:00 UTC and attempt shared H1/H4 source capture at 12:00; do not infer missing incumbent. No APK generated from docs-only research.

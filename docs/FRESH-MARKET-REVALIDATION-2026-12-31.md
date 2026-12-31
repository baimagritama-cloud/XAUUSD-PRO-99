# Fresh-market revalidation — 31 December 2026 WIB

User requested accuracy audit against the actual market and a correction only backed by market outcomes. M3 is intentionally kept unchanged (physical-device feedback). This is an evidence report, not an APK/production model change.

## Fresh data replay (separate outcome cohort)

Captured genuine XAUUSD BiQuote REST OHLC for 1m, 5m, 15m, 30m, 1h, 4h, 1d around 23:37 UTC on 30 Dec; all HTTP 200. All outcomes and origins below are after the previous 14:55 UTC capture, excluding open candles and incomplete consecutive bars. Existing production core at 0dedeaecc543cc0d7d5e6d405e722af33618aa40 ran locally (ECJ Java 17) using real historical bar prefixes, actual indicator/structure/zone/pattern/direction engine and exact M2/M3/H8/H12 aggregation methods extracted unchanged from MultiTimeframeEngine; Android-only I/O and storage excluded. Retrospective receipt times are simulated at each origin, M1 opening quote is a historical candle-open proxy, not the original device's observed quote. For D1 timing envelope only actual known next session open may be used, never future OHLC. M2/M30/H8/H12 use audit-only next-close extension. H1/H4/D1 use chart-direction core at close origin, not actual rolling display issuance. These are replay comparisons, not actual device predictions or profit results. No live tick order inferred from OHLC.

| TF | closed | new eligible | evaluated | directional | next body hit | 1 close | 2 closes | 3 closes | 6 closes |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| M1 | 300 | 291 | 284 | 125 | 56/125 | 61/125 | 43/84 | 30/67 | 23/39 |
| M2 | 149 | 98 | 96 | 38 | 11/38 | 15/38 | 11/21 | 9/17 | 4/10 |
| M3 | 99 | 48 | 46 | 15 | 6/15 | 6/15 | 4/10 | 2/7 | 2/5 |
| M5 | 288 | 91 | 89 | 57 | 29/57 | 30/57 | 18/33 | 9/22 | 5/13 |
| M15 | 192 | 29 | 28 | 17 | 9/17 | 9/17 | 5/9 | 4/7 | 2/4 |
| M30 | 192 | 14 | 14 | 10 | 5/10 | 5/10 | 3/6 | 2/3 | 1/2 |
| H1 | 168 | 7 | 7 | 6 | 3/6 | 3/6 | 1/3 | 1/2 | 1/1 |
| H4 | 180 | 1 | 1 | 1 | 1/1 | 1/1 | 0/0 | 0/0 | 0/0 |
| H8 | 85 | 0 | 0 | 0 | — | — | — | — | — |
| H12 | 55 | 0 | 0 | 0 | — | — | — | — | — |
| D1 | 499 | 0 | 0 | 0 | — | — | — | — | — |
| W1 | — | — | — | — | — | — | — | — | — |

Endpoint sign uses 0.02 neutral band from prior close (M1 from target open proxy); next body uses existing doji rule. Nonoverlapping directional paths per horizon; denominators differ; do not pool with prior audit. M5 uses its uncalibrated multi-horizon direction core. New M5 10m 54.5%, 15m 40.9%, 30m 38.5%; previous higher percentages cannot be treated as stable. For M3 small new sample does not justify changing user-approved behavior. H8/H12/D1 no new complete eligible consecutive path; W1 withheld until verified calendar; D1 hourly still needs sufficient matched history and actual observed session opening.

## Alternative-model test

Fixed existing ten body/momentum/wick/deviation features compared against the incumbent on identical outcomes, selecting on older origins whose endpoints were <=14:55 UTC; new holdout begins at 14:55 UTC with no spanning paths. Require >=30 paired samples, >=60%, Wilson lower bound >.5 and incumbent improvement in both cohorts before considering promotion; existing stricter prospective certification remains unchanged. No candidate met this gate. Examples:

- M5 10m, feature 8: earlier 26/42 vs incumbent 25/42, new 17/28 vs 16/28; insufficient new evidence. M5 15m feature 2: earlier 19/25 vs 17/25, new 8/17 vs 7/17; weak. M5 30m no selectable candidate with >=20 older pairs.
- M15 1 close feature 2: earlier 27/46 vs 25/46, new 9/15 vs 8/15. M15 2 closes earlier 18/26 vs 16/26, new 5/7 vs 4/7. Insufficient.
- M30 1 close feature 2: earlier 25/41 vs 22/41, new 6/8 vs 5/8; insufficient.
- H4 1 close earlier 12/20 vs 8/20, new 1/1 vs 1/1. D1 no fresh paired cases. Prior H1/H8/H12 confidence still unproven.
- M1 reverse wick (prior selected example) new 32/58 vs 26/58, 55.2%, below 60%. M2 best-looking reverse deviation new 21/35 vs 14/35, 60% point rate but Wilson lower <50% and no independent selection validation. No M3 change.

Do not force trend reversals, inflate probabilities or loosen gates to achieve a count. Accuracy must be measured per distinct endpoint, with coverage and abstentions, and separately from BUY/SELL/voice. Technical CI does not prove market accuracy.

## Real forward lock

Independent JVM market input, captured with real per-response receipt times and actual fresh quote 23:40:02Z, 3522.48, issued 23:40:03.388Z before outcomes. Not the physical phone's issuance ledger. M1 evaluated bearish, anchor 3522.48, ends 23:41:00Z (evaluate close vs actual issue price); M2 research-only next-close bearish, target bar opens 23:40:00Z, closes 23:42:00Z (aggregate two contiguous native M1 candles, evaluate candle body); M5 next-close MIXED (abstain), M5 10/15/30 all direction 0, Prob.— n=0, close anchor 3522.54 at 23:40Z. Others not within valid issuance window; no signal claimed. W1 withheld. Settle only against later verified closed native OHLC; do not treat abstention as direction success or failure. Actual original device's stored forecast and real market tick sequence remain unavailable. Continue independent forward audit rather than guess production corrections.

Raw response SHA256 (capture only; raw candles not embedded in repository): 1m 2f955963be922ba5f17bc4d7cf790850c34136bf9239b6745c22f08bfcdfcd90; 5m 0d415d483b9bb5b7fed348bdb705de8027731ba8942f2c6bddfec1eb6361c030; 15m 43c2bdbefdbc53eec5e58d7d2e1e051bed8aaeabcf1550bbc09ebd2cca840395; 30m 48c15a84c148d000979f7a48aa7754a286ac2fd1290faef1ce216518dabf2b02; 1h bde931334c7237ebfcd38302b82021289dc8dbbabf9c8a2d1b69d2bb59310005; 4h 468b8651b5712414a517ebc717b6a612de20f9d04c5b25c75f48fd6af342401b; 1d a81e48854bafb4e8e2d6ce6afac03c5903d3746d418ab2ab788e538dba315b40.

## Forward settlement at 23:42:45Z

Actual BiQuote native closed M1 bars (HTTP 200): 23:40 open 3522.667, high 3523.012, low 3522.171, close 3522.940; 23:41 open 3522.682, high 3523.057, low 3522.144, close 3523.057. M1 bearish forecast from real issue mid 3522.48 closed higher by 0.460: WRONG. M2 audit-only bearish forecast for 23:40–23:42: the two adjacent closed native M1 candles form M2 open 3522.667/high 3523.057/low 3522.144/close 3523.057; body +0.390 >10% range, actual BULLISH: WRONG. M5 direction was MIXED, horizons withheld; no directional verdict. One real forward case per lane cannot establish rate or validate an alternative. M1 and M2 need further prospective analysis; no clinically or financially actionable claim. Continue evaluating later independent samples; no production override based on isolated losses.

## Second prospective lock — 23:45:17.842Z

First fetch at 23:45 received transient provider HTTP503; fresh retry succeeded. Actual independent quote 23:45:16Z, mid 3521.167, valid receipt. M3 NEXT_CLOSE bearish (RULE_V2_HORIZON), target native M1 aggregate window 23:45:00–23:48:00Z; M15 NEXT_CLOSE bearish (RULE_V2_HORIZON), native M15 window 23:45:00–00:00:00Z. Both outcomes pending, frozen before close; use candle own body and 10% doji range. M1 evaluated insufficient; M5 next-close MIXED and all 10/15/30 direction=0, Prob.— n=0; no directional result. Other next-close windows missed, W1 withheld. No phone issuance claim. Host audit harness saved at docs/market-audit (pure JVM compile and actual capture validated; no app modification). Settle in next scheduled check after both bars close; keep M3 production unchanged.

## Second forward lock settlement — 31 Dec 07:00 WIB

M3: native 1m OHLC at 23:45, 23:46, 23:47 UTC all closed and contiguous, aggregate open 3521.437/high 3521.483/low 3520.347/close 3520.770. Bearish forecast 23:45:17.842Z matched bearish candle body (correct). M15 native OHLC HTTP200 at 00:00:46Z: open 3521.437/high 3522.942/low 3516.464/close 3521.328, actual closed. Body -0.109 within 10% of range 6.478 = DOJI under production rule. Bearish next-close forecast incorrect on this specific definition; the endpoint is slightly lower, but this is not a successful predicted bearish candle. Both locks made before outcomes, one case per scope. M3 user-requested unchanged. Independent next lock tried at 00:00 and retry, transient provider HTTP503 on OHLC, no issuance recorded. Quote itself fresh HTTP200 at 00:00:42Z. No app defect inferred. Continue M1/M2/M3 prioritised calibration; M2 is a separate research-only next-close lane, not a published directional prediction; no candidate promoted without paired real-market validation. New executable calibration 326dc1f (Build #1120 passed, full Emulator #1051 pending at 07:00 WIB).

## Third forward lock — priority M1/M2/M3, 00:02:08.012Z

At user request prioritize M1, M2 and M3, require independent machine evaluation before promotion. After transient simultaneous OHLC fetch 503, prefetched real slow context with individual receipt times and fetched native M1 and quote at the target boundary. Fresh quote 00:02:07Z mid 3519.236. M1 evaluated bearish at anchor 3519.236, ends 00:03:00Z; M2 research-only next-close bearish, window 00:02:00–00:04:00Z, model AUDIT_NEXT_CLOSE_V1_RULE_V2_HORIZON; both outcomes pending at issue. M3 did not issue at this nonaligned boundary. M5 horizons 10/15/30 direction zero, withheld. No other next-close claim. Host independent forecast capture, not physical device ledger.

## Fourth forward lock — 00:03:07.460Z

Fresh quote 00:03:06Z mid 3517.457. M1 evaluated bearish anchor 3517.457, expiry 00:04Z; actual quote-to-native-close, not candle color. M3 NEXT_CLOSE bearish RULE_V2_HORIZON, aggregate native M1 00:03–00:06Z. Both pending when issued. M2 not aligned, no direction. M5 all horizons abstained. No other next-close claims. Independent host/live input, no phone-issuance claim. New per-frame machine research must be separately validated; no promotion merely because the Android build succeeds.

## Third and fourth forward lock settlement — 07:07 WIB

M1 at 00:02:08Z bearish anchor 3519.236, native 00:02 close 3517.777: correct. M2 audit-only bearish 00:02–00:04; actual M1 closed two bars form open 3519.259/high 3519.532/low 3517.457/close 3518.758, body bearish: correct. M1 00:03:07Z bearish anchor 3517.457, actual 00:03 native close 3518.758: wrong. M3 00:03–00:06 bearish: contiguous native M1 aggregate open 3517.756/high 3520.386/low 3517.457/close 3519.787, bullish body: wrong. Actual native OHLC query timed out once at 00:06:54Z, retry provided exact closed candles. Across these limited actual host-issued forward examples M1 1/3, M2 research 1/2, M3 1/2; do not call these stable rates or promote any direction change. M3 user-requested direction retained. M5 abstentions not directional misses.

## Dedicated M1/M2/M3 model exploration

User requested each independent machine must pass its own real-market validation. Fixed per-frame distinct feature sets (M1 short body/wick/impulse, M2 multi-close pressure and trend, M3 longer structure), separate L2 regularized classifiers trained by timeframe on actual native M1 and complete exact-duration aggregation, chronological 60/40 split with one-target-close embargo, fixed confidence threshold 0.55. Historical replay only, not actual phone or new prospective evidence; M1 opening proxy vs close, M2/M3 next body. Compared only paired directional outputs on held-out actual outcomes; separate coverage.

| TF | train | holdout | candidate issued | candidate hits | paired candidate vs incumbent | Wilson lower |
|---|---:|---:|---:|---:|---:|---:|
| M1 | 163 | 110 | 13 | 8 | 2/6 vs 2/6 | 9.7% |
| M2 | 72 | 50 | 13 | 2 | 1/6 vs 0/6 | 3.0% |
| M3 | 39 | 28 | 5 | 2 | 0/0 | — |

None passes paired sample threshold >=30, accuracy >=60%, Wilson lower >50%, improvement and coverage; M1 total 8/13 alone is not a pass, very low coverage and paired 2/6. These research candidates are rejected for production promotion. Preserve current direction engines while collecting more prospective evidence. Source harness docs/market-audit/dedicated_fast_frames.py; no raw market data committed. Each timeframe and outcome-specific model must qualify independently; no misleading technical-pass = market accuracy claims.

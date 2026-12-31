# Alternative short-duration research and native forward outcomes — 31 Dec 2026 20:20 WIB

No Android production change or APK. Build #1123 / Emulator #1054 technical qualification remains separate from predictive accuracy. No model passes stable acceptance.

## New genuinely different research target
M2 and M3 next-body forecasts are weak. Study **prior-close endpoint** at multiple durations, instead of next candle color or waiting to enter. M2 4/6/10m; M3 6/9/15m. Closed, complete 2×/3× M1 aggregates only; no future high/low/close enters features. Delta relative to last completed aggregate close, fixed .02 neutral band, all future constituent windows complete. Archive training and threshold selection only from private EV source 70/15/15 with embargo; logistic C=.12, predefined threshold grid. Chronological nonoverlap across validation, holdout and actual retrospective native cohort; no choose by correctness. BiQuote native union 937 distinct closed 1m receipts, zero conflicts; not prospectively locked historic predictions. Compared to same-case last-body persistence and reversal (not app output). No raw archive, weights or private data published.

|TF/duration|Archive validation hits/issued|Archive holdout hits/issued|Native retrospective hits/issued|Native same-case challenger/persistence/fade|Pass|
|---|---:|---:|---:|---:|---|
|M2 4m|5934/11742|5891/11743|94/199|94/94/105|No|
|M2 6m|3545/7080|3547/7088|58/121|58/53/65|No|
|M2 10m|2346/4702|2445/4704|38/79|38/39/40|No|
|M3 6m|3495/6964|3472/6936|59/119|59/54/65|No|
|M3 9m|2597/5125|2578/5126|45/85|45/48/37|No|
|M3 15m|1449/2909|1519/2924|30/49|30/21/28|No|

M3 15m native 61.2%, coverage49/51, paired native 30/49 vs persistence21/49 and fade28/49. Archive holdout only 52.0%, insufficient robust evidence. Selection is exploratory only; freeze exactly this candidate for genuinely future independent 15m endpoints, no production refresh. Model SHA256 22e10cddb8fef87387c4c59b418e26ef755ffb7a19e9926f709beb1a4b86c686, threshold.5. The other five did not pass retrospective screen. No repeat tuning on native cohort.

New helper paths/hashes:
- shortdur1320/research_short_duration.py fb789ca56b9acbd523d7dcd5edf2b32d7c4e0ec43a740f56b37ca06acaf1f5e5
- results.json 330eab02a4e0d0177f2524925ea261602baf77a621973901b022f285928c4418
- issue_m3_duration.py ec9bf17f0a4b926dea6555cacefefb4ae60103cd585895329a4f5e1b05a883f6
- settle_m3_duration.py e905d47a40fd8aff0364353c970e01c08b67936992d3ae6a43440fb7d83b00dc
- summarize_m3_duration.py 6392719806024775ee2693e8124393540085a1cde64f97a411ca4378ddc12882
- capture_m3_duration.sh a66e35599cb43d70da076f8cd983f46a0726138ec07fe02c1f2e5095c6753a4c
- 4 tests PASS (future invariance, missing constituent rejection, independence, exact maturity and mismatch), explicit 192-closed-M1 bounded source feature equivalence to full prefix (exact float32 vector). Future-only issue requires strict aligned 3m origin <30s, fresh source <=15s, same observed native open, complete prior, exact frozen model identity. Outcome requires 15 complete native1m from origin, previous aggregate and observed open matching, actual endpoint only. No incumbent inferred, standalone separate from M3 next-body. 13:15 attempted but 1m absent after full transport failed, no lock. Next13:33 standalone 192 native1m + quote, no full capture simultaneously. Do not backdate.

## New actual native results
- First H1 12:00 candidate bullish wrong, O3557.838 H3559.308 L3551.567 C3553.163 actual bearish at13:00, native 4×15m matched. Second H1 bounded capture 13:00 issued13:00:25.074, prior native exact as above; opening3553.153, quote source13:00:22 mid3552.693, candidate bearish score.5208138, expiry14:00. Both lower64/target8 initial timeout; retry HTTP200 5.825/5.575s. Successful timely lock but no sustained transport speed claim. H1 standalone0/1 + pending.
- M15 12:45 next-body both bearish wrong, actual neutral O3553.136 H3555.361 L3551.567 C3553.163. Distinct M15 duration first 30m bearish wrong at13:15 C3555.639 vs original anchor3553.283 (native15m receipt13:15:20.045). 45/90 still pending13:30/14:15. 13:15 M15 opener bearish old MIXED, pending13:30.
- M5 12:45 10m bear right C3553.015 vs3553.283,30m bear wrong C3555.639. 13:05 10m bear wrong old bullish right C3555.639 vs3553.534; 15m both bullish wrong;30m overlapping pending13:35. Full13:15 missing native1m; no opening-model lock. M5 10m quote fade7/13 vs base7/13.
- M3 13:03 both bullish correct O3551.876 C3552.339 vs old MIXED. 13:06 candidate bear and follow bull both wrong neutral. M2 13:06 candidates bull/bear both wrong neutral, old MIXED. No new M1 directionally confirmed lock.
- 13:20 native5m HTTP503, retry bounded64 succeeded13:20:19; exact outcomes only.

Cumulative independent: M1 7/14 vs old6/14; M2 opener5/19 paired2/6 vs3/6, fade3/15; M3 opener24/52 paired9/20 vs4/20, follow6/21 vs base9/21; M5 10m7/17,15m6/14,30m6/11 (54.5%); M15 next-body1/4 (paired0/2 vs1/2); M15 duration30m0/1. M30 0/1, H1 0/1 (one new pending), H4 next16:00 UTC. No model promoted.

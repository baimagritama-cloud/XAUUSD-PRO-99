# Error-adaptive timeframe specialists — historical revalidation 2026-12-31

Research-only; no APK production prediction changed. User requested improvement after prior global context models failed. Test 10 interpretable specialists (momentum, EMA trend, wick rejection, range reversion, squeeze breakout, structure, trend pullback, pressure, higher-frame context and inverse context) within 12 volatility/efficiency/context regimes. Separate models for each timeframe and M5 10/15/30-minute horizon. Bayesian-style count shrinkage to frame-wide observed rates; candidate policy compares static versus scores updated only after actual outcomes settle, with half-life 32/128/512, selection on validation only. Non-overlapping targets, chronological 70/15/15 EVTrade train/validation/test with label embargo. Actual BiQuote closed OHLC captured 00:38 UTC, separate source (BID vs MID), challenger updates causally on earlier settled observations only; never use later outcomes. Repeated exploratory holdouts are not independent final promotion tests.

Fresh research per scope, same outcome definition as prior studies: M1 historical open proxy, M2/M3/M15 next candle body direction, M5 and larger frames endpoint from prior close. H8/H12 allow gaps in observed historical prefix only; outcome windows contiguous, no invented bars. W1 new **UTC Mon–Fri full week proxy**, built from 350 complete actual EV daily weeks; not the provider's actual W1 calendar; still withheld in production. D1 same daily proxy as previous studies. Real-time path order and hourly D1 use independent tests. Archive totals 497,479 raw source candles; 2006 M5 regime excluded.

| TF | h | Archive validation correct/issued (eligible) | Archive test | BiQuote replay | Paired challenger vs incumbent direction core |
|---|---:|---:|---:|---:|---:|
| M1 | 1 | 8878/17761 (48303) | 8157/16361 (49.9%) | 40/94 (42.6%, eligible 270) | 19/43 vs 21/43 |
| M2 | 1 | 5974/13124 (23880) | 6105/13384 (45.6%) | 19/34 (55.9%, eligible 120) | 4/10 vs 4/10 |
| M3 | 1 | 2718/6008 (15740) | 3172/6907 (45.9%) | 0/1 (0.0%, eligible 69) | 0/1 vs 1/1 |
| M5 | 2 | 1783/3451 (4599) | 1972/3925 (50.2%) | 36/61 (59.0%, eligible 129) | 26/46 vs 21/46 |
| M5 | 3 | 1590/3048 (3077) | 1564/3002 (52.1%) | 38/79 (48.1%, eligible 85) | 22/48 vs 27/48 |
| M5 | 6 | 756/1497 (1521) | 778/1489 (52.2%) | 21/36 (58.3%, eligible 42) | 11/22 vs 13/22 |
| M15 | 1 | 667/1468 (2722) | 754/1575 (47.9%) | 19/34 (55.9%, eligible 154) | 12/21 vs 10/21 |
| M30 | 1 | 445/839 (1094) | 275/539 (51.0%) | 28/55 (50.9%, eligible 118) | 15/32 vs 16/32 |
| H1 | 1 | 46/88 (138) | 40/89 (44.9%) | 3/8 (37.5%, eligible 25) | 2/3 vs 2/3 |
| H4 | 1 | 72/136 (230) | 104/187 (55.6%) | 15/34 (44.1%, eligible 60) | 7/13 vs 5/13 |
| D1 | 1 | 93/178 (320) | 97/186 (52.2%) | 8/10 (80.0%, eligible 23) | 2/3 vs 2/3 |
| H8 | 1 | 47/77 (85) | 45/83 (54.2%) | 11/19 (57.9%, eligible 19) | 1/2 vs 1/2 |
| H12 | 1 | 18/37 (41) | 20/41 (48.8%) | 2/8 (25.0%, eligible 8) | 0/0 vs 0/0 |
| W1 | 1 | 27/47 (49) | 23/49 (46.9%) | 1/1 (100.0%, eligible 1) | 0/0 vs 0/0 |

**Decision**: no candidate met research validation, >=60% independent historical and paired accuracy plus >=35% coverage, adequate paired cases, and positive improvement. No scope may be declared prospectively passed. M5 10m paired improved 26/46 vs incumbent direction core 21/46 (=56.5% vs45.7%), but EV holdout 1972/3925=50.2%; M5 15m and 30m paired worsened. The new adaptive policy is not consistently more accurate. D1 BiQuote 8/10 is not robust (EV holdout 97/186). Range-reversion dominates M1 but performs approximately chance. H8/H12 and weekly proxy did not reach qualification. M3 remains unchanged.

Reproduce: python adaptive_specialists.py /path/to/private/archive.zip (all scope models); optional scope names H8 H12 W1 to rerun the corrected slow-frame warmup. Input raw BiQuote and incumbent replay log as in previous research. Script updates counts only after explicit outcome ends; no archive or artifacts include private raw data. Paired comparator is the incumbent direction core, not final APK issued signal or notification. Keep production risk gates and strict source/tick verification.

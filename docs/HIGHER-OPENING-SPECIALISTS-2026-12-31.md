# Independent M30, H1 and H4 opening specialists — 31 December 2026

Research only. Separate models per timeframe from 24 complete lower-frame bars (M30←M5, H1/H4←M15), normalized structure/range/pressure and first observed target opening. Three-class outcome: candle body bullish/bearish/neutral (10% target range threshold). Current target high/low/close never enter features. Target eligibility requires exact same-source aggregate O/H/L/C matching native when evaluated; missing prior lower candle, mismatched native target or gap excludes the record. EV BID training uses its own aggregates, private archive 2026, no BQ/EV price fusion. 70/15/15 chronological split, embargo target boundary, selection on validation only. BiQuote MID native receipt union through 06:57 UTC, retrospective (not phone or host live issuance). No repeated tuning on target-source holdout.

| TF | Train | EV validation correct/issued | EV holdout correct/issued | BQ all correct/issued | Same-case comparison candidate vs incumbent |
|---|---:|---:|---:|---:|---:|
|M30|6766|551/1193|537/1186|14/36|9/23 vs 13/23|
|H1|2632|247/524|228/527|13/27|7/16 vs 9/16|
|H4|491|42/105|43/104|3/5|1/2 vs 1/2|

M30 post00:40 matched 2/4 each and recent matched 2/2 vs 1/2; latter overlapping subset not sufficient. H1/H4 later continuous and exact native windows unavailable in this evaluation. Earlier H4 H1-lower variant yielded zero eligible complete windows; explicit count guard prevents empty training. No scope passes 57% on independent archive validation/holdout and adequate later matched cohort. No candidate promoted. Three subtests proved invariance of features to current-target outcome changes, rejection of mismatched native target and missing prior constituents, sensitivity to opening print only. Raw data and private weights remain local. Production and risk gates unchanged.

Scripts in docs/market-audit/ev-transfer: higher_open.py and test_higher_open.py (requires already validated latest1400 local raw native captures, prior replay, private user archive, and existing m15_opening.py helper).
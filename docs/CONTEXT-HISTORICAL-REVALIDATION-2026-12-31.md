# Context-aware historical direction revalidation — 2026-12-31 00:46 UTC

Research only. Uses existing private EVTrade BID historical archive (497,479 source candles, including the 2006 M5 archive withheld from contemporary training) plus actual BiQuote MID closed OHLC captured 00:38 UTC. No price-series merge, no private data or trained weights in this repository. Scope: independent direction estimators per timeframe and separate M5 10/15/30-minute endpoints. W1 excluded from scoring because session-aligned week boundaries have not been established. D1 hourly and ordered two-way tick path are different events and cannot be qualified by direction replay.

Compared with previous archive-only candidate study, this adds causal cross-timeframe context (higher closed candles as-of issuance, 14-bar normalized range, 3/10-return, EMA gap, pressure, squeeze, location, efficiency) plus cyclic UTC time of day. Model fixed HistGradientBoosting, 100 iterations, max 15 leaves, regularization 15, threshold selected only on chronological validation at required >=35% directional coverage and >=30 issued forecasts. Training excludes neutral outcomes; neutral outcomes count as misses in evaluation. Outcome windows nonoverlapping, training and validation labels purged at next partition. Test: archive final 15%; target-source post-archive BiQuote replay. M1 open is an explicit historical proxy rather than the actual locked live quote; M2/M3/M15 use candle-body direction; M5 and other TF use prior close endpoint. D1 adjacent daily observations do not prove actual provider session boundaries. Repeated exploratory studies share the archives and BiQuote snapshot, so none is an untouched final prospectively held-out test.

| TF | Horizon | Archive holdout correct/issued (eligible) | BiQuote correct/issued (eligible) | Paired candidate vs incumbent direction core | Qualification |
|---|---:|---:|---:|---:|---|
| M1 | 1 candle(s) | 9077/18082 (47944) = 50.2% | 37/82 (249) = 45.1% | 23/46 vs 21/46 | FAIL |
| M2 | 1 candle(s) | 4524/9689 (23523) = 46.7% | 15/34 (99) = 44.1% | 9/14 vs 3/14 | FAIL |
| M3 | 1 candle(s) | 7039/15384 (15384) = 45.8% | 22/49 (49) = 44.9% | 4/6 vs 2/6 | FAIL |
| M5 | 2 candle(s) | 2230/4530 (4530) = 49.2% | 58/125 (125) = 46.4% | 35/74 vs 39/74 | FAIL |
| M5 | 3 candle(s) | 1514/3008 (3008) = 50.3% | 47/83 (83) = 56.6% | 27/50 vs 27/50 | FAIL |
| M5 | 6 candle(s) | 544/1065 (1487) = 51.1% | 17/34 (41) = 50.0% | 12/22 vs 15/22 | FAIL |
| M15 | 1 candle(s) | 1123/2368 (2368) = 47.4% | 59/134 (134) = 44.0% | 36/86 vs 43/86 | FAIL |
| M30 | 1 candle(s) | 103/242 (740) = 42.6% | 16/29 (78) = 55.2% | 11/22 vs 14/22 | FAIL |
| H1 | 1 candle(s) | 68/140 (140) = 48.6% | 11/25 (25) = 44.0% | 4/12 vs 4/12 | FAIL |
| H4 | 1 candle(s) | 50/101 (173) = 49.5% | 13/25 (40) = 52.0% | 2/5 vs 2/5 | FAIL |
| H8 | 1 candle(s) | 15/28 (28) = 53.6% | 3/5 (5) = 60.0% | 1/2 vs 1/2 | FAIL |
| H12 | 1 candle(s) | 9/14 (14) = 64.3% | 1/2 (2) = 50.0% | 0/0 vs 0/0 | FAIL |
| D1 | 1 candle(s) | 166/320 (320) = 51.9% | 17/23 (23) = 73.9% | 5/8 vs 4/8 | FAIL |

The paired comparator is the incumbent direction core from FreshReplay, not the final per-horizon publication eligibility or a recorded APK forecast. These are retrospective causal replay comparisons.

## Decision
0 of 13 independent direction/horizon candidates met the screen. A few paired results favor a challenger, but archive holdout accuracy is unstable or worse, coverage/gate requirements fail, or both. In particular M5 10m is worse than incumbent on paired examples (35/74 vs 39/74); 15m tied (27/50 vs 27/50); 30m worse (12/22 vs 15/22). Do not promote any challenger. D1 aggregate 17/23 is exploratory, not stable calibration (archive holdout 166/320 and paired 5/8 vs 4/8). M3 unchanged. Actual ordered path, D1 hourly, W1 remain separate, with no invented outcomes. Preserve BUY/SELL hard gates, existing voice, monitoring, source validity and existing model selection. Unit/emulator pass is not real-market direction accuracy.

Reproduce in directory containing authorized private archive, raw BiQuote capture and incumbent replay log: python context_research.py /path/to/authorized-archive.zip. Results emitted as context_results.json. This is research code only, no production integration or APK changes.

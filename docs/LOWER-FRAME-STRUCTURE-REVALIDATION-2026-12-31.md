# Lower-frame microstructure candidate — 2026-12-31
Separate research experiment after higher-context-only candidate failed. Add actual lower-frame closed candle microstructure to causal higher-frame predictors: normalized wick, body, local pressure, efficiency, acceleration, range and high/low distances. M2/M3/M5 read M1; M15/M30 read M5; H1 reads M15; H4 reads H1; H8/H12/D1 read H4. Lower candles must be aligned, complete and closed before the forecast origin; no target candle information. Missing lower history abstains. Independent per-frame/horizon regularized gradient boosting, threshold selected on chronological validation only, 70/15/15 EV source partitions purged and non-overlapping target windows. Separate actual BiQuote MID target-source replay after archive ends; archive EV BID and BiQuote prices never merged. Exact event definitions as previous reports. M1/W1 not part of lower-frame experiment; D1 hourly and path are separate. Research reuses previously explored historical holdout, not final prospective proof.

| TF | Horizon candles | EV test correct/issued | BiQuote correct/issued | Paired challenger vs incumbent core |
|---|---:|---:|---:|---:|
| M2 | 1 | 10839/23520 | 45/99 | 15/27 vs 7/27 |
| M3 | 1 | 7036/15383 | 22/49 | 4/6 vs 2/6 |
| M5 | 2 | 2278/4529 | 9/17 | 6/10 vs 5/10 |
| M5 | 3 | 1521/3008 | 5/11 | 3/6 vs 2/6 |
| M5 | 6 | 733/1487 | 3/5 | 3/4 vs 1/4 |
| M15 | 1 | 1115/2368 | 35/67 | 27/42 vs 21/42 |
| M30 | 1 | 337/740 | 9/21 | 7/16 vs 9/16 |
| H1 | 1 | 56/109 | 4/7 | 4/7 vs 4/7 |
| H4 | 1 | 16/27 | 1/2 | 0/0 vs 0/0 |
| H8 | 1 | 14/28 | 2/5 | 1/2 vs 1/2 |
| H12 | 1 | 8/14 | 1/2 | 0/0 vs 0/0 |
| D1 | 1 | 14/29 | 3/6 | 1/2 vs 0/2 |

No candidate qualifies. The most promising paired result is M15 27/42 (64.3%) vs 21/42 (50.0%), lower Wilson bound 49.2%, archive holdout 1115/2368 (47.1%). M2 also improves paired 15/27 vs 7/27 but overall 45/99 and archive 10839/23520. These are useful directions for additional research, not established higher accuracy or authorization for promotion. M3 unchanged. M5 10/15/30 minute horizon comparisons not stable. No APK production signal, notification, risk gate, or data source modified.

Reproduce using lower_structure.py with authorized private EV archive, raw actual BiQuote and prior incumbent.log. Model weights and raw market archive not committed. py_compile passed.

# Target-source error-adaptive residual calibration research — 2026-12-31

Follow-up to failed EV source transfer, using the same actual source-separated EVTrade BID archive and BiQuote MID 00:38 UTC capture. Model per timeframe/horizon uses causal closed higher timeframe context. Fixed multiclass histogram boosting base on earlier EV archive; lightweight bounded online softmax residual learns source-specific errors from previously **settled** outcomes only. Neutral outcomes are explicit, never directional successes. Correction uses normalized candle body/wick/range and base logits, never raw price level. Separate state for each scope and each source. Fixed learning rate/regularization; publication threshold selected only on EV validation chronology and minimum coverage. Non-overlapping labels and purge at archive splits. Model reset before new source; paired replay baseline is incumbent direction core, not exact phone issue ledger. M1 historical open proxy, M2/M3/M15 body, M5 10/15/30m and others endpoint. W1 still separate calendar proxy. No future price or post-hoc label used; same earlier explored data is not fresh prospective validation.

3 chronological/reset fixtures PASS (not accuracy evidence).

| TF/horizon candles | EV adaptive correct/issued | EV fixed | BiQuote adaptive | BiQuote fixed | Same paired incumbent comparison |
|---|---:|---:|---:|---:|---:|
| M1 / 1 | 23440/47944 | 23841/47944 | 119/249 | 110/249 | 46/108 vs 55/108 |
| M2 / 1 | 10680/23507 | 10855/23523 | 36/99 | 41/99 | 6/27 vs 7/27 |
| M3 / 1 | 6466/14461 | 6782/14748 | 27/49 | 23/47 | 4/6 vs 2/6 |
| M5 / 2 | 2267/4442 | 2202/4370 | 59/122 | 58/123 | 34/73 vs 39/73 |
| M5 / 3 | 1491/2975 | 1492/2959 | 50/82 | 42/81 | 32/49 vs 27/49 |
| M5 / 6 | 428/865 | 299/596 | 11/22 | 8/17 | 9/16 vs 12/16 |
| M15 / 1 | 1095/2367 | 1074/2368 | 67/134 | 59/134 | 43/86 vs 43/86 |
| M30 / 1 | 365/735 | 369/734 | 36/77 | 40/76 | 23/54 vs 29/54 |
| H1 / 1 | 39/83 | 49/92 | 4/11 | 2/6 | 2/5 vs 3/5 |
| H4 / 1 | 93/173 | 89/170 | 21/40 | 21/40 | 8/13 vs 5/13 |
| H8 / 1 | 19/28 | 15/28 | 3/5 | 3/5 | 1/2 vs 1/2 |
| H12 / 1 | 9/14 | 9/14 | 1/2 | 1/2 | 0/0 vs 0/0 |
| D1 / 1 | 48/99 | 55/113 | 9/11 | 7/9 | 2/4 vs 2/4 |

Decision: 0/13 qualified. Online adjustment gives some improvement over the frozen base on BiQuote (e.g. M15 67/134 vs 59/134), but same-origin paired incumbent score 43/86 vs 43/86, and archive 1095/2367. Other TFs similarly fail stable 60% and improvement/coverage. No production modification. This method is not repeated unless new independent real outcomes justify distinct evaluation. 

Reproduce target_residual.py with private archive, raw actual capture and incumbent replay log as in previous EV transfer reports. Test via python test_target_residual.py. No private source data or weights in repo.

Fresh independent capture 01:02:32 UTC actual source 01:02:32, mid 3512.782, M5 closed anchor 3520.285 at 01:00 UTC. Existing 10m/15m/30m core all abstained, frozen research 10m/15m also abstained (0.5153/0.5039 binary direction max under fixed .55) before endpoints. No scored direction. Do not equate source freshness or technical CI with accuracy proof.

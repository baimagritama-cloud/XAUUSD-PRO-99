# New BiQuote-only direction holdout — 2026-12-31 02:33 UTC

Fresh actual later closed candles, source separated and no EV price merge. Combined authorized native BiQuote REST captures with actual receive timestamps, dropped open candles, invalid geometry, wrong frame alignment, and conflicting duplicate closed OHLC. Union valid unique closed counts M1 414, M5 311, M15 200, M30 196, H1 170, H4 180, D1 499; zero conflicting duplicate OHLC. M2/M3/H8/H12 aggregate only complete original candles. Chronological replay using exact unchanged production direction core (4e97f712, unchanged by later portrait chat fix). Holdout origins >=2026-12-31 00:40 UTC, after previous 00:38 data snapshot. Retrospective causal replay, not actual historical phone issue receipt or trade result. W1 withheld provider calendar. 

Fixed reversal candidate rule per TF/horizon selected earlier from EV archive; no modifications or rule selection after viewing new holdout. Compare identical incumbent-issued cases and retain all untriggered outputs; no artificial prediction count change. M1 historical opening proxy, M2/M3/M15 body, M5 separate close endpoints, others prior-close endpoint. Non-overlap within each horizon. This new cohort tests previously selected rules, not a new model.

| TF/horizon candles | Same changed cases candidate vs old | Whole cohort candidate vs old |
|---|---:|---:|
| M1 / 1 | 2/7 vs 5/7 | 19/47 vs 22/47 |
| M2 / 1 | 0/1 vs 1/1 | 8/29 vs 9/29 |
| M3 / 1 | 0/1 vs 1/1 | 10/23 vs 11/23 |
| M5 / 2 | 0/0 vs 0/0 | 2/5 vs 2/5 |
| M5 / 3 | 0/0 vs 0/0 | 1/3 vs 1/3 |
| M5 / 6 | 0/0 vs 0/0 | 0/1 vs 0/1 |
| M15 / 1 | 0/0 vs 0/0 | 1/1 vs 1/1 |
| M30 / 1 | 0/0 vs 0/0 | 0/0 vs 0/0 |
| H1 / 1 | 0/0 vs 0/0 | 0/0 vs 0/0 |
| H4 / 1 | 0/0 vs 0/0 | 0/0 vs 0/0 |
| H8 / 1 | 0/0 vs 0/0 | 0/0 vs 0/0 |
| H12 / 1 | 0/0 vs 0/0 | 0/0 vs 0/0 |
| D1 / 1 | 0/0 vs 0/0 | 0/0 vs 0/0 |

**Decision:** no candidate improved. M1 exception now worsens the same changed cases (2/7 vs 5/7), M2 and M3 each 0/1 vs 1/1, M5 10m rule never triggers a change on this cohort (2/5 equal overall); previously favorable exploratory 44/77 vs40/77 result did not transfer. Do not promote; keep M3 unchanged. This validates the importance of independent newer market data instead of changing thresholds or arbitrarily reversing predictions. M5 10m retrospective core differs from final publication eligibility; exact prospective host locks are tracked separately. No production changes, no synthetic market source or private data committed. Reproduce with new actual native captures, union validation and unchanged FreshReplay source and frozen reversal rule report. evaluate_fixed_reversal.py processes the new local merged closed capture and corresponding incumbent replay log. 

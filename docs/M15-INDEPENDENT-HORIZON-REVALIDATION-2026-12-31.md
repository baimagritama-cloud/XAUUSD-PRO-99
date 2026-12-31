# M15 independent horizon evidence -- 31 Dec 2026

Research only; no production model, risk gate, probability UI, voice or path change. Native BiQuote MID captures through 05:33 UTC (571 M1, 342 M5, 210 M15, 201 M30, 172 H1, 181 H4, 499 D1 valid unique closed candles; zero conflicting duplicates). Raw receipts retained privately. Retrospective chronological prefix replay, not an actual APK-issued or LIVE-locked prediction. The next-body label and prior-close endpoint sign (.02 band) are separate outcomes. Incumbent M15 next-body 52/107; one-close endpoint 54/107; nonoverlap 30m 36/58, 45m 28/41 and 90m 15/22. Historical performance does not establish predictive probability or justify a late entry.

Experiment: test exact M15 feature vector on each distinct horizon using the same fixed opposite-side analog rule previously defined for M5 (at least 20 completed nonoverlapping analogs, opposite endpoint fraction >=57%, opposite-own difference >=14 percentage points). At most 50 neighbors, fixed feature-distance rank then latest first, contiguous feature/outcome window and causal prefix only. Every matched nonzero incumbent retains coverage. Exclusion when current feature vector unavailable is shared between arms. Neither thresholds nor cohort splits were optimized for M15.

| horizon | matched incumbent | challenger | before 00:40 UTC incumbent / challenger | after 00:40 UTC incumbent / challenger | flips | challenger Wilson lower |
|---|---:|---:|---:|---:|---:|---:|
|15 min|50/96|48/96|43/84 vs 44/84|7/12 vs 4/12|8|40.2%|
|30 min|33/51|31/51|28/45 vs 27/45|5/6 vs 4/6|2|47.1%|
|45 min|24/36|23/36|22/32 vs 22/32|2/4 vs 1/4|1|47.6%|
|90 min|13/19|13/19|12/17 vs 12/17|1/2 vs 1/2|0|46.0%|

No horizon qualifies for promotion: 15/30/45 minute challenger degrades matched accuracy and 90 minutes no change, fewer than 30 settled cases. This also demonstrates why the apparently favorable retrospective longer endpoint performance cannot replace the existing same-timeframe next-body outcome. Keep independent real-time boundary locks for M15 once an exact boundary is observed, continue other TFs without data fabrication. The research Java compiled and executed with the exact current audited core; script under docs/market-audit. No private raw data included.

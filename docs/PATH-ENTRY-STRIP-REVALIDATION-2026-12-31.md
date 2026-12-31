# Actual-zone entry strip shadow test — 2026-12-31 01:03 UTC

Follow-up to width bottleneck. Research only, unchanged production. On existing nearest confirmed demand/supply zones, create interior observation strips (depth at most 0.5 ATR) at the existing real zone's nearest edge. Preserve full original zone outer invalidation price (original lower demand/upper supply plus existing ATR buffer), existing distance limits and full travel budget. No invented price level for entry; no relaxed tick guard. Replay separately on EVTrade actual M1 BID-derived closed bars and actual BiQuote MID data captured 00:38 UTC. First-zone order and complete A→B separate. Same-minute rival touch, unprinted range cross, gap skip, competing invalidation ambiguous; no interpolation. Opening print proxy not real issue receipt. All eligibility origins and chronology exactly as previous path study; model/threshold selected on earlier validation only; no raw data/weights committed. Repeated holdout not new prospective proof.

8 conservative fixture checks PASS including preserved outer invalidation and ambiguous simultaneous breach, not accuracy evidence.

| TF/event | EV test issued | EV known hit/known issued | Conditional paired challenger vs nearest | Ambiguous issued | BiQuote issued / paired |
|---|---:|---:|---:|---:|---:|
| M3_first | 2869 | 1510/2624 | 1510/1971 vs 1510/1971 | 245 | 6 / 2/3 vs 2/3 |
| M3_full | 0 | 0/0 | 0/0 vs 0/0 | 0 | 0 / 0/0 vs 0/0 |
| M5_first | 1651 | 1021/1558 | 1021/1264 vs 1021/1264 | 93 | 11 / 7/7 vs 7/7 |
| M5_full | 5 | 1/2 | 1/2 vs 1/2 | 3 | 0 / 0/0 vs 0/0 |
| M15_first | 529 | 318/520 | 318/404 vs 317/404 | 9 | 0 / 0/0 vs 0/0 |
| M15_full | 5 | 2/4 | 2/4 vs 2/4 | 1 | 0 / 0/0 vs 0/0 |

Decision: none of six scope candidates met research gates. M5 first-touch known predictions 1021/1558=65.5%, conditional paired 1021/1264 equals nearest baseline; previous full-width proxy 1066/1617=65.9%, so strip did not establish improvement. M15 full-order 2/4 known, no independent BiQuote issued; M5 1/2 known with 3 ambiguous; M3 no issued full path. Narrow entry strip increases order uncertainty and reduces known outcomes compared with broad zones. Do not promote this alternative or adjust production width/invalidations from unqualified research. Retain existing live tick verification and future prospective evidence. 

Reproduce using PathBoundaryStripReplay.java compiled against executable 4e97f712 pure production classes, same local inputs as docs/market-audit/path-history/prepare.py. Run main with no args for 8 fixtures, with EV.tsv EV-BID M3/M5/M15 or actual native BQ context to write WIDE_EV_*/WIDE_BQ_* CSVs (names retained for strip_model.py compatibility only). Run strip_model.py. Use private files only.

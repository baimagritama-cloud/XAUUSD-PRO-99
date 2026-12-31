# Historical two-way path diagnosis (2026-12-31 UTC)
Research only. Uses the existing production chart-only SupplyDemandEngine geometry and Wilder ATR calculations (executable commit 4e97f712), with independent M3, M5, M15 hypotheses, chronological replay, and strict separation of first-zone identification and complete ordered visits. No production path or tick guard changed. No model promoted.

## Actual-source input and conservative label
* Authorized private EVTrade/Dukascopy BID M1 2026 archive: 325,659 valid distinct closed rows, original private ZIP digest decfa55320a6afed2397abe2c4bc3ab3f7a6316d10a7376397720c8de733f1a9. Separate native BiQuote MID capture from 00:38 UTC: 300 closed M1 rows. No price series merged, no raw data/weights published.
* Exact UTC-aligned complete M1 aggregation for EV and native M3. BiQuote M5/M15 use native closed context earlier than target origin; verified OHLC matches M1 aggregation at every overlapping complete M5 (58/58) and M15 (18/18) origin. Each origin uses only prior closed timeframe bars (50 minimum, up to 300) and 12 prior complete M1 bars; hypothetical issue anchor is target interval's first archived M1 opening print, not later OHLC. Actual issue/receipt cannot be reconstructed. Snapshots explicitly STALE chart-only; constructed close times are NOT real receipt evidence.
* First-order: a known OHLC point must actually lie in its zone. A range crossing with no printed OHLC point there, gap across still-relevant zone, or both rival zones possible in the same 1-minute candle is ambiguous, never success. Full A→B: second provable in later minute; simultaneous invalidation and relevant touch ambiguous; observed prior invalidation fails. No-touch/first-only not full successes. Conservative BAR evidence, not strict LIVE ordered-tick mechanism: cannot prove absence of hidden intra-minute gaps/conflicting ticks or reproduce 30s lock and early-tick pressure.
* Six synthetic conservative fixtures PASS (correct order across minutes, same-minute ambiguity, skip gap, range-only unprinted zone, no touch, opposite first). Exact eligible outcome bars nonoverlapping. No fabricated market input or tick interpolation.

## Strict existing geometry census, every eligible historical origin
Original nearest valid above/below zone distance 0.05 ATR (min 0.02) to 1 ATR; width <=0.5 ATR; 1.35 ATR complete travel budget at exact open (generous proxy compared with true remaining time after lock). No retuning.

| TF | EV eligible origins | Both zones within distance, ignoring width | Both pass width | Any side passes full budget | Known first down / up / none / unknown among strict width | Provable full down / up |
|---|---:|---:|---:|---:|---:|---:|
| M3 | 107,529 | 30,052 | 61 | 24 | 19 / 15 / 22 / 5 | 2 / 3 |
| M5 | 64,354 | 17,950 | 49 | 18 | 12 / 16 / 18 / 3 | 1 / 0 |
| M15 | 21,405 | 5,538 | 1 | 0 | 0 / 0 / 1 / 0 | 0 / 0 |

Strict budget eligibility coverage remains 24/107529=0.0223%, 18/64354=0.0280%, and 0%. This is a geometric bottleneck despite hundreds of thousands of candle records; precedes direction model and LIVE tick-lock restriction. BiQuote fresh capture: M3/M5/M15 45/53/16 eligible origins, 15/17/2 width-independent pairs, zero strict narrow pairs each. Not source retrieval failure nor production defect by itself; current guard deliberately demands unusually narrow nearby zones.

Other TF are NOT currently supported by production path engine. Historical no-activation census only using exactly aligned complete M1 sub-bars:

| TF | EV eligible origins | Both any width | Both original width | Full budget any side |
|---|---:|---:|---:|---:|
| M2 | 161,323 | 46,514 | 71 | 32 |
| M30 | 10,551 | 2,752 | 6 | 2 |
| H1 | 5,125 | 1,217 | 1 | 0 |
| H4 | 898 | 276 | 2 | 2 |
| H8 | 212 | 73 | 0 | 0 |
| H12 | 0 | 0 | 0 | 0 |

H12 237 complete aligned aggregate bars but no target with contiguous predecessor and required prior/future fine windows. M1 has no finer within-bar order evidence; D1/W1 actual session calendars not established. No path model qualified.

## WIDER-WIDTH exploration (NOT production guard proposal)
Only remove original width bound in research cohort; all other geometry, exact open distance and budget checked. All active zones/prices originally produced by unchanged causal engine. More pairs, but **different eligibility cohort**, NOT calibrated production paths.

Fit distinct models per timeframe/event: regularized ridge and histogram boosting on normalized gap, width, zone age/test count, prior candle shape/momentum, M1 preceding efficiency/time. Conditional first-touch discrimination trained only known UP/DOWN labels; no-touch included as failure in all-known-issued rate. Full-order separate binary event models; unknown and budget-invalid excluded from training, reported, never correct. Choose candidate/threshold only on first 70% chronological fit + next 15% validation with >=35% issuance and paired minimum, purge outcome windows before boundary; final 15% archive holdout, then independent BiQuote. Paired comparator is nearest boundary on exact same cases, NOT incumbent LIVE tick-pressure selector. Research qualification: paired n>=30 each held-out source, >=60% correct, higher than baseline, Wilson lower >0.5 and coverage >=35%; none met it.

| TF | Broad EV pairs | Verified first down/up | Neither | Ambiguous | Budget applicable | Full down/up verified | Full per-direction ambiguous down/up |
|---|---:|---:|---:|---:|---:|---:|---:|
| M3 | 30,052 | 10,810 / 10,272 | 7,732 | 1,238 | 16,476 | 1,009 / 1,045 | 1,078 / 1,044 |
| M5 | 17,950 | 6,658 / 6,283 | 4,528 | 481 | 10,079 | 707 / 710 | 406 / 410 |
| M15 | 5,538 | 2,057 / 1,912 | 1,506 | 63 | 3,032 | 252 / 244 | 57 / 62 |

### First-touch holdout (distinct from complete path)
| TF | EV test rows / issued | Conditional paired correct challenger vs nearest | Known all issued correct (no-touch miss) | Ambiguous issued | BiQuote challenger vs nearest |
|---|---:|---:|---:|---:|---:|---:|
| M3 | 4,508 / 2,806 | 1,589/2,065 (77.0%) vs 1,589/2,065 | 1,589/2,708 (58.7%) | 98 | 2/3 vs 2/3 |
| M5 | 2,693 / 1,658 | 1,066/1,322 (80.6%) vs 1,066/1,322 | 1,066/1,617 (65.9%) | 41 | 7/7 vs 7/7 |
| M15 | 831 / 533 | 314/398 (78.9%) vs 314/398 | 314/529 (59.4%) | 4 | no issued case |

Strong direction percentages conditional on verified first touch are not two-way forecast improvement: nearest geometry predicts same hit count on held-out paired cases. Full-order models independently fitted/scored: M3 2,472 EV test rows, zero issues; M5 1,512 test rows, 4 issues (2 ambiguous, 1 ordered success, 1 fail; baseline likewise 1/2 verified paired); M15 455 test rows, zero issues. Prospective LIVE tick evidence not available here. No ≥60% stable improvement.

## Recommendation
Separate first touch and full A→B objectives. Historical width sensitivity diagnoses rare strict plans, but broadening width alone did not demonstrate better prediction. An actionable research-only hypothesis is testing a narrow entry strip at an ACTUAL nearest confirmed zone boundary (upper demand edge/lower supply edge), with separately audited original outer-boundary invalidation. No invented price level, no change to existing production guards; only shadow until the boundary semantics, actual live tick order, coverage and out-of-sample improvement are independently proved. Keep M3 direction intact, BUY/SELL risk gate, independent voice and source restrictions. Do not lower gap/order/confirmation rules.

## Reproduction
prepare.py reads authorized private ZIP and captured native M1 JSON (optionally sibling 5m.json, 15m.json for context), writes transient TSVs. Compile PathHistoryReplay.java in com.xauusdpro99.data.candle against compiled pure production classes for 4e97f712 (JDK17+; ECJ where javac unavailable). Run with no args for conservative fixture tests. Replay command: java -cp <research-classes>:<production-classes> com.xauusdpro99.data.candle.PathHistoryReplay EV.tsv EV-BID M3 (repeat M5/M15); native context optional fourth arg, e.g. BQ.tsv BIOQUOTE-MID M5 BQ_5m.tsv. Use PATH_RESEARCH_WIDE=1 only for nonproduction full-width cohort. Run model.py after local generated EV_M3.csv, BQ_M3.csv etc. and WIDE_* files. It emits aggregate results. Never commit TSV/CSV/weights/private data.

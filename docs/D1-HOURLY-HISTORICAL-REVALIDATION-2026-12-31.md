# D1 hourly direction: source-separated, causal blocked walk-forward research

2026-12-31 00:53 UTC. Research only; no changes to production engine, source rules, notifications, BUY/SELL, or real-market accuracy claim.

## Data and exact measured event

- EVTrade private H1 actual BID archive: 5,431 unique valid closed H1 candles (2026-01-01 23:00 UTC–2026-12-01 23:00 UTC). Archive SHA256 decfa55320a6afed2397abe2c4bc3ab3f7a6316d10a7376397720c8de733f1a9.
- Actual native BiQuote MID H1 captured 2026-12-31 00:38 UTC: 168 unique closed H1 candles (one open H1 excluded), SHA256 32f643187e8540e4db4aab750679f3283851a958abde5c32694c07dc814677f7. Price series remain separate; no cross-source price merge or transform of historical discrepancies. Relative features normalized by original source ATR.
- Origin is the close of an observed valid H1 bar. Lead h means target opens at origin + h hours and closes at origin + (h+1) hours. Thus lead 1 is the first future slot that can be offered after origin under the current D1 hourly UI; lead 0 is already in progress. Outcome = actual target H1 candle body, BULLISH when close-open > 0.15 origin ATR, BEARISH when < -0.15 ATR, otherwise SIDEWAYS. Same label definition as D1HourlyForecastEngine. This is **not** total D1 direction, not target-touch accuracy, and not two-way intrabar touch order.
- Features are closed historical H1 candles at/before origin only, including relative body/wicks, momentum, compression/range, location, efficiency and pressure; UTC/civil time-zone features for origin and future target clock (London/New York DST accounted for). Clock features are **not evidence of actual provider market opening/closing**. Require 24 observed input bars with elapsed window <=36h and last four <=6h, then exact contiguous path to future target. Any missing hour/no available actual target yields no evaluation. Lead 22/23 have no qualifying uninterrupted path in these captures; this is not a failed prediction.

## Method and anti-leakage

- For each lead 1–23, separate multiclass ridge-logistic and regularized histogram gradient boosting candidate. Frozen grids and gates before scoring holdout; select model/threshold by Aug–Sep chronological validation issued accuracy, with >=30 issued and >=35% coverage. Threshold grid .40/.45/.50/.55/.60/.65/.70; preserve uncovered cases. No mixed/sideways conversion into directional hit.
- Fit through 2026-08-01 UTC (only target closes before/equal cutoff); select on Aug–Sep. Refit the selected model through 2026-10-01 UTC (again labels settled by cutoff), freeze, then score Oct–Dec1 EV and later BiQuote with no BiQuote fitting. Expanding train boundary and purged labels; this is retrospective blocked walk-forward, not logged prospective real-market audit. EV source archive and BiQuote snapshot shared with previous experiments, so neither is a new untouched final test.
- Paired comparison: on exactly candidate-issued rows, count baseline last closed H1 body direction at origin and baseline historical majority class by target UTC hour, estimated from training only. Score all three classes and separately bullish/bearish. Baselines do not imply exact installed APK outputs; real installed engine additionally requires live context/news, observed provider session and validation gate.
- Strict predeclared research gate: each of validation, EV holdout and BiQuote holdout must have >=30 issued, >=35% coverage, >=60% hit rate, Wilson descriptive lower bound >50%, better than both paired simple baselines, >=30 directional forecasts and >=60% directional accuracy. Correlated hourly outcomes mean Wilson lower bound is a conservative screen only, not a statistical guarantee. Price/target errors and breakout/touch order not qualified by direction research.

## Results

Counts correct/issued; parentheses give exactly paired baseline last-body / clock-majority hits, followed by candidate accuracy. `--` means no observed fit, not zero success.

| Lead | EV holdout candidate | EV eligible | BiQuote candidate | BiQuote eligible | Screen |
|---:|---|---:|---|---:|---|
| 1h | 143/392 (160 / 160) = 36.5% | 726 | 25/49 (19 / 26) = 51.0% | 102 | FAIL |
| 2h | 108/291 (108 / 128) = 37.1% | 691 | 12/25 (16 / 11) = 48.0% | 97 | FAIL |
| 3h | 130/339 (126 / 143) = 38.3% | 656 | 24/45 (18 / 21) = 53.3% | 92 | FAIL |
| 4h | 110/253 (89 / 106) = 43.5% | 621 | 12/36 (10 / 17) = 33.3% | 87 | FAIL |
| 5h | 167/469 (164 / 189) = 35.6% | 586 | 25/67 (31 / 28) = 37.3% | 82 | FAIL |
| 6h | 90/239 (95 / 100) = 37.7% | 551 | 10/25 (8 / 11) = 40.0% | 77 | FAIL |
| 7h | 122/289 (96 / 116) = 42.2% | 516 | 18/40 (13 / 19) = 45.0% | 72 | FAIL |
| 8h | 91/237 (92 / 103) = 38.4% | 481 | 13/29 (13 / 11) = 44.8% | 67 | FAIL |
| 9h | 136/378 (146 / 145) = 36.0% | 446 | 15/43 (15 / 20) = 34.9% | 62 | FAIL |
| 10h | 144/349 (120 / 142) = 41.3% | 411 | 18/45 (17 / 20) = 40.0% | 57 | FAIL |
| 11h | 67/136 (61 / 58) = 49.3% | 376 | 7/16 (7 / 5) = 43.8% | 52 | FAIL |
| 12h | 78/191 (69 / 76) = 40.8% | 341 | 4/8 (2 / 4) = 50.0% | 47 | FAIL |
| 13h | 67/159 (57 / 60) = 42.1% | 306 | 7/14 (7 / 5) = 50.0% | 42 | FAIL |
| 14h | 85/189 (63 / 75) = 45.0% | 271 | 9/22 (8 / 9) = 40.9% | 37 | FAIL |
| 15h | 61/149 (56 / 60) = 40.9% | 236 | 7/9 (2 / 3) = 77.8% | 32 | FAIL |
| 16h | 41/105 (40 / 41) = 39.0% | 201 | 6/17 (6 / 8) = 35.3% | 27 | FAIL |
| 17h | 41/143 (46 / 52) = 28.7% | 166 | 11/18 (4 / 9) = 61.1% | 22 | FAIL |
| 18h | 25/86 (28 / 32) = 29.1% | 132 | 0/7 (0 / 2) = 0.0% | 17 | FAIL |
| 19h | 19/53 (11 / 18) = 35.8% | 98 | 4/7 (2 / 1) = 57.1% | 12 | FAIL |
| 20h | 14/37 (12 / 14) = 37.8% | 64 | 0/1 (0 / 0) = 0.0% | 8 | FAIL |
| 21h | 11/28 (5 / 15) = 39.3% | 31 | 2/3 (0 / 2) = 66.7% | 4 | FAIL |
| 22h | -- | 0 | -- | 0 | NO FIT |
| 23h | -- | 0 | -- | 0 | NO FIT |

## Decision

21/23 lead-specific models were fitted; 0/21 qualified. No model is promoted. 22h and 23h have no complete observed target paths (cannot interpolate over the break). For the nearest actionable lead 1h, candidate hits only 25/49 (51.0%) actual BiQuote; paired last-body 19/49 and historical clock baseline 26/49, with worse EV archive result 143/392 (36.5%) than both 160/392. Lead 15h seemingly hits 7/9 BiQuote but EV 61/149 (40.9%); lead 17h hits 11/18 BiQuote but EV 41/143 (28.7%). This is unstable accuracy, not proof of improvement. Do not infer 60% from the tiny favorable patches.

Future research can use this diagnostic to prioritize source/session-specific regime features, but any further testing on these same snapshots is exploratory. To qualify for production require genuinely subsequent locked forecasts, measured hourly open/close direction and target error separately, same-horizon comparisons, and native live gates. Existing D1 full session, D1 per-hour output, and two-direction paths remain separate.

Reproduce (private files required, no raw/weights committed): `python hourly_walk_forward.py /path/EVTRADE.zip /path/biquote-H1.json hourly_results.json`. Machine-readable result output includes exact directional and forced-coverage metrics. Python scikit-learn 1.8.0.

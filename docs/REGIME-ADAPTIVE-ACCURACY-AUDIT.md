# Regime-adaptive directional research, 26 December 2026 WIB

Access: **Notifications > AUDIT AKURASI ADAPTIF**. Runs only on the existing background audit worker. This is not a LIVE or BUY/SELL model replacement, not a signal, and not proof of a 60% probability. No raw EVTradeLabs archive is in source control or CI. Existing EV/BiQuote transfer research remains separate; native observations are not mixed with candidate BID.

## Three independently testable parts

* Direction challenger: trend continuation, mean reversion, transition/reversal, and extreme-volatility breakout/exhaustion use predeclared feature rules. Select from earlier settled, same-regime paired outcomes, and compare on identical targets versus candle persistence. No model is promoted. Feature window fixed by timeframe: 36 except H1/H4 (18), H8 (12), H12 (8); the short hypotheses are separately scoped. Missing bars are not filled; W1 is withheld without verified provider-session calendar. D1 only uses the documented archived UTC Friday-to-Sunday observed pair convention, not an official market calendar.
* Error evidence: prior frozen range boundaries, failed close breakouts, rejection and higher-TF conflict can overlap; unknown and abstentions have separate denominators. Window 14 prior bars except H8 (11) and H12 (7). OHLC alone cannot show intrabar order or establish the cause of a miss. Retrospective receipts are explicitly marked late, and never treated as recorded LIVE evidence.
* Probability calibration: frozen class-correctness score, separate model/timeframe/source/regime/lead scope; chronological 60% train/40% holdout, one candle gap and purged unavailable outcomes. Sparse regime rates shrink/fallback only within same scope/predicted class. Accuracy, coverage, sample counts, paired reliability/Brier/ECE; insufficient probability displayed as unavailable. No forced 60%.

D1 hourly: independent rolling H1 horizons 0–23 are only archive research, using strictly contiguous H1 path and origin-frozen ATR14 threshold. Real provider-session D1 forecasts are read separately from existing SQLite first-issuance ledger, no migration or write. Historical validation hit at issuance is explicitly treated as a score/reliability proxy, not an individual probability. The true stored ATR, receipt times and exact observed open/close are required for error context; missing context is unknown. Bounded receipt-locked candidate reconstruction (at most 256 valid settled slots) compares to the saved original direction only when origin ATR agrees and original issue cutoff is respected; not a claim the challenger was actually published then. Actual LIVE proof requires prospective observations, not closed-history replay.

## Local results on actual captured BiQuote OHLC

Used the native archive fetched 26 Dec at 19:29 WIB (same snapshot used by EV transfer audit); no live ticks available. Maximum 180 eligible origins per timeframe, complete native aggregation where applicable; all used origins are retrospective with late receipts. Paired same-target comparisons:

| TF | Adaptive correct / paired | Candle-last correct / paired |
|---|---:|---:|
| M1 | 37/85 | 33/85 |
| M2 | 28/55 | 24/55 |
| M3 | 11/29 | 14/29 |
| M5 | 37/82 | 43/82 |
| M15 | 15/41 | 12/41 |
| M30 | 11/17 | 9/17 |
| H1 | 9/14 | 8/14 |
| H4 | 18/39 | 19/39 |
| H8 | 5/8 | 3/8 |
| H12 | 3/5 | 3/5 |
| D1 | 22/59 | 29/59 |
| W1 | unavailable | unavailable |

No timeframe passed the predefined research gate. M30/H1/H8/H12 rates can be 60% or above on small matched samples; this is not robust proof. Rolling hourly lead +0 6/13 vs 6/13; +1 3/9 vs 3/9; +2 1/7 vs 1/7; +3 0/4 vs 1/4; +4 1/1 vs 1/1; +5–23 no contiguous eligible samples. All paired calibration fit/holdout probabilities were insufficient; no estimated calibration gain. Error evidence examples (not causal explanations): M15 29 directional misses, conflict with higher TF in 12, prior-range rejection in 3; M5 47 misses, conflict in 25. The comparison is against persistence only, not the existing live model. Future real market sample collection is necessary before any production change.

Local exact source compilation Java 17/ECJ, Android API symbol stub compilation for report adapter, 40 unit tests passed across the three new modules plus integrated report and existing calibration/regime/transfer tests. Real actual native archive replay executed end-to-end. New Android instrumentation fixture verifies real SQLite read-only first D1 issuance and actual settlement, and guards no DB creation when absent. Android Build and Emulator CI remain separate verification. No actual personal phone test or live accuracy claim.

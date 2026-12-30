# M5 directional error audit — 30 Dec 2026, 21:36 WIB

User reported an M5 bullish forecast followed by bearish movement. Build #1116 / Emulator #1047 passed software acceptance, not market accuracy. Executable fd8288acf72e3cbd80826006935cd38c9a361686; source snapshot 2b0d7b6572704a0d6444181acef0e2a396abfc7f.

## Reproduction
BiQuote native closed REST M5, H1, H4 captured at approximately 14:33–14:34 UTC. Source history is retrospective, not original device receipts. Each replay origin uses only closes through that origin; chronological prefix receipt times are simulated for evaluation, never stored as LIVE evidence. Executed source CandleEngine, IndicatorEngine, MarketStructureEngine, SupplyDemandEngine, CandlePatternEngine, MonitoringTrendContext, CandleForecastEngine and CausalForecastCalibration on JVM; Input and shadow-call adapter extracted from production, no Android UI or tick-level reproduction. No D1 snapshot, no claim that device displayed the identical reading. Doji per production body <=10% of range, counted as miss for directional forecast; abstentions separate.

- 21:15–21:20 WIB: high 3551.210, close 3547.405; upper wick 3.805.
- 21:20–21:25 WIB: prior closed bars yielded BULLISH (3 bullish / 0 bearish: OHLC 3 bars, RSI/momentum, structure), fallback RULE_V2_HORIZON; H1 unconfirmed, H4 bearish; no calibrated model passed 60% gate. Analog frequency 63% (n=30) on most recent capture; this is not a guarantee.
- Actual 21:20–21:25 open 3547.078 close 3546.106 BEARISH. Actual 21:25–21:30 open 3546.248 close 3543.970 BEARISH. At second origin replay returned MIXED, not a forced reversal.
- Recent capture 235 evaluable origins; 141 directional, 65 correct (46.1%); bullish 19/39, bearish 46/102. Remaining 94 abstentions/non-directional. This is next-candle close/body accuracy, not rolling quote horizon, target touch, order, or trading profit.

## Candidate research, not a production promotion
Combine the previous captured M5 native REST (06:45 UTC) with newest capture, dedup open time, exclude open bars; 381 closed source bars. Two chronological slices, split at 06:45 UTC on 30 Dec. Exact incumbent evaluated at 328 eligible origins, 221 directional, 99 correct (44.8%), bullish 19/40, bearish 80/181. Latest history union changes early prefix lengths; do not pool with the previous run.

Tested symmetric rejection abstention (opposing wick >= half range, close in opposite half, range >= .75 ATR14, new extreme beyond prior three bars). It catches the reported 21:20 error but does not generalize: first slice incumbent 66/156, gated 64/148; 8 withheld including 2 correct. Second slice incumbent 33/65, gated 27/57; 8 withheld including 6 correct. Therefore do not promote this guard.

Existing fixed adaptive candidates on pairs:
| Model | Earlier incumbent → candidate | Later incumbent → candidate |
|---|---|---|
| MAJORITY3 | 23/50 → 23/50 | 13/23 → 13/23 |
| REVERSAL3 | 23/50 → 22/50 | 13/23 → 8/23 |
| MOMENTUM8 | 49/119 → 47/119 | 27/51 → 28/51 |
| MEAN_REVERSION8 | 38/92 → 47/92 | 24/49 → 20/49 |

None qualify under current minimum 60% paired evidence and Wilson gate. Do not simply invert forecasts, suppress all misses in hindsight, fake probability, or weaken BUY/SELL gates. Request original device screenshot/forecast history with issuance time, target and model; distinguish the chart rolling horizon from next-close forecast. Improve only with independent future matched outcome evidence. No production code modified by this audit.

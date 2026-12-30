# All-timeframe forecast relevance audit — 30 Dec 2026, 21:59 WIB

User asked to compare every timeframe to real market and correct relevance; stated M3 is already correct on the physical device. Preserve M3 production behavior. Executable #1117 is under CI; no new production change in this document.

Capture BiQuote native REST OHLC at 14:55 UTC (HTTP 200 for all seven intervals); exclude open bars and verify source/chronology. M5 includes prior same-provider captures, deduplicated by open; M2/M3 derived using exact MultiTimeframeEngine M1 aggregation; H8/H12 derive complete H4 buckets using exact rules. W1 has 78 historical aggregate candles but LIVE calendar unvalidated, so do not issue or score W1. Prefix-only replay on JVM: genuine production direction core, Indicators, Structure, SupplyDemand, Pattern, higher context. The original phone's actual issuance and receipt records are unavailable; historical prefix times are simulated only for replay. M1 actual candle open used as a proxy for opening live quote (not proof of tick/receipt). D1 running bucket anchor reconstructed from actual historical open only in the direction replay; no future OHLC used as feature. M2/M30/H8/H12 use existing audit-only next-close extension; they are not claims of current published forecasts. H1/H4/D1 chart direction sampled at origin, not actual recorded rolling tick horizon. No target-touch or profit guarantees.

For endpoint comparisons anchor previous closed price; M1 uses actual target open proxy. Direction hit sign of endpoint movement with 0.02 neutral band. For next-candle-body, actual uses own open/close with doji threshold (different outcome definition). Endpoints are contiguous; each horizon sampled in nonoverlapping paths independently, with own denominators, not pooled.

| TF | Closed | All evaluated | Directional | Next candle body hit | 1 close | 2 closes | 3 closes | 6 closes |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| M1 | 300 | 292 | 125 | 45/125 | 55/125 | 27/61 | 16/40 | 8/21 |
| M2 | 149 | 99 | 65 | 28/65 | 32/65 | 18/31 | 14/24 | 7/11 |
| M3 | 99 | 49 | 41 | 20/41 | 23/41 | 14/20 | 8/14 | 5/7 |
| M5 | 386 | 333 | 223 | 101/223 | 117/223 | 63/109 | 41/76 | 24/36 |
| M15 | 192 | 139 | 73 | 34/73 | 35/73 | 22/38 | 14/25 | 7/13 |
| M30 | 192 | 133 | 82 | 36/82 | 39/82 | 20/39 | 14/26 | 6/12 |
| H1 | 168 | 103 | 51 | 23/51 | 24/51 | 10/25 | 6/16 | 3/7 |
| H4 | 180 | 117 | 38 | 15/38 | 16/38 | 4/17 | 3/13 | 1/3 |
| H8 | 85 | 26 | 10 | 3/10 | 3/10 | 3/5 | 1/2 | 2/2 |
| H12 | 56 | 3 | 1 | 1/1 | 1/1 | 0/0 | 0/0 | 0/0 |
| D1 | 499 | 373 | 198 | 98/198 | 109/198 | 45/79 | 23/35 | 0/0 |
| W1 | 78 | — | — | — | — | — | — | — |

Common origin comparison (all six adjacent closes present; same direction denominator across horizons) yields M1 6/21,8/21,7/21,8/21; M2 7/11,9/11,8/11,7/11; M3 5/7,7/7,5/7,5/7; M5 16/36,22/36,20/36,24/36; M15 6/13,8/13,7/13,7/13; M30 6/12,7/12,6/12,6/12; H1 1/7,2/7,2/7,3/7; H4 2/3,1/3,1/3,1/3; H8 1/2,1/2,1/2,2/2; H12 and D1 no complete six-contiguous outcomes in this matched scope. A market closure is not synthesized. D1 3-close result is 23/35 separate, not comparable to six-bar matched scope.

D1 hourly engine: 168 native H1 closed bars; exact model build on hypothetical analysis-slot origins only (not actual observed market-open), evaluating future contiguous slots +1..+23h. +1h 125 eligible, 0 valid; +2h 118, 0 valid; all remaining horizons 0 valid. +22/+23 none eligible. Correct to withhold hourly direction until model evidence is sufficient.

## Correction decision
- M3 keep its existing production implementation. Observed six-minute direction promising but n=20 and same-window n=7, no justification for changing from user's tested behavior.
- M5 explicit 10/15/30-minute horizons already in #1117, 30-min matched 24/36 and first-close adverse then eventual success on 11 of those cases; not a guaranteed rate.
- M2, M15, M30 and D1 longer horizons warrant independent calibration, but differences and sample sizes do not justify immediate changes; D1 3 contiguous closes show 23/35, not live evidence.
- M1, H1, H4 direction accuracy remains weak; extending time blindly did not resolve it. H8/H12 insufficient; W1 withheld.
- Tested ten existing fixed body/momentum/wick/deviation continuation/reversal candidate features at 1/2/3/6 horizons. Selection used earlier 65% origins; later 35% disjoint holdout. None passed minimum 30 paired examples, >=60%, Wilson lower >.5, incumbent outperformance and coverage in both chronological groups. Example M1 reverse-wick h1 earlier incumbent 20/43→24/43, later 6/18→10/18; H4 reverse-deviation h1 earlier 4/11→7/11, later 1/6→5/6; sample insufficient. M5 h1 reverse-deviation earlier 42/98→53/98, later 51/80→30/80: rejects promotion. D1 h3 body earlier 6/10→8/10, later 8/10→4/10: rejects promotion. No candidate production swap on this evidence.
- Retain software acceptance versus market accuracy distinction, exact predictive event and prospective audit per horizon; preserve BUY/SELL hard gates and existing voice.

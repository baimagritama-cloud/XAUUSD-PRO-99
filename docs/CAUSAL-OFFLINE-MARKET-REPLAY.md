# Automated offline historical replay audit

**Scope:** Next-close CAL_V1_WALK_FORWARD calibration component and historical swing-only horizon target geometry; not the full APK forecast, RULE_V2 fallback, late-M1, two-direction path, chart projection, or D1 hourly model.

- Notifications > AUDIT REPLAY HISTORIS OTOMATIS adds bounded read-only offline audit. Existing MARKET REPLAY remains the independent alert snapshot viewer.
- Separate native BiQuote SQLite MID and EVTradeLabs historical candidate BID cohorts. Candidate uses only the authorized device staging table, including any strictly staged derived rows. No labels, candles, or prices are persisted to new storage or production; no fabricated LIVE status. Weekly replay withheld because market-calendar validation is unresolved; unavailable native aggregated timeframes are reported rather than invented.
- Last 480 closed rows per series; evaluate last 180 origins, using up to last 300 closed bars per prefix. Skip nonadjacent target gaps rather than fabricate missing candles. Historical market-time availability is an explicit assumption (native rows may have later receipt timestamps, counted separately). This does not establish data actually received on time by the APK.
- Each issued direction is decided on a closed immutable prefix. Qualified CAL override and selected unqualified shadow are separate; no promotion or hard-gate relaxation. Compare with previous candle direction on the same issued cases, and on all eligible cases separately. Report direction accuracy and coverage, qualified and shadow; an empty denominator is undefined, never 0% accuracy. Report volatility bins and ADX<20 sideways based only on prefix. Report measured local elapsed p95/max, not quote-to-voice latency.
- Swing-only horizon target uses same extracted production target geometry, using closed historical swing levels only (not all production supply/demand targets). Score subsequent adjacent candle high/low touch separately from closing direction, no intrabar execution order, timing, fills or trade return claims.

## Validation (cloud JVM, not Android LIVE)

10/10 pure Java JUnit tests pass (synthetic fixtures distinctly labelled): bounds/gaps, source isolation, closed-time cutoff, unverified W1 refusal, immutable prefix, separate denominators, native receipt never promotes freshness, empty denominator, high/low touch independent of close direction, and 1,500 random exact comparisons of shared target geometry to the previous implementation.

Private user-authorized archived BID data was replayed locally, without publishing any raw rows or prices. Each cohort used 480 actual archived bars. Only aggregate figures below:

| Frame | Eligible | Qualified overrides | Shadow directional / hits | Paired prior direction hits (same shadow cases) | Shadow target touch |
|---|---:|---:|---:|---:|---:|
| M1 | 179 | 0 | 0 / 0 | — | — |
| M5 | 179 | 0 | 0 / 0 | — | — |
| M15 | 178 | 0 | 9 / 3 | 4 | 1/4 |
| H1 | 172 | 0 | 0 / 0 | — | — |
| H4 | 174 | 0 | 45 / 24 | 20 | 6/16 |
| D1 | 150 | 0 | 17 / 10 | 6 | 3/7 |

Qualified overrides showed **0% coverage on these six samples; accuracy undefined**. Neither candidate data nor shadow findings are production performance evidence. D1 shadow 10/17 is limited and below the 60% target; no promotion. Cloud JVM replay compute p95 approximately 0.36–2.43 ms per origin on this run; device LIVE and UI notification latency remain to be measured.

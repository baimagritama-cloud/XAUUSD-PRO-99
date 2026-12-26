# OHLC quality watchdog and timeframe alignment (targets 2 and 8)

Indicator Center appends two sections after the existing indicator rows. The report is
computed on each existing indicator snapshot/update, including service-snapshot and
cached-history rendering. All 12 timeframe rows appear even without data. The report
has its own evaluation timestamp; it describes this cohort, not a continuous fresh
price feed. No network/SQLite work or recalculation of indicators is introduced.

## Data quality

* Validate the closed-bar geometry, symbol, timeframe, UTC alignment, chronology,
  matching native/derived kind, causal receipt timestamp and provenance labels again
  before they enter the diagnostic. Count valid bars against the 300-bar retention
  target; 300 is depth, not proof of full coverage. Show invalid and last-response
  rejected counts separately.
* Native REST/SQLite and existing BiQuote aggregate provenance only. W1 remains
  historical; imported candidate history is never consulted. Derived provenance is
  supplied by the existing native-only aggregation pipeline, not independently
  re-certified by this screen.
* Distinguish unavailable, invalid, stale, recent response with old close, and a
  current closed bucket. Check response age independently even if a frozen snapshot
  previously said LIVE. A recent OHLC close is NOT evidence that the live price
  stream is currently healthy.
* Count gaps between observed buckets and number of unobserved slots. Weekend,
  holiday, or session pauses can legitimately create them; no unverified exchange
  calendar is assumed and no candle is synthesized. Gaps are not a definitive missing
  traded-candle count.

## Matrix

This is an indicator-context consistency view, not a newly validated prediction
model, market-direction guarantee, probability or BUY/SELL signal. It only compares
strict indicator results already calculated for the same cohort at the same time.
At least 50 valid closed bars, current close and response, and finite ADX14, +DI/-DI,
EMA20/EMA50 are required. ADX below 20 means SIDEWAYS. Otherwise directional labels
require agreement among existing indicator bias, DI dominance, EMA20 vs EMA50 and
latest close vs EMA20; disagreements are MIXED. Stale, invalid and sparse rows are
UNAVAILABLE. H1/H4 reference comparisons are separate for every row: agreement,
conflict, neutral, mixed, waiting or self-reference. Thus M3/M5/M15 conflict with the
higher context is visible without turning one TF into a trade directive.

The report neither replaces existing market structure/forecast analysis nor changes
any trade, alert, freshness, history import, correction or publication gate.

## Local verification

10 JUnit cases exercised the actual report entry point and native/aggregate fixture
engines on Java 17 against the current production source classes; no network/Android
runtime needed. Tests cover all 12 rows, opposing reference directions, sideways,
W1 historical, gap slots, response/close aging, sparse, cached, invalid/candidate,
future receipts, duplicate/wrong TF, cohort timestamp and rejection evidence.
Physical UI and actual provider freshness still require GitHub Android/device audit.

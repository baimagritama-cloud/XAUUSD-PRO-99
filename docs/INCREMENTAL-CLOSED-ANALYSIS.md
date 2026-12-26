# Incremental closed-candle analysis — 26 December 2026

## Scope and invariants

Indicator, structure, supply/demand geometry and candle-pattern engines reuse unchanged, validated closed-candle calculations in a bounded per-engine, per-timeframe cache (maximum twelve entries per engine). All original formulas, pattern status and price-action rules remain unchanged. No synthetic pricing is introduced. The normal closed-candle validity and LIVE-only gates still execute and the historical chart-only path retains its STALE label. Running candle/receipt-time changes alone are not inputs to these calculations.

Cache matching uses exact (not hash-only) ordered candle values, symbol, timeframe, open time, closed status, per-row source, snapshot source/kind/status and valid closed-candle filtering at capture. A wall-clock rollback defeats reuse; corrected candles, changed provenance and invalid data defeat reuse. Receipt timestamps are not calculation inputs and are therefore not used as numeric cache keys; current snapshot status, current quote, and downstream time/market-epoch gates continue to be evaluated separately. Cached contents are immutable, locked per instance, and do not advance network freshness. Structure and indicator result timestamps are refreshed to the current analysis time, not earlier than the original behavior.

Dependencies:
- Indicator cache also matches the actual final D1 pivot reference candle and its provenance/status.
- Pattern cache additionally matches same-timeframe swing levels, higher-timeframe bias/validity and ordered active-zone labels and bounds.
- Supply/demand geometry cache compares the exact price-dependent duplicate tolerance, and computes each zone's current distance/time from the requested price on every hit. Breakout/retest evidence remains tied to closed candle evidence.

The service and activity retain engine instances across refreshes; no BUY/SELL hard gate or scoring threshold is changed. No cache is persisted on disk or shared between service and activity. This is analysis reuse, not a change in predictive algorithms or an accuracy claim.

## Verification

Local ECJ Java 17 compile + JUnit 4.13.2: 34/34 tests passed (3 new incremental tests plus 31 existing indicator, pattern, structure and supply/demand tests, including live-zone visit validation). Deterministic fixture verified all twelve timeframes field-by-field against fresh calculations and 45 cache hits on the unchanged cycle (12 indicator, 12 structure, 12 geometry, 9 pattern-supporting TF). Tests additionally check corrected rows, provenance changes, stale and historical paths, D1 pivot dependency, large price-dependent tolerance change, pattern context and clock rollback.

A timing probe in the unit fixture printed fresh 124.2 ms versus cached 15.9 ms on one run; another run printed 69.5 ms versus 48.8 ms. A third run printed 57.9 ms versus 10.3 ms. These are diagnostic JVM fixture measurements, not Android/physical-phone or LIVE tick-to-notification benchmarks. Confirm actual on-device latency, battery and thermal behavior on active market data without weakening the LIVE baseline.

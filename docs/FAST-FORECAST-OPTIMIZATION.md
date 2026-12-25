# D1 zone optimization and M1–M15 fast forecast lane

## Scope (25 December 2026)
User approved two improvements after UI #998 measured a D1 supply/demand span of 608.282 ms in a 719.037 ms service pipeline. The source returned no live XAUUSD tick, so the timing is not a complete live-market acceptance benchmark.

- The zone engine calculates the identical 14-term ATR and per-candle tolerance once per validated bar. Arithmetic order is preserved; no thresholds or zones are changed. Its bounded instance-local LIVE D1 cache is keyed by the validated ordered closed OHLC/time geometry and exact duplicate tolerance. Distance to current reference and result/zone timestamps are regenerated every call. Stale/invalid/chart-only inputs continue through the existing validity checks; changed candle or tolerance forces recomputation.
- Service owns its zone engine. M1–M15 technical work is processed before large-frame zones; H1/H4 structures and all indicators use the same snapshot and analysis time. The M1 voice receives matching fast-lane zone context if available; existing independent M1 feed and preview behavior remain. M3/M5/M15 forecasts are submitted once after M15, before M30/H1/H4/H8/H12/D1/W1 technical zone scans. Frozen forecast-only maps cannot be published as trade signals. Full 12-timeframe scoring, market alerts, BUY/SELL gates, ledger and replay processing remain required and unchanged.
- Guard owner/market epoch before asynchronous forecast insertion, before transaction completion and when offering path/voice; keep one locked forecast per timeframe and target. No historical backdating, synthetic live prices, or weakened freshness/coverage.
- The all-timeframe OHLC fetch barrier is separate and unchanged; this is an analysis/publication scheduling optimization, not a claim of faster network acquisition.

## Local validation
- Actual Java legacy-vs-new zone replay on synthetic deterministic OHLC: 600 exact output comparisons (M1 and D1; cold, cached/repriced, corrected, changed tolerance, stale and chart-only).
- Actual JUnit 4.13.2 local compilation and execution of the pure production dependency set for SupplyDemandOptimizationTest and CandleForecastEngineTest: 13 tests PASS. The freeze test compares full versus forecast-only outputs for bullish/bearish and missing higher context, including target, evidence, model, probability and immutability.
- Nine changed Java files passed JavacTask syntax parsing. Android instrumentation guarded transaction rollback and duplicate insertion are in CandleForecastStoreTest; Android compile/runtime and physical handset validation remain pending.
- Benchmark with valid live input, including close-to-insert/voice latency and full analysis p95, max, count >500 ms, before/after cold and warm, is required. Retain existing probability evidence and hard gates; do not interpret emulator success as real-market prediction accuracy.

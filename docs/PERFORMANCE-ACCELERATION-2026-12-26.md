# Six parallel performance improvements — 26 December 2026

Base: 5d2447c0d35301ed208c51405bd4f0a9054a90ac. Existing LIVE/STALE, 12 timeframe,
indicator, SQL provenance, BUY/SELL and independent notification gates remain.
No new provider, fee, fabricated market data or candidate-to-production promotion.

- Independent network fast lane: M1/M5/M15 native and M2/M3 derived while slow HTTP
  lane runs; full onUpdated still required for trade/monitoring. Higher-context freshness
  and boundary checks, immutable snapshots and existing forecast epoch/dedup remain.
- Incremental closed analysis: cached exact dependencies per timeframe with price/time
  and freshness revalidation. Local regression suite 34/34 (3 new +31 existing), 45
  verified hits across 12 TF, exact result equivalence.
- Offline causal market replay audit: separate native MID and candidate BID, no lookahead;
  qualified model only, plus unqualified shadow diagnostic. Private actual history audit
  found 1,032 eligible samples across six source series but no qualified directional
  override: coverage 0%, accuracy undefined, not overall production forecast accuracy.
- Smart notification queue: scalp forecast priority only among optional forecasts,
  compatible grouping, per-member validation at actual TTS start, no active sentence
  preemption. Queue unit tests and stubbed integration tests, not real audio proof.
- Render memoization: static chart calculations reused across live quote redraws; actual
  candle correction, resize, viewport, EMA changes invalidate. 3 JVM tests and Android
  fixture retain prior assertions.
- Native OHLC smart recovery: request 16 in steady-state, bounded wider recent windows
  for uncovered intervals and depth. Provider's real recent-limit REST behavior verified
  with historical 16 and 40 closed rows, not LIVE proof. No invented missing candles.

Integrated local pure JVM suite compiled with ECJ Java 17: 38/38 test methods PASS
(only Android/network/SQLite dependencies stubbed for the scheduling test; actual
algorithms). Android Build/Emulator and actual physical device timing remain required.
BiQuote quote endpoint still returned HTTP404 during this holiday/weekend; do not
rerun a LIVE-only failure until real fresh data is available.

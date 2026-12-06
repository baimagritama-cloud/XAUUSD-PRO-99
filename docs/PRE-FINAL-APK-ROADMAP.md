# XAUUSD PRO 99 — Pre-final APK roadmap
Approved by user 2026-12-06. Planning only; do not start implementation until all 12 Stage 14C gates are verified. Do not build final APK until these additional targets are accepted.

1. Data reliability: legal free independent backup, anomaly detection, OHLC comparison, reconnect and gap recovery.
2. Backtest and forward validation: win rate, profit factor, maximum drawdown, TP1–TP3, frequency and coverage; aim for 3–6 months across regimes, disclose insufficient evidence. Approximately 12 candidates/day is an evaluation target, not a quota. No profit guarantee.
3. Market Regime Engine and 12-timeframe trend engine: bullish/bearish, sideways, continuation, reversal, high/low volatility; Indonesian voice notifications driven by analysis events, not fixed time schedules; deduplication and cooldown. Validate before changing scoring.
4. Operational resilience: 24-hour monitoring, screen off, Doze, restart, network switching, reconnect, database growth.
5. Intermarket Correlation Engine: DXY, US10Y, real yields, XAGUSD, VIX, Fed rate expectations; dynamic correlation, source freshness and legal free availability; report unavailable inputs, never fabricate.
6. Performance: RAM, CPU, battery, SQLite, chart responsiveness, multi-timeframe analysis latency; benchmark on Android.

## Acceptance rules
Preserve SignalR, Background Monitoring, all indicators and 12 timeframes, score floor 57 and existing categories, alert features and risk controls. No VPS, subscriptions, Twelve Data or fabricated production data. Each target requires code audit, tests, evidence and documented acceptance. Subjective 94/100 estimate is not measured accuracy or a guarantee. Stage numbering for these additions is not yet assigned. No Stage 15/16 implementation authorized by this planning record alone.

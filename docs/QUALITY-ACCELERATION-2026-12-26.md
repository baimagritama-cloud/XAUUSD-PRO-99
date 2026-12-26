# 26 Dec 2026: second acceleration batch (10 targets)

This batch is additive to 9537f631 and does not change any BUY/SELL hard gate, remove indicators, change the 12 supported timeframes, weaken source validation, or present candidate history as LIVE. Market conditions, evidence and empirical evaluation are separate from entry confirmation. No sample or accuracy claim can be manufactured by the user interface or test harness.

Acceptance checklist:

1. Closed-candle regime classification; explicit unavailable/sideways/trend/extreme-volatility evidence.
2. Native closed-candle data-quality diagnostics for all 12 timeframes; provider gaps are not guessed market closures.
3. Real elapsed-time endurance audit, recording background monitoring and available device measurements; no 24-hour pass before 24 actual hours.
4. Causal outcome drift comparison, matched horizons/model/sources and explicit sample sizes.
5. Calendar news-window risk context; no unsupported confidence adjustment or causal claim.
6. Independent offline functional and actual LIVE acceptance jobs; unavailable provider cannot be a LIVE pass.
7. Explain observed evidence and empirical sample count; unknown evidence remains unknown.
8. 12-TF alignment, including M3/M5/M15 vs H1/H4, with missing or stale data explicit.
9. App-private integrity checks, verified backups and non-destructive consented recovery; never blindly replace an open DB.
10. Bounded local APK diagnostics: resource pressure, process interruption and actual slow analysis.

Real-market accuracy, battery and latency remain separate physical-device outcomes. Verify emulator jobs and download exact latest successful build; install over existing APK without uninstalling. BiQuote source must be truly fresh before LIVE tests can pass. Continue tracking unresolved actual LIVE gate when market data returns.

Local integrated verification: 37/37 new pure Java tests (9 market regime/news, 10 candle quality/alignment, 6 endurance, 8 drift/evidence, 4 backup codec) with exact merged sources; six Python CI-scope/provider diagnostic tests PASS. Java syntax parser accepted all 31 changed Java files; Bash syntax PASS. Android framework-specific behavior, compiled APK, actual SQLite instrumentation, and LIVE market gate require GitHub Actions. All 95 explicit existing named invocation lines retained, plus six new fixture invocations. Real 24h phone soak not yet measured. Prior #1003 grouped TTS fixture corrected independently; see UI-1003-FORECAST-VOICE-FIXTURE.md.

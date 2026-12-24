# Audit prediksi BiQuote dan kalibrasi kausal per timeframe
24 Dec 2026 — request: target accuracy 60%, actual available data determines reported percentage; do not suppress existing prediction or voice merely because history is incomplete.

Private audit fetched actual BiQuote XAUUSD native closed OHLC, validated positive price, timestamp alignment, uniqueness and OHLC bounds. No raw candles redistributed. Native available 300 M1, 288 M5, 192 M15, 168 H1, 180 H4, 499 D1; M3 derived only from 100 complete M1 triplets. A prior-range query returned just the existing oldest boundary, not extra history. Existing app retains 300 closed bars per chart.

Historical directional replay at exact next opening, chronological prefixes using actual production Java indicator/structure/zone/pattern/forecast methods (M1 reference was last closed price, not live tick). Actual close direction including DOJI as a miss, not trade profit:
|TF|Eligible|Directional|Hits|Accuracy|Same-case persistence hits|
|---|---:|---:|---:|---:|---:|
|M1|292|135|61|45.19%|60|
|M3|50|13|5|38.46%|3|
|M5|237|150|81|54.00%|68|
|M15|140|75|43|57.33%|33|
|H1|113|40|17|42.50%|15|
|H4|126|45|19|42.22%|19|
D1 overall exact chart replay unavailable: native contemporaneous running daily state not recorded; never reconstruct. D1 hourly historical closed H1 replay evaluated 1,193 available horizon-origin comparisons (not independent samples); current strict model produced 0 eligible valid outputs. Two-leg A/B order cannot be evaluated from OHLC: requires actual source tick sequence.

A nearest-analog direction-only candidate was examined and not promoted (most frames worse; small N). Fixed candidate pool (body, momentum, longer displacement, wick imbalance, mean deviation, each continuation/reversal); selection on prior outcomes, validation of selected policy on later origins, per TF and direction, minimum 30 evaluated directional cases, empirical >=60%, Wilson lower >50%, and better than persistence on same cases. Real-data replay of policy: 0 qualified predictions on all seven frames, so no claim that target 60% has been reached, and no unproven candidate replaces existing estimates. The calibrated method can become active only when rolling evidence supports it. Existing rule/voice remains available in limited data as requested; M1 confirmation and M3/M5/M15 voice use resulting direction/target; independent price and news voice & BUY/SELL hard gate unchanged. Preview remains a separate provisional method. D1 hourly retains its original stringent data guards.

Prob. is descriptive empirical frequency, not a guaranteed probability: prefer actual prospective outcomes, same model + direction + horizon; where not available, show current closed OHLC analog frequency with explicit n and analog label (fixed regime matching, max 50, minimum 5). Analog support alone never qualifies replacement, is not a backtested winrate. No fabricated values; unavailable shows Prob. —. M1 preview, M1 confirmed candle close, M1 late remaining interval, and chart end-price direction have separate SQLite records; chart end sampled from actual fresh validated quote at expiry or within 15s (missing otherwise). M3/M5/M15 use existing persisted forecast records as of issuance; preserve version separation. D1 hourly uses its held-out horizon validation and stored initial forecast. A→B probability only from evaluated tick sequences, not OHLC. Actual physical phone outcomes still need audit. No raw provider history redistributed.

Exact Java local gate/analog checks passed on all seven frames (synthetic fixtures for logic only, not market evidence). Actual latest closed-window analog support for bullish/bearish: M1 52/38% (n50), M3 51/43% (n47), M5 52/38% (n50), M15 47/47% (n43), H1 insufficient, H4 60/32% (n25), D1 48/46% (n50). These are conditional frequencies, not model accuracy; no candidate was promoted. Actual current hours may differ. D1 hourly speech includes its historical test percentage/sample when a valid row exists; the original M1 short phrase is preserved.

The fast M1 REST close now keeps older validated non-overlapping shared native/SQLite bars as feature history; the fresh snapshot alone provides LIVE status and last-response timestamp. Preview still never masquerades as a closed sample. Added native SQLite tests for settlement timing, model/direction and horizon isolation, missing endpoint exclusion, reopening persistence, and M1 prefix integrity.

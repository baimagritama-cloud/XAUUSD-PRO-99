# M5: separate 10/15/30-minute close horizons
30 Dec 2026, 21:50 WIB. User clarified M5 should estimate movement after two or more candles (first candle may pull back); confirmed 10, 15, 30-minute horizons.

## Correction against actual market
Retrospective BiQuote native M5/H1/H4 captures (06:48, 14:33 and 14:46 UTC, union 384 M5 closed bars after deduplication; exclude open candles). Exact fixed production rule vote without next-close calibration promotion, closed prefixes only, reconstructed receipt times used **only** in retrospective replay. No original device forecast ledger; not live receipt-locked evidence.

A matching pattern at 12:50 WIB: fixed rule bullish, origin close 3565.350; first M5 candle bearish, close 3564.997 at 12:55; next closes 3566.525 (13:00), 3567.134 (13:05), 3567.433 (13:10). Thirty-minute close 3568.857 (13:20). This is a reproduced example, not confirmation of the user's exact screenshot.

Comparable **nonoverlapping 30-minute origin windows**, 55 eligible; 36 directional. Common anchor previous M5 close, endpoint sign with 0.02 neutral band:
- 5 min 16/36 (44.4%)
- 10 min 22/36 (61.1%)
- 15 min 20/36 (55.6%)
- 30 min 24/36 (66.7%)

Earlier slice (before 13:45 WIB) 5/10/15/30 min: 10/26,16/26,13/26,17/26. Later slice: 6/10,6/10,7/10,7/10. Eleven successful 30-minute cases initially closed opposite the forecast. These are small historical samples with different outcome horizons, not evidence of prospective performance, not pooled with next-candle-body accuracy in M5-DIRECTION-FAILURE-2026-12-30.md.

## Implementation and validation
PRED.M5 and chat show distinct 10, 15 and 30-minute conditional target scenarios from one native closed M5 anchor, with horizon-specific analog direction frequency, not the next-close probability. Original rule-based directional hypothesis (no next-candle-calibrated override). Select real technical levels scaled by sqrt(horizon), no manufactured target; omit targets already reached before issuance. Analog outcomes must be fully closed, contiguous and non-overlapping within the same horizon. Minimum 5 analog cases to report frequency, under 20 clearly small sample. Separately disclose first-close pullback frequency among successful direction cases. Not a target-hit probability nor certainty. Existing M5 one-candle prediction audit/voice remains a distinct feature; no change to trade gates or other timeframes. Persistent visual audit records three separate kinds with original origin, issuance, expiry, direction; settles on exact final native M5 close with every intervening native closed candle present. Historical no-issued records are never backfilled. Touch status is latched for the currently displayed rows on valid post-issuance live quotes, not inferred from OHLC or guaranteed across app restart.

Replay of final implementation with same windows but explicit validity / selection sequencing (54 eligible; 38 directional):
- 10 min 25/38 (65.8%), targets available 23/38
- 15 min 22/38 (57.9%), targets available 24/38
- 30 min 24/38 (63.2%), targets available 25/38
Different cohort from above; do not combine. No proof of 60% live accuracy. Local JVM 5/5 unit tests. Native SQLite regression test requires Android CI. APK release only after real build and emulator acceptance, including LIVE. No BUY/SELL gate modification. 

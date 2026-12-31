# First independent M3 15-minute outcome and bounded quote retry — 31 Dec 2026 20:51 WIB

No production change, no promotion. User requested continuing at20:35 WIB; first result sent20:48.

## New M3 15-minute native prospective evaluation
First lock13:33:09.532 UTC, original prior close3555.888, opening3556.049, prior exact M3 [3554.269,3556.192,3552.553,3555.888], candidate bearish score0.5153825, no incumbent observed. Bounded native1m192 initial HTTP200 in5.623s. At13:48 all 15 native closed1m matched observed opening and prior aggregate. Actual close3565.210 vs3555.888, bullish; bearish candidate wrong (0/1). Actual receipt13:48:07.053. Never conflate with M3 next-body or retrospective 30/49. Second independent lock13:51:21.195, anchor3568.125, opening3568.475, prior [3565.167,3569.711,3564.585,3568.125], quote13:51:18 mid3568.094, candidate bearish score.5257731, expiry14:06. First 1m attempt timeout, retry2.072s HTTP200; quote first successful in3.317s. No production incumbent.

## Higher source failure diagnosis and bounded quote-only retry
13:30 M30: bounded native30m8 and5m64 initial HTTP200 (4.644s and5.349s), quote connection timeout after5.002s, so NO issuance. M30 remains0/1. To avoid wasting completed OHLC context, added one bounded retry for fresh quote transport only, provided start of attempt is within24s from origin and final issuance still <30s / source age<=15s. Atomic response then actual receipt timestamp, transport log. No acceptance of stale quote, no backdating. Existing independent validators unchanged.
New copies:
- higherstandalone1800/fetch_quote_strict.sh SHA077e64e8c98d72bef46c0da91ed83cb6ae358405f93b709a87fdc15c0f6fc809
- higherstandalone1800/capture_higher_bounded_v2.sh SHAba31b0f89a2f5336249288f76fd8a0036e1df3bf5c93c719b3f66614f2623cde
- higherstandalone1800/capture_h1_h4_bounded_v2.sh SHA0bf8c665e756c73f00ae60e18453a841c5402fbddedbfde19441fb5cfc5c5f87
- shortdur1320/capture_m3_duration_v2.sh SHAfe7dbdd9defc3ca043b5149744ec64a10d57db821c07d938708da3c038efb4d3
Bash syntax PASS. Isolated fixture curl first failure then success recorded only fixture receipt, and late start25s denied before curl. Higher preflight5 tests pass including exact/mismatch native and all 12 model identifiers. Synthetic fixtures are never included in real receipt directories or accuracy. 13:51 quote first success; retry benefit not yet established live. H1 second pending14:00; M30 next14:30; H4 next16:00.

## Other exact forward outcomes 
- M15 first duration45m bearish wrong at13:30 C3554.201 vs original3553.283 (30m previously wrong). 90m expiry14:15. 13:15 M15 next-body candidate bearish correct O3555.374 C3554.201, old MIXED. 13:45 new next-body candidate bearish vs old bullish pending14:00; second M15 duration original bullish anchor3564.966, prior native[3554.269,3565.069,3552.553,3564.966], open3565.196, expiry14:15/14:30/15:15. Its 90 overlaps first 90 and excluded. 30/45 independent.
- M3 next-body13:36 bearish wrong actual bullish O3558.335 C3561.072;13:45 both original bear and old bull wrong actual neutral O3565.196 H3565.732 L3562.888 C3565.210. M2 13:36 candidate and fade bear wrong old bull right O3558.335 C3561.720. M1 13:36 fade bear wrong old bull right issue3558.489 C3560.175;13:45 fade correct.
- M5 13:35 bearish10/15 wrong, anchors3556.666, actual C3564.966 and3568.121; 30 pending14:05. 13:45 new10/15 bear with old MIXED, 30 abstention.10 independent expiry13:55,15 overlap expiry14:00. 13:50 native5m HTTP503, bounded retry succeeded13:50:21.750; exact result only.

Independent cumulative M1 fade8/16 vs old7/16; M2 opener5/20 paired2/7 vs4/7; M3 opener24/54 paired9/21 vs4/21, follow7/23 vs base9/23; M5 10m7/18,15m6/15,30m6/11 (one independent pending and one abstention); M5 quote fade7/14 vs base7/14; M15 opener2/5 paired0/2 vs1/2; M15 30 and45 each0/1; M3 15min standalone0/1 plus one pending; H1 and M30 each0/1. No stable accuracy qualification, no APK/Android change.

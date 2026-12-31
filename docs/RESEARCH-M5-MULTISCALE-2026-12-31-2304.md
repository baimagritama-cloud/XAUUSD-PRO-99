# M5 multiscale opening-context research — 31 December 2026, 23:04 WIB

Status: research-only, no candidate promoted or production forecast changed.

## Hypothesis and strict method
The frozen opening specialist uses the first observed M5 open and 24 completed M1 bars. Test whether adding longer native M5 context (at least 25 contiguous completed bars, 3/6/12/24 returns, mean, efficiency, volatility, range geometry, trend) improves M5 10/15/30-minute endpoint direction. Current/open candle high, low, close and future outcomes are never features. Existing frozen opening specialists have exact SHA-256 identities checked before comparison. Matched eligibility and non-overlapping windows, original private EV source train/validation/holdout boundary, purge outcomes crossing partitions. Model and threshold selected solely on private source validation by paired net gain, eligible coverage at least 35%, >=30 comparable outcomes. BiQuote native history evaluated separately, not used for selection. 1,114 M1 and 466 M5 unique native closed candles, zero conflicting timestamps; only receipt-observed closed rows accepted. Source archive stays private. Causality and gap-rejection self-tests passed.

## Results
All counts are correct / issued; paired columns apply to the same issued opportunities only. Native is retrospective receipt-backed, not prospectively published.

| Horizon | Source validation candidate / matched old | Source holdout candidate / matched old | Native candidate / matched old |
|---|---:|---:|---:|
| 10m | 2150/4232 vs 2153/4232 | 2150/4227 vs 2179/4227 | 39/87 vs 38/87 |
| 15m | 1370/2727 vs 1377/2727 | 1395/2736 vs 1385/2736 | 24/55 vs 27/55 |
| 30m | 734/1414 vs 694/1414 | 689/1395 vs 681/1395 | 9/29 vs 13/29 |

For 30m, candidate native all-issued 10/30 (33.3%), Wilson lower ~19.2%; despite source paired improvement, the native transfer worsened. M5 10m only one additional paired correct native and below chance; 15m native worse. All three fail 57% qualification and paired improvement gates. No new candidate file saved; no live issue, no APK change, no altered BUY/SELL gates. Do not repeat this same ablation or infer a next-trade probability from these numbers.

Research executable SHA-256: b7439c32eb6259d73d396064fa35fb57b5cd3fa9b7345ef7f201238b2dd18e08.

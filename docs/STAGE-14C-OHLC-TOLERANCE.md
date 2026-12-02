# Priority 3.1 — OHLC tolerance calibration
2026-12-02. Actual local Python/NumPy execution against EVTradeLabs 2026 D1 gzip SHA256 b9565407fec5af9f8f4b15a0bfac2db2159efec6d57a20c381eb59877399df11 and BiQuote reference ZIP artifact 15603107168 SHA256 38d0af7b1a02539047204a01027672e63f3d35aa5f889aa138c65a6d4eab5078. Exact UTC date intersection 276 closed reference bars. Absolute component differences USD/oz; linear percentile. Proxy = arithmetic mean of bid/ask OHLC components, not actual tick midpoint.
| Side | Median O/H/L/C | P95 O/H/L/C | Max O/H/L/C |
|---|---|---|---|
| Bid | .3735/.367/.302/.339 | 16.7335/4.4015/8.77/2.7675 | 187.914/101.503/187.445/12.51 |
| Ask | .5145/.4275/.4965/.471 | 16.855/8.001/4.00625/2.8125 | 187.144/102.253/186.515/13.26 |
| Proxy | .1875/.1335/.163/.1605 | 16.85275/5.92825/6.65/1.431 | 187.529/101.878/186.98/12.885 |
Counts where all four absolute differences <= threshold:
| USD | Bid | Ask | Proxy |
|---|---:|---:|---:|
| .25 | 4 | 0 | 73 |
| .50 | 97 | 37 | 153 |
| 1 | 171 | 163 | 192 |
| 2 | 197 | 192 | 211 |
| 5 | 227 | 229 | 227 |
| 10 | 246 | 249 | 251 |

Provisional D1 screening proposal only: max component difference <=0.50 candidate for further checks (153); >0.50 through 1.00 review (39); >1.00 quarantine (84). No automatic acceptance, no permanent rejection solely by price difference. Thresholds are conservative engineering proposals, not validated trading tolerances or user-approved. Do not use proxy as production midpoint. No extrapolation to M1–H12/W1. Require quote-side/session compatibility, dated calendar, intraday overlap, indicator and signal sensitivity, source rights, provenance and user approval. Unmatched dates and unknown gaps remain quarantined pending evidence. BiQuote live protected. No production changes or CI rerun. 3.1 empirical D1 calibration complete; final per-timeframe acceptance thresholds remain open.

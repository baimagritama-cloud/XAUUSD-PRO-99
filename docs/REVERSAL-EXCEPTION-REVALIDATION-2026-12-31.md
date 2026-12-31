# Targeted reversal exception research — 2026-12-31 01:24 UTC

Triggered by actual independent host locked M5 01:05 bearish, prior-close anchor 3511.432. BiQuote native actual closed bar 01:05–01:10 close 3515.425 (+3.993, body bullish); 01:10–01:15 close 3515.435 (+4.003); 01:15–01:20 close 3518.513 (+7.081). Incumbent next close/10m/15m direction all wrong. 30m expiry 01:35 pending as of 01:23:53.429Z receipt. Candidate frozen binary models abstained, no paired score. Host evidence, not phone ledger or recommendation.

Targeted expert exception rather than unconditional reversal of an existing prediction: eight interpretable closed-candle rules for extreme wick, failed breakout, exhaustion, rejection-close, compression turn, engulfing recovery, overextension recovery and swing retest. Direction defined by earlier three-close impulse normalized against past median true range; only consider opposition to incumbent direction. All rule inputs known by origin. Train 70%, select with next 15%, final 15% EVTrade source holdout. Purged labels and non-overlapping targets. Separate actual BiQuote MID 00:38 capture replay, paired incumbent direction core on identical eligible cases. All untriggered incumbent outputs preserved; unknown/neutral never correct. This is exploratory on previously examined historical data, not an untouched final test or actual prospective challenger lock.

| Scope | Selected research rule | EV validation | EV test reversal vs continuation | BiQuote changed cases: candidate vs old | BiQuote overall patched vs old |
|---|---|---:|---:|---:|---:|
| M1 / 1 candle(s) | exhaustion | 847/1695 | 914/1810 vs 866/1810 | 4/6 vs 2/6 | 58/119 vs 56/119 |
| M2 / 1 candle(s) | overextension_recover | 290/579 | 253/576 vs 256/576 | 2/2 vs 0/2 | 9/28 vs 7/28 |
| M3 / 1 candle(s) | exhaustion | 252/500 | 252/540 vs 237/540 | 0/0 vs 0/0 | 7/14 vs 7/14 |
| M5 / 2 candle(s) | swing_retest | 102/207 | 117/197 vs 78/197 | 4/4 vs 0/4 | 44/77 vs 40/77 |
| M5 / 3 candle(s) | extreme_wick | 67/125 | 69/132 vs 63/132 | 1/2 vs 1/2 | 28/52 vs 28/52 |
| M5 / 6 candle(s) | engulfing_recovery | 7/9 | 4/10 vs 6/10 | 0/0 vs 0/0 | 17/26 vs 17/26 |
| M15 / 1 candle(s) | overextension_recover | 38/72 | 38/68 vs 26/68 | 1/3 vs 1/3 | 43/86 vs 43/86 |
| M30 / 1 candle(s) | engulfing_recovery | 9/11 | 3/5 vs 2/5 | 0/0 vs 0/0 | 41/79 vs 41/79 |
| H1 / 1 candle(s) | rejection_close | 11/13 | 2/4 vs 2/4 | 0/0 vs 0/0 | 14/29 vs 14/29 |
| H4 / 1 candle(s) | exhaustion | 8/15 | 7/14 vs 7/14 | 0/1 vs 1/1 | 8/24 vs 9/24 |
| H8 / 1 candle(s) | failed_breakout | 5/7 | 3/6 vs 3/6 | 0/1 vs 1/1 | 2/5 vs 3/5 |
| H12 / 1 candle(s) | failed_breakout | 8/10 | 3/3 vs 0/3 | 0/0 vs 0/0 | 1/1 vs 1/1 |
| D1 / 1 candle(s) | overextension_recover | 7/11 | 5/8 vs 3/8 | 0/0 vs 0/0 | 4/8 vs 4/8 |

No candidate cleared the prespecified 60%, adequate paired coverage and improvement gates. Promising M5 10m swing-retest exception: EV test117/197=59.4% vs continuation78/197; BiQuote same changed cases4/4 vs0/4; entire historical BQ cohort44/77=57.1% vs40/77=51.9%, **same total issued count**. However EV validation102/207=49.3%, training491/934=52.6%, and actual changed cases only 4. This is not a qualified improvement. Other scopes no stable candidate. M5 reversal case arose after research dataset capture, not used in selection or claimed as successful candidate forecast. M3 unchanged. Do not change production direction or hard gates until independent, pre-locked demonstration. W1 withheld actual calendar; D1 hourly and ordered path distinct.

Reproduce reversal_exception.py with authorized private archive and earlier raw BiQuote capture + incumbent.log. No private raw prices or weights in repository. The exact actual locked settlement rows above are aggregate audit evidence and not private user phone data.

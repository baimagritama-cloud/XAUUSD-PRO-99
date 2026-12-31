# M5 horizon opening-gap error review / ablation — 31 Dec 2026 14:35 WIB

Actual frozen 10m M5 opening model misclassified 06:40 and07:00. Reconstructed probabilities from exact frozen quote/candle prefix and verified model hashes, not future data. Ridge bullish-minus-bearish logit at06:40 -0.09527 (bearish), largest absolute features b6 +0.26387, r6 -0.15442, body_lag2 +0.13848, b24 -0.11188; at07:00 +0.24258 bullish, open_gap +0.16251 largest feature (other b6 -0.08046, b12 +0.07852). 30m 07:00 logit +0.09972 with open_gap +0.09383 (overlapping actual 30m observation excluded from independent count). Diagnostics describe model contributions, not causal market explanation.

New exploratory independent 10/15/30 minute models with the opening-gap feature removed, trained separate EV BID using same exact chronological purge/nonoverlap and model family selection on archive validation only; native BiQuote MID exact frozen retrospective cohort through07:27 is reused, so not independent proof; no production change and no promotion. 3 ablation unit tests PASS (only selected feature removed, gap mutation invariant, input unchanged).

|Duration|EV validation|EV holdout|BQ all issued|Paired new vs incumbent|Paired new vs prior opening|
|---|---:|---:|---:|---:|---:|
|10m|2238/4450|2232/4452|36/55|25/29 vs11/29|36/55 vs33/55|
|15m|1530/3050|1521/3071|20/38|11/20 vs10/20|19/36 vs17/36|
|30m|766/1544|748/1536|11/20|7/11 vs7/11|11/20 vs9/20|

10m newer matched incumbent12/18 vs9/18; compared prior opening21/37 vs22/37 (worse). Recent matched opening9/15 vs8/15; post06:40 matched1/4 equal. 15m newer matched9/15 equal; 30m newer5/7 vs3/7, opening7/13 equal. Overlapping summary subsets not pooled; archive holdout about50%, no scope meets 57% gate. Do not promote or claim that 25/29 on reused limited historical cohort is real-market forward accuracy. Raw archive, native prices, frozen model weights remain local. 

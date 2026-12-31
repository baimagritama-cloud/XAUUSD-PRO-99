# M3 neutral/DOJI two-stage hurdle research — 31 Dec 2026 05:03 UTC

Motivation: two latest strictly locked M3 forecasts missed because the actual body was a DOJI, not a reversal. A neutral outcome must be counted as a directional miss, not reclassified to improve accuracy.

Distinct candidate: gradient boosting neutral-vs-directional classifier followed by separate binary sign classifier on directional training observations. Joint class probabilities are P(neutral), P(non-neutral)*P(bearish|directional), P(non-neutral)*P(bullish|directional). Same exact M3 opening feature extraction and outcome definition (observed first M1 open, only prior fully closed M1, next three M1 aggregated after close, DOJI body <=10% of range). No target candle close/high/low/volume leakage, no merging EV and BQ price levels. Fixed model specification and validation selection on separate historical EV BID archive, independent BQ MID chronological replay. No cross-timeframe pooling.

EV train 74,449; archive validation 7,149 correct/15,739 issued (15,954 eligible), archive holdout 7,185/15,718 (15,954 eligible). Selected joint threshold .40 and neutral risk maximum .12, based entirely on archive validation before BQ evaluation. Fails 57% on both archive partitions. 

BQ actual closed union 514 M1/336 M5/206 M15/199 M30/171 H1/181 H4/499 D1, zero conflicting duplicate OHLC. Chronological BQ paired M3 replay:
- 00:40–02:36 UTC: candidate 15/25 (60%), incumbent 12/25 (48%); actual neutral 1, neutral risk exclusion 0, total candidate20/37.
- 02:36–03:36 UTC: candidate 7/17 (41.2%), incumbent11/17 (64.7%); actual neutral3, neutral risk exclusion1, total candidate7/17.
- 03:36–04:36 UTC: candidate7/15 (46.7%), incumbent6/15 (40%); actual neutral3, neutral risk exclusion0, total candidate10/20.
- >=04:36 no eligible complete opening-feature case in that capture union. No claim of LIVE issue evidence from retrospective replay. Actual separate locked M3 outcomes remain independent.

No scope qualifies under minimum 57% plus sample, coverage, paired improvement, Wilson gate and chronological repeatability. Do not promote the candidate, modify BUY/SELL, remove directional voice, or fabricate probability. Reproduce using m3_neutral_hurdle.py (reuses m3_opening.py), merge_native.py on authorized receipt captures and FreshReplay all exact incumbent. Private archive not included; no raw data/model weights committed.

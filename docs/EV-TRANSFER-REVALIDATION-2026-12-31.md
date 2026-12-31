# Independent EVTrade training / BiQuote holdout — 31 December 2026, 07:42 WIB

User request: improve accuracy, each replacement must demonstrably outperform existing machine on real market with distinct timeframe/horizon, not merely technical PASS. No model is promoted here.

Used exact user-authorized EVTrade private archive verified SHA256 decfa55320a6afed2397abe2c4bc3ab3f7a6316d10a7376397720c8de733f1a9, all source rows private. EVTrade BID OHLC 2026 up through 1 Dec (M1 325659, M5 65138, M15 21713, H1 5431, H4 2025–26 3067, D1 2020–26 2152); normalize within each source, no raw-price merging, no assumption of exact BID/MID equivalence. Complete M2/M3 aggregates from EV/BiQuote M1; complete H8/H12 from H4; M30 EV from native M15, target BiQuote native M30. Exclude 2006 M5 from training. W1 withheld calendar. Source validity, aligned native bars, OHLC bounds, no duplicates/conflicting rows, gaps excluded; D1 research permits existing distinct trading buckets separated by <=4 days, not synthetic fill. Features only closed prefixes; normalized range/body/wick, momentum, efficiency, structure and timeframe-specific fast features; no raw price or volume cross-source feature. Fixed regularized logistic and histogram gradient-boosted candidates, separate by timeframe and M5 horizon. Chronological archive 70/15/15, purge overlapping outcome at selection/test boundaries; archive algorithm selection uses source validation only, no target-source fitting. First variant three-class directional/neutral; second exploratory binary-direction-conditioned variant includes neutral outcome as miss on holdout. Fixed 0.55 directional score threshold; different M5 shorter window and H1 shorter window used in second exploratory variant because the first 24-consecutive-H1 condition found no usable archive cases (daily session gap). Do not claim second variant was independently blinded to first observed results. Fixed model frozen after this research for subsequent genuinely fresh market samples only.

Target source BiQuote captured 00:38Z, seven REST intervals HTTP200, source end cutoff after archive. Same endpoint event scored versus exact production rule replay, host hypothetical receipt, M1 target open proxy, M2/M3/M15 own candle body, M5 horizon end vs prior close, H1/H4 etc prior close (not actual rolling quote). All target rows from after EV archive cutoff, no source price mixing. Distinct independent chronological fresh subset after 23:37Z prior capture. Require archive selection coverage >=35%/30, archive holdout >=60%/30/35% coverage, target matched >=30 pairs, >=60%, greater than incumbent, Wilson lower >50%, candidate coverage >=35% for research screen. Production additionally requires stricter prospective validation. No candidate passed.

| TF/horizon | Three-class BiQuote correct/issued/eligible | Paired challenger vs incumbent | Binary exploratory correct/issued/eligible | Paired challenger vs incumbent |
|---|---:|---:|---:|---:|
| M1 1m | 1/1/249 | 1/1 vs 0/1 | 4/5/249 | 3/4 vs 1/4 |
| M2 2m | 0/0/99 | — | 4/6/99 | 2/3 vs 1/3 |
| M3 3m | 0/0/49 | — | 0/1/49 | 0/1 vs 1/1 |
| M5 10m | 8/16/122 | 8/15 vs 6/15 | 10/15/125 | 7/8 vs 2/8 |
| M5 15m | 11/23/81 | 7/14 vs 9/14 | 8/10/83 | 6/7 vs 2/7 |
| M5 30m | 8/19/40 | 5/16 vs 11/16 | 4/6/41 | 2/4 vs 3/4 |
| M15 | 6/12/134 | 1/5 vs 3/5 | 15/36/134 | 7/21 vs 12/21 |
| M30 | 18/41/78 | 12/32 vs 17/32 | 17/40/78 | 10/28 vs 14/28 |
| H1 | no eligible archive | — | 8/15/25 | 3/8 vs 2/8 |
| H4 | 16/33/40 | 4/8 vs 2/8 | 15/29/40 | 2/6 vs 1/6 |
| H8 | 1/3/5 | 0/1 vs 1/1 | 1/3/5 | 0/1 vs 1/1 |
| H12 | 2/2/2 | — | 2/2/2 | — |
| D1 | 6/8/23 | 2/3 vs 1/3 | 6/8/23 | 2/3 vs 1/3 |
| W1 | withheld | — | withheld | — |

A three-class candidate/variant is not a calibrated market probability. Binary confidence is conditional on a directional outcome, not probability of overall correctness and never a trade probability. M5 10/15 binary matched results promising only on tiny subsets; source validation/holdout 251/494 and 209/453 for 10m, 182/379 and 200/389 for 15m, plus poor coverage and very small BiQuote pairs. M1/M2 binary high apparent hit fractions are low-coverage outcomes, not stable evidence. M3 kept unchanged. No candidate activated; no proof of 60%.

## Frozen prospective M5 research

HistGradientBoosting model selected only by EV training/selection then frozen for the two fixed M5 10/15 horizons (trained with binary directional labels, scoring later neutral outcomes as misses). SHA256 model files 61d8835a0c21fdbdb40fc9ce0e3113940591e92b15629d63aa1a478ce3c284f2 and 9ec27a4c1eaaa8548088abe8be9a8b233a383305087626d6ff6aafa2cae9c8ce; derived models local only, no private archive or weights committed. At actual 00:41:37.842Z, validated native M5 receipt 00:41:16.508Z, real quote source00:41:34 mid3523.109, closed anchor3522.928 at00:40Z, candidate 10m conditional up .4941752397/down .5058247603 abstained; 15m up .4779386431/down .5220613569 abstained. Incumbent host actual at00:41:18.055Z also direction0 for both same horizon (anchor3522.928). No directional score or pass. Endpoints 00:50 and 00:55 are not predictions when direction=0. Future comparison at fresh frozen locks must use full verified closed M5 path, same event/duration, no retroactive prediction. Retain no-promotion status until real prospective paired evidence clearly passes.

Reproducibility scripts in docs/market-audit/ev-transfer; run with local private archive path argument and actual closed BiQuote bars.tsv/raw capture/incumbent.log from independent host replay. No raw data or learned weights published. 

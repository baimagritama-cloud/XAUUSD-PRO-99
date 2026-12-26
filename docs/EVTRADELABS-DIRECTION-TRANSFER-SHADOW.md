# Cross-source directional research, 26 Dec 2026

Owner requests bundled EV Trading Labs history as supplemental directional forecast analysis, not only storage. The private candidate archive from the same verified asset/SAF is now queried by Notifications > AUDIT REPLAY HISTORIS OTOMATIS, section ANALISIS ARAH TAMBAHAN EVTRADELABS → BIQUOTE (SHADOW). It uses existing candidate validated closed BID and separate native closed MID provenance. No raw prices, targets, or timestamp series are concatenated; only normalized categorical shape features from the existing fixed model pool are comparable. The candidate and native analog pools are independent, each up to 48 closest completed labels in fixed Hamming distance 0–2, recent-first on ties. At least 20 labels per stream, strict adjacent intervals (D1 additionally permits the observed UTC Friday→Sunday archive pairing, not an official market calendar), next observed D1 close / next-close direction using existing doji definition; one fixed blend (native 2/3, candidate 1/3), no tuning to observed outcomes, no probability if either stream has insufficient samples. Doji labels remain part of denominator. Use no label settled after the tested origin.

Retrospective paired native results: directional accuracy and coverage separately, candidate-only, native-only, blend, equal-origin paired comparisons (candidate-only vs native; blend vs native), persistence baseline including doji, wins/losses and explicit sample sizes. A research pass requires existing minimum 30, empirical 60%, stronger matched native and persistence results, Wilson lower bound >50%. Never promotes the model, changes notification/live BUY/SELL, or presents historical analog vote as a calibrated trade probability. Native archive receipts after issue are counted and reported; retrospective market-time evaluation isn't actual causal receipt/live proof. Needs prospective held-out live validation before any model promotion.

Native data are read only. Supported M1 M5 M15 M30 H1 H4 D1, plus M2/M3 and H8/H12 from complete aligned native M1/H4 component groups, with max original receipt. No gap filling. W1 is withheld pending session calendar, D1 hourly different horizon and not assessed here. Bounds: last 6,000 candidate closed rows and last 480 validated native/derived rows, max 180 held-out origins per timeframe. User can use the existing background audit button, no new periodic LIVE work. Unit fixtures generated only, not real market performance. The private APK asset remains optional in public CI and must travel with all user-private APK builds.

## Actual private archive replay, 26 Dec 2026 19:29 WIB

Local Java execution of the exact new engine against the owner-supplied ZIP (verified SHA-256 and 497,479 source rows) and actual BiQuote OHLC REST responses fetched during the holiday, not injected LIVE ticks. Receipt is the fetch time; retrospective only, not evidence of source availability at those historical origins. Data manifest kept private, no raw rows committed. Native rows limited to same production read bounds; research candidate aggregation uses complete groups only. JUnit 10/10 passed (seven new transfer cases, three existing calibration cases).

| TF | Matched candidate vs native (n) | Candidate / native correct | Matched blend vs native (n) | Blend / native correct |
|---|---:|---:|---:|---:|
| M1 | 18 | 7 / 12 | 34 | 14 / 14 |
| M2 | 6 | 1 / 3 | 12 | 4 / 4 |
| M3 | 0 | 0 / 0 | 2 | 0 / 0 |
| M5 | 31 | 11 / 17 | 50 | 24 / 24 |
| M15 | 49 | 24 / 27 | 49 | 27 / 27 |
| M30 | 19 | 8 / 7 | 26 | 9 / 9 |
| H1 | 2 | 1 / 1 | 1 | 0 / 0 |
| H4 | 21 | 9 / 9 | 27 | 14 / 14 |
| H8 | 0 | 0 / 0 | 0 | 0 / 0 |
| H12 | 0 | 0 / 0 | 0 | 0 / 0 |
| D1 | 48 | 16 / 16 | 60 | 18 / 18 |
| W1 | withheld | — | withheld | — |

On the available matched directional origins, fixed blend did not beat native; no timeframe cleared the 60% research gate. M30 candidate-only improvement is a small 19-case comparison and insufficient; none may be promoted. Preserve all results, including low-coverage and no-sample horizons. Actual input receipts all later than the historical origins; this is market-time replay only. No live accuracy or improvement claim.

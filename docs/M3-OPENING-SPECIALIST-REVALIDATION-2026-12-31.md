# Dedicated M3 opening-context specialist — 31 Dec 2026

Targeted M3 research prompted by user question. Predict same next completed 3-minute candle **body** direction (bullish/bearish beyond 10% of actual body-to-range threshold; neutral counted as not directional success). Model uses observed target opening print as soon as available, and previous 24 contiguous completed M1 candles only: wick/body/close location, momentum, normalized range, compression, pressure, distance to prior extremes, cyclic time, and opening gap from prior close. No current target high/low/close/volume enters features; the body label is only computed after completion. Four synthetic causality/parity checks pass; not market accuracy evidence. EVTrade BID separate private historical M1, completely aligned 3-minute aggregation, chronological 70/15/15 train/validation/test with label purging, two fixed model families and threshold chosen only on earlier validation. Actual BiQuote MID separate, earlier and new post-00:40 cohort. Repeated historical exploration is not a final prospective validation.

| Scope | Candidate | Same paired incumbent |
|---|---:|---:|
| EV validation | 7277/15954 (45.6%) | n/a |
| EV holdout | 7275/15954 (45.6%) | n/a |
| Earlier BiQuote all issued | 35/74 (47.3%) | paired 6/14 vs 7/14 |
| Newer BiQuote all issued | 22/36 (61.1%) | paired 15/23 (65.2%) vs 11/23 (47.8%) |

Newer real-market candle replay is promising but prior EV holdout and earlier BiQuote don't support stable 57%, and paired 23 below threshold. No production replacement. Freeze exact selected M3 research-only model for prospective independent host issuance before outcome. Actual opening quote must be observed in live native M1 response, fresh BiQuote and exact M3 cutoff <=30s. Compare actual body after 3 contiguous closed M1; neutral not directional correct. No invented prices or late locks. Model private local SHA256 f036cf3eaf5acb91b649b972e51426e6e0866cc012a8070651eeb29b460eaeb7. No raw data/model weight committed. Script m3_opening.py deterministic training; test_m3_opening.py fixtures; issue_m3_open_shadow.py prospective freeze. Production M3 and risk gates unchanged; retain previous M3 until real independent confirmation.

# Audit native close — 1 Januari 2027, 05:03 WIB

Research only, no model promotion. The unchanged full-archive replay from fa944493d129d8f2a502ede27c909de3211a33a8 was rerun on **new strictly later origins**, after 18:01 UTC on 31 December, through receipt cutoff 22:02 UTC. Exact frozen Java source SHA-256 `147aff314dfef2144a29ddf5f3b68cce603325ebccd192405c68d45bae490e46`. Actual authorized BiQuote closed-receipt union SHA-256 `1b2c2b973de258eddd5b9ad7e2ff8afd9e6ab20a477c75b56d9d821295bf7cb7`. Native unique closed candles: M1 1630, M5 555, M15 281, M30 236, H1 190, H4 186, D1 500. Zero conflicting duplicate OHLC for every timeframe. Unchanged production aggregation in bounded research chunks and exact retained-tail parity passed: M2 815/300, M3 542/300, H8 88/88, H12 57/57. No change to production retention.

| TF | Eligible origins | Directional | Next body correct | Endpoint 1 | Endpoint 2 | Endpoint 3 | Endpoint 6 |
|---|---:|---:|---:|---:|---:|---:|---:|
| M1 |229|87|29/87|34/87|26/63|20/48|16/31|
| M2 |114|48|22/48|23/48|15/29|10/22|6/12|
| M3 |75|21|11/21|10/21|7/12|5/9|2/6|
| M5 |46|6|3/6|3/6|2/5|2/5|1/3|
| M15 |14|3|0/3|0/3|0/3|0/3|0/1|
| M30 |6|4|1/4|1/4|1/3|1/2|0/1|
| H1 |2|2|0/2|0/2|0/1|—|—|
| H4/H8/H12/D1 |0|0|—|—|—|—|—|
| W1 |withheld: unverified calendar|—|—|—|—|—|—|

Separate fixed M2 rule #3 check: 24/44 = 54.5% versus incumbent 20/44 = 45.5% on the **same paired cases**. Wilson 95% lower 40.1%. Earlier independent check was 26/46 = 56.5%. Neither meets the preassigned 57% point minimum or Wilson >50% criterion. No alternate rule selected based on this new cohort and no production promotion. These are retrospective close-prefix calculations with later receipt availability, not live locked forecast performance, not estimated win rates or calibrated probabilities. Each multi-close horizon has independent nonoverlap.

At 22:02 UTC provider emitted HTTP 200 and marketState=open but last actual quote 21:57:59 UTC, quoteAgeSeconds=243. H1/M30 22:00 issuance was correctly rejected by timestamp/freshness guards. Native 21:55 five-minute candle still marked isOpen; missing completed outcomes are excluded from accuracy. Continue checking provider; do not assume closure, fabricate candles, infer touch order, or backdate. No BUY/SELL hard gate changes.

Technical CI separate: Build #1129 passed 586/587 indexed, 1 skipped. Emulator #1059 and #1060 each 4/5 with actual LIVE acceptance verified; offline-main pending at 05:03 WIB.

## 05:04–05:07 WIB update

Provider confirmation: at 22:04 UTC `allowStale=false` returned HTTP 404 “No tick data available”; the stale-only response explicitly said `marketState: closed`, `stale: true`, age 389s. All seven native history requests returned HTTP 200, but terminal 1m 21:57, 5m 21:55, 15m 21:45, 30m 21:30, H1 21:00, H4 20:00, and D1 00:00 UTC were still marked open. No synthetic market-close candle or new prediction; unresolved horizon results stay pending/excluded. Resume live research only when the same source is genuinely open with fresh valid quotes; continue scheduled checks during closure.

Emulator #1060 exact offline artifact 18362219585, SHA-256 `36409d99592f268b16af606adb26ac6c831c649219bf4c198b7c128db0e9417c`: all 24 actual portrait/landscape timeframe captures passed, and earlier page swipe tests passed. Failure at standardPortraitSixPagesEvidence, auditPageEnd (“Page did not scroll away from end: NEWS”); failed native XML showed visible scrollable NEWS bounds [11,448][1069,1849], calendar refresh settled and ~800–936 ms renderer frames before/after failure. Test-only commit `41b4bd92e9ceabcf8f63e518dac2eb673f5eacf2` requires real dispatched swipe, lower offset, actual content below and unchanged viewport, permits bounded slower retry only if still at verified unchanged terminal location; never resets via scrollTo after first initial seek. Genuine return and final visible terminal text retained. Build #1130 run 53045834338 and emulator #1061 run 53045834310 queued. Actual-live failure during confirmed market closure would not establish app defect. No production code or forecast changes.

# Audit native close — 1 Januari 2027, 01:02 WIB

Research only, no model promotion. New real BiQuote receipts through 18:00 UTC 31 Dec were merged with earlier receipts, unique closed native candles: M1 1367, M5 501, M15 266, M30 224, H1 187, H4 185, D1 500. Conflicting duplicate OHLC = 0 for each interval. Only source-matched native rows with actual receipts after candle close were accepted. Archive TSV SHA-256 1be2b45f5ab7c0e55b97da9aa88c52f9e381e4852da43d18047748a95b4e8fe6.

Audit-only improvement: production aggregate helper retains 300 closed buckets for live snapshots. Full research replay now invokes the SAME production helper on UTC-aligned 250-bucket blocks without changing the production retention, then verifies exact final retained-tail OHLC/volume/tick count parity and strict unique ordered buckets. M2: 683 instead of 300; M3: 455 instead of 300; H8: 88 and H12: 57 unchanged. Native archive and original frozen engine are unchanged. Compiled via JDK compiler, completed with all four retained-tail parity assertions. Source SHA-256 147aff314dfef2144a29ddf5f3b68cce603325ebccd192405c68d45bae490e46. As with previous FreshReplay, calculations use only closed prefixes at each historical anchor, but retrospective receipt availability is not prospective issuance; body, endpoint and target-touch results must not be conflated.

| TF | Next candle body correct / directional issued | Close endpoint 1 | Close endpoint 2 | Close endpoint 3 | Close endpoint 6 |
|---|---:|---:|---:|---:|---:|
| M1 |261/586|289/586|209/405|154/313|97/184|
| M2 |106/271|123/271|78/159|59/120|33/73|
| M3 |73/178|82/178|49/104|32/79|16/48|
| M5 |104/227|119/227|68/130|50/93|28/54|
| M15 |63/130|67/130|42/72|32/52|18/28|
| M30 |47/104|53/104|34/59|20/39|11/23|
| H1 |26/58|27/58|13/35|11/25|6/12|
| H4 |17/43|18/43|9/28|7/20|2/11|
| H8 |5/14|5/14|4/8|2/5|2/3|
| H12 |2/3|2/3|1/1|0/1|0/0|
| D1 |99/199|110/199|53/92|31/55|0/0|
| W1 | withheld (calendar not yet verified) | — | — | — | — |

Each longer horizon has independent nonoverlap; body and endpoint denominators differ. M15 6 closes 18/28=64.3% is NOT a validated production promotion (fewer than 30, no independent paired superiority demonstrated). M5 6 closes 28/54=51.9%. M3 standalone 15-minute actual lock sample 6/10 is separate.

Frozen ten candidate feature rules screened ONLY against earlier 18:12 WIB historical replay under >=30 matching cases, point >=57%, Wilson 95% lower >50%, paired improvement. Only M2 rules #1 and #3 qualified on earlier sample; #3 chosen by best historical correct fraction (52/83 vs incumbent 37/83; #1 54/88 vs39/88). New strictly later native origins after previous M2 last case 10:58 UTC: 66 directional issues, 46 matching candidate cases; #3 26/46=56.5%, incumbent23/46. Fails 57% and uncertainty requirement. No alternate rule was selected using new outcomes; no model promoted, no change to live forecasts or BUY/SELL gates. This is retrospective evidence, not a claim of live accuracy.

Technical CI separate: Build #1126 passed 586/587 indexed, 1 skipped, 0 failures/errors; emulator #1057 4/5 as of 00:58 WIB, genuine LIVE markers verified, offline-main remains in progress. Earlier #1055 failed timeout at standardPortraitChartSelectors; later #1056 reached signal history after rotation but failed accessibility acquisition despite visible button. New commit bdfc67f bounds native acquisition and pressure glyphs to glass; awaits exact offline proof.
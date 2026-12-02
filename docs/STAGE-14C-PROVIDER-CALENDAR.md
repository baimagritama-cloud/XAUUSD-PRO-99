# Priority 2.1 — provider calendar research
Reviewed 2026-12-02: https://evtradelabs.com/data and https://evtradelabs.com/stats/XAUUSD identify Dukascopy tick provenance, UTC epoch seconds, D1 midnight and H4 fixed UTC grid. Statistical session windows are not official trading schedules. https://biquote.io/docs/ describes mixed historical sources, rolling OHLC windows, UTC timestamps and no candle for a window without ticks. Economic calendar holidays are not instrument trading closures. Full dated XAUUSD closure/early-close schedules 2020–2026 not established. Target 2.1 remains open; seek Dukascopy instrument-specific historical notices, distinguish current regular hours from historical exceptions and do not substitute futures calendars. No production changes or repeated CI tests.

## Official Dukascopy sources — 2026-12-02
- https://www.dukascopy.com/swiss/english/marketwatch/trading-breaks-calendar/ : official special-hours calendar in GMT, subject to change; iframe archive not retrieved. Support: support@dukascopy.com.
- https://www.dukascopy.com/swiss/english/forex/forex-trading-accounts/link/ : XAU/USD regular daily break 21:00–22:00 GMT summer and 22:00–23:00 winter. General Friday close 21:00 summer / 22:00 winter. US national holiday additional metals break 17:00–21:00 summer / 18:00–22:00 winter. Do not assume general Sunday opening overrides metal-specific break.
- https://www.dukascopy.com/europe/russian/about/ournews/daylight-saving-time-2024-in-the-us/ : dated announcement explicitly includes XAU/USD in US summer hours effective March 10 2024.
Official calendar source and baseline identified. Full historical dated exceptions 2020–2026 remain unavailable in retrieved evidence. Target 2.1 partial; no assertion of complete calendar, no production changes. Next investigate embedded calendar archive and dated notices, preserve UNKNOWN classification where unavailable.

## Additional official evidence
https://wiki.dukascopy.com/en/manuals/jforex4-desktop/trading-sessions/ specifies XAU session 18:00–17:00 America/New_York. Derived regular Sunday opening 22:00 UTC summer / 23:00 winter; Friday close 21:00/22:00; daily break 21:00–22:00 / 22:00–23:00. These are baseline rules, not historical exceptions. https://www.dukascopy.com/swiss/english/about/ournews/daylight-saving-time-2025-in-the-us confirms US summer transition March 9 2025 explicitly for XAU/USD. https://www.dukascopy.com/europe/english/about/ournews/?page=2 lists notices dated Nov 18 2025 (Thanksgiving Nov 27 and following Friday), Dec 19 2025 (Christmas/New Year), Jan 15 2026 (MLK Jan 19). Notices refer to detailed trading-break calendar; exact special hours remain unverified. Full 2020–2026 archive not established. Retain UNKNOWN for undocumented exceptions; target 2.1 remains partial. No production changes or rerun.

## Targeted 2026 holiday notice correlation
Retrieved official notices from https://www.dukascopy.com/europe/english/about/ournews/?page=1 and https://www.dukascopy.com/swiss/french/home/?from=hp. Compared with existing docs/EVTRADELABS-GAP-INTERVALS.md, not a new raw-data execution.
| Gap date | Notice date | Holiday | Recorded gap minutes |
|---|---|---|---:|
| Jan 19 | Jan 15 | MLK | 151 |
| Feb 16 | Feb 12 | Presidents Day | 151 |
| Apr 3 | Apr 2 | Easter | 1380 |
| May 25 | May 20 | Memorial Day | 151 |
| Jun 19 | Jun 15 | Juneteenth | 241 |
| Jul 3 | Jul 1 | Independence Day observed | 241 |
| Sep 7 | Sep 4 | Labor Day | 151 |
Sum 2466; existing record additionally identifies one April 2 minute, giving 2467 holiday-associated minutes out of 2496 (98.838%). Notices support holiday association, not exact XAU closure boundaries. June notice contains weekday typo; use date only. No full 2020–2026 schedule recovered. Target 2.1 partial; exact exceptions UNKNOWN until verified. No synthetic fill, production import or repeated tests.

## Exact-hour reconciliation
Official generic rule https://www.dukascopy.com/swiss/english/forex/forex-trading-accounts/link/?mob=1 specifies US holiday metals break 17:00–21:00 summer, 18:00–22:00 winter. Comparing existing gap record: Jan 19 and Feb 16 observed 19:29–22:00; May 25 and Sep 7 observed 18:29–21:00; Jun 19 and Jul 3 observed 16:59–21:00. The generic rule therefore does not establish exact historical boundaries. Good Friday full closure likewise needs dated evidence. Official notices https://www.dukascopy.com/europe/english/about/ournews/?page=2 confirm Jan/Feb special breaks but not hours. Do not substitute another broker schedule. Exact exceptions remain UNKNOWN; retain observed intervals separately from scheduled closures. Recommend dated provider archive or targeted original tick probe, not repeated generic searches. No tests rerun or production changes.

## Tick probe evidence
Run 46886715063: 56 HTTP 429, zero available. Run 46892882042, job 143501404862, commit 11a68dbd6dfae80362e8ca815514745c48dd95f6: log confirms first request HTTP 429, Retry-After null, 56 records, zero available, exit 1; remaining 55 skipped by rate-limit guard. Artifact 15609521540, 504 bytes, reported SHA256 7bed93a752bda024e4f4a6bf61a22a7b074e3cf644f65a2ef659388f7eb60dcf; metadata only. Guard behavior verified, acquisition BLOCKED. Do not repeat identical network tests. No inference of market closure from HTTP 429. Next seek authorized dated calendar evidence or classify observed gaps conservatively UNKNOWN; no synthetic fills or production acceptance. Target 2.1 remains open.

## DST evidence verified
Run 46893473891 job 143503491898 commit 0398443224beb57258fd6bc5ead9c7d078541038: all four steps SUCCESS. Actual log contains all 14 transitions 2020–2026 and PASS. Friday close before March transition 22 UTC, Sunday open 22 UTC; before November transition Friday close 21 UTC, Sunday open 23 UTC. Monday breaks 21–22 summer / 22–23 winter. Zoneinfo civil time basis https://www.iana.org/time-zones. Artifact 15611280343, 325 bytes, reported SHA256 484652f42f7ea11386e53de68a7ba2494a871e6b57a1bf09a225070bb10b6b77; metadata verified, ZIP not independently inspected. Target 2.4 PASS for regular conversion, 2.5 regular boundary test PASS within transition scope. Not production engine or observed historical closure verification. Holiday exceptions and exact gap causes remain unknown; no rerun of passed tests.

## Target 2.8 UTC boundary evidence
Run 46893841807 job 143504811245 commit bc1fd9db8689b6351083976a6036d7a1054bd7f4: six steps SUCCESS; actual log PASS alignment assertions=368208; duration checks=3; UTC convention only. Production CandleTimeframe.java compiled and executed. H8 00/08/16 UTC, H12 00/12 UTC, W1 Sunday 00 UTC. Artifact 15610761378, 211 bytes, reported SHA256 db6888bad023b526e041b4d04c9c61c08e462d0dbae3172ecc962227fbdda411; metadata verified, archive not independently inspected. Boundary arithmetic PASS; full OHLC aggregation, running/closed behavior and provider calendar equivalence remain separate gates. Do not repeat passed alignment checks without relevant changes.

## Aggregation edge audit verified
Run 46894208077 job 143506100497 commit 2e743cbfc55ee358a9783f6c93679259627dcf2d: all ten steps SUCCESS, scoped AggregationEdgeAuditTest covers H8/H12/W1 revision preference, duplicate handling, reversed input, OHLC and running constituent rejection using fixtures. Artifact 15609383006, 509 bytes, reported SHA256 8e2bd76a7217633ce72f027114bb3f7b756e732c87c25f4625584b77573b4f3d; metadata verified, XML not independently inspected. Code behavior scope of 2.8 passed; provider calendar equivalence and actual 300-bar capacity remain unresolved. No repeat of passed checks requested.

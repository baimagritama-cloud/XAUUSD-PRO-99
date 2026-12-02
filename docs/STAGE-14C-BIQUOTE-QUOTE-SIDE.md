# Target 1.8 — quote-side investigation
2026-12-02. Actual container Python execution read artifact 15603107168 ZIP and original EVTradeLabs D1 gzip. SHA256 ZIP 38d0af7b1a02539047204a01027672e63f3d35aa5f889aa138c65a6d4eab5078; JSON f962178b431191d2c6936967a770ff317be4702677a3d73781a1fb07894e910c; candidate b9565407fec5af9f8f4b15a0bfac2db2159efec6d57a20c381eb59877399df11. Actual intersection 276 of 278 candidate and 277 reference dates; candidate-only July 31, August 21; reference-only November 23. This supplies direct execution evidence for earlier date and OHLC documentation.
For each field compare absolute reference minus candidate bid, ask, and arithmetic average of the two OHLC field values. Actual median USD (bid,ask,mid proxy), and strictly closest counts:
Open: .3735,.5145,.1875; 90,52,134.
High: .367,.4275,.1335; 71,21,184.
Low: .302,.4965,.163; 76,44,156.
Close: .339,.471,.1605; 69,33,174.
Totals closest: bid 306, ask 150, mid proxy 648, total 1104. Metadata only symbol and interval; bar fields openTime, open, high, low, close, volume, tickVolume, isOpen. Mid proxy is not true tick-derived mid OHLC. Statistical proximity is not provider semantics. Target 1.8 remains open pending authoritative provider documentation or direct same-feed quote aggregation evidence. Do not assume mid or approve production import. No raw data committed, no emulator rerun requested.

## Authoritative confirmation — 2026-12-02
Official API reference https://biquote.io/docs/ inspected on 2026-12-02. OHLC / Candlestick section explicitly states: "Bars are built from the mid price". ReceiveCandle section confirms the same basis and UTC openTime. Data Models defines tick mid as midpoint of bid/ask. Target 1.8 PASS for documented API semantics; supersedes the open gate above. Historical bootstrap sources include Yahoo Finance and MT5 historical feeds, so individual historical bar provenance and exact same-feed tick reconstruction are not independently established. EVTradeLabs arithmetic OHLC midpoint remains a proxy, not true tick-mid aggregation. No production import approval. Next target 1.9; no emulator rerun required.

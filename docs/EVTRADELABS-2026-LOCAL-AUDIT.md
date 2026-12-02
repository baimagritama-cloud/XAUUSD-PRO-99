# EVTradeLabs 2026 local actual-data audit

Local audit, 2026-12-02. Original user-provided gzip files, not synthetic fixtures. Raw prices not redistributed.

- M1 rows: 316344; distinct timestamps: 316344.
- D1 rows: 278; UTC day groups from M1: 278; all D1 dates matched.
- Sorted M1 grouped by UTC epoch day. First open, maximum high, minimum low, last close.
- Bid OHLC exact matches: 278/278; maximum absolute difference 0.
- Ask OHLC exact matches: 278/278; maximum absolute difference 0.
- M1 counts per day vary: 170 days have 1380 rows, 34 have 120, 31 have 1260, 13 have 1320, 12 have 60; other days have different counts.
- This establishes internal aggregation consistency only, not session completeness or external price accuracy.
- Full BiQuote overlap statistics, quote-side semantics, session coverage and redistribution rights remain unresolved.
- Production approval: false. No change to live feed, SQLite ingestion or trading engine.

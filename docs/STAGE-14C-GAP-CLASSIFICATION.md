# Stage 14C gap classification
Derived from existing EVTRADELABS-GAP-INTERVALS.md, not a new raw data run. All intervals UTC half-open. Context labels are observational; every interval remains UNKNOWN as to exact cause. No confirmed closure or missing tick inferred.

| Date | UTC | Minutes | Context | Cause |
|---|---|---:|---|---|
| 2026-01-19 | 19:29–22:00 | 151 | HOLIDAY | UNKNOWN |
| 2026-01-20 | 13:36–13:37 | 1 | INTRADAY | UNKNOWN |
| 2026-02-01 | 23:00–23:06 | 6 | REOPEN | UNKNOWN |
| 2026-02-01 | 23:07–23:08 | 1 | REOPEN | UNKNOWN |
| 2026-02-01 | 23:09–23:10 | 1 | REOPEN | UNKNOWN |
| 2026-02-01 | 23:28–23:29 | 1 | REOPEN | UNKNOWN |
| 2026-02-12 | 23:02–23:09 | 7 | REOPEN | UNKNOWN |
| 2026-02-16 | 19:29–22:00 | 151 | HOLIDAY | UNKNOWN |
| 2026-02-17 | 23:01–23:03 | 2 | REOPEN | UNKNOWN |
| 2026-02-24 | 23:02–23:03 | 1 | REOPEN | UNKNOWN |
| 2026-03-01 | 23:04–23:05 | 1 | REOPEN | UNKNOWN |
| 2026-03-05 | 23:01–23:03 | 2 | REOPEN | UNKNOWN |
| 2026-03-10 | 22:00–22:01 | 1 | REOPEN | UNKNOWN |
| 2026-04-01 | 22:01–22:03 | 2 | REOPEN | UNKNOWN |
| 2026-04-02 | 20:59–21:00 | 1 | HOLIDAY | UNKNOWN |
| 2026-04-02 | 22:00–Apr 3 21:00 | 1380 | HOLIDAY | UNKNOWN |
| 2026-05-25 | 18:29–21:00 | 151 | HOLIDAY | UNKNOWN |
| 2026-05-26 | 22:01–22:02 | 1 | REOPEN | UNKNOWN |
| 2026-05-26 | 22:03–22:04 | 1 | REOPEN | UNKNOWN |
| 2026-06-19 | 16:59–21:00 | 241 | HOLIDAY | UNKNOWN |
| 2026-07-03 | 16:59–21:00 | 241 | HOLIDAY | UNKNOWN |
| 2026-09-07 | 18:29–21:00 | 151 | HOLIDAY | UNKNOWN |
| 2026-09-30 | 22:28–22:29 | 1 | REOPEN | UNKNOWN |

Computed totals: {"HOLIDAY":{"intervals":8,"minutes":2467},"INTRADAY":{"intervals":1,"minutes":1},"REOPEN":{"intervals":14,"minutes":28}}. 23 intervals, 2496 minutes. Rate-limit evidence run 46892882042. Do not synthesize candles or certify affected buckets complete; retain original observations separately, quarantine affected derived buckets pending acceptance rules. Calendar 2020–2026 incomplete; target 2.1 blocked, 2.6 observational classification complete, 2.7 causal distinction unresolved. No production code change. No network retry.

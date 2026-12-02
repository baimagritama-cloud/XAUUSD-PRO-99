# Historical session acceptance gate (14C)

Status: proposed, not production approved. Prior local audit is recorded in EVTRADELABS-2026-LOCAL-AUDIT.md. Session completeness and full cross-provider comparison remain open.

Acceptance requirements:
- Validate UTC timestamps, unique closed bars and OHLC ordering.
- Determine expected minute slots from verified provider session schedules, holidays and DST; never assume 1440 minutes per day.
- Distinguish scheduled closures from unexplained missing slots. Quarantine unexplained gaps pending review.
- Do not synthesize missing candles or aggregate incomplete groups without a verified session rule.
- Preserve source and quote-side provenance; never mix providers within one candle.
- Compare overlapping D1 OHLC by quote side and session class, reporting median, P95, maximum and missing dates.
- Keep BiQuote live feed unchanged. Do not enable historical SQLite ingestion until acceptance evidence and usage rights are verified.

Prior conversation reported session-count and gap observations; these are not independently verified by this documentation commit. No numerical session completeness claim is made here.

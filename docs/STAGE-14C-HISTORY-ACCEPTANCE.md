# Stage 14C — 3.2 historical candle acceptance specification
Status: specification only; no production ingestion authorization. Applies to XAUUSD, all 12 timeframes. References: STAGE-14C-PRIORITY-2-CLOSURE.md and STAGE-14C-OHLC-TOLERANCE.md.

## Mandatory gates
1. Verify instrument identity, quote currency USD, price unit per troy ounce, quote side and upstream provider. Unknown or incompatible semantics => HOLD.
2. Verify original file checksum, source URL, retrieval date, dataset version, coverage and usage rights. Unknown rights => HOLD.
3. Parse timestamp with explicitly declared unit and UTC; reject invalid, ambiguous, future or misaligned timestamp. No timestamp shifting.
4. Require closed candle and end <= trusted as-of timestamp. Running candles never imported as closed.
5. Require finite positive O/H/L/C, low <= min(open,close), high >= max(open,close), high >= low; volume/ticks finite nonnegative when present, preserve missing volume as unknown rather than invent it.
6. Deduplicate exact identical records with provenance; conflicting revisions require evidence and deterministic precedence; unresolved conflict => HOLD.
7. Verify provider-specific session and holiday calendar and expected coverage; unresolved gaps or affected buckets => HOLD. No inference of closure from HTTP errors.
8. For derived candles require complete approved constituents for expected trading intervals, correct chronological open/close, extrema and safe volume/tick sums. M2/M3 from M1; H8/H12 from H4; W1 current Sunday UTC convention provisional pending provider equivalence. Never fabricate missing constituents.
9. Require comparable reference quote side and session, exact timestamp overlap, approved timeframe-specific OHLC tolerances and indicator/signal sensitivity. D1 provisional proxy screening <=0.50 USD candidate, >0.50 through 1 review, >1 quarantine; proxy not true midpoint. No automatic acceptance or extrapolation. Unmatched rows require separately approved evidence.
10. Protect existing BiQuote records: external data may only fill verified historical gaps under approved source policy, never overwrite live/native rows or mark feed LIVE.
11. Require approved dataset and user authorization before transaction-based import; preserve source metadata, rollback and post-import integrity checks.
12. Capacity gate separately requires 300 validated closed candles for each of M1 M2 M3 M5 M15 M30 H1 H4 H8 H12 D1 W1; no count-based bypass.

## Decision contract
REJECT_INVALID: structurally invalid record, no production import.
HOLD_QUARANTINE: unresolved semantics, calendar, conflicts, tolerance, rights or approval; retain evidence separately.
CANDIDATE: structural checks passed, outstanding acceptance gates remain.
ACCEPT: all applicable gates explicitly evidenced and approved; only then eligible for controlled import.
Missing evidence fails closed. No external dataset currently granted ACCEPT by this specification. Priority 3.1 final tolerances and priority 2 calendar blockers remain open. Priority 3.3 will specify rejection reason codes and 3.4 quarantine implementation. No production code or workflow changes; no new tests claimed.

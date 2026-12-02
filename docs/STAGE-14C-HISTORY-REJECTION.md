# Priority 3.3 — Historical rejection contract
Specification only. Extends STAGE-14C-HISTORY-ACCEPTANCE.md. No production import or approval.

| Code | Decision | Condition |
|---|---|---|
| R_SCHEMA | REJECT_INVALID | Required field absent or malformed |
| R_INSTRUMENT | REJECT_INVALID | Confirmed instrument other than XAUUSD |
| R_TIMESTAMP | REJECT_INVALID | Invalid, ambiguous or overflowing timestamp |
| R_ALIGNMENT | REJECT_INVALID | Timestamp violates established applicable grid |
| R_FUTURE | REJECT_INVALID | Open timestamp after trusted as-of |
| R_NOT_CLOSED | REJECT_INVALID | Running candle or end after as-of; reject from closed import only |
| R_PRICE | REJECT_INVALID | Nonfinite or nonpositive OHLC |
| R_OHLC | REJECT_INVALID | Low > min(O,C), high < max(O,C), or high < low |
| R_VOLUME | REJECT_INVALID | Supplied volume/ticks negative, nonfinite, fractional ticks or overflow |
| R_CHECKSUM | REJECT_INVALID | Actual digest mismatches trusted manifest; block entire dataset |
| R_SYNTHETIC | REJECT_INVALID | Confirmed fabricated or unauthorized shifted candle |
| H_SOURCE | HOLD_QUARANTINE | Instrument, quote side, units, provenance or upstream identity unverified |
| H_CALENDAR | HOLD_QUARANTINE | Provider session or holiday boundary unknown |
| H_GAP | HOLD_QUARANTINE | Unresolved missing interval or affected bucket |
| H_CONSTITUENTS | HOLD_QUARANTINE | Derived bucket lacks approved required constituents |
| H_CONFLICT | HOLD_QUARANTINE | Conflicting duplicates without verified revision precedence |
| H_TOLERANCE | HOLD_QUARANTINE | Threshold absent, exceeded or not approved |
| H_REFERENCE | HOLD_QUARANTINE | No comparable reference or unmatched timestamp |
| H_RIGHTS | HOLD_QUARANTINE | License unknown or permission absent |
| H_APPROVAL | HOLD_QUARANTINE | Dataset/user approval absent |
| H_SENSITIVITY | HOLD_QUARANTINE | Indicator/signal impact not validated |
| S_IDENTICAL | SKIP | Exact duplicate; retain provenance without second candle |
| S_NATIVE | SKIP | Existing BiQuote native record protected, no overwrite |

Decision order: dataset integrity gate, structural reject, native protection/identical skip, unresolved evidence hold, candidate/accept only under 3.2. Record all applicable reasons in stable code order, not just first error. Dataset-level failures block all rows. Unknown grid is H_CALENDAR or H_SOURCE, not R_ALIGNMENT. Missing optional volume remains unknown, not zero. Never infer closure from HTTP 429. Price discrepancy alone is HOLD, not proof of corruption. D1 provisional screening from 3.1 is not final acceptance; do not extrapolate. Retain original bytes or immutable reference, digest, dataset ID, row locator, raw timestamp, normalized key when available, reason codes, validator version, UTC audit time and evidence references. Do not log secrets. No rejected/held records enter production candle queries, indicators, signals or capacity counts. Re-evaluation requires new evidence/version; preserve original decision history. Target 3.4 must implement isolated quarantine and tests; this document does not implement it. Existing native live behavior unchanged. No tests rerun.

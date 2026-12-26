# Forecast accuracy drift and frozen-evidence explanation

Targets 4 and 7 are read-only diagnostic enhancements; no change to forecast direction,
probability calculation, publication, notification eligibility, BUY/SELL gates, market monitoring,
or source ingestion. No automatic challenger promotion.

## Device entry points
* Signal Center → AUDIT PREDIKSI CANDLE: next candle M3/M5/M15 evidence and accuracy drift;
  latest recorded visual M1 close/late/preview and M15/H1/H4/D1 chart evidence and drift.
* D1 long-press details: D1 hourly audit and evidence for the original issued slot. Each valid
  future row may show the frozen model's analog support, validation n and hit rate, baseline
  hit rate and normalized MAE; none is a probability of trade profit.

## Drift
Each cohort has the same timeframe, prediction kind, version, predicted direction, and
horizon. Chart forecasts are grouped by remaining-duration bins (1 minute through 1 hour,
then 1 hour); M1 late estimates use 5-second remaining-time bins. D1 hourly uses exact
origin-to-slot lead hours and WIB hour of the slot. For D1, retain only the first immutable
forecast for a slot, not revisions produced later. Compare 30 most recent valid outcomes
with up to 30 preceding comparable outcomes actually settled before the earliest new
forecast issuance. Missing, pending, malformed/future settlement, and ambiguous duplicate
target rows are not hits or losses. DOJI outcomes count as misses for directional forecasts.
No 60-sample claim if chronological blocks or causal settlement are incomplete.

A deterioration of at least 10 percentage points is an indication; a severe warning additionally
requires non-overlapping Wilson 95% intervals. These are descriptive guardrails, not an
independent statistical significance test for temporally dependent market samples.
No warning triggers model changes or entry signals. Logs issue changed severe warnings at
most once per five minutes after next-candle/visual processing (after speech dispatch for
next-candle) and on hourly report refresh. Reports can be opened manually; no extra speech,
push notifications or new external services. Up to 5,000 records / 24 cohort lines per report,
warning cohorts first; small/unavailable counts remain explicit. Cohort sparsity is expected.
D1 store v3 and visual store v2 migrate additively; legacy rows without evidence/settlement
timestamps or model provenance remain intact but are excluded from drift until defensible.
Existing historical probability reporting is unchanged and remains separate from this audit.
D1 audit model label must be updated when a material forecast algorithm version changes.

## Explanation provenance
Known rule vote tokens are matched exactly from persisted evidence. Same-direction and opposite
votes are shown separately; non-recorded factor votes are unknown, not inferred neutral.
Higher timeframe context is displayed separately, not counted twice. For calibrated analog
models, rule votes are context, not causal attribution to the analog model. M1 uses its actual
frozen setup code; preview is explicitly provisional. D1 support is weighted analog agreement;
validation n/hit and baseline/MAE are shown separately. Existing unrecorded evidence is not
reconstructed or backfilled. No prices or market samples are invented.

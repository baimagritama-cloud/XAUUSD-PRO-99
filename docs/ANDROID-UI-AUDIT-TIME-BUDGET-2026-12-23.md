# Android UI audit time budget — 2026-12-23

Run 51217110068, main job 158197718069 (Emulator #968), hit exit 124
exactly 600 seconds after premiumAllTimeframeVisualEvidence started.
Evidence artifact 17617511498 SHA-256 e7dc9bc212ac84dd20586d3502b0d3096ed6f4b1b315bd7ee5b65e0ca68bac52
was checksum and CRC verified. The log shows all 12 portrait captures and
11 landscape capture markers; screenshots/hierarchies contain both W1 files
but no landscape W1 completion or restored-heads-up marker before timeout.
The last logged capture was landscape D1 at 01:57:17 UTC; test timeout
at 01:57:44 UTC. The preceding six-page, chart-controls/selectors/gestures,
and live-price tests passed. No failing timeframe assertion was reported.

Split the existing actual-touch audit into independent portrait and landscape
tests sharing the exact same assertions and overlay restoration. Each retains
the existing 600-second deadline; evidence is exported after each, and all
24 PNG plus 24 XML files are required. Main job budget increases from 110
to 150 minutes to account for the additional bounded test and existing
reboot/Doze and evidence upload (prior #965 exhausted 110 minutes).
No production source, market data, notification, or signal gates changed.
CI must pass on the new commit; no historical failure is marked as a pass.

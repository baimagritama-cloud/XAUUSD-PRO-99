# Independent Android acceptance scopes (26 Dec 2026)

CI now separates the market-dependent actual-live job from UI/function checks. The five matrix scopes execute independently (`fail-fast: false`), so an actual-live failure cannot stop offline-main, provider-history, candidate-history or premium-resolution.

| Scope | Evidence and acceptance boundary |
|---|---|
| offline-main | Six-page/gesture tests, real background service lifecycle (including non-LIVE states), notification and TTS controls, SQLite, forecast/replay, offline publication block, actual reboot receiver, and legacy preference migration. No actual tick requirement. It may use network services for normal app behavior and TTS provisioning; it is not an air-gapped fixture. |
| provider-history | Existing production history/indicator audit on a fresh emulator, with coverage and deficit TSV. An executed audit or green job is not proof of 3,600 bars or valid indicator checks for every timeframe. |
| actual-live | Original actual loss/recovery, subscription, old-epoch rejection, ownership, UI handoff and Doze gates; actual automatic reboot recovery and abrupt process death. All actual assertions and marker checks retained. |
| candidate-history | Existing independent candidate storage/import tests; never LIVE acceptance. |
| premium-resolution | Existing eight orientation/resolution configurations. |

The independent REST diagnostic checks the app's source-timestamp/price freshness criteria before testing. It is advisory, not a substitute for on-device SignalR: even a 404 does not prove market closure or justify skipping actual acceptance. If the actual stage 8 baseline assertion fails, before/after REST diagnoses distinguish unavailable quotes from fresh/unknown REST. No status changes a nonzero exit to success. Failed LIVE acceptance remains a red job; it can be retried alone when a fresh tick reappears. Legacy calendar-based skip logic is removed. `LIVE_GATES_VERIFIED` now appears only after stage 14 **and** stage 15 automatic fresh recovery **and** stage 17 process-death successful markers, never for a calendar assumption.

A shared real reboot receiver assertion runs in both recovery scopes because each has an independent emulator. All named pre-existing instrumentation methods remain exactly once in the script; the previously compiled bounded native recovery Android fixture and new database protection and local endurance diagnostics checks are explicitly registered under offline-main; the endurance start/sample/stop marker does not claim 24 hours or LIVE measurements; existing prayer deferral remains unchanged. Candidate and premium paths remain unchanged. Evidence artifact names use explicit scopes: `XAUUSD-PRO-99-<scope>-evidence`. The separate Android Build workflow still contributes its own build and live-calendar jobs. Full acceptance requires the newest build and every applicable scope (including actual-live) to pass; offline green alone is not all-green release status. No production app code or BUY/SELL hard gate is altered.

Local reproduction: `bash -n .github/scripts/run-emulator-ui-tests.sh`, `python3 .github/scripts/test-probe-live-provider.py`. Local tests simulate only REST diagnostic inputs (never publish or inject app LIVE data); Android instrumentation and actual fresh quote acceptance require CI.

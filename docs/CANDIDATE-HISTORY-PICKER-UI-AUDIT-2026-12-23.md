# Candidate history picker UI regression, 2026-12-23

Run #981 (51294492905), job 158453725522, head 0b50ccc. Build #1050 and premium-resolution passed. All earlier candidate-history import, validation, staging, readback and dialog tests passed. The final quality-export picker stopped before dispatching its real touch, at tapFreshSettingsControl:4760.

Artifact 17645764392, SHA-256 8345c70209b1fcfec5cb96eaeadbf53fdc9d747bf18accfc9a728f2445784f65; ZIP CRC verified. The failure screenshot and hierarchy show the real enabled/clickable quality-export button at [18,1725][1062,1851]; it was not absent. The previous commit's candidate-history quality-export test passed (#980).
Log timestamps (UTC):
- 09:20:20.395: notification page confirmed.
- 09:20:21.306, 23.813 and 25.223: accessibility queries for LOCAL_HISTORY_QUALITY_TSV.
- 09:20:25.734–39.331: repeated live heads-up notifications pinned/unpinned (IDs 14–21, 15 first); the pre-touch loop made no further query before 09:20:41.223 screenshot. No SETTINGS_FRESH_SCREEN_TAP for the quality control and no document-picker launch.
- 09:20:47.006: assertion. The artifact screenshot was captured after the last heads-up unpinned, so it does not show an overlay physically covering the export button.

The evidence points to accessibility acquisition stalling during repeated SystemUI heads-up events, not a failed export handler. Isolate heads-up presentation only within each of the four candidate-history UI audits using the existing scoped mechanism, and bound the per-query UiAutomator idle wait to 1 second for that scope. Restore both settings on every exit. Retain real navigation, exact enabled/clickable control, stable two successive bounds, one touch, required native document picker/dialog, screenshots and cancel/return checks. Log pre-touch query durations and bounds, plus restoration completion. No production, market subscription, alert storage, voice, notification tray, history/import or gate behavior changed. Successor full CI required.

# Cold restart cooldown UI evidence — 2026-12-23

Emulator #969 run 51217818756, main job 158200088655 failed
`verifyNotificationSettingsAfterColdRestart` at the restore action
`tapFreshSettingsControl("COOLDOWN: 6 MENIT")`, after the persisted
value assertion, legacy settings migration, dialog opening, value check and cancel
had succeeded. Earlier 24 visual capture stage, compact/portrait, M1 voice
and prior main stages passed.

Artifact 17617939526 was checked against SHA-256
052746509633c22171bd28ece05065a236490002728bf101c4382a182ca249b5
and ZIP CRC. Failure hierarchy shows the cooldown button enabled and clickable
at [18,885][1902,1011], and an additional SystemUI window at
[506,121][1414,339]. The screenshot contains a pinned live supply-touch
notification; the log shows consecutive heads-up events 193–199 between
02:34:09 and 02:34:30 UTC. This is consistent with the pre-touch foreground guard
not acquiring a stable app-owned window; the prior helper did not log the
package for every sample. No restore tap was dispatched.
This is evidence of system overlay interference, not lost cooldown settings.

Reuse the existing test-only HeadsUpIsolation around both cold restart tests,
including restore-on-exit checks and first real tap acquisition. Keep the
actual typed value, original-value restoration, session migration, new PID,
live monitoring service assertions, and notification delivery unchanged.
Verify both stages with normal CI and exact markers; no production change.

# Target 1.10 — anomaly diagnosis
Actual local Python execution 2026-12-02 read original candidate gzip and artifact 15603107168. SHA256 candidate b9565407fec5af9f8f4b15a0bfac2db2159efec6d57a20c381eb59877399df11, ZIP 38d0af7b1a02539047204a01027672e63f3d35aa5f889aa138c65a6d4eab5078, JSON f962178b431191d2c6936967a770ff317be4702677a3d73781a1fb07894e910c. 276 matched dates. Signed field midpoint proxy minus reference, USD. Actual counts of dates with max absolute field difference strictly greater than 1,5,10,25,50,100: 84,49,25,15,4,3. Diagnostic thresholds only, not acceptance criteria.
Actual top 15 signed differences O H L C:
```
2026-08-05 -187.529 0.044 -154.206 0.188
2026-08-19 -182.301 12.125 -186.980 -0.451
2026-08-18 95.479 101.878 -2.863 0.188
2026-03-01 56.579 0.310 -13.635 0.101
2026-08-24 -40.833 0.142 -30.511 0.063
2026-07-29 -23.475 -0.141 -40.468 -0.239
2026-07-28 35.616 32.492 -2.386 -0.198
2026-07-27 17.536 34.257 -4.616 0.175
2026-08-26 22.466 34.235 -0.085 12.885
2026-01-18 -27.577 0.130 -33.403 0.243
2026-04-12 -32.462 7.391 -6.455 0.104
2026-08-04 -15.030 32.031 -22.799 0.177
2026-01-28 0.002 28.211 0.357 0.217
2026-08-27 27.716 24.771 -24.202 -0.161
2026-02-01 26.947 3.913 -0.826 1.320
```
Neighbor inspection shows candidate open follows preceding candidate close closely on Aug 5,18,19, while reference open differs substantially. Aug 6 and 20 show close agreement again. This supports a localized coverage/session/provenance discrepancy hypothesis, not proof of which provider is correct. Historical intraday reference coverage and source provenance remain unverified. Target 1.10 diagnostic calculation complete; causal attribution remains open. Recommend quarantine pending acceptance criteria; no production import, no raw data committed, no emulator rerun. Earlier documentation claims of execution are not independently established by this run beyond the actual hashes, intersection and anomaly results above.

## Intraday evidence — 2026-12-02
Run 46884385230, job 143471537324, commit e02518739bb760fa48c9a711bf53379a8ff1facb: all four steps SUCCESS. Actual job log inspected: all 15 date/interval combinations (Aug 5,18,19; 1m,5m,15m,1h,4h) returned EMPTY, zero eligible closed candles, no ERROR. Artifact 15604852512, 597 bytes, reported ZIP digest aae1b110f14c3b7ca0cc6c43b14026a628f07a4dc9704d524a1484e3ec0423fb; metadata verified, archive not independently inspected. Same-feed D1 reconstruction is blocked by unavailable data in tested ranges. Audit execution PASS, causal attribution unresolved. Close diagnostic scope with explicit limitation, carry quarantine recommendation into priority 3, do not certify historical equivalence. No repeat of identical probes required. Next 1.11 unmatched-date analysis; no production change.

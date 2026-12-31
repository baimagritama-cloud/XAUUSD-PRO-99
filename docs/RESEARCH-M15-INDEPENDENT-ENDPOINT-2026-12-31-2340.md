# M15 specialist horizon 30/45/90 menit — 31 Desember 2026, 23:40 WIB

Research-only. Existing production-like rule emits one M15 direction; this test fits independent models for each longer endpoint, using observed first M15 open and only 24 completed M5 bars. Prior native M15 close is anchor, each native M15 bar must match exact closed three-M5 aggregation. Gap windows excluded; source training/validation/holdout separated by original body-model boundaries and target-duration purge; nonoverlapping windows selected separately per horizon. Models and thresholds selected solely using private EV source validation, then compared against the exact frozen M15 next-body specialist when reused as longer-endpoint baseline (not an observed live incumbent). Native receipts: 473 M5 and 246 M15 unique closed rows, zero conflicts. Self-tests verify future outcome perturbation does not change features and missing lower bar invalidates a case.

| Horizon | Source validation paired challenger vs baseline | Archive holdout paired | Native retrospective paired |
|---|---:|---:|---:|
| 30m | 675/1312 vs 667/1312 | 645/1319 vs 652/1319 | 24/58 vs 28/58 |
| 45m | 410/845 vs 408/845 | 422/867 vs 439/867 | 22/40 vs 19/40 |
| 90m | 222/425 vs 208/425 | 229/425 vs 194/425 | 12/21 vs 12/21 |

90m new all-issued archive holdout 247/461=53.6%, native 12/21=57.1% with Wilson lower ~36.5%, but no paired improvement and <30 opportunities. 45m native modest gain but source holdout worsens and fails 57%; 30m native worsens. All three fail frozen 57% qualification, including coverage/paired and uncertainty requirements. No candidate weights saved; no model promoted, no production change. Cannot equate these retrospective results with next-trade probability or fully validated actual prospective accuracy.

Executable SHA256 a17214dc98b09c9842e929461b73a80ca59f33511c8e270d5529d0b36318ecfe.

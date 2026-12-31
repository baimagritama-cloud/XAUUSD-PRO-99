# Native independent outcomes and M3 trend-override test — 31 Dec 2026 21:48 WIB

User manual audit remains separate. No production model or APK change. Technical baseline remains Build #1123/Emulator #1054.

## Fresh standalone and exact duration outcomes
- M5 standalone14:10 original bullish all durations, anchor3583.351. 10m C3589.581,15m C3588.741,30m C3585.146: all correct, exact native chain, 14:40:15.913 receipt after first HTTP503 and bounded retry. One origin, correlated three horizons, not three independent opportunities. Per-horizon counts each1/1; no incumbent inferred or pooled with original context scores.
- M3 standalone15m third lock14:09 bearish wrong, actual14:24 close3590.173 vs prior anchor3575.367. 0/3. 14:33 both native requests timed out, no forecast. Retry next aligned14:39 lock14:39:08.973, bearish score.509245, prior anchor3585.145/open3585.261, previous exact3×M1 OHLC [3585.265,3586.626,3582.216,3585.145], quote14:39:06 mid3584.537; expiry14:54. Native bounded192 first200 4.047s, quote first200.
- M30 14:30 lock14:30:20.807, bullish score.4920113, observed opening3582.710, previous [3568.475,3591.645,3567.323,3582.452], quote14:30:18 mid3586.012. Both initial timeouts; 30m8/5m64 retry success1.733/3.588s, quote first200; exact native prior aggregate. Expiry15:00. M300/1 plus pending, H1 0/2 pending third expiry15:00.
- M15 second duration45m original bullish correct actual14:30 C3582.452 vs3564.966. 30/45 totals each1/2,90m0/1. New 14:45 original bullish anchor3584.264, prior native [3582.710,3588.425,3576.439,3584.264], opening3583.918, duration30/45/90 expire15:15/15:30/16:15; all independent within horizons except prior 13:45 90 overlapped first and excluded. New M15 next-body candidate bearish vs incumbent bullish expires15:00.
- M3 next-body14:36 both bull wrong actual neutral O3585.265 H3586.626 L3582.216 C3585.145;14:45 both bull wrong neutral O3583.918 H3587.105 L3579.065 C3583.778. M2 14:36 both research bear wrong neutral O3585.265 C3585.155, old MIXED.
- Full-context14:45 all source receipts available; M5 anchor3584.264, candidate bear10/bull15/bear30, incumbent bullish all. Independent from previous standalone origin whose 30 expired14:40; expires14:55/15:00/15:15 respectively. Source retry not model promotion.

## Tested distinct M3 15m trend override, rejected
Actual three initial M3 15m bearish errors during rising prices motivated an **exploratory** rule study; do not fit those forward outcomes then claim gain. Preserve frozen M3 15m model. Predeclare candidate override only when past standardized signed returns over 6 and 12/24 complete M3 agree, exceed .05/.10/.20, 9-bar efficiency .3/.5/.7, and original nonzero direction opposes that trend. No future values. Select rule from private archive validation independent windows only, minimum100 changed and at least5% coverage; archive holdout and separate native retrospective unchanged. Never force directional answer on abstention.
Selected k24, ret.20, efficiency.5:
- archive validation old1449/2909 vs revised1446/2909, 175 changed (old89, new86);
- archive holdout old1519/2924 vs revised1514/2924,167 changed (old86,new81);
- native retrospective 1018 unique closed1m zero conflicts: old32/53 vs revised29/53,3 changed (old3 correct,new0).
No improvement even on validation, no new rule deployed or prospectively locked. Native cohort includes some prior observations, retrospective only; not equivalent to 0/3 forward. Script shortdur_regime1431/evaluate_trend_override.py SHA7f6585667589786fa8cb9581d1cbba59e55c195f2791e89c9ee3a8d45dc245d3; result SHAecc438fbe80ceabdeca385f58158628558647b3c43849241e474259b4c9cb90c. No raw historical data or weights committed.

Current full-context independent candidates: M1 fade8/16 vs7/16 paired; M2 opener5/21 paired2/7 vs4/7; M3 opener24/56 paired9/23 vs4/23; follow7/25 vs9/25; M5 10m7/19,15m6/15,30m6/12, one new pending each; M15 opener2/6 paired0/3 vs2/3 and pending. Standalone M5 each1/1, M3 duration0/3 + pending, H1 0/2 + pending, M30 0/1 + pending. None qualifies stable. 

# Bounded higher-frame source transport and prospective outcomes, 31 Dec 2026 19:50 WIB

No production or risk-gate changes. Frozen model weights and strict issuance/quote gates unchanged. Distinct evidence, never backdated.

## Transport diagnosis and test
12:30 M30 capture with limit1000: both 5m/30m initial socket timeouts approximately6s; 30m retry HTTP200 in4.378s; 5m retry timed out. No complete prospective lock, not a failed direction. Previous M30 0/1 remains. H1 pending13:00 and H4 next16:00 after identity fix.

Off-boundary source probe using bounded query returned HTTP200 for all five intervals: 5m limit64 65 rows 6.159s; 30m limit8 9 rows1.817s; 15m limit64 65 rows1.547s; 1h limit8 9 rows1.887s; 4h limit8 9 rows1.949s. No issuance from probe. Exact overlapping closed OHLC vs earlier full receipt: 5m61,30m7,15m63,1h8,4h8; all exact within 1e-8. Replayed full prefix versus its last64 lower candles at latest visible aligned origins: maximum feature deviation M30 6.66e-16; H1/H4 3.05e-16; same exact prior target aggregate in all three. Rolling feature chain needs up to48 complete lower bars;64 preserves warmup. Eight target closed bars are sufficient to verify prior native target (only previous target used in predictor). No relaxation of source/open/aggregate/provenance or 30s/15s timing gates, no change to incumbent comparison. Bounded transport is host standalone only; full-context incumbent capture unchanged. No claim of speed/reliability improvement at market opening until separately verified.

New script copies:
- higherstandalone1800/capture_higher_bounded.sh SHA6a6739bbf3f943e39e9bf389acf8e1f461fb02bf14aeab091878b091c13f5552
- higherstandalone1800/capture_h1_h4_bounded.sh SHA7d9303dcda082a86aa9c674844103b3b0e916b41622ab992d5e9fad24bb86457
- higherstandalone1800/limit_probe/check_equivalence.py SHA9205b6f729629398af1907542387cc0a6aae49191d9a6ee2002ca45b934d7ac9

Change only: lower native limit64 and target limit8, append requested limit to receipt transport log. Bash syntax and equivalent-feature checks PASS. Preflight3 tests pass from previous verified fix. Next H1 standalone13:00 UTC uses bounded transport; exact native closed outcome requirements unchanged. 12:39 and 12:50 settlement native1m full/first request 503; fresh retry limit64 resolved exact short outcomes, not new prediction. No late backfill.

## New prospective outcomes
- M5 12:15 10m bullish right C3555.426 vs anchor3553.021;30m bearish wrong C3553.283. 15m bull right C3555.735 but overlap excluded. 12:35 10m and15m bullish wrong (C3553.283 and3552.910 versus anchor3555.525), incumbent MIXED. 12:45 new 10 bear,15 bull,30 bear vs old MIXED; independent10 expires12:55 and30 expires13:15; 15 overlaps12:35–50. 
- M1 reversal at12:33 and12:35 bullish wrong while incumbent bearish right. No new directionally confirmed M1 at12:45.
- M3 12:33 bearish correct O3557.809 C3555.476, 12:36 bullish correct O3555.794 C3556.519 (follow bearish wrong), 12:45 bullish correct and follow correct; incumbent MIXED. M2 12:36 bearish opening correct O3555.794 C3555.025, fade bull wrong, incumbent MIXED.
- M15 12:15 bearish wrong O3552.967 H3556.638 L3552.055 C3555.735. 12:45 native old and candidate bearish, expiry13:00. First fixed M15 duration research lock issued12:45:22.638 UTC with prior native OHLC [3555.596,3559.308,3552.877,3553.283], opening3553.136, anchor3553.283, conditional original rule direction bearish. Expiry13:15/13:30/14:15 for30/45/90m; not next-candle result, no calibration claim. Verify exact native 15m closed chain and full horizon only.

## Independent cumulative statistics (through12:50 UTC)
M1 7/14 vs old6/14 paired. M2 opening5/18, paired2/6 vs3/6; fade3/14 vs base5/14. M3 opening23/50, paired9/20 vs4/20; follow5/19 vs base8/19, paired2/9 vs2/9. M5 10m6/15,15m6/13,30m6/10; paired respectively1/2 vs0/2,1/2 vs1/2,1/3 vs0/3. M5 quote fade5/11 vs base6/11. M15 opener1/3, paired0/1 vs1/1, one pending; fixed-duration first prospectively locked and pending. M30 standalone0/1; H1 pending; H4 no proper upcoming origin yet. No stable 57% or 60% pass. Build#1123 / Emulator#1054 technical checks remain separate.

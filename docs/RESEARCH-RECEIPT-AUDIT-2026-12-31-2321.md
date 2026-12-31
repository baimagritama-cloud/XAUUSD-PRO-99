# Audit prospektif 31 Desember 2026, 23:21 WIB

Penelitian receipt-locked, bukan klaim akurasi produksi. Tidak ada perubahan model aktif/risk gate. Data BiQuote native, tanpa backdating.

- M3 durasi 15m origin15:39 UTC bearish anchor3576.982, close15:54 3576.018, benar. Origin16:03:21.199 bullish, anchor3567.388, opening3567.341; first exact prior [3571.913,3571.913,3565.126,3567.388]; close16:18 3569.089, receipt16:18:15.127, benar. Total 5/8 (62.5%), lima terakhir benar, belum memenuhi ukuran sampel/interval, tidak ada incumbent pada scope ini. Origin16:21:09.640 bullish anchor3570.550, open3570.717, prior[3569.096,3571.091,3567.921,3570.550], expiry16:36; belum matang.
- M3 origin16:12 next body bearish salah C3571.485 > O3569.872; follow bullish benar, incumbent abstain. M2 origin sama bearish benar pada dua M1 C3569.429 < O3569.872; incumbent juga benar.
- M5 origin15:45 semua bullish, anchor3577.211; 10/15/30 actual close3576.622/3571.626/3571.485, ketiganya salah; incumbent abstain. M5 standalone origin16:20:20.192 bear semua tiga horizon, anchor3570.156/open3570.158, prior native [3571.138,3572.522,3567.921,3570.156], quote16:20:17 mid3569.640, expiry16:30/35/50; belum matang. Scope standalone terpisah, tidak dipool.
- M15 origin15:45 both bull, native O3577.302 C3571.626, kedua salah. 30m bullish salah C3571.485 vs3577.211. 90m origin14:45 bullish salah C3571.485 vs3584.264. 45m origin15:45 berakhir16:30; 90m overlap dikecualikan.
- H1 origin15:00 bullish salah native O3580.564 C3571.626. H1/H4 16:00 shared real quote and native 15m/1h/4h each retry successful. H1 issued16:00:21.240 bullish, open3571.913, exact prior[3580.564,3594.173,3570.193,3571.626], expiry17:00. H4 issued16:00:21.213 bearish, open3571.913 prior[3557.838,3594.173,3550.602,3571.626], expiry20:00. No incumbent inferred. 
- 15:57 M3 duration first/second native1m timeout; 16:06 full short source HTTP503; 16:15 full seven-source incomplete. No timely forecasts scored, no source substitution, actual native settlements use independent valid later receipts.

| Scope | Benar / selesai | Paired kandidat / lama |
|---|---:|---:|
| M1 fade | 9/17 | 9/17 vs 7/17 |
| M2 body | 7/24 | 4/10 vs 6/10 |
| M3 body | 26/61 | 10/24 vs 4/24 |
| M3 15m standalone | 5/8 | unavailable |
| M5 opening 10m | 9/22 | 2/4 vs 1/4 |
| M5 opening 15m | 6/18 | 1/4 vs 1/4 |
| M5 opening 30m | 7/15 | 2/4 vs 0/4 |
| M15 body | 4/9 | 2/6 vs 3/6 |
| M15 30m / 45m / 90m | 1/5 / 1/3 / 0/2 | separate horizons |
| M30 standalone | 0/2 | unavailable |
| H1 standalone | 1/4 | unavailable |

M5 multiscale experiment separately recorded in dafbf07b, none qualified. No new production model applied. Technical CI Build#1125 passed 586 unit tests, 1 skipped; emulator#1056 four of five PASS, exact actual LIVE artifacts verified; offline-main pending at16:21 UTC.

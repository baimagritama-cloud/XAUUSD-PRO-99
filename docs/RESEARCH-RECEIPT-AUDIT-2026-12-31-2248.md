# Audit aktual 31 Desember 2026, 22:48 WIB (15:48 UTC)
Status: penelitian prospektif, bukan promosi model produksi. APK audit personal sebelumnya tetap #1119; tidak ada perubahan mesin prediksi dari hasil ini.

## Bukti penerbitan dan penyelesaian
- M5 origin 15:15 UTC, warmup/quote dan prediksi dikunci 15:15:20.330 UTC, anchor 3582.003. 10m bullish: close 3582.131, benar. 15m bearish: close 3582.627, salah. 30m bullish: close 3577.211, salah. Incumbent abstain pada ketiganya; bukan perbandingan berpasangan. Receipt native 5m yang sudah tutup: 15:27:26.255, 15:36:46.022, 15:45:07.043 (angka epoch asli disimpan di host; periksa timestamp yang tercatat pada receipt bila diperlukan). Setiap horizon dihitung terpisah, tidak dianggap tiga sampel independen.
- M15 origin 15:15, prediksi dan incumbent bullish; native 15m O3581.902 C3582.627, keduanya benar. M15 30m arah bullish salah pada C3577.211; M15 45m origin 14:45 bullish salah C3582.627 vs anchor3584.264. 90m origin14:45 belum matang.
- M3 standalone 15m origin15:21, diterbitkan 15:21:23.273, bearish anchor3584.590; pada expiry15:36 C3579.074, benar. Tidak ada incumbent pada penerbitan ini. Penerbitan 15:39:25.209 bearish anchor3576.982, expiry15:54, belum dinilai saat dokumen ini.
- M3 next body origin15:36 dan15:45 kandidat bullish keduanya salah, close3576.982 vs O3579.103 dan close3573.650 vs O3577.302. Kandidat follow bearish benar keduanya; incumbent abstain. M2 origin15:36 bearish benar sama dengan incumbent, native dua M1 tertutup O3579.103 C3575.758; fade salah.
- M30 origin15:30: transport dua percobaan 5m/30m timeout, no timely issuance, tidak dinilai. M3 origin15:33: native 1m incompletely received, tidak diterbitkan. HTTP 503 transport pada 15:30–31, data kembali pada15:36; tidak dianggap prediksi salah/benar, tidak ada backdating.
- Penerbitan 15:45 valid semua 7 sumber native, quote 15:45:18 UTC, M5 10/15/30 bullish anchor3577.211, akhir15:55/16:00/16:15. M15 baru bullish, akhir30/45/90=16:15/16:30/17:15 (90 overlap dikecualikan). M3 body sudah diselesaikan. M1 incumbent belum terkonfirmasi: tidak membuat hasil perbandingan fiktif.

## Rekap scope terpisah
| Scope | Benar / selesai | Berpasangan kandidat / incumbent |
|---|---:|---:|
| M1 fade issue-mid | 9/17 | 9/17 vs 7/17 |
| M2 opening body | 6/23 | 3/9 vs 5/9 |
| M3 opening body | 26/60 | 10/24 vs 4/24 |
| M3 standalone endpoint 15m | 3/6 | tidak tersedia |
| M5 opening 10m | 9/21 | 2/4 vs 1/4 |
| M5 opening 15m | 6/17 | 1/4 vs 1/4 |
| M5 opening 30m | 7/14 | 2/4 vs 0/4 |
| M15 opening body | 4/8 | 2/5 vs 3/5 |
| M15 durasi 30m / 45m / 90m | 1/4 / 1/3 / 0/1 | scope terpisah |
| M30 standalone | 0/2 | tidak tersedia |
| H1 standalone | 1/3 | tidak tersedia |

Belum ada model baru yang memenuhi target 57% dengan ukuran sampel, interval ketidakpastian, coverage dan pembandingan berpasangan yang dipersyaratkan. Jangan menyamakan statistik penelitian dengan probabilitas trading berikutnya. M5 standalone 14:10 tetap 1/1 per horizon dari satu origin, bukan tiga kesempatan independen. W1 belum dinilai tanpa kalender valid.

## Perubahan APK terpisah
- 77f3da32: buku receipt target M5 per origin/horizon, SQLite v3 migrasi, tick LIVE valid first touch, tanpa inferensi OHLC; unit 2/2.
- 95aa1bc9: panel sholawat dibagi dengan tekanan BUY/SELL timeframe aktif, normalisasi +DI/-DI, BUY+SELL=100%, tidak menampilkan angka untuk data tidak valid/stale. Bukan volume order flow atau probabilitas. Unit 3/3.
- Build #1125 (52988189419) sukses 2/2, index artifact18338214431 SHA256 9ae145fbc5b5e46acd69509cbd9b74d07bbcecaec6013fdfc1228cf8f09ca5c6: 587 indexed / 586 PASS / 1 skip / 0 failure. Emulator #1056 (52988189410) sementara 4/5 lulus; offline-main masih berjalan. Artifact actual-live 18339054863 SHA256 2d2682d64b36ca4fc29002043238f51a5de0ddc3670fbd4ca2930730b877c652 diverifikasi, dua marker LIVE_GATES_VERIFIED dan LIVE_ACCEPTANCE_VERIFIED. Tidak dianggap bukti akurasi prediksi. APK terbaru belum dinyatakan lulus keseluruhan.
- Pengujian lokal harness higher5, M3 durasi4, M5 standalone2: 11/11 lulus. Tidak ada perubahan signal gate.

# Audit ketahanan APK dan diagnostik lokal (target 3, 10)

## Penggunaan
Notifications → **AUDIT KETAHANAN APK 24 JAM** → MULAI AUDIT 24 JAM → konfirmasi.
Audit baru menggantikan hasil sebelumnya hanya setelah konfirmasi. Perbarui/stop melalui
dialog. Biarkan Background Monitoring mengikuti pengaturan Android yang sudah ada.
Fitur ini tidak mengubah keputusan perdagangan, probabilitas, forecast, feed, notifikasi,
aturan freshness 15 detik, atau background service admission. Tidak ada wakelock,
alarm, jaringan, sink eksternal, permission baru, atau data harga/stack/message dalam
rekaman audit. Audit tidak berjalan otomatis sebelum pengguna mengaktifkannya.

## Meter dan interpretasi
- Lama sesi dihitung dari elapsedRealtime, maksimal 24 jam; reboot atau urutan waktu
  tidak dapat dibuktikan menghentikan audit dengan status TERPUTUS. Boot count
  tidak tersedia + proses berubah juga dianggap tidak bisa dibuktikan.
- Interval teramati: hanya dua heartbeat satu instance service dengan gap maksimal 90s.
  Tidak mengekstrapolasi sebelum heartbeat pertama, sesudah terakhir, ketika force-stop,
  atau antara instance yang berbeda. Jika deadline disilang oleh dua heartbeat sah,
  credit berhenti tepat di deadline. Waktu tanpa bukti ditampilkan terpisah.
  Dua heartbeat bukan bukti kontinu; service dapat hidup saat pasar tutup.
- Heartbeat memakai scheduler 30 detik yang sudah tersedia; battery/PSS/Java heap/system
  low-memory diambil tiap sekitar 60 detik ketika opt-in, overhead fisik perlu diukur.
  Battery adalah perubahan persen seluruh perangkat (charging/full terpisah), bukan
  konsumsi khusus APK. PSS dan heap merupakan maksimum **sampel**, bukan maksimum absolut.
- Process/service interruption bukan bukti crash. Android API 30+ mencatat sebab exit
  yang dilaporkan OS dari 16 riwayat terakhir, dedup timestamp, hanya selama jendela audit:
  crash, ANR, lainnya; tidak mengklaim daftar lengkap dan tidak menyimpan trace.
  API lama tidak mengarang angka crash. OS history dapat terbatas, timestamp sama
  bisa tidak terbaca sebagai dua catatan. Trim/low-memory bukan bukti OOM;
  error pipeline tertangkap dan OOM tertangkap dicatat terpisah, tidak mengganti
  handler uncaught atau alur error aplikasi.
- Durasi pipeline service semua TF dan jalur independent fast network menggunakan
  monotonic timestamps yang sudah ada, hitung n/max/jumlah >500 ms (termasuk non-LIVE).
  Tidak mengarang p95 atau menggabungkan durasi dengan latensi jaringan.
- Observer LiveLatencyAudit hanya membaca hasil callback TTS yang telah divalidasi
  oleh audit asli (per lane; missing/expired/epoch mismatch tidak memiliki durasi).
  TTS start bukan suara terverifikasi terdengar. Ditampilkan count/max/missing;
  request dalam jendela audit, bukan data pasar palsu. NEWS, zona mandiri, D1 hourly dan
  fallback UI belum tercakup. Callback yang tidak terjadi karena force-stop bisa
  hilang; persist adalah checkpoint sekitar satu menit, bukan jurnal atomik semua event.
- Data tersimpan sebagai satu string fixed size pada SharedPreferences privat (tidak
  menyentuh SQLite/histori). Tidak ada laporan otomatis keluar perangkat.

## Pengujian
6 JVM tests mencakup audit start/stop tanpa mengarang cakupan, gaps/restart,
encode/decode fixed-size, deadline monotonic 24h simulated, reboot/interruption,
slow analysis dan genuine validated voice callback observer. Unit test bukan
bukti 24 jam Android. Android fixture
`com.xauusdpro99.monitoring.AppEnduranceDiagnosticsInstrumentTest`
menjalankan operasi start/heartbeat/summary/stop yang sama dengan dialog, resource
sampling Android aktual, duration fixture 600ms, non-LIVE, tanpa klaim 24 jam.
Jalankan sebelum langkah CI yang memerlukan akses LIVE. Bukti physical-device
baru setelah sesi 24 jam yang benar-benar terjadi dan cakupan data ditinjau.

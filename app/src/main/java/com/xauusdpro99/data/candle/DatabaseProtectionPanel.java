package com.xauusdpro99.data.candle;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Process;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-authorized local operations; no periodic heavyweight SQLite scans in LIVE path. */
public final class DatabaseProtectionPanel {
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private DatabaseProtectionPanel() {}

    public static void show(Activity activity) {
        if (RUNNING.get()) {
            Toast.makeText(activity,"Pemeriksaan atau cadangan SQLite sedang berjalan",Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("Perlindungan database SQLite")
                .setItems(new String[]{
                        "Periksa integritas database & cadangan",
                        "Buat cadangan lokal",
                        "Pulihkan candle native yang hilang"
                },(dialog,index)->{
                    if(index==0) run(activity,0);
                    else if(index==1) new AlertDialog.Builder(activity).setTitle("Cadangan lokal")
                            .setMessage("Cadangan dibuat di penyimpanan privat perangkat, bukan cloud. Pemeriksaan dapat memerlukan waktu; jalankan saat analisis tidak sibuk. Histori kandidat dan native tetap terpisah.")
                            .setPositiveButton("BUAT",(d,w)->run(activity,1)).setNegativeButton("BATAL",null).show();
                    else if(index==2) new AlertDialog.Builder(activity).setTitle("Pulihkan histori native?")
                            .setMessage("Hanya kunci candle BiQuote tertutup yang hilang dari database sehat yang ditambahkan setelah checksum diperiksa. Data yang sudah ada tidak ditimpa. Data kandidat tidak digunakan. Database rusak tidak diganti otomatis.")
                            .setPositiveButton("PULIHKAN",(d,w)->run(activity,2)).setNegativeButton("BATAL",null).show();
                }).setNegativeButton("TUTUP",null).show();
    }

    private static void run(Activity activity,int operation) {
        if(!RUNNING.compareAndSet(false,true)){
            Toast.makeText(activity,"Operasi SQLite lain sedang berjalan",Toast.LENGTH_LONG).show();
            return;
        }
        WeakReference<Activity> reference=new WeakReference<>(activity);
        Context context=activity.getApplicationContext();
        Toast.makeText(activity,"Operasi SQLite sedang berjalan di latar",Toast.LENGTH_LONG).show();
        try {
            new Thread(()->{
                String result;
                try {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                    if(operation==0) result=LocalDatabaseProtection.audit(context);
                    else if(operation==1) result=LocalDatabaseProtection.backup(context);
                    else result=LocalDatabaseProtection.recoverMissingNative(context);
                } catch(Exception failure) {
                    result="Operasi SQLite tidak selesai ("+failure.getClass().getSimpleName()+").";
                } finally { RUNNING.set(false); }
                Activity owner=reference.get();
                String report=result;
                if(owner!=null)owner.runOnUiThread(()->{
                    if(!owner.isFinishing()&&!owner.isDestroyed())
                        new AlertDialog.Builder(owner).setTitle("Perlindungan SQLite").setMessage(report)
                                .setPositiveButton("TUTUP",null).show();
                });
            },"database-protection").start();
        } catch(RuntimeException failure) {
            RUNNING.set(false);
            Toast.makeText(activity,"Tidak dapat menjalankan pemeriksaan SQLite",Toast.LENGTH_LONG).show();
        }
    }
}

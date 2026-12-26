package com.xauusdpro99.data.candle;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.system.Os;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.security.MessageDigest;

/**
 * Manual app-private integrity/backup/recovery actions. No live handle replacement,
 * no automatic corruption deletion, no candidate-to-native transfer.
 */
public final class LocalDatabaseProtection {
    static final String NATIVE_NAME = "biquote_ohlc.db";
    private static final String TABLE = "biquote_closed";
    private static final String NATIVE_FILE = "native-history.v1";
    private static final String[] NAMES = {"tf","ts","o","h","l","c","volume","ticks","received"};
    private static final String[] TYPES = {"TEXT","INTEGER","REAL","REAL","REAL","REAL","REAL","INTEGER","INTEGER"};
    private static final long MAX_PHYSICAL_BYTES = 128L * 1024L * 1024L;
    private static final long MAX_PHYSICAL_TOTAL = 384L * 1024L * 1024L;
    private static final long SPACE_MARGIN = 16L * 1024L * 1024L;
    private LocalDatabaseProtection() {}

    // Synchronized across Activity recreation and multiple callers; UI performs on a worker.
    public static synchronized String audit(Context context) {
        StringBuilder out = new StringBuilder("INTEGRITAS SQLITE — pemeriksaan internal\n");
        int checked = 0;
        for (String name : databases(context)) {
            File file = context.getDatabasePath(name);
            if (!file.isFile()) continue;
            checked++;
            try (SQLiteDatabase db = open(file, true)) {
                checkIntegrity(db);
                out.append(name).append(": OK\n");
            } catch (Exception failure) {
                out.append(name).append(": PERLU PEMERIKSAAN (").append(failure.getClass().getSimpleName()).append(")\n");
            }
        }
        if (checked == 0) out.append("Belum tersedia database untuk diperiksa.\n");
        try {
            File backup = new File(backupDir(context), NATIVE_FILE);
            if (backup.isFile()) {
                NativeHistoryBackupCodec.Summary summary = verify(backup, System.currentTimeMillis());
                out.append("Cadangan native: SHA-256 valid • ").append(summary.rows).append(" candle.\n");
            } else out.append("Cadangan native: belum tersedia.\n");
        } catch (Exception failure) {out.append("Cadangan native: tidak dapat diverifikasi.\n");}
        return out.append("\nTidak ada database yang diganti atau dihapus.").toString();
    }

    public static synchronized String backup(Context context) {
        StringBuilder out = new StringBuilder("CADANGAN SQLITE LOKAL\n");
        File dir;
        try { dir = backupDir(context); }
        catch (Exception failure) { return "Penyimpanan cadangan tidak tersedia."; }
        cleanupInterruptedStages(dir);
        try {
            NativeHistoryBackupCodec.Summary summary = backupNative(context.getDatabasePath(NATIVE_NAME),
                    new File(dir, NATIVE_FILE), System.currentTimeMillis());
            out.append("BiQuote native: ").append(summary.rows).append(" candle • checksum valid.\n");
        } catch (Exception failure) {
            out.append("BiQuote native: tidak diperbarui (").append(failure.getClass().getSimpleName())
                    .append("). Cadangan lama dipertahankan.\n");
        }
        for (String name : databases(context)) {
            if (NATIVE_NAME.equals(name)) continue; // same data has its own portable codec
            File source = context.getDatabasePath(name);
            if (!source.isFile()) continue;
            try {
                physicalSnapshot(source, new File(dir, name + ".snapshot"));
                out.append(name).append(": snapshot internal terverifikasi.\n");
            } catch (Exception failure) {
                out.append(name).append(": tidak dicadangkan (").append(failure.getClass().getSimpleName()).append(").\n");
            }
        }
        return out.append("\nSemua file tetap di perangkat. Pemulihan hanya untuk kunci candle native yang hilang; snapshot lainnya terpisah dan tidak dipasang otomatis.").toString();
    }

    public static synchronized String recoverMissingNative(Context context) {
        try {
            File from = new File(backupDir(context), NATIVE_FILE);
            RestoreResult result = restoreMissing(context.getDatabasePath(NATIVE_NAME), from, System.currentTimeMillis());
            return "PEMULIHAN HISTORI NATIVE\n" + result.inserted + " candle yang hilang ditambahkan.\n"
                    + result.existing + " kunci yang sudah ada dipertahankan tanpa perubahan.\n\n"
                    + "Tidak ada penggantian database, data kandidat, atau status LIVE buatan. Histori digunakan sesuai mekanisme refresh normal.";
        } catch (Exception failure) {
            return "Pemulihan ditolak (" + failure.getClass().getSimpleName() + "). Tidak ada baris cadangan yang diterapkan. Jangan hapus data aplikasi.";
        }
    }

    /** Same directory, bounded I/O, complete snapshot verified before atomic replacement of last good backup. */
    static NativeHistoryBackupCodec.Summary backupNative(File source, File destination, long now) throws Exception {
        if (!source.isFile()) throw new IOException("Database native tidak ada");
        File dir = destination.getParentFile();
        if (dir == null || !dir.isDirectory() || dir.getUsableSpace() < NativeHistoryBackupCodec.MAX_BYTES + SPACE_MARGIN)
            throw new IOException("Ruang cadangan tidak mencukupi");
        File stage = File.createTempFile("native-", ".tmp", dir);
        try {
            NativeHistoryBackupCodec.Summary written;
            try (SQLiteDatabase db = open(source, false)) {
                checkIntegrity(db);
                verifyNativeSchema(db);
                db.beginTransactionNonExclusive(); // one consistent read view, no application rows written
                try {
                    String order = "CASE tf";
                    for (CandleTimeframe tf : CandleTimeframe.values())
                        order += " WHEN '" + tf.name() + "' THEN " + tf.ordinal();
                    order += " ELSE 999 END, ts ASC";
                    try (Cursor rows = db.query(TABLE,NAMES,null,null,null,null,order);
                         FileOutputStream file = new FileOutputStream(stage);
                         BufferedOutputStream buffer = new BufferedOutputStream(file)) {
                        // Capture after acquiring the transaction so receipts from its committed snapshot cannot be in the future.
                        long capturedAt = Math.max(now, System.currentTimeMillis());
                        written = NativeHistoryBackupCodec.write(buffer, capturedAt, () -> rows.moveToNext() ? nativeRow(rows) : null);
                        buffer.flush();
                        file.getFD().sync();
                    }
                    db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
            }
            NativeHistoryBackupCodec.Summary validated = verify(stage, Math.max(now, System.currentTimeMillis()));
            if (validated.rows != written.rows || validated.capturedAt != written.capturedAt
                    || !MessageDigest.isEqual(validated.checksum,written.checksum))
                throw new IOException("Isi cadangan berubah");
            publish(stage, destination);
            return validated;
        } finally { if (stage.exists()) stage.delete(); }
    }

    static final class RestoreResult {
        final int inserted, existing;
        RestoreResult(int inserted,int existing) {this.inserted=inserted;this.existing=existing;}
    }

    /** Only insert absent keys. First validate before touching database, then revalidate stream inside transaction. */
    static RestoreResult restoreMissing(File destination, File backup, long now) throws Exception {
        NativeHistoryBackupCodec.Summary first = verify(backup, now);
        if (!destination.isFile()) throw new IOException("Database tujuan tidak tersedia");
        int[] counts = {0,0};
        try (SQLiteDatabase db = open(destination, false)) {
            checkIntegrity(db);
            verifyNativeSchema(db);
            db.beginTransactionNonExclusive();
            try {
                NativeHistoryBackupCodec.Summary restored;
                try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(backup))) {
                    restored = NativeHistoryBackupCodec.read(in, now, c -> {
                        ContentValues v = new ContentValues();
                        v.put("tf", c.timeframe.name());v.put("ts", c.openTimeMs);
                        v.put("o",c.open);v.put("h",c.high);v.put("l",c.low);v.put("c",c.close);
                        v.put("volume",c.volume);v.put("ticks",c.tickVolume);v.put("received",c.receivedAtMs);
                        long row = db.insertWithOnConflict(TABLE, null, v, SQLiteDatabase.CONFLICT_IGNORE);
                        if (row >= 0) counts[0]++;
                        else {
                            try (Cursor existing = db.query(TABLE,new String[]{"ts"},"tf=? AND ts=?",
                                    new String[]{c.timeframe.name(),Long.toString(c.openTimeMs)},null,null,null,"1")) {
                                if (!existing.moveToFirst()) throw new IOException("Baris pemulihan tidak diterima");
                                counts[1]++;
                            }
                        }
                    });
                }
                if (restored.rows != first.rows || restored.capturedAt != first.capturedAt
                        || !MessageDigest.isEqual(restored.checksum,first.checksum)
                        || counts[0] + counts[1] != first.rows) throw new IOException("Isi cadangan berubah");
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
        }
        return new RestoreResult(counts[0], counts[1]);
    }

    private static Candle nativeRow(Cursor rows) throws IOException {
        if (rows.getType(0) != Cursor.FIELD_TYPE_STRING || rows.getType(1) != Cursor.FIELD_TYPE_INTEGER
                || rows.getType(7) != Cursor.FIELD_TYPE_INTEGER || rows.getType(8) != Cursor.FIELD_TYPE_INTEGER)
            throw new IOException("Tipe kunci candle tidak valid");
        for (int i=2;i<=6;i++) if (rows.getType(i) != Cursor.FIELD_TYPE_FLOAT && rows.getType(i) != Cursor.FIELD_TYPE_INTEGER)
            throw new IOException("Tipe nilai candle tidak valid");
        CandleTimeframe tf;
        try {tf=CandleTimeframe.valueOf(rows.getString(0));}
        catch (IllegalArgumentException e) {throw new IOException("Timeframe tidak valid",e);}
        return new Candle("XAUUSD",tf,rows.getLong(1),rows.getDouble(2),rows.getDouble(3),rows.getDouble(4),
                rows.getDouble(5),rows.getDouble(6),rows.getLong(7),false,NativeHistoryBackupCodec.SQLITE_SOURCE,rows.getLong(8));
    }

    private static void verifyNativeSchema(SQLiteDatabase db) throws IOException {
        if (scalar(db,"PRAGMA user_version") != 1) throw new IOException("Versi skema native tidak didukung");
        try (Cursor c=db.rawQuery("PRAGMA table_info("+TABLE+")",null)) {
            int i=0;
            while(c.moveToNext()) {
                if (i>=NAMES.length || !NAMES[i].equals(c.getString(1)) || !TYPES[i].equalsIgnoreCase(c.getString(2))
                        || c.getInt(3)!=1 || c.getInt(5)!=(i<2?i+1:0))
                    throw new IOException("Skema candle native tidak cocok");
                i++;
            }
            if (i!=NAMES.length) throw new IOException("Skema candle native tidak lengkap");
        }
        try (Cursor c=db.rawQuery("SELECT name FROM sqlite_master WHERE type='trigger' AND tbl_name=?",new String[]{TABLE})) {
            if(c.moveToFirst()) throw new IOException("Trigger yang tidak dikenal");
        }
    }

    private static NativeHistoryBackupCodec.Summary verify(File file,long now) throws IOException {
        if(!file.isFile() || file.length()<=0 || file.length()>NativeHistoryBackupCodec.MAX_BYTES)
            throw new IOException("Cadangan tidak tersedia atau melampaui batas");
        try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(file))) {
            return NativeHistoryBackupCodec.read(in,now,null);
        }
    }

    // On Android SQLite older than 3.27, VACUUM INTO is not available; report it, never copy a live DB/WAL.
    static void physicalSnapshot(File source,File destination) throws Exception {
        File dir=destination.getParentFile();
        if(dir==null||!dir.isDirectory())throw new IOException("Lokasi cadangan tidak ada");
        File stage=File.createTempFile("physical-", ".tmp",dir);
        try {
            try(SQLiteDatabase db=open(source,false)) {
                checkIntegrity(db);
                long pages=scalar(db,"PRAGMA page_count"), size=scalar(db,"PRAGMA page_size");
                long bytes=Math.multiplyExact(pages,size);
                if(bytes<=0 || bytes>MAX_PHYSICAL_BYTES || existingSnapshotBytes(dir,destination)+bytes>MAX_PHYSICAL_TOTAL
                        || dir.getUsableSpace()<bytes+SPACE_MARGIN)throw new IOException("Batas penyimpanan cadangan");
                if(!supportsVacuumInto(db))throw new UnsupportedOperationException("SQLite lama");
                db.execSQL("VACUUM INTO ?",new Object[]{stage.getAbsolutePath()});
            }
            if(stage.length()<=0 || stage.length()>MAX_PHYSICAL_BYTES
                    || existingSnapshotBytes(dir,destination)+stage.length()>MAX_PHYSICAL_TOTAL)
                throw new IOException("Batas ukuran snapshot");
            try(SQLiteDatabase copy=open(stage,true)){checkIntegrity(copy);}
            try(FileOutputStream sync=new FileOutputStream(stage,true)){sync.getFD().sync();}
            publish(stage,destination);
        } finally {if(stage.exists())stage.delete();}
    }

    private static void cleanupInterruptedStages(File dir) {
        File[] files=dir.listFiles();
        if(files==null)return;
        for(File file:files)if(file.isFile() && (file.getName().startsWith("native-")||file.getName().startsWith("physical-"))
                && file.getName().endsWith(".tmp"))file.delete();
    }

    private static long existingSnapshotBytes(File dir,File except) throws IOException {
        long sum=0;
        File[] files=dir.listFiles();
        if(files==null)throw new IOException("Direktori cadangan tidak tersedia");
        for(File f:files)if(f.isFile() && f.getName().endsWith(".snapshot") && !f.equals(except))
            sum=Math.addExact(sum,f.length());
        return sum;
    }

    private static boolean supportsVacuumInto(SQLiteDatabase db) {
        try(Cursor c=db.rawQuery("SELECT sqlite_version()",null)) {
            if(!c.moveToFirst())return false;
            String[] a=c.getString(0).split("\\.");
            int major=Integer.parseInt(a[0]),minor=Integer.parseInt(a[1]);
            return major>3 || major==3 && minor>=27;
        }
    }

    private static SQLiteDatabase open(File file,boolean readOnly) {
        // Suppress the framework's default corruption handler that may DELETE a damaged DB.
        return SQLiteDatabase.openDatabase(file.getAbsolutePath(),null,
                (readOnly?SQLiteDatabase.OPEN_READONLY:SQLiteDatabase.OPEN_READWRITE)|SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                damaged -> {});
    }

    private static void checkIntegrity(SQLiteDatabase db) throws IOException {
        try(Cursor c=db.rawQuery("PRAGMA quick_check(20)",null)) {
            if(!c.moveToFirst()||!"ok".equalsIgnoreCase(c.getString(0))||c.moveToNext())
                throw new IOException("Integritas SQLite gagal");
        }
    }
    private static long scalar(SQLiteDatabase db,String sql)throws IOException {
        try(Cursor c=db.rawQuery(sql,null)){if(!c.moveToFirst())throw new IOException("SQLite tidak merespons");return c.getLong(0);}
    }
    private static void publish(File stage,File destination)throws Exception {
        // Both files are app-private and same-directory. POSIX rename is atomic; no delete-first.
        Os.rename(stage.getAbsolutePath(),destination.getAbsolutePath());
    }
    private static String[] databases(Context context) {
        String[] all=context.databaseList();
        if (all==null) return new String[0];
        // Actual app-owned database names only, not journal/WAL/SHM sidecars or arbitrary paths.
        return Arrays.stream(all).filter(n->n.matches("[A-Za-z0-9_-]+\\.db")).sorted().toArray(String[]::new);
    }
    private static File backupDir(Context context)throws IOException {
        // Excluded from Android cloud auto-backup, never exported/shared.
        File dir=new File(context.getNoBackupFilesDir(),"database-protection-v1");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Lokasi cadangan tidak tersedia");
        return dir;
    }
}

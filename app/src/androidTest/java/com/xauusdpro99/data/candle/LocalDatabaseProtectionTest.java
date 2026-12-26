package com.xauusdpro99.data.candle;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalDatabaseProtectionTest {
    private Context context(){return InstrumentationRegistry.getInstrumentation().getTargetContext();}
    private Candle bar(long ts,double close,long now) {
        return new Candle("XAUUSD",CandleTimeframe.M1,ts,2000,2010,1990,close,1,2,false,"BiQuote OHLC REST",now);
    }
    @Test public void nativeBackupRestorePreservesExistingKeysAndRejectsTampering()throws Exception {
        Context ctx=context();
        String source="native_backup_source_test.db",dest="native_backup_dest_test.db";
        ctx.deleteDatabase(source);ctx.deleteDatabase(dest);
        long now=System.currentTimeMillis(),start=now-now%60000L-180000L;
        File backup=File.createTempFile("native-fixture-", ".bak",ctx.getCacheDir());
        try {
            try(CandleStore db=new CandleStore(ctx,source)) {
                db.saveNative(CandleTimeframe.M1,Arrays.asList(bar(start,2001,now),bar(start+60000,2002,now)),now);
            }
            assertEquals(2,LocalDatabaseProtection.backupNative(ctx.getDatabasePath(source),backup,now).rows);
            try(CandleStore db=new CandleStore(ctx,dest)) {
                db.saveNative(CandleTimeframe.M1,Arrays.asList(bar(start,2009,now)),now);
            }
            LocalDatabaseProtection.RestoreResult restored=LocalDatabaseProtection.restoreMissing(ctx.getDatabasePath(dest),backup,System.currentTimeMillis());
            assertEquals(1,restored.inserted);assertEquals(1,restored.existing);
            try(CandleStore db=new CandleStore(ctx,dest)) {
                List<Candle> rows=db.loadNative(CandleTimeframe.M1,10,System.currentTimeMillis());
                assertEquals(2,rows.size());assertEquals(2009,rows.get(0).close,0);assertEquals(2002,rows.get(1).close,0);
                assertEquals(now,rows.get(1).receivedAtMs);
                CandleEngine engine=new CandleEngine(CandleTimeframe.M1);engine.restoreNativeHistory(rows,System.currentTimeMillis());
                assertEquals(CandleEngine.SourceStatus.STALE,engine.snapshot(System.currentTimeMillis()).sourceStatus);
                assertEquals(0L,engine.snapshot(System.currentTimeMillis()).lastResponseAtMs);
            }
            LocalDatabaseProtection.RestoreResult repeat=LocalDatabaseProtection.restoreMissing(ctx.getDatabasePath(dest),backup,System.currentTimeMillis());
            assertEquals(0,repeat.inserted);assertEquals(2,repeat.existing);
            // A truncated/tampered file must not produce any inserts into even an empty healthy database.
            ctx.deleteDatabase(dest);
            try(CandleStore db=new CandleStore(ctx,dest)){db.getWritableDatabase();}
            try(RandomAccessFile file=new RandomAccessFile(backup,"rw")){
                long last=file.length()-1;file.seek(last);int value=file.read();file.seek(last);file.write(value^1);
            }
            try{LocalDatabaseProtection.restoreMissing(ctx.getDatabasePath(dest),backup,System.currentTimeMillis());fail("tampered restore accepted");}
            catch(Exception expected){}
            try(CandleStore db=new CandleStore(ctx,dest)){assertTrue(db.loadNative(CandleTimeframe.M1,10,System.currentTimeMillis()).isEmpty());}
            android.util.Log.i("DatabaseProtection","NATIVE_BACKUP_MISSING_ONLY_SHA256_AND_STALE_VERIFIED");
        }finally{ctx.deleteDatabase(source);ctx.deleteDatabase(dest);backup.delete();}
    }

    @Test public void invalidSourceDoesNotReplaceLastGoodSnapshot()throws Exception {
        Context ctx=context();String source="native_backup_good_test.db";
        ctx.deleteDatabase(source);File backup=File.createTempFile("native-good-", ".bak",ctx.getCacheDir());
        File corrupt=File.createTempFile("native-corrupt-", ".db",ctx.getCacheDir());
        long now=System.currentTimeMillis(),start=now-now%60000L-120000L;
        try {
            try(CandleStore db=new CandleStore(ctx,source)){db.saveNative(CandleTimeframe.M1,Arrays.asList(bar(start,2001,now)),now);}
            LocalDatabaseProtection.backupNative(ctx.getDatabasePath(source),backup,now);
            byte[] before=Files.readAllBytes(backup.toPath());
            try(FileOutputStream o=new FileOutputStream(corrupt)){o.write(new byte[4096]);}
            try{LocalDatabaseProtection.backupNative(corrupt,backup,System.currentTimeMillis());fail("corrupt source accepted");}
            catch(Exception expected){}
            assertTrue("corrupt source must not be deleted by default Android handler",corrupt.isFile());
            assertArrayEquals(before,Files.readAllBytes(backup.toPath()));
            android.util.Log.i("DatabaseProtection","CORRUPTION_PRESERVES_DATABASE_AND_LAST_GOOD_BACKUP_VERIFIED");
        }finally{ctx.deleteDatabase(source);backup.delete();corrupt.delete();}
    }

    @Test public void ordinaryCandleStoreOpenPreservesCorruptNativeFileAndHealthyBackup()throws Exception {
        Context ctx=context();
        String good="native_startup_backup_fixture.db",bad="native_startup_corrupt_fixture.db";
        ctx.deleteDatabase(good);ctx.deleteDatabase(bad);
        File damaged=ctx.getDatabasePath(bad);
        File backup=File.createTempFile("native-startup-backup-", ".bak",ctx.getCacheDir());
        long now=System.currentTimeMillis(),start=now-now%60000L-120000L;
        // Only disposable fixtures are affected. Never corrupt actual user databases.
        try {
            try(CandleStore db=new CandleStore(ctx,good)){
                db.saveNative(CandleTimeframe.M1,Arrays.asList(bar(start,2001,now)),now);
            }
            LocalDatabaseProtection.backupNative(ctx.getDatabasePath(good),backup,now);
            byte[] lastGood=Files.readAllBytes(backup.toPath());
            byte[] bytes=new byte[4096];Arrays.fill(bytes,(byte)0x5A);
            try(FileOutputStream o=new FileOutputStream(damaged)){o.write(bytes);}
            for(int attempt=0;attempt<2;attempt++){
                try(CandleStore db=new CandleStore(ctx,bad)){
                    db.loadNative(CandleTimeframe.M1,10,System.currentTimeMillis());
                    fail("corrupt ordinary history open unexpectedly succeeded");
                }catch(android.database.sqlite.SQLiteException expected){}
                assertTrue("ordinary open must retain original database",damaged.isFile());
                assertArrayEquals(bytes,Files.readAllBytes(damaged.toPath()));
                assertArrayEquals(lastGood,Files.readAllBytes(backup.toPath()));
            }
            try(CandleStore db=new CandleStore(ctx,good)){
                assertEquals(1,db.loadNative(CandleTimeframe.M1,10,System.currentTimeMillis()).size());
            }
            android.util.Log.i("DatabaseProtection","NATIVE_NORMAL_OPEN_CORRUPTION_PRESERVED_VERIFIED");
        }finally{ctx.deleteDatabase(good);ctx.deleteDatabase(bad);backup.delete();}
    }

    @Test public void physicalSnapshotKeepsWalCommittedRowsWhenSupported()throws Exception {
        Context ctx=context();String name="physical_wal_backup_test.db";ctx.deleteDatabase(name);
        File snapshot=File.createTempFile("physical-wal-", ".snapshot",ctx.getCacheDir());
        try(SQLiteDatabase db=ctx.openOrCreateDatabase(name,Context.MODE_PRIVATE,null)){
            assertTrue(db.enableWriteAheadLogging());
            db.execSQL("CREATE TABLE fixture(id INTEGER PRIMARY KEY, value TEXT NOT NULL)");
            db.execSQL("INSERT INTO fixture VALUES(1,'committed')");
            boolean supported;
            try(Cursor c=db.rawQuery("SELECT sqlite_version()",null)){
                assertTrue(c.moveToFirst());String[] parts=c.getString(0).split("\\.");
                supported=Integer.parseInt(parts[0])>3 || Integer.parseInt(parts[0])==3 && Integer.parseInt(parts[1])>=27;
            }
            if(!supported){
                try{LocalDatabaseProtection.physicalSnapshot(ctx.getDatabasePath(name),snapshot);fail("unsupported accepted");}
                catch(UnsupportedOperationException expected){}
                assertEquals(0,snapshot.length());
                return;
            }
            LocalDatabaseProtection.physicalSnapshot(ctx.getDatabasePath(name),snapshot);
            db.execSQL("INSERT INTO fixture VALUES(2,'after snapshot')");
            try(SQLiteDatabase copy=SQLiteDatabase.openDatabase(snapshot.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
                Cursor c=copy.rawQuery("SELECT value FROM fixture ORDER BY id",null)){
                assertTrue(c.moveToFirst());assertEquals("committed",c.getString(0));assertFalse(c.moveToNext());
            }
            try(Cursor c=db.rawQuery("SELECT count(*) FROM fixture",null)){assertTrue(c.moveToFirst());assertEquals(2,c.getInt(0));}
            android.util.Log.i("DatabaseProtection","WAL_CONSISTENT_PRIVATE_SQLITE_SNAPSHOT_VERIFIED");
        }finally{ctx.deleteDatabase(name);snapshot.delete();}
    }
}

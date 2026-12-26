package com.xauusdpro99;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.zip.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AutomaticLocalHistoryTest {
    private static final long NOW=2000000000L;
    private static final String SRC=AutomaticLocalHistory.SOURCE;
    private static final double[] PRICES={10,13,9,12,11,14,10,13};
    private static final long BASE=1577836800L; // UTC aligned for all base frames
    private Context ctx(){return InstrumentationRegistry.getInstrumentation().getTargetContext();}

    private File bundle(boolean incomplete)throws IOException {
        File zip=File.createTempFile("seed-test-", ".zip",ctx().getCacheDir());
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){
            int[] frames={60,300,900,3600,14400,86400};
            for(int i=0;i<(incomplete?13:14);i++){
                int seconds=frames[i%6];int year=2020+i/6;long ts=BASE+(long)i*86400L;
                out.putNextEntry(new ZipEntry(seconds+"-"+year+".json.gz"));
                ByteArrayOutputStream member=new ByteArrayOutputStream();
                try(GZIPOutputStream gz=new GZIPOutputStream(member)){
                    String bar="[{\"ts\":"+ts+",\"o\":10,\"h\":13,\"l\":9,\"c\":12,\"ao\":11,\"ah\":14,\"al\":10,\"ac\":13}]";
                    gz.write(bar.getBytes(StandardCharsets.UTF_8));
                }
                out.write(member.toByteArray());out.closeEntry();
            }
        }
        return zip;
    }
    @Test public void automaticSeedReusesIdenticalRowsAcrossRestartAndProtectsOtherData() throws Exception {
        assertTrue(AutomaticLocalHistory.isOldArchiveName("HISTORI-XAUUSD-14-FILE-ANDROID(1).zip"));
        assertTrue(AutomaticLocalHistory.isOldArchiveName("HISTORI-XAUUSD-14-FILE-ANDROID.zip"));
        assertFalse(AutomaticLocalHistory.isOldArchiveName("xauusd-unverified.zip"));
        File zip=bundle(false);String digest=AutomaticLocalHistory.archiveDigest(zip);File file=File.createTempFile("seed-db-", ".sqlite",ctx().getCacheDir());
        try {
            try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,null)){
                LocalHistoryStaging.store(db,SRC,60,Collections.singletonList(new LocalHistoryCandidate.Bar(BASE,PRICES)));
                LocalHistoryStaging.store(db,"unrelated",60,Collections.singletonList(new LocalHistoryCandidate.Bar(BASE,PRICES)));
                db.execSQL("CREATE TABLE native_sentinel (v INTEGER)");
                db.execSQL("INSERT INTO native_sentinel VALUES (73)");
                AutomaticLocalHistory.Result r=AutomaticLocalHistory.stageAndMerge(ctx().getCacheDir(),db,zip,digest,14,NOW);
                assertFalse(r.alreadyStored);assertEquals(14,r.rawRows);assertEquals(14,r.stagedRows);
                assertEquals(Integer.valueOf(3),LocalHistoryCoverage.counts(db,SRC).get(60));
                assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"unrelated").get(60));
            }
            try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,null)){
                AutomaticLocalHistory.Result prior=AutomaticLocalHistory.priorReceipt(db,digest,14);
                assertNotNull(prior);assertTrue(prior.alreadyStored);
                // File no longer needed once receipt and rows persist.
                zip.delete();
                AutomaticLocalHistory.Result again=AutomaticLocalHistory.stageAndMerge(ctx().getCacheDir(),db,zip,digest,14,NOW);
                assertTrue(again.alreadyStored);
                try(android.database.Cursor c=db.rawQuery("SELECT v FROM native_sentinel",null)){
                    assertTrue(c.moveToFirst());assertEquals(73,c.getInt(0));
                }
                assertEquals(Integer.valueOf(3),LocalHistoryCoverage.counts(db,SRC).get(60));
            }
            android.util.Log.i("LocalHistoryAuto","AUTO_HISTORY_RECEIPT_RESTART_EXACT_REUSE_NATIVE_ISOLATION_VERIFIED");
        }finally{zip.delete();SQLiteDatabase.deleteDatabase(file);}
    }
    @Test public void bundledStreamIsVerifiedRestoredOnFreshDatabaseAndIdempotent() throws Exception {
        File zip=bundle(false),dbFile=File.createTempFile("bundled-seed-", ".sqlite",ctx().getCacheDir());
        String digest=AutomaticLocalHistory.archiveDigest(zip);
        try {
            assertFalse("Default test APK must not include the private archive",
                AutomaticLocalHistory.hasBundledArchive(ctx()));
            try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(dbFile,null)){
                db.execSQL("CREATE TABLE native_sentinel (v INTEGER)");
                db.execSQL("INSERT INTO native_sentinel VALUES (89)");
                try(InputStream in=new FileInputStream(zip)){
                    try {
                        AutomaticLocalHistory.stageBundledStream(ctx().getCacheDir(),db,in,
                            "bad-digest",14,NOW);
                        fail("Changed bundled input accepted");
                    }catch(IOException expected){}
                }
                assertNull(AutomaticLocalHistory.priorReceipt(db,digest,14));
                try(InputStream in=new FileInputStream(zip)){
                    AutomaticLocalHistory.Result r=AutomaticLocalHistory.stageBundledStream(
                        ctx().getCacheDir(),db,in,digest,14,NOW);
                    assertFalse(r.alreadyStored);assertEquals(14,r.rawRows);assertEquals(14,r.stagedRows);
                }
                try(InputStream neverRead=new InputStream(){
                    @Override public int read() throws IOException {throw new IOException("Receipt must avoid re-reading ZIP");}
                }){
                    assertTrue(AutomaticLocalHistory.stageBundledStream(ctx().getCacheDir(),db,
                        neverRead,digest,14,NOW).alreadyStored);
                }
                try(android.database.Cursor c=db.rawQuery("SELECT v FROM native_sentinel",null)){
                    assertTrue(c.moveToFirst());assertEquals(89,c.getInt(0));
                }
            }
            // Emulate a fresh app database after reinstall; not a real uninstall.
            assertTrue(SQLiteDatabase.deleteDatabase(dbFile));
            try(SQLiteDatabase fresh=SQLiteDatabase.openOrCreateDatabase(dbFile,null);
                InputStream in=new FileInputStream(zip)){
                AutomaticLocalHistory.Result r=AutomaticLocalHistory.stageBundledStream(
                    ctx().getCacheDir(),fresh,in,digest,14,NOW);
                assertFalse(r.alreadyStored);assertEquals(14,r.rawRows);
                assertEquals(Integer.valueOf(3),LocalHistoryCoverage.counts(fresh,SRC).get(60));
            }
            android.util.Log.i("LocalHistoryAuto","BUNDLED_HISTORY_VERIFIED_FRESH_DATABASE_IDEMPOTENT");
        }finally{zip.delete();SQLiteDatabase.deleteDatabase(dbFile);}
    }
    @Test public void conflictOrIncompleteBundleNeverChangesExistingStaging() throws Exception {
        File zip=bundle(false),bad=bundle(true);
        File file=File.createTempFile("seed-conflict-", ".sqlite",ctx().getCacheDir());
        try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,null)){
            double[] conflict={20,23,19,22,21,24,20,23};
            LocalHistoryStaging.store(db,SRC,60,Collections.singletonList(new LocalHistoryCandidate.Bar(BASE,conflict)));
            try{
                AutomaticLocalHistory.stageAndMerge(ctx().getCacheDir(),db,zip,"not-matching",14,NOW);
                fail("Incorrect digest accepted");
            }catch(IOException expected){}
            for(File f:new File[]{zip,bad}){
                String digest=AutomaticLocalHistory.archiveDigest(f);
                try {
                    AutomaticLocalHistory.stageAndMerge(ctx().getCacheDir(),db,f,digest,14,NOW);
                    fail("Conflict or incomplete ZIP accepted");
                }catch(IOException expected){}
                assertNull(AutomaticLocalHistory.priorReceipt(db,digest,14));
                assertEquals(1,LocalHistoryCoverage.cappedTotal(LocalHistoryCoverage.counts(db,SRC)));
                assertEquals(20,LocalHistoryReadback.read(db,SRC,60,300).get(0).price(0),0);
            }
            android.util.Log.i("LocalHistoryAuto","AUTO_HISTORY_CONFLICT_AND_INCOMPLETE_ATOMIC_ROLLBACK_VERIFIED");
        }finally{zip.delete();bad.delete();SQLiteDatabase.deleteDatabase(file);}
    }
}

package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalHistoryImportTest {
    private InputStream gzip(String s) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(GZIPOutputStream z=new GZIPOutputStream(out)){z.write(s.getBytes(StandardCharsets.UTF_8));}
        return new ByteArrayInputStream(out.toByteArray());
    }
    private String bar(long ts) {
        return "{\"ts\":"+ts+",\"o\":10,\"h\":13,\"l\":9,\"c\":12,\"ao\":11,\"ah\":14,\"al\":10,\"ac\":13}";
    }
    @Test public void validImportAndInvalidBatchIsolation() throws IOException {
        SQLiteDatabase db=SQLiteDatabase.create(null);
        try {
            assertEquals(1,LocalHistoryImport.importFile(db,gzip("["+bar(120)+"]"),"test",60,180));
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(60));
            try {
                LocalHistoryImport.importFile(db,gzip("["+bar(180)+","+bar(240)+"]"),"test",60,240);
                fail("Unclosed candle must reject batch");
            } catch(IOException expected) {}
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(60));
            assertEquals(1,LocalHistoryCoverage.cappedTotal(LocalHistoryCoverage.counts(db,"test")));
        } finally {db.close();}
    }

    @Test public void importAutomaticallyStagesCompleteDerivedBuckets() throws IOException {
        SQLiteDatabase db=SQLiteDatabase.create(null);
        try {
            StringBuilder json=new StringBuilder("[");
            for(int i=0;i<6;i++){
                if(i>0)json.append(",");
                json.append(bar(360L+i*60L));
            }
            json.append("]");
            assertEquals(6,LocalHistoryImport.importFile(db,gzip(json.toString()),"test",60,720));
            java.util.Map<Integer,Integer> counts=LocalHistoryCoverage.counts(db,"test");
            assertEquals(Integer.valueOf(6),counts.get(60));
            assertEquals(Integer.valueOf(3),counts.get(120));
            assertEquals(Integer.valueOf(2),counts.get(180));
            assertEquals(11,LocalHistoryCoverage.cappedTotal(counts));
        } finally {db.close();}
    }
    @Test public void derivedConflictRollsBackEntireImport() throws IOException {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            double[] prices={10,13,9,12,11,14,10,13};
            LocalHistoryStaging.store(db,"test",120,java.util.Collections.singletonList(
                new LocalHistoryCandidate.Bar(360,prices)));
            try {
                LocalHistoryImport.importFile(db,gzip("["+bar(360)+","+bar(420)+","+bar(480)+"]"),"test",60,540);
                fail("Conflicting derived candle must reject entire import");
            } catch(android.database.sqlite.SQLiteConstraintException expected) {}
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(60));
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(120));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(180));
        }
    }

    @Test public void splitFilesCompletePreviouslyPartialBuckets() throws IOException {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(360)+"]"),"test",60,540);
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(120));
            LocalHistoryImport.importFile(db,gzip("["+bar(420)+","+bar(480)+"]"),"test",60,540);
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(120));
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(180));
            assertEquals(360L,LocalHistoryReadback.read(db,"test",180,300).get(0).timestamp);
        }
    }
    @Test public void repeatedAndOverlappingFilesRejectAtomically() throws IOException {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(360)+","+bar(420)+"]"),"test",60,600);
            for(String json:new String[]{"["+bar(360)+","+bar(420)+"]","["+bar(420)+","+bar(480)+"]"}) {
                try {LocalHistoryImport.importFile(db,gzip(json),"test",60,600); fail("Expected overlap rejection");}
                catch(android.database.sqlite.SQLiteConstraintException expected) {}
                assertEquals(Integer.valueOf(2),LocalHistoryCoverage.counts(db,"test").get(60));
                assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(120));
                assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(180));
            }
        }
    }
    @Test public void corruptedGzipPreservesStaging() throws IOException {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(360)+"]"),"test",60,600);
            try {LocalHistoryImport.importFile(db,new ByteArrayInputStream(new byte[]{1,2,3}),"test",60,600);fail("Expected corrupt gzip rejection");}
            catch(IOException expected) {}
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(60));
        }
    }
    @Test public void differentSourcesNeverCompleteEachOthersBuckets() throws IOException {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(360)+"]"),"a",60,600);
            LocalHistoryImport.importFile(db,gzip("["+bar(420)+","+bar(480)+"]"),"b",60,600);
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"a").get(180));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"b").get(180));
        }
    }

    private String series(long start,int count,int seconds) {
        StringBuilder json=new StringBuilder("[");
        for(int i=0;i<count;i++){
            if(i>0) json.append(',');
            json.append(bar(start+(long)i*seconds));
        }
        return json.append(']').toString();
    }
    @Test public void streamingBatchBoundaryRetainsAllDerivedCandles() throws IOException {
        int n=LocalHistoryImport.BATCH_SIZE*2+5;
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            assertEquals(n,LocalHistoryImport.importFile(db,gzip(series(360,n,60)),"test",60,360L+n*60L));
            java.util.Map<Integer,Integer> counts=LocalHistoryCoverage.counts(db,"test");
            assertEquals(Integer.valueOf(n),counts.get(60));
            assertEquals(Integer.valueOf(n/2),counts.get(120));
            assertEquals(Integer.valueOf(n/3),counts.get(180));
            for(int tf:new int[]{60,120,180}) {
                java.util.List<LocalHistoryCandidate.Bar> read=LocalHistoryReadback.read(db,"test",tf,300);
                assertEquals(300,read.size());
                for(int i=1;i<read.size();i++) assertEquals((long)tf,read.get(i).timestamp-read.get(i-1).timestamp);
                for(LocalHistoryCandidate.Bar b:read) {
                    double[] expected={10,13,9,12,11,14,10,13};
                    for(int i=0;i<8;i++) assertEquals(expected[i],b.price(i),0);
                }
            }
        }
    }
    @Test public void malformedLateRecordRollsBackEarlierChunks() throws IOException {
        int n=LocalHistoryImport.BATCH_SIZE+5;
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(60)+"]"),"test",60,180);
            String json=series(360,n,60);
            String bad=bar(360L+n*60L).replace("\"ac\":13","\"ac\":0");
            assertTrue("Fixture must contain invalid ask close",bad.contains("\"ac\":0"));
            json=json.substring(0,json.length()-1)+","+bad+"]";
            try {
                LocalHistoryImport.importFile(db,gzip(json),"test",60,360L+(n+1L)*60);
                fail("Invalid late record accepted");
            } catch(IOException expected) {}
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(60));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(120));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(180));
            assertEquals(60L,LocalHistoryReadback.read(db,"test",60,300).get(0).timestamp);
        }
    }
    @Test public void lateDatabaseConflictRollsBackEarlierChunks() throws IOException {
        int n=LocalHistoryImport.BATCH_SIZE+9;
        long conflict=360L+(n-1L)*60;
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryStaging.store(db,"test",60,java.util.Collections.singletonList(
                new LocalHistoryCandidate.Bar(conflict,new double[]{10,13,9,12,11,14,10,13})));
            try {
                LocalHistoryImport.importFile(db,gzip(series(360,n,60)),"test",60,360L+n*60L);
                fail("Late duplicate accepted");
            } catch(android.database.sqlite.SQLiteConstraintException expected) {}
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(60));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(120));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(180));
            assertEquals(conflict,LocalHistoryReadback.read(db,"test",60,300).get(0).timestamp);
        }
    }
    @Test public void damagedGzipTrailerRollsBackStagedChunks() throws IOException {
        int n=LocalHistoryImport.BATCH_SIZE+13;
        byte[] compressed;
        try(InputStream input=gzip(series(360,n,60))) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buffer=new byte[8192]; int k;
            while((k=input.read(buffer))!=-1)out.write(buffer,0,k);
            compressed=out.toByteArray();
        }
        compressed[compressed.length-8]^=1;
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(60)+"]"),"test",60,180);
            try {
                LocalHistoryImport.importFile(db,new ByteArrayInputStream(compressed),"test",60,360L+n*60L);
                fail("Corrupt CRC accepted");
            } catch(IOException expected) {}
            assertEquals(Integer.valueOf(1),LocalHistoryCoverage.counts(db,"test").get(60));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(120));
            assertEquals(Integer.valueOf(0),LocalHistoryCoverage.counts(db,"test").get(180));
        }
    }
    @Test public void realisticSizedM1FixtureImportsAndReopens() throws IOException {
        int n=325659;
        File dir=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        File data=File.createTempFile("history-large-", ".json.gz",dir);
        File dbFile=File.createTempFile("history-large-", ".db",dir);
        long started=android.os.SystemClock.elapsedRealtime();
        try {
            try(Writer writer=new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(new FileOutputStream(data)),StandardCharsets.UTF_8))) {
                writer.write("[");
                for(int i=0;i<n;i++){
                    if(i>0)writer.write(",");
                    writer.write(bar(360L+i*60L));
                }
                writer.write("]");
            }
            try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(dbFile,null);
                InputStream input=new FileInputStream(data)) {
                assertEquals(n,LocalHistoryImport.importFile(db,input,"large-fixture",60,360L+n*60L));
            }
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(dbFile.getPath(),null,SQLiteDatabase.OPEN_READONLY)){
                java.util.Map<Integer,Integer> counts=LocalHistoryCoverage.counts(db,"large-fixture");
                assertEquals(Integer.valueOf(n),counts.get(60));
                assertEquals(Integer.valueOf(n/2),counts.get(120));
                assertEquals(Integer.valueOf(n/3),counts.get(180));
                assertEquals(900,LocalHistoryCoverage.cappedTotal(counts));
                assertEquals(0,LocalHistoryCoverage.cappedTotal(LocalHistoryCoverage.counts(db,"other")));
                java.util.List<LocalHistoryCandidate.Bar> tail=LocalHistoryReadback.read(db,"large-fixture",60,300);
                assertEquals(300,tail.size());
                assertEquals(360L+(n-1L)*60,tail.get(299).timestamp);
                for(int i=0;i<8;i++)assertEquals(new double[]{10,13,9,12,11,14,10,13}[i],tail.get(299).price(i),0);
            }
            android.util.Log.i("LocalHistoryFixture","LARGE_M1_FIXTURE_VERIFIED count="+n+" elapsedMs="+(android.os.SystemClock.elapsedRealtime()-started)+" compressedBytes="+data.length()+" dbBytes="+dbFile.length()+" NOT_ACTUAL_MARKET_DATA");
        } finally {data.delete();SQLiteDatabase.deleteDatabase(dbFile);}
    }

    @Test public void m15AndH4SplitFilesCompleteOnlySameBucket() throws IOException {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            LocalHistoryImport.importFile(db,gzip("["+bar(8100)+"]"),"test",900,10800);
            LocalHistoryImport.importFile(db,gzip("["+bar(7200)+"]"),"test",900,10800);
            assertEquals(7200L,LocalHistoryReadback.read(db,"test",1800,300).get(0).timestamp);
            // Two separate H4 files, deliberately imported newest first.
            LocalHistoryImport.importFile(db,gzip("["+bar(57600)+","+bar(72000)+"]"),"test",14400,86400);
            LocalHistoryImport.importFile(db,gzip("["+bar(43200)+"]"),"test",14400,86400);
            assertEquals(43200L,LocalHistoryReadback.read(db,"test",43200,300).get(0).timestamp);
            assertEquals(57600L,LocalHistoryReadback.read(db,"test",28800,300).get(0).timestamp);
        }
    }
    @Test public void auditTsvReportsBoundedCountsAndIsolatedTimestampRange() {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            String empty=LocalHistoryCoverage.auditTsv(db,"candidate");
            assertEquals(14,empty.split("\n").length);
            assertTrue(empty.contains("candidate\tW1\t604800\t0\t0\t300\t\t\tCANDIDATE_ONLY"));
            java.util.List<LocalHistoryCandidate.Bar> bars=new java.util.ArrayList<>();
            for(int i=1;i<=301;i++) bars.add(new LocalHistoryCandidate.Bar(i*60L,new double[]{10,13,9,12,11,14,10,13}));
            LocalHistoryStaging.store(db,"candidate",60,bars);
            LocalHistoryStaging.store(db,"other",60,java.util.Collections.singletonList(new LocalHistoryCandidate.Bar(60000L,new double[]{10,13,9,12,11,14,10,13})));
            String report=LocalHistoryCoverage.auditTsv(db,"candidate");
            assertTrue(report.contains("candidate\tM1\t60\t301\t300\t0\t60\t18060\tCANDIDATE_ONLY"));
            assertTrue(report.contains("candidate\tTOTAL\t\t301\t300\t3300\t\t\tCANDIDATE_COUNT_NOT_MET"));
            assertFalse(report.contains("other"));
            assertFalse(report.contains("60000\t"));
            assertEquals(14,report.split("\n").length);
        }
    }
}

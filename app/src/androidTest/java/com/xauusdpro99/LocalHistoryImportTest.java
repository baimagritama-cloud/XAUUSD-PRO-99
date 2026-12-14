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
}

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
}

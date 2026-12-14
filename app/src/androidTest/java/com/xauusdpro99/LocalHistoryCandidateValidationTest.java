package com.xauusdpro99;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalHistoryCandidateValidationTest {
    private static final String BAR="{\"ts\":360,\"o\":10,\"h\":12,\"l\":9,\"c\":11,\"ao\":11,\"ah\":13,\"al\":10,\"ac\":12}";
    private static InputStream gzip(String json) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(GZIPOutputStream out=new GZIPOutputStream(bytes)){out.write(json.getBytes(StandardCharsets.UTF_8));}
        return new ByteArrayInputStream(bytes.toByteArray());
    }
    private static void rejects(String json) throws IOException {
        try { LocalHistoryCandidate.read(gzip(json),60,420); fail("Invalid candidate accepted"); }
        catch(IOException expected) { }
    }
    @Test public void rejectsDuplicateTimestampField() throws IOException {rejects("["+BAR.replace("\"ts\":360","\"ts\":360,\"ts\":360")+"]");}
    @Test public void rejectsDuplicatePriceField() throws IOException {rejects("["+BAR.replace("\"o\":10","\"o\":10,\"o\":10")+"]");}
    @Test public void rejectsMissingAskClose() throws IOException {rejects("["+BAR.replace(",\"ac\":12","")+"]");}
    @Test public void rejectsNegativePrice() throws IOException {rejects("["+BAR.replace("\"o\":10","\"o\":-10")+"]");}
    @Test public void rejectsInvalidBidGeometry() throws IOException {rejects("["+BAR.replace("\"h\":12","\"h\":9")+"]");}
    @Test public void rejectsInvalidAskGeometry() throws IOException {rejects("["+BAR.replace("\"al\":10","\"al\":13")+"]");}
    @Test public void rejectsMisalignedTimestamp() throws IOException {rejects("["+BAR.replace("360","361")+"]");}
    @Test public void rejectsRepeatedBar() throws IOException {rejects("["+BAR+","+BAR+"]");}
    @Test public void rejectsEmptyArray() throws IOException {rejects("[]");}
    @Test public void rejectsTrailingDocument() throws IOException {rejects("["+BAR+"] []");}
}

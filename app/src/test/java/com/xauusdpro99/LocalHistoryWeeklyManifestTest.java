package com.xauusdpro99;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static org.junit.Assert.*;

public class LocalHistoryWeeklyManifestTest {
    private static final long WEEK=1767484800L;
    private static final String HEADER="XAUUSD_WEEKLY_CANDIDATE_V1\nsource\tEVTradeLabs-local\nreference\tTEST FIXTURE ONLY\nweek_start_utc_epoch_s\tday_open_utc_epoch_s\n";
    private static String row(long w,long d){return w+"\t"+d+"\n";}
    private static LocalHistoryWeeklyManifest read(String s)throws IOException{
        return LocalHistoryWeeklyManifest.read(new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)));
    }
    private static void reject(String s)throws IOException{
        try {read(s);fail("Invalid schedule accepted");}catch(IOException expected){}
    }
    @Test public void exactBytesDigestAndImmutableSchedule()throws Exception{
        String data=HEADER+row(WEEK,WEEK)+row(WEEK,WEEK+172800);
        LocalHistoryWeeklyManifest m=read(data);
        assertEquals("EVTradeLabs-local",m.source);
        assertEquals("TEST FIXTURE ONLY",m.reference);
        assertEquals(Arrays.asList(WEEK,WEEK+172800),m.weeks.get(WEEK));
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex=new StringBuilder();
        for(byte b:hash)hex.append(String.format(Locale.ROOT,"%02x",b&255));
        assertEquals(hex.toString(),m.sha256);
        assertNotEquals(m.sha256,read(data.replace("TEST FIXTURE ONLY","OTHER FIXTURE")).sha256);
        try{m.weeks.get(WEEK).clear();fail("Mutable day list");}catch(UnsupportedOperationException expected){}
        try{m.weeks.clear();fail("Mutable schedule");}catch(UnsupportedOperationException expected){}
    }
    @Test public void rejectsMissingReferenceAndUnknownFormat()throws Exception{
        reject(HEADER.replace("reference\tTEST FIXTURE ONLY\n","")+row(WEEK,WEEK));
        reject(HEADER.replace("XAUUSD_WEEKLY_CANDIDATE_V1","UNKNOWN")+row(WEEK,WEEK));
        reject(HEADER.replace("TEST FIXTURE ONLY"," ")+row(WEEK,WEEK));
    }
    @Test public void rejectsDuplicateUnorderedAndMisalignedDays()throws Exception{
        reject(HEADER+row(WEEK,WEEK)+row(WEEK,WEEK));
        reject(HEADER+row(WEEK,WEEK+86400)+row(WEEK,WEEK));
        reject(HEADER+row(WEEK,WEEK+1));
        reject(HEADER+row(WEEK,WEEK+604800));
    }
    @Test public void rejectsOverlappingAndInconsistentWeekAnchors()throws Exception{
        reject(HEADER+row(WEEK,WEEK)+row(WEEK+86400,WEEK+86400));
        reject(HEADER+row(WEEK,WEEK)+row(WEEK+691200,WEEK+691200));
        reject(HEADER+row(WEEK+1,WEEK+86400));
    }
    @Test public void rejectsEmptyAndOversizedManifest()throws Exception{
        reject(HEADER);
        byte[] huge=new byte[512*1024+1];Arrays.fill(huge,(byte)'a');
        try{LocalHistoryWeeklyManifest.read(new ByteArrayInputStream(huge));fail("Oversized accepted");}catch(IOException expected){}
    }
    @Test public void unexpectedDailyBarCannotBeSilentlyDiscarded(){
        SortedMap<Long,List<Long>> schedule=new TreeMap<>();
        schedule.put(WEEK,Arrays.asList(WEEK,WEEK+172800));
        List<LocalHistoryCandidate.Bar> bars=new ArrayList<>();
        for(int i=0;i<3;i++)bars.add(new LocalHistoryCandidate.Bar(WEEK+i*86400,new double[]{10,13,9,12,11,14,10,13}));
        assertTrue(LocalHistoryWeekly.aggregate(bars,schedule,WEEK+604800).isEmpty());
    }
}

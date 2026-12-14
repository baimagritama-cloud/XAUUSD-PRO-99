package com.xauusdpro99;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class LocalHistoryWeeklyProvenanceTest {
    private static final long WEEK=1767484800L;
    private static final String SOURCE="fixture";
    private static LocalHistoryWeeklyManifest manifest()throws IOException{
        String text="XAUUSD_WEEKLY_CANDIDATE_V1\nsource\tfixture\nreference\tSYNTHETIC TEST ONLY\nweek_start_utc_epoch_s\tday_open_utc_epoch_s\n"+WEEK+"\t"+WEEK+"\n"+WEEK+"\t"+(WEEK+86400)+"\n";
        return LocalHistoryWeeklyManifest.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
    private static LocalHistoryCandidate.Bar bar(long ts,double n){
        return new LocalHistoryCandidate.Bar(ts,new double[]{n,n+2,n-1,n+1,n+1,n+3,n,n+2});
    }
    @Test public void stagedWeeklyHasExactBidAskAndUnverifiedProvenance()throws IOException{
        LocalHistoryWeeklyManifest m=manifest();
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            LocalHistoryStaging.store(db,SOURCE,86400,Arrays.asList(bar(WEEK,10),bar(WEEK+86400,15)));
            assertEquals(1,LocalHistoryWeeklyStaging.stageDeclaredCalendar(db,SOURCE,m,WEEK+604800));
            List<LocalHistoryCandidate.Bar> result=LocalHistoryReadback.read(db,SOURCE,604800,300);
            assertEquals(1,result.size());assertEquals(WEEK,result.get(0).timestamp);
            double[] expected={10,17,9,16,11,18,10,17};
            for(int i=0;i<8;i++)assertEquals(expected[i],result.get(0).price(i),0);
            try(Cursor row=db.rawQuery("SELECT manifest_sha256,declared_reference,expected_days,status FROM local_history_weekly_provenance WHERE source=? AND ts=?",new String[]{SOURCE,Long.toString(WEEK)})){
                assertEquals(1,row.getCount());assertTrue(row.moveToFirst());
                assertEquals(m.sha256,row.getString(0));assertEquals(m.reference,row.getString(1));
                assertEquals(2,row.getInt(2));assertEquals("DECLARED_NOT_PROVIDER_VERIFIED",row.getString(3));
            }
        }
    }
    @Test public void incompleteOpenAndDifferentSourceWeeksDoNotStage()throws IOException{
        LocalHistoryWeeklyManifest m=manifest();
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            LocalHistoryStaging.store(db,SOURCE,86400,Collections.singletonList(bar(WEEK,10)));
            LocalHistoryStaging.store(db,"other",86400,Collections.singletonList(bar(WEEK+86400,15)));
            assertEquals(0,LocalHistoryWeeklyStaging.stageDeclaredCalendar(db,SOURCE,m,WEEK+604800));
            LocalHistoryStaging.store(db,SOURCE,86400,Collections.singletonList(bar(WEEK+86400,15)));
            assertEquals(0,LocalHistoryWeeklyStaging.stageDeclaredCalendar(db,SOURCE,m,WEEK+604799));
            try{LocalHistoryWeeklyStaging.stageDeclaredCalendar(db,"other",m,WEEK+604800);fail("Wrong source accepted");}catch(IllegalArgumentException expected){}
            assertTrue(LocalHistoryReadback.read(db,SOURCE,604800,300).isEmpty());
            assertTrue(LocalHistoryReadback.read(db,"other",604800,300).isEmpty());
        }
    }
    @Test public void provenanceConflictRollsBackNewWeeklyCandle()throws IOException{
        LocalHistoryWeeklyManifest m=manifest();
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            LocalHistoryStaging.store(db,SOURCE,86400,Arrays.asList(bar(WEEK,10),bar(WEEK+86400,15)));
            db.execSQL("CREATE TABLE local_history_weekly_provenance (source TEXT NOT NULL,ts INTEGER NOT NULL,manifest_sha256 TEXT NOT NULL,declared_reference TEXT NOT NULL,expected_days INTEGER NOT NULL,status TEXT NOT NULL,PRIMARY KEY(source,ts))");
            db.execSQL("INSERT INTO local_history_weekly_provenance VALUES(?,?,?,?,?,?)",new Object[]{SOURCE,WEEK,"prior","prior",2,"prior"});
            try {LocalHistoryWeeklyStaging.stageDeclaredCalendar(db,SOURCE,m,WEEK+604800);fail("Conflict accepted");}
            catch(android.database.sqlite.SQLiteConstraintException expected){}
            assertTrue(LocalHistoryReadback.read(db,SOURCE,604800,300).isEmpty());
            assertEquals(2,LocalHistoryReadback.read(db,SOURCE,86400,300).size());
            try(Cursor row=db.rawQuery("SELECT manifest_sha256 FROM local_history_weekly_provenance",null)){
                assertEquals(1,row.getCount());assertTrue(row.moveToFirst());assertEquals("prior",row.getString(0));
            }
        }
    }
}

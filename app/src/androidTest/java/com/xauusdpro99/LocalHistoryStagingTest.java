package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalHistoryStagingTest {
    private LocalHistoryCandidate.Bar bar(long t) {
        return new LocalHistoryCandidate.Bar(t,new double[]{10,13,9,12,11,14,10,13});
    }
    @Test public void duplicateRollsBackEntireBatch() {
        SQLiteDatabase db=SQLiteDatabase.create(null);
        try {
            LocalHistoryStaging.store(db,"test",60,Collections.singletonList(bar(120)));
            try {
                LocalHistoryStaging.store(db,"test",60,Arrays.asList(bar(180),bar(120)));
                fail("Expected duplicate rejection");
            } catch(android.database.sqlite.SQLiteConstraintException expected) {}
            try(Cursor c=db.rawQuery("SELECT ts FROM local_history_candidate",null)) {
                assertEquals(1,c.getCount()); assertTrue(c.moveToFirst()); assertEquals(120,c.getLong(0));
            }
        } finally {db.close();}
    }
}

package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Map;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalHistoryEmptyCoverageTest {
    @Test public void emptyDatabaseReportsAllTwelveTimeframes() {
        try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
            Map<Integer,Integer> counts = LocalHistoryCoverage.counts(db,"candidate");
            assertEquals(12,counts.size());
            for(int tf:LocalHistoryCoverage.TIMEFRAMES)
                assertEquals(Integer.valueOf(0),counts.get(tf));
            assertEquals(0,LocalHistoryCoverage.cappedTotal(counts));
            for(int tf:LocalHistoryCoverage.TIMEFRAMES)
                assertTrue(LocalHistoryReadback.read(db,"candidate",tf,300).isEmpty());
        }
    }
}

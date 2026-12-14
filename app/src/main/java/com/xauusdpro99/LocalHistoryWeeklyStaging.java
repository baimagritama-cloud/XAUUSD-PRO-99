package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** Stage weekly candidates only with caller-supplied verified session dates. */
public final class LocalHistoryWeeklyStaging {
    private LocalHistoryWeeklyStaging() {}
    public static int stage(SQLiteDatabase db,String source,List<LocalHistoryCandidate.Bar> daily,
            SortedMap<Long,List<Long>> expectedWeeks,long closedBefore) {
        List<LocalHistoryCandidate.Bar> weekly=LocalHistoryWeekly.aggregate(daily,expectedWeeks,closedBefore);
        if(!weekly.isEmpty()) LocalHistoryStaging.store(db,source,604800,weekly);
        return weekly.size();
    }
}

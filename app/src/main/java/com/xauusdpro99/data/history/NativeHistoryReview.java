package com.xauusdpro99.data.history;
import com.xauusdpro99.data.candle.CandleStore;
import com.xauusdpro99.data.candle.CandleTimeframe;
import android.database.Cursor;

/** Advisory review only: no promotion, engine mutation or freshness update. */
public final class NativeHistoryReview {
    private NativeHistoryReview(){}
    public enum Decision { KEEP_NATIVE, HOLD_NO_NATIVE_KEY, HOLD_DERIVED }
    public static Decision review(HistoricalStagingStore staging,CandleStore nativeStore,String digest,String locator){
        if(staging==null||nativeStore==null||digest==null||locator==null)throw new IllegalArgumentException("review identity");
        try(Cursor q=staging.getReadableDatabase().query("candidates",new String[]{"timeframe","open_ms"},"digest=? AND locator=? AND state='HOLD'",new String[]{digest,locator},null,null,null)){
            if(!q.moveToFirst())throw new IllegalArgumentException("unknown held candidate");
            CandleTimeframe tf=CandleTimeframe.valueOf(q.getString(0));
            if(!tf.nativeSupported)return Decision.HOLD_DERIVED;
            return nativeStore.hasNativeKey(tf,q.getLong(1))?Decision.KEEP_NATIVE:Decision.HOLD_NO_NATIVE_KEY;
        }
    }
}

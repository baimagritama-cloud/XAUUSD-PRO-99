package com.xauusdpro99.data.prediction;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class M5TargetReceiptBookTest {
    private static final long A=1798729200000L;
    private M5TargetReceiptBook.Entry e(int m,long origin,String dir,double target){
        return new M5TargetReceiptBook.Entry("M5_HORIZON_"+m,dir,origin,origin+1_000,origin+m*60_000L,target);
    }
    @Test public void overlappingOriginsKeepAllOlderTargetsUntilExpiry(){
        M5TargetReceiptBook b=new M5TargetReceiptBook();
        M5TargetReceiptBook.Entry first=e(30,A,"BULLISH",102),shorter=e(10,A,"BULLISH",101);
        M5TargetReceiptBook.Entry newRow=e(30,A+300_000,"BULLISH",105);
        assertTrue(b.remember(first,A+1000));assertTrue(b.remember(shorter,A+1000));assertTrue(b.remember(newRow,A+301000));
        long src=A+660_000;
        List<M5TargetReceiptBook.Entry> hits=b.reserveHits(src,src+100,102d);
        assertEquals(Collections.singletonList(first),hits); // old 10m expired; old 30m is still active
        assertTrue(b.reserveHits(src+1,src+101,102d).isEmpty()); // in-flight dedup
        b.completed(first,false);assertEquals(Collections.singletonList(first),b.reserveHits(src+2,src+102,102d));
        b.completed(first,true);assertTrue(b.reserveHits(src+3,src+103,102d).isEmpty());
    }
    @Test public void duplicateRestartRestoreKeepsOriginalAndRejectsStaleOrLate(){
        M5TargetReceiptBook b=new M5TargetReceiptBook();
        M5TargetReceiptBook.Entry original=e(15,A,"BEARISH",99),different=e(15,A,"BULLISH",105);
        assertTrue(b.remember(different,A+1000));b.restore(original,A+300000); // DB wins
        assertTrue(b.reserveHits(A+500,A+1000,98).isEmpty());
        assertTrue(b.reserveHits(A+301000,A+317000,98).isEmpty());
        assertTrue(b.reserveHits(A+301000,A+302000,106).isEmpty());
        assertEquals(Collections.singletonList(original),b.reserveHits(A+301000,A+302000,98));
        b.completed(original,false);
        assertTrue(b.reserveHits(A+900000,A+900000,98).isEmpty());
    }
}

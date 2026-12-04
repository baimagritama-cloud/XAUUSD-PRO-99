package com.xauusdpro99.data.candle;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.io.File;
import java.io.PrintWriter;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ActualHistoryAuditTest {
    @Test public void auditActualHistory() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Map<CandleTimeframe,CandleEngine.Snapshot>> result = new AtomicReference<>();
        MultiTimeframeEngine engine = new MultiTimeframeEngine(context, new MultiTimeframeEngine.Listener() {
            public void onUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> snapshots) {
                result.set(snapshots); done.countDown();
            }
            public void onLog(String message) { android.util.Log.i("ActualHistoryAudit",message); }
        });
        try {
            engine.refreshAll();
            assertTrue("Production OHLC refresh timed out",done.await(240,TimeUnit.SECONDS));
            Map<CandleTimeframe,CandleEngine.Snapshot> snapshots = result.get();
            assertEquals(12,snapshots.size());
            long now = System.currentTimeMillis();
            auditIndicators(context,snapshots,now);
            int total=0;
            File report = new File(context.getCacheDir(),"actual-history-audit.tsv");
            try (PrintWriter out = new PrintWriter(report,"UTF-8")) {
                out.println("TF\tCLOSED\tDEFICIT\tSTATUS\tKIND\tFIRST_MS\tLAST_MS\tGAPS\tSOURCE");
                for (CandleTimeframe tf : CandleTimeframe.values()) {
                    CandleEngine.Snapshot s = snapshots.get(tf);
                    assertNotNull(s);
                    int count=s.closed.size();
                    assertTrue(count<=300);
                    long first=0,last=0;
                    for(Candle bar:s.closed) {
                        assertEquals(tf,bar.timeframe);
                        assertFalse(bar.isOpen);
                        assertTrue(CandleEngine.isValid(bar,now));
                        assertTrue(bar.openTimeMs>last);
                        if(first==0) first=bar.openTimeMs;
                        last=bar.openTimeMs;
                    }
                    if(s.lastResponseAtMs==0 || tf==CandleTimeframe.W1)
                        assertNotEquals(CandleEngine.SourceStatus.LIVE,s.sourceStatus);
                    total+=count;
                    out.println(tf+"\t"+count+"\t"+(300-count)+"\t"+s.sourceStatus+"\t"+s.kind+"\t"+first+"\t"+last+"\t"+s.gapCount+"\t"+s.source.replaceAll("[\\r\\n\\t]"," "));
                }
                out.println("TOTAL\t"+total+"\t"+(3600-total)+"\t"+(total==3600?"CAPACITY_MET":"CAPACITY_NOT_MET"));
                assertFalse(out.checkError());
            }
        } finally { engine.close(); }
    }

    private static void auditIndicators(Context context, Map<CandleTimeframe,CandleEngine.Snapshot> snapshots,long now) throws Exception {
        IndicatorEngine engine=new IndicatorEngine();
        try(PrintWriter out=new PrintWriter(new File(context.getCacheDir(),"actual-indicator-audit.tsv"),"UTF-8")){
            out.println("TF\tSTATUS\tBARS\tMOMENTUM\tEMA10\tEMA20\tEMA50\tEMA100\tEMA200\tTENKAN\tKIJUN\tSPAN_A\tSPAN_B\tPIVOT\tCHECKED");
            for(CandleTimeframe tf:CandleTimeframe.values()){
                CandleEngine.Snapshot s=snapshots.get(tf);
                IndicatorEngine.Result r=engine.calculate(s,snapshots.get(CandleTimeframe.D1),now);
                java.util.List<Candle> b=s.closed;
                int n=b.size(), checked=0;
                if(s.sourceStatus==CandleEngine.SourceStatus.LIVE){
                    assertEquals(n,r.closedBars);
                    check(n>14?100d*b.get(n-1).close/b.get(n-15).close:null,r.momentum14); checked++;
                    int[] periods={10,20,50,100,200};
                    Double[] emas={r.ema10,r.ema20,r.ema50,r.ema100,r.ema200};
                    for(int i=0;i<periods.length;i++){check(referenceEma(b,periods[i]),emas[i]);checked++;}
                    Double a=mid(b,9), k=mid(b,26);
                    check(a,r.tenkan9);check(k,r.kijun26);check(a==null||k==null?null:(a+k)/2,r.senkouA);check(mid(b,52),r.senkouB52);checked+=4;
                    CandleEngine.Snapshot d=snapshots.get(CandleTimeframe.D1);
                    Double p=null;
                    if(d.sourceStatus==CandleEngine.SourceStatus.LIVE&&!d.closed.isEmpty()){
                        Candle c=d.closed.get(d.closed.size()-1);
                        p=(c.high+c.low+c.close)/3d;
                    }
                    check(p,r.pivot);checked++;
                }else{
                    for(Double v:new Double[]{r.rsi14,r.momentum14,r.adx14,r.plusDi14,r.minusDi14,r.ema10,r.ema20,r.ema50,r.ema100,r.ema200,r.tenkan9,r.kijun26,r.senkouA,r.senkouB52,r.atr14,r.pivot})assertNull(v);
                }
                out.println(tf+"\t"+r.validity+"\t"+n+"\t"+r.momentum14+"\t"+r.ema10+"\t"+r.ema20+"\t"+r.ema50+"\t"+r.ema100+"\t"+r.ema200+"\t"+r.tenkan9+"\t"+r.kijun26+"\t"+r.senkouA+"\t"+r.senkouB52+"\t"+r.pivot+"\t"+checked);
            }
            assertFalse(out.checkError());
        }
    }
    private static void check(Double expected,Double actual){
        if(expected==null){assertNull(actual);return;}
        assertNotNull(actual);assertTrue(Double.isFinite(actual));
        assertEquals(expected,actual,Math.max(1e-8,Math.abs(expected)*1e-10));
    }
    private static Double referenceEma(java.util.List<Candle> b,int p){
        int n=b.size();if(n<p)return null;
        double alpha=2d/(p+1),q=1-alpha,sum=0;
        for(int i=0;i<p;i++)sum+=b.get(i).close/p*Math.pow(q,n-p);
        for(int i=p;i<n;i++)sum+=alpha*b.get(i).close*Math.pow(q,n-1-i);
        return sum;
    }
    private static Double mid(java.util.List<Candle> b,int p){
        if(b.size()<p)return null;
        double hi=Double.NEGATIVE_INFINITY,lo=Double.POSITIVE_INFINITY;
        for(Candle c:b.subList(b.size()-p,b.size())){hi=Math.max(hi,c.high);lo=Math.min(lo,c.low);}
        return (hi+lo)/2;
    }
}

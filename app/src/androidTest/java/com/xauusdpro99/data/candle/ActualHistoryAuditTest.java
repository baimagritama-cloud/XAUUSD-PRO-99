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
                    int numeric=0;
                for(Double v:new Double[]{r.momentum14,r.ema10,r.ema20,r.ema50,r.ema100,r.ema200,r.tenkan9,r.kijun26,r.senkouA,r.senkouB52,r.pivot,r.r1,r.r2,r.r3,r.s1,r.s2,r.s3,r.rsi14,r.atr14,r.adx14,r.plusDi14,r.minusDi14,r.atrPercent,r.atrVsAverage})if(v!=null)numeric++;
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
            out.println("TF\tSTATUS\tBARS\tMOMENTUM\tEMA10\tEMA20\tEMA50\tEMA100\tEMA200\tTENKAN\tKIJUN\tSPAN_A\tSPAN_B\tPIVOT\tRSI\tATR\tADX\tPLUS_DI\tMINUS_DI\tATR_PERCENT\tATR_RELATIVE\tVOLATILITY\tSUPPORTS\tRESISTANCES\tNUMERIC_VALUES\tCHECKED");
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
                    if(p!=null){
                        Candle c=d.closed.get(d.closed.size()-1);
                        double range=c.high-c.low;
                        check(2*p-c.low,r.r1);check(p+range,r.r2);check(c.high+2*(p-c.low),r.r3);
                        check(2*p-c.high,r.s1);check(p-range,r.s2);check(c.low-2*(c.high-p),r.s3);
                    }else for(Double v:new Double[]{r.r1,r.r2,r.r3,r.s1,r.s2,r.s3})assertNull(v);
                    checked+=6;
                    double[] gains=new double[n],losses=new double[n],tr=new double[n],plus=new double[n],minus=new double[n],dx=new double[n];
                    for(int i=1;i<n;i++){
                        Candle c=b.get(i),prev=b.get(i-1);
                        double change=c.close-prev.close,up=c.high-prev.high,down=prev.low-c.low;
                        gains[i]=Math.max(0,change);losses[i]=Math.max(0,-change);
                        tr[i]=Math.max(c.high,prev.close)-Math.min(c.low,prev.close);
                        plus[i]=up>down?Math.max(0,up):0;
                        minus[i]=down>up?Math.max(0,down):0;
                    }
                    Double rsi=null,atr=null,adx=null,pdi=null,mdi=null;
                    if(n>=15){
                        double g=wilder(gains,1,n-1),l=wilder(losses,1,n-1);
                        rsi=g+l==0?50:100*g/(g+l);
                        atr=wilder(tr,1,n-1);
                    }
                    if(n>=28){
                        for(int i=14;i<n;i++){
                            double t=wilder(tr,1,i),u=wilder(plus,1,i),v=wilder(minus,1,i);
                            pdi=t==0?0:100*u/t;mdi=t==0?0:100*v/t;
                            dx[i]=u+v==0?0:100*Math.abs(u-v)/(u+v);
                        }
                        adx=wilder(dx,14,n-1);
                    }
                    check(rsi,r.rsi14);check(atr,r.atr14);check(adx,r.adx14);check(pdi,r.plusDi14);check(mdi,r.minusDi14);checked+=5;
                    Double percent=atr==null?null:100*atr/b.get(n-1).close;
                    Double relative=null;
                    if(atr!=null){
                        int start=Math.max(14,n-50);
                        double sum=0;
                        for(int i=start;i<n;i++)sum+=wilder(tr,1,i);
                        if(sum>0)relative=atr*(n-start)/sum;
                    }
                    check(percent,r.atrPercent);check(relative,r.atrVsAverage);
                    assertEquals(relative==null?IndicatorEngine.Volatility.NOT_ENOUGH_DATA:
                        relative<0.8?IndicatorEngine.Volatility.LOW:relative>1.2?IndicatorEngine.Volatility.HIGH:IndicatorEngine.Volatility.NORMAL,r.volatility);
                    assertEquals(referenceSwings(b,false),r.swingSupports);
                    assertEquals(referenceSwings(b,true),r.swingResistances);
                    checked+=5;
                }else{
                    for(Double v:new Double[]{r.rsi14,r.momentum14,r.adx14,r.plusDi14,r.minusDi14,r.ema10,r.ema20,r.ema50,r.ema100,r.ema200,r.tenkan9,r.kijun26,r.senkouA,r.senkouB52,r.atr14,r.pivot,r.r1,r.r2,r.r3,r.s1,r.s2,r.s3,r.atrPercent,r.atrVsAverage})assertNull(v);
                    assertTrue(r.swingSupports.isEmpty());assertTrue(r.swingResistances.isEmpty());
                    assertEquals(IndicatorEngine.Volatility.NOT_ENOUGH_DATA,r.volatility);
                }
                out.println(tf+"\t"+r.validity+"\t"+n+"\t"+r.momentum14+"\t"+r.ema10+"\t"+r.ema20+"\t"+r.ema50+"\t"+r.ema100+"\t"+r.ema200+"\t"+r.tenkan9+"\t"+r.kijun26+"\t"+r.senkouA+"\t"+r.senkouB52+"\t"+r.pivot+"\t"+r.rsi14+"\t"+r.atr14+"\t"+r.adx14+"\t"+r.plusDi14+"\t"+r.minusDi14+"\t"+r.atrPercent+"\t"+r.atrVsAverage+"\t"+r.volatility+"\t"+r.swingSupports+"\t"+r.swingResistances+"\t"+numeric+"\t"+checked);
            }
            assertFalse(out.checkError());
        }
    }
    private static java.util.List<Double> referenceSwings(java.util.List<Candle> b,boolean high){
        java.util.List<Double> result=new java.util.ArrayList<>();
        for(int i=b.size()-3;i>=2 && result.size()<5;i--){
            double v=high?b.get(i).high:b.get(i).low;
            boolean strict=true;
            for(int offset:new int[]{-2,-1,1,2}){
                double other=high?b.get(i+offset).high:b.get(i+offset).low;
                if(high?other>=v:other<=v){strict=false;break;}
            }
            if(strict)result.add(v);
        }
        return result;
    }
    // Explicit weighted sum, independent of the production recursive smoother.
    private static double wilder(double[] x,int start,int end){
        double q=13d/14d,sum=0;
        for(int i=start;i<start+14;i++)sum+=x[i]/14d*Math.pow(q,end-start-13);
        for(int i=start+14;i<=end;i++)sum+=x[i]/14d*Math.pow(q,end-i);
        return sum;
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

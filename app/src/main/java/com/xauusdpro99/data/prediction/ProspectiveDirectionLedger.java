package com.xauusdpro99.data.prediction;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import java.util.concurrent.*;
import static com.xauusdpro99.data.prediction.ProspectiveDirectionEvidence.*;

/**
 * Shadow-only paired prospective ledger. A capture receives the actual immutable
 * incumbent at its original issuance, validates the same closed prefix, then
 * runs the challenger on a separate bounded worker. Persisted candidate must
 * itself precede the outcome; no backdated forecast, quote/target mixing, or
 * alteration of production alerts, predictions, settings or BUY/SELL gates.
 */
public final class ProspectiveDirectionLedger {
    private static final String TAG="ProspectiveDirection";
    private static final long DAY=86_400_000L,HOUR=3_600_000L;
    private static final int RETAIN=5000, MAX_CONTEXT=400;
    private static final ThreadPoolExecutor WORKER=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(128),r->{Thread t=new Thread(r,"prospective-direction-ledger");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
    static {WORKER.allowCoreThreadTimeOut(true);}
    private static volatile Store store;
    private static final Map<String,Long> offered=new ConcurrentHashMap<>();
    private static final EnumMap<CandleTimeframe,SettlementStamp> settlementOffers=new EnumMap<>(CandleTimeframe.class);
    private static final class SettlementStamp{
        final long lastOpen,receipt,offeredAt;final int gaps;
        SettlementStamp(CandleEngine.Snapshot snap,long lastOpen,long now){
            this.lastOpen=lastOpen;receipt=snap.lastResponseAtMs;offeredAt=now;gaps=snap.gapCount;
        }
    }
    private static synchronized SettlementStamp offerSettlement(CandleEngine.Snapshot snap,long lastOpen,long now){
        SettlementStamp old=settlementOffers.get(snap.timeframe);
        if(old!=null&&(lastOpen<old.lastOpen||snap.lastResponseAtMs<=old.receipt||
            lastOpen==old.lastOpen&&snap.gapCount==old.gaps&&now>=old.offeredAt&&now-old.offeredAt<60_000L))return null;
        SettlementStamp fresh=new SettlementStamp(snap,lastOpen,now);settlementOffers.put(snap.timeframe,fresh);return fresh;
    }
    private static synchronized void unofferSettlement(CandleTimeframe tf,SettlementStamp stamp){
        if(settlementOffers.get(tf)==stamp)settlementOffers.remove(tf);
    }
    private ProspectiveDirectionLedger(){}
    public static synchronized void initialize(Context c){
        if(store==null)store=new Store(c,"xauusd_prospective_direction_v1.db");
    }
    private static boolean submit(Runnable task){
        if(store==null)return false;
        try{WORKER.execute(()->{try{task.run();}catch(RuntimeException e){Log.w(TAG,"AUDIT_IO_FAILED",e);}});return true;}
        catch(RejectedExecutionException e){Log.w(TAG,"AUDIT_QUEUE_FULL");return false;}
    }
    private static boolean mark(String k,long window){
        synchronized(offered){
            Long old=offered.get(k);if(old!=null&&old>=window)return false;
            offered.put(k,window);return true;
        }
    }
    static String source(CandleTimeframe tf){
        if(tf==null||tf==CandleTimeframe.W1)return null;
        return tf.nativeSupported?NATIVE:tf.isAggregatedFromM1()?AGG_M1:tf.isAggregatedFromH4()?AGG_H4:null;
    }
    static boolean validBar(Candle c,CandleTimeframe tf,long now,boolean settlement){
        if(c==null||tf==null||c.timeframe!=tf||c.isOpen||!CandleEngine.isValid(c,now)||
                c.receivedAtMs<c.closeTimeMs()||c.receivedAtMs>now)return false;
        String family=source(tf);
        if(NATIVE.equals(family))return "BiQuote OHLC REST".equals(c.source)||(!settlement&&"BiQuote OHLC SQLite".equals(c.source));
        if(AGG_M1.equals(family))return "AGGREGATED dari BiQuote M1".equals(c.source);
        if(AGG_H4.equals(family))return "AGGREGATED dari BiQuote H4".equals(c.source);
        return false;
    }
    static boolean fresh(CandleEngine.Snapshot s,long now){
        return s!=null&&source(s.timeframe)!=null&&s.sourceStatus==CandleEngine.SourceStatus.LIVE
            &&s.lastResponseAtMs>0&&s.lastResponseAtMs<=now&&now-s.lastResponseAtMs<=Math.max(120_000L,2*s.timeframe.durationMs)
            &&s.kind==(s.timeframe.nativeSupported?CandleEngine.DataKind.NATIVE:CandleEngine.DataKind.AGGREGATED);
    }
    static List<Candle> prefix(List<Candle> bars,CandleTimeframe tf,long origin,long issued){
        if(bars==null||bars.isEmpty()||origin<=0||origin>issued||source(tf)==null)return Collections.emptyList();
        int start=Math.max(0,bars.size()-MAX_CONTEXT);ArrayList<Candle> out=new ArrayList<>();
        long previous=0;
        for(int i=start;i<bars.size();i++){
            Candle c=bars.get(i);
            if(!validBar(c,tf,issued,false)||c.openTimeMs<=previous||c.closeTimeMs()>origin)return Collections.emptyList();
            previous=c.openTimeMs;out.add(c);
        }
        return !out.isEmpty()&&out.get(out.size()-1).closeTimeMs()==origin?Collections.unmodifiableList(out):Collections.emptyList();
    }
    static long latestReceipt(List<Candle> bars){long latest=0;for(Candle c:bars)latest=Math.max(latest,c.receivedAtMs);return latest;}
    static boolean openingWindow(long opening,long issued,long ending){
        return opening>0&&issued>=opening&&issued-opening<=CandleForecastEngine.MAX_DELAY_MS&&issued<ending;
    }
    public static void next(CandleForecastEngine.Forecast f,CandleEngine.Snapshot snap,long now){capture(f,snap,now,NEXT_CLOSE);}
    public static void auditNext(CandleForecastEngine.Forecast f,CandleEngine.Snapshot snap,long now){capture(f,snap,now,AUDIT_NEXT_CLOSE);}
    private static void capture(CandleForecastEngine.Forecast f,CandleEngine.Snapshot snap,long now,String scope){
        if(f==null||snap==null||snap.timeframe!=f.frame||!fresh(snap,f.generatedAt)||now<f.generatedAt||
            !openingWindow(f.targetOpen,f.generatedAt,f.targetClose())||!openingWindow(f.targetOpen,now,f.targetClose()))return;
        issueNext(scope,f.frame,f.direction.name(),f.model,f.targetOpen,f.generatedAt,now,snap.closed);
    }
    public static void m1(M1MinuteForecast.Reading reading,CandleEngine.Snapshot snap,long now){
        if(reading==null||snap==null||snap.timeframe!=CandleTimeframe.M1
            ||reading.dataStatus!=M1MinuteForecast.DataStatus.EVALUATED||reading.lateEstimate
            ||reading.evaluatedAtMs<reading.minuteOpenMs||reading.evaluatedAtMs-reading.minuteOpenMs>25_000L
            ||now<reading.evaluatedAtMs||!fresh(snap,reading.evaluatedAtMs)
            ||!openingWindow(reading.minuteOpenMs,now,reading.minuteOpenMs+60_000L))return;
        // Record first evaluated MIXED or sideways as abstention, even if a
        // later evaluation locks a directional reading in the same minute.
        issueNext(NEXT_CLOSE,CandleTimeframe.M1,reading.direction,reading.model,reading.minuteOpenMs,reading.evaluatedAtMs,now,snap.closed);
    }
    private static void issueNext(String scope,CandleTimeframe tf,String label,String model,long origin,long incumbentIssued,long captured,List<Candle> closed){
        if(store==null||model==null||model.isEmpty()||source(tf)==null)return;
        List<Candle> frozen=prefix(closed,tf,origin,incumbentIssued);
        if(frozen.isEmpty())return;
        String key="issue:"+scope+":"+tf.name();if(!mark(key,origin))return;
        if(!submit(()->{
            try{
                RegimeAdaptiveDirectionAudit.FrozenNext f=RegimeAdaptiveDirectionAudit.forecastNext(tf,frozen,origin,incumbentIssued);
                long sealed=System.currentTimeMillis(),end=origin+tf.durationMs;
                if(sealed<captured||!openingWindow(origin,sealed,end)){offered.remove(key,origin);return;}
                Row row=new Row(scope,tf.name(),f.regime.name(),source(tf),model,REGIME_MODEL,0,-1,
                    direction(label),f.direction,PENDING,sealed,origin,end,0,f.probability,
                    incumbentIssued,origin,latestReceipt(frozen),0,Double.NaN,Double.NaN,Double.NaN,variant(f.model)+": "+f.reason,"");
                store.insert(row);
            }catch(RuntimeException e){offered.remove(key,origin);throw e;}
        }))offered.remove(key,origin);
    }
    private static String variant(int model){return model==0?"PRIMARY":model==1?"SECONDARY":"ABSTAIN";}
    /** Only originally inserted (first-ever slot) D1 plan rows, not recalculated
     * historical plans. Prefix and ATR correspond to the actual native H1 model
     * issue. The worker may not complete after the target opens. */
    public static void hourly(List<D1HourlyForecastEngine.Row> inserted,List<Candle> history,long incumbentIssued){
        if(store==null||inserted==null||inserted.isEmpty()||history==null||history.isEmpty())return;
        ArrayList<D1HourlyForecastEngine.Row> copy=new ArrayList<>(inserted);
        List<Candle> frozen=prefix(history,CandleTimeframe.H1,history.get(history.size()-1).closeTimeMs(),incumbentIssued);
        if(frozen.isEmpty())return;
        long origin=frozen.get(frozen.size()-1).closeTimeMs();
        submit(()->{
            for(D1HourlyForecastEngine.Row r:copy){
                if(r==null||!r.valid()||r.origin!=origin||r.start<=incumbentIssued||r.end!=r.start+HOUR
                    ||r.start<origin||(r.start-origin)%HOUR!=0||!Double.isFinite(r.atrReference)||r.atrReference<=0)continue;
                int lead=(int)((r.start-origin)/HOUR);if(lead<0||lead>23)continue;
                long clockBefore=System.currentTimeMillis();if(clockBefore<incumbentIssued||clockBefore>=r.start)continue;
                RegimeAdaptiveDirectionAudit.FrozenForecast f=RegimeAdaptiveDirectionAudit.forecastHourly(frozen,origin,incumbentIssued,lead);
                long sealed=System.currentTimeMillis();
                if(sealed<incumbentIssued||sealed>=r.start)continue;
                // Actual and challenger must use the same frozen ATR threshold; no
                // comparison if the origin feature windows or ATR scale disagree.
                boolean atrSame=Double.isFinite(f.atrReference)&&Math.abs(f.atrReference-r.atrReference)<=1e-9*Math.max(1,Math.abs(r.atrReference));
                boolean eligible=atrSame&&f.start==r.start&&f.end==r.end&&f.directional();
                int clock=(int)Math.floorMod(Math.floorDiv(r.start,HOUR)+7L,24L);
                Row row=new Row(D1_HOUR,CandleTimeframe.D1.name(),f.regime.name(),NATIVE,"D1_NATIVE_H1_ANALOG_V1",
                    REGIME_MODEL,lead,clock,direction(r.direction.name()),eligible?f.direction:0,
                    PENDING,sealed,r.start,r.end,0,eligible?f.probability:Double.NaN,
                    incumbentIssued,origin,latestReceipt(frozen),0,r.atrReference,Double.NaN,Double.NaN,
                    variant(eligible?f.model:-1)+": "+(atrSame?f.reason:"ATR origin tidak identik; pasangan ditahan."),"");
                store.insert(row);
            }
        });
    }
    /** Settlement uses only native REST or validated complete aggregation with
     * a LIVE network receipt, never candidate history, running bar or later
     * nearest candle. Missing windows expire to UNKNOWN, not wrong/directional. */
    public static void observeClosed(CandleEngine.Snapshot snap,long now){
        if(store==null||!fresh(snap,now)||snap.closed.isEmpty())return;
        Candle last=snap.closed.get(snap.closed.size()-1);
        if(!validBar(last,snap.timeframe,now,false))return;
        long watermark=snap.lastResponseAtMs;
        SettlementStamp stamp=offerSettlement(snap,last.openTimeMs,now);
        if(stamp==null)return;
        List<Candle> copy=new ArrayList<>(snap.closed);
        if(!submit(()->{try{store.settle(snap.timeframe,copy,watermark,now,System.currentTimeMillis());}
            catch(RuntimeException e){unofferSettlement(snap.timeframe,stamp);throw e;}}))unofferSettlement(snap.timeframe,stamp);
    }
    /** Background readers only. No retroactive reconstruction. */
    public static List<Row> evidence(long asOf){
        Store s=store;if(s==null||asOf<=0)return Collections.emptyList();
        return s.rows(asOf);
    }
    private static String calibrationSide(int direction){
        return direction==1?"BULLISH":direction==-1?"BEARISH":direction==0?"DOJI":direction==PENDING?"PENDING":"UNKNOWN";
    }
    private static String liveCalibration(List<Row> rows,long asOf){
        StringBuilder out=new StringBuilder("\nKALIBRASI AKURASI REAL MARKET — ARAH TERBIT/AUDIT TERPISAH\n");
        for(CandleTimeframe tf:CandleTimeframe.values()){
            if(tf==CandleTimeframe.W1){out.append("W1 | DITAHAN — kalender belum terverifikasi.\n");continue;}
            LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(asOf);
            LiveOutcomeCalibration.Builder hourly=new LiveOutcomeCalibration.Builder(asOf);
            boolean any=false,anyHour=false;
            for(Row r:rows){
                if(!tf.name().equals(r.timeframe)||r.incumbent==0)continue;
                // Neutral/abstention in the paired ledger shares code 0; never
                // claim successful DOJI from that ambiguous recorded state.
                boolean hour=D1_HOUR.equals(r.scope);if(hour)anyHour=true;else any=true;
                String key=r.timeframe+" "+r.scope+" "+r.source+" "+r.incumbentVersion+" "+calibrationSide(r.incumbent)+
                        (hour?" lead="+r.lead+" jam WIB="+r.clockHour:" close berikut");
                String actual=r.known()&&r.actualReceipt>=r.targetClose&&r.actualReceipt<=r.settledAt?calibrationSide(r.actual):r.actual==PENDING?"PENDING":"UNKNOWN";
                (hour?hourly:b).add(key,r.targetOpen,r.incumbentIssuedAt,r.targetClose,r.settledAt,calibrationSide(r.incumbent),actual);
            }
            if(!any)out.append(tf.name()).append(" | BUKTI KALIBRASI BELUM CUKUP.\n");
            else out.append(b.report(tf.name()+" — aktual arah",24));
            if(tf==CandleTimeframe.D1){
                if(!anyHour)out.append("D1 per jam | BUKTI KALIBRASI BELUM CUKUP.\n");
                else out.append(hourly.report("D1 per jam — lead/slot terpisah",48));
            }
        }
        return out.toString();
    }
    public static String report(long asOf){
        List<Row> rows=evidence(asOf);StringBuilder b=new StringBuilder("\nAUDIT PROSPEKTIF BERPASANGAN (SHADOW)\n"+
            "Arah produksi NEXT_CLOSE (awal candle ≤30 detik; M1 evaluasi pertama), AUDIT_NEXT_CLOSE (riset aturan, bukan prediksi tayang), "+
            "dan D1_HOUR (terbit sebelum slot, ambang ATR sama) terpisah. Tidak ada perubahan sinyal, target atau suara.\n");
        LinkedHashMap<String,int[]> counts=new LinkedHashMap<>();
        for(Row r:rows){
            String k=r.scope+" "+r.timeframe+(D1_HOUR.equals(r.scope)?" +"+r.lead+" jam WIB "+r.clockHour:"")+
                " | "+r.regime+" | "+r.source+" | "+r.incumbentVersion+" / "+r.candidateVersion;
            int[] n=counts.computeIfAbsent(k,x->new int[11]);n[0]++;
            if(r.actual==PENDING){n[1]++;continue;}if(!r.known()){n[2]++;continue;}
            n[3]++;if(directional(r.incumbent))n[4]++;if(directional(r.candidate))n[5]++;
            if(r.directionalPair()){n[6]++;if(r.incumbent==r.actual)n[7]++;if(r.candidate==r.actual)n[8]++;}
            if(r.policyAt>0&&directional(r.selectedDirection)){n[9]++;if(r.selectedDirection==r.actual)n[10]++;}
        }
        for(CandleTimeframe tf:CandleTimeframe.values()){
            if(tf==CandleTimeframe.W1){b.append("W1 | DITAHAN: kalender sesi belum terverifikasi.\n");continue;}
            boolean any=false;for(Row r:rows)if(tf.name().equals(r.timeframe)&&!D1_HOUR.equals(r.scope)){any=true;break;}
            if(!any)b.append(tf.name()).append(" | belum ada pasangan prospektif yang terekam.\n");
        }
        // Keep the Android report bounded even after months of M1/D1 records.
        // All settled evidence remains available through evidence(asOf) for the
        // independent selection and drift calculations.
        ArrayList<Map.Entry<String,int[]>> details=new ArrayList<>(counts.entrySet());
        details.sort(Comparator.<Map.Entry<String,int[]>>comparingInt(e->e.getValue()[0]).reversed().thenComparing(Map.Entry::getKey));
        final int maxGroups=96;int shown=0;
        for(Map.Entry<String,int[]> e:details){
            if(shown++>=maxGroups)break;
            int[] n=e.getValue();
            b.append(e.getKey()).append(" | n=").append(n[0]).append("; pending=").append(n[1]).append("; unknown=").append(n[2])
                .append("; settle=").append(n[3]).append("; coverage lama/baru=").append(n[4]).append('/').append(n[5])
                .append("; pasangan=").append(n[6]).append("; lama ").append(rate(n[7],n[6])).append("; kandidat ").append(rate(n[8],n[6])).append("; arah pilihan SHADOW ").append(rate(n[10],n[9])).append('\n');
        }
        if(details.size()>maxGroups)b.append("Kelompok lain ").append(details.size()-maxGroups).append(" tidak dirinci; bukti lengkap tetap tersimpan.\n");
        if(rows.stream().noneMatch(r->D1_HOUR.equals(r.scope)))b.append("D1 per jam | belum ada penerbitan prospektif pertama yang terekam.\n");
        return b.toString()+liveCalibration(rows,asOf);
    }

    static final class Store extends SQLiteOpenHelper{
        Store(Context c,String name){super(c.getApplicationContext(),name,null,1);}
        @Override public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE paired(scope TEXT NOT NULL,tf TEXT NOT NULL,regime TEXT NOT NULL,source TEXT NOT NULL,"+
                "inc_model TEXT NOT NULL,cand_model TEXT NOT NULL,lead INTEGER NOT NULL,hour INTEGER NOT NULL,"+
                "inc INTEGER NOT NULL,cand INTEGER NOT NULL,actual INTEGER NOT NULL,issued INTEGER NOT NULL,opening INTEGER NOT NULL,"+
                "ending INTEGER NOT NULL,settled INTEGER NOT NULL,prob REAL,inc_issued INTEGER NOT NULL,origin INTEGER NOT NULL,"+
                "origin_receipt INTEGER NOT NULL,actual_receipt INTEGER NOT NULL,atr REAL,actual_open REAL,actual_close REAL,reason TEXT,actual_source TEXT,selected_model TEXT NOT NULL,selected_dir INTEGER NOT NULL,policy_at INTEGER NOT NULL,"+
                "PRIMARY KEY(scope,tf,opening))");
            db.execSQL("CREATE INDEX paired_pending ON paired(tf,scope,actual,ending)");
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
        private static void num(ContentValues v,String key,double value){if(Double.isFinite(value))v.put(key,value);else v.putNull(key);}
        boolean insert(Row r){
            // Enforce temporal invariants again at the persistence boundary.
            if(r==null||r.actual!=PENDING||r.settledAt!=0||r.targetClose<=r.targetOpen||r.incumbentIssuedAt<=0
                ||r.issuedAt<r.incumbentIssuedAt||r.origin<=0||r.originReceipt<r.origin||r.originReceipt>r.incumbentIssuedAt
                ||r.candidate<-1||r.candidate>1||r.incumbent<-1||r.incumbent>1
                ||!REGIME_MODEL.equals(r.candidateVersion)||r.incumbentVersion==null||r.incumbentVersion.isEmpty()
                ||(!Double.isNaN(r.candidateProbability)&&(!Double.isFinite(r.candidateProbability)||r.candidateProbability<0||r.candidateProbability>1)))return false;
            boolean hourly=D1_HOUR.equals(r.scope);CandleTimeframe tf;
            try{tf=CandleTimeframe.valueOf(r.timeframe);}catch(RuntimeException e){return false;}
            if(hourly){
                if(tf!=CandleTimeframe.D1||!NATIVE.equals(r.source)||r.issuedAt>=r.targetOpen||r.targetOpen%HOUR!=0||r.targetClose-r.targetOpen!=HOUR
                    ||r.lead<0||r.lead>23||r.targetOpen-r.origin!=r.lead*HOUR||r.clockHour!=(int)Math.floorMod(Math.floorDiv(r.targetOpen,HOUR)+7L,24L)
                    ||!Double.isFinite(r.atrReference)||r.atrReference<=0)return false;
            }else if((!NEXT_CLOSE.equals(r.scope)&&!AUDIT_NEXT_CLOSE.equals(r.scope))||source(tf)==null||!Objects.equals(source(tf),r.source)||!tf.isAligned(r.targetOpen)
                    ||r.origin!=r.targetOpen||!openingWindow(r.targetOpen,r.incumbentIssuedAt,r.targetClose)
                    ||!openingWindow(r.targetOpen,r.issuedAt,r.targetClose)||r.targetClose-r.targetOpen!=tf.durationMs||r.lead!=0||r.clockHour!=-1)return false;
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                ContentValues v=new ContentValues();v.put("scope",r.scope);v.put("tf",r.timeframe);v.put("regime",r.regime);v.put("source",r.source);
                v.put("inc_model",r.incumbentVersion);v.put("cand_model",r.candidateVersion);v.put("lead",r.lead);v.put("hour",r.clockHour);
                v.put("inc",r.incumbent);v.put("cand",r.candidate);v.put("actual",r.actual);v.put("issued",r.issuedAt);
                v.put("opening",r.targetOpen);v.put("ending",r.targetClose);v.put("settled",0);num(v,"prob",r.candidateProbability);
                v.put("inc_issued",r.incumbentIssuedAt);v.put("origin",r.origin);v.put("origin_receipt",r.originReceipt);v.put("actual_receipt",0);
                num(v,"atr",r.atrReference);v.put("reason",r.reason);v.put("actual_source","");
                ProspectiveSelectionMonitor.Choice chosen=ProspectiveSelectionMonitor.choice(r);
                v.put("selected_model",chosen.model);v.put("selected_dir",chosen.direction);v.put("policy_at",chosen.policyAt);
                boolean inserted=db.insertWithOnConflict("paired",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1;
                if(inserted)db.execSQL("DELETE FROM paired WHERE scope=? AND tf=? AND opening IN (SELECT opening FROM paired WHERE scope=? AND tf=? ORDER BY opening DESC LIMIT -1 OFFSET "+RETAIN+")",
                        new Object[]{r.scope,r.timeframe,r.scope,r.timeframe});
                db.setTransactionSuccessful();return inserted;
            }finally{db.endTransaction();}
        }
        void settle(CandleTimeframe tf,List<Candle> bars,long receipt,long now,long persistedAt){
            if(source(tf)==null||receipt<=0||receipt>now||persistedAt<now)return;
            Map<Long,Candle> actual=new HashMap<>();
            for(Candle c:bars){
                if(!validBar(c,tf,now,true)||c.closeTimeMs()>receipt)continue;
                if(actual.put(c.openTimeMs,c)!=null)return;
            }
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                // H1 settles both its own next-candle audit and original D1 slots.
                String where=tf==CandleTimeframe.H1?
                    "((tf=? AND scope!='D1_HOUR') OR (tf='D1' AND scope='D1_HOUR'))"
                    :"(tf=? AND scope!='D1_HOUR')";
                try(Cursor c=db.rawQuery("SELECT scope,tf,source,opening,ending,issued,atr FROM paired WHERE "+where+" AND actual=? AND ending<=?",
                        new String[]{tf.name(),Integer.toString(PENDING),Long.toString(receipt)})){
                    while(c.moveToNext()){
                        String scope=c.getString(0),frame=c.getString(1);long open=c.getLong(3),end=c.getLong(4),issued=c.getLong(5);
                        Candle result=actual.get(open);
                        boolean hourly=D1_HOUR.equals(scope);
                        if(result==null||result.closeTimeMs()!=end||result.receivedAtMs<end||result.receivedAtMs<=issued||
                           !source(tf).equals(c.getString(2)))continue;
                        final int side;
                        if(hourly){double atr=c.isNull(6)?Double.NaN:c.getDouble(6);if(!Double.isFinite(atr)||atr<=0)continue;
                            side=direction(D1HourlyForecastEngine.direction(result.close-result.open,atr).name());
                        }else side=direction(CandleForecastEngine.actual(result).name());
                        ContentValues v=new ContentValues();v.put("actual",side);v.put("settled",persistedAt);v.put("actual_receipt",result.receivedAtMs);
                        v.put("actual_open",result.open);v.put("actual_close",result.close);v.put("actual_source",result.source);
                        db.update("paired",v,"scope=? AND tf=? AND opening=? AND actual=?",
                            new String[]{scope,frame,Long.toString(open),Integer.toString(PENDING)});
                    }
                }
                ContentValues missing=new ContentValues();missing.put("actual",UNKNOWN);missing.put("settled",persistedAt);
                db.update("paired",missing,where+" AND actual=? AND ending<?",
                    new String[]{tf.name(),Integer.toString(PENDING),Long.toString(now-Math.max(7*DAY,4*tf.durationMs))});
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        List<Row> rows(long asOf){
            ArrayList<Row> out=new ArrayList<>();
            try(Cursor c=getReadableDatabase().rawQuery("SELECT scope,tf,regime,source,inc_model,cand_model,lead,hour,inc,cand,actual,issued,opening,ending,settled,prob,inc_issued,origin,origin_receipt,actual_receipt,atr,actual_open,actual_close,reason,actual_source,selected_model,selected_dir,policy_at FROM paired WHERE issued<=? ORDER BY opening,scope,tf",
                    new String[]{Long.toString(asOf)})){
                while(c.moveToNext()){
                    long sat=c.getLong(14);
                    // An as-of reader must not receive a result settled later.
                    boolean knownAt=sat>0&&sat<=asOf;
                    out.add(new Row(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),
                        c.getInt(6),c.getInt(7),c.getInt(8),c.getInt(9),knownAt?c.getInt(10):PENDING,c.getLong(11),c.getLong(12),c.getLong(13),
                        knownAt?sat:0,number(c,15),c.getLong(16),c.getLong(17),c.getLong(18),knownAt?c.getLong(19):0,
                        number(c,20),knownAt?number(c,21):Double.NaN,knownAt?number(c,22):Double.NaN,c.getString(23),knownAt?c.getString(24):"",c.getString(25),c.getInt(26),c.getLong(27)));
                }
            }
            return Collections.unmodifiableList(out);
        }
        private static double number(Cursor c,int i){return c.isNull(i)?Double.NaN:c.getDouble(i);}
    }
}

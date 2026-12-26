package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import com.xauusdpro99.data.candle.*;
import java.io.File;
import java.util.*;

/** Read existing real issuance/settlement ledger only; no backdated issuance, no new DB, no trade changes. */
public final class D1HourlyAccuracyReadback {
    private D1HourlyAccuracyReadback(){}
    private static final long H=D1HourlyForecastEngine.HOUR;
    public static String run(Context ctx,Map<CandleTimeframe,List<Candle>> nativeRows,long now){
        return runFile(ctx.getDatabasePath("d1_hourly_forecasts.db"),nativeRows,now);
    }
    static String runFile(File file,Map<CandleTimeframe,List<Candle>> nativeRows,long now){
        StringBuilder out=new StringBuilder("\n=== D1 PER JAM — PREDIKSI SESI YANG BENAR-BENAR TERSIMPAN ===\n")
            .append("Ledger prediksi pertama setiap slot; lead dan jam WIB tidak dipool dalam kalibrasi. ")
            .append("Angka hit historis saat terbit adalah skor uji, bukan probabilitas individual; evaluasi reliabilitasnya hanya eksperimen. ")
            .append("Regime dan bukti OHLC hanya bila histori tercatat sebelum penerbitan serta sesuai outcome tersimpan; konteks yang hilang tidak direka.\n")
            .append("Model adaptif rolling H1 di atas belum menjadi challenger yang diterbitkan pada pembukaan sesi D1.\n");
        int[] all=new int[24],settledCount=new int[24],hits=new int[24];
        if(!file.isFile())return out.append("Belum ada ledger D1 per jam.\n").append(leads(all,settledCount,hits)).toString();
        List<Candle> h1=nativeRows.getOrDefault(CandleTimeframe.H1,Collections.emptyList());
        Map<Long,Candle> actuals=new HashMap<>();for(Candle c:h1)actuals.put(c.openTimeMs,c);
        RegimeProbabilityCalibration.Builder cal=new RegimeProbabilityCalibration.Builder(now,H);
        Set<String> scopes=new TreeSet<>();
        PredictionErrorAudit.Builder errors=new PredictionErrorAudit.Builder(PredictionErrorAudit.Mode.RECEIPT_LOCKED);
        int invalid=0,legacy=0,reconstructionAttempts=0;
        int[] reconstructed=new int[24],newHits=new int[24],oldHits=new int[24],newWins=new int[24],oldWins=new int[24];
        // No migration or destructive recovery as part of this audit.
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY,
                damaged->android.util.Log.e("AccuracyAudit","Hourly ledger unreadable; preserved"));
            Cursor x=db.rawQuery("SELECT slot,origin,issued,side,hit,n,atr_ref,actual_open,actual_close,actual_side,settled_at,audit_model FROM forecasts f WHERE origin=(SELECT MIN(origin) FROM forecasts WHERE slot=f.slot) ORDER BY slot DESC LIMIT 5000",null)){
            while(x.moveToNext()){
                if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Audit interrupted");
                long slot=x.getLong(0),origin=x.getLong(1),issued=x.getLong(2);
                if(slot<=0||origin<=0||slot<origin||slot-origin>=24*H||(slot-origin)%H!=0
                   ||issued<origin||issued>=slot||issued>now||slot%H!=0){invalid++;continue;}
                int lead=(int)((slot-origin)/H);
                String pred=x.getString(3),actualLabel=x.getString(9);
                long settled=x.isNull(10)?0:x.getLong(10);
                String model=x.isNull(11)?null:x.getString(11);
                int side=RegimeAccuracyReplay.side(pred),observed=RegimeAccuracyReplay.side(actualLabel);
                all[lead]++;
                if(model==null||model.isEmpty()){legacy++;continue;}
                if(side==0||observed==0||settled<slot+H||settled>now||slot+H>now||
                    x.isNull(7)||x.isNull(8)||!Double.isFinite(x.getDouble(7))||!Double.isFinite(x.getDouble(8))
                    ||x.getDouble(7)<=0||x.getDouble(8)<=0){continue;}
                settledCount[lead]++;if(side==observed)hits[lead]++;
                List<Candle> prefix=RegimeAccuracyReplay.prefix(h1,origin);
                MarketRegimeEngine.Regime regime=MarketRegimeEngine.Regime.UNAVAILABLE;
                if(!prefix.isEmpty()&&prefix.get(prefix.size()-1).closeTimeMs()==origin)
                    regime=MarketRegimeEngine.evaluatePrefix(prefix,CandleTimeframe.H1,prefix.size(),issued).regime;
                RegimeAdaptiveDirectionAudit.FrozenForecast candidate=null;
                if(reconstructionAttempts<256){
                    reconstructionAttempts++;
                    List<Candle> bounded=prefix.subList(Math.max(0,prefix.size()-400),prefix.size());
                    candidate=RegimeAdaptiveDirectionAudit.forecastHourly(bounded,origin,issued,lead);
                    if(candidate.regime!=MarketRegimeEngine.Regime.UNAVAILABLE)regime=candidate.regime;
                }
                String scope="D1 "+model+" lead "+lead+"j / "+Math.floorMod(Math.floorDiv(slot,H)+7,24)+":00 WIB (skor hit historis)";
                if(scopes.add(scope))cal.register(scope);
                double score=x.isNull(4)||x.getInt(5)<=0?Double.NaN:x.getDouble(4);
                cal.add(scope,regime,slot,issued,slot+H,settled,pred,actualLabel,score);
                Candle actual=actuals.get(slot);
                if(actual!=null&&(Math.abs(actual.open-x.getDouble(7))>1e-8||Math.abs(actual.close-x.getDouble(8))>1e-8))actual=null;
                PredictionErrorAudit.Frozen f=PredictionErrorAudit.freezeStoredHourly(prefix,side,origin,issued,slot,now,
                    x.getDouble(6),RegimeAccuracyReplay.higher(nativeRows,CandleTimeframe.H1,origin));
                errors.recordStoredHourly(lead,origin,slot,f,actual,observed,settled);
                // Bounded as-of reconstruction, not an actual new forecast issued then.
                // All prefix receipts must be available before original issuance; no later backfill.
                if(candidate!=null){
                    if(candidate.directional()&&Double.isFinite(candidate.atrReference)&&Double.isFinite(x.getDouble(6))
                        &&Math.abs(candidate.atrReference-x.getDouble(6))<=1e-8*Math.max(1d,x.getDouble(6))){
                        reconstructed[lead]++;
                        boolean n=candidate.direction==observed,o=side==observed;
                        if(n)newHits[lead]++;if(o)oldHits[lead]++;
                        if(n&&!o)newWins[lead]++;if(o&&!n)oldWins[lead]++;
                        String shadowScope="D1 AS-OF REKONSTRUKSI lead "+lead+"j / "+Math.floorMod(Math.floorDiv(slot,H)+7,24)+":00 WIB";
                        if(scopes.add(shadowScope))cal.register(shadowScope);
                        cal.add(shadowScope,candidate.regime,slot,issued,slot+H,settled,
                            RegimeAccuracyReplay.predictionLabel(candidate.direction),actualLabel,candidate.probability);
                    }
                }
            }
        }catch(RuntimeException e){
            if(Thread.currentThread().isInterrupted())throw e;
            return out.append("Ledger tidak tersedia / schema lama: ").append(e.getClass().getSimpleName()).append('\n')
               .append(leads(new int[24],new int[24],new int[24])).toString();
        }
        out.append(leads(all,settledCount,hits)).append("Catatan legacy tanpa model=").append(legacy)
            .append(" | timestamp/scope tidak sah=").append(invalid).append("\n");
        if(scopes.isEmpty())out.append("Belum ada kalibrasi D1 dengan outcome aktual valid.\n");
        Map<String,RegimeProbabilityCalibration.ScopeResult> results=cal.evaluate();
        for(String scope:scopes){
            if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Audit interrupted");
            out.append(scope).append('\n');RegimeAccuracyReplay.appendCalibration(out,results.get(scope));
        }
        out.append("Rekonstruksi challenger receipt-locked (maks 256 origin/slot, bukan penerbitan asli): ")
            .append(reconstructionAttempts).append(" percobaan; ATR harus sama dengan yang dibekukan.\n");
        for(int h=0;h<24;h++)out.append("lead ").append(h).append("j | pasangan arah ").append(reconstructed[h])
            .append(" | adaptif ").append(newHits[h]).append('/').append(reconstructed[h])
            .append(" | lama ").append(oldHits[h]).append('/').append(reconstructed[h])
            .append(" | menang/kalah ").append(newWins[h]).append('/').append(oldWins[h]).append('\n');
        out.append("Bukti kesalahan dengan konteks receipt-locked: ").append(errors.hourly().detail()).append('\n');
        return out.toString();
    }
    private static String leads(int[] all,int[] settled,int[] hits){
        StringBuilder s=new StringBuilder("Lead dari origin (0–23 jam):\n");
        for(int h=0;h<24;h++)s.append(h).append("j | aktual valid ").append(settled[h]).append('/').append(all[h])
            .append(" | arah benar ").append(hits[h]).append('/').append(settled[h]).append('\n');
        return s.toString();
    }
}

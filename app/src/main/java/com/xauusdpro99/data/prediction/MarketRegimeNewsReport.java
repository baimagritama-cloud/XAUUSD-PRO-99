package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.news.EconomicNewsEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Entry point for Signal Center forecast audit. No trade-state or forecast writes. */
public final class MarketRegimeNewsReport {
    private MarketRegimeNewsReport(){}
    public static NewsConfidenceContext.Result news(EconomicNewsEngine calendar,long now){
        if(calendar==null)return NewsConfidenceContext.evaluate(false,0,null,now);
        synchronized(calendar){
            List<NewsConfidenceContext.Event> events=new ArrayList<>();
            for(EconomicNewsEngine.Event e:calendar.getEvents()){
                if(e==null)continue;
                events.add(new NewsConfidenceContext.Event(e.releaseAtMs,e.updatedAtMs,
                    e.impact==null?NewsConfidenceContext.Impact.UNKNOWN:NewsConfidenceContext.Impact.valueOf(e.impact.name()),
                    e.status==EconomicNewsEngine.EventStatus.CANCELLED,e.actual!=null&&!e.actual.trim().isEmpty()));
            }
            return NewsConfidenceContext.evaluate(calendar.getDataStatus()==EconomicNewsEngine.DataStatus.LIVE,
                    calendar.getUpdatedAtMs(),events,now);
        }
    }
    public static String render(Map<CandleTimeframe,CandleEngine.Snapshot> snaps,EconomicNewsEngine calendar,long now,boolean quoteFresh){
        StringBuilder out=new StringBuilder("KONDISI PASAR & RISIKO NEWS (diagnostik)\n");
        out.append(news(calendar,now).label()).append("\n");
        if(!quoteFresh)out.append("Harga tidak LIVE; konteks aktif ditahan.\n");
        for(CandleTimeframe tf:CandleTimeframe.values()){
            CandleEngine.Snapshot s=quoteFresh&&snaps!=null?snaps.get(tf):null;
            MarketRegimeEngine.Result r=MarketRegimeEngine.evaluate(s,now);
            out.append(tf.name()).append(": ").append(r.detail()).append("\n");
            if(r.regime!=MarketRegimeEngine.Regime.UNAVAILABLE)
                out.append(r.hypothesis()).append(" | ").append(MarketRegimeEngine.audit(s,now,r.regime).detail()).append("\n");
        }
        return out.append("Hipotesis memakai candle tertutup dari satu snapshot kini; evaluasi retrospektif, bukan hasil forward LIVE. Tidak mengubah prediksi, probabilitas, suara atau hard gate BUY/SELL.").toString();
    }
}

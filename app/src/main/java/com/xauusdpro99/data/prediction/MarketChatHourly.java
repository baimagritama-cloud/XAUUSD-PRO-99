package com.xauusdpro99.data.prediction;
/** Read-only view of the native D1 per-hour plan. */
public final class MarketChatHourly {
    private MarketChatHourly(){}
    private static String p(double v){return MarketChatEngine.price(v);}
    public static String hourly(D1HourlyForecastMonitor.Plan plan,long now){
        if(plan==null||!plan.fresh(now))return "Rencana jam LIVE belum valid. Tidak mengarang harga atau waktu.";
        StringBuilder out=new StringBuilder(plan.context).append('\n');
        String active=plan.activeLine(now);
        if(active!=null)out.append("Jam aktif: ").append(active).append('\n');
        for(int k=0;k<plan.rows.size();k++){
            D1HourlyForecastEngine.Row row=plan.rows.get(k);
            if(row.start<=now){out.append(row.window()).append(" WIB • ").append(plan.prior.get(k).isEmpty()?"Tidak ada prediksi awal tersimpan":plan.prior.get(k)).append('\n');continue;}
            out.append(row.line()).append('\n');
            if(row.valid())out.append("Rentang close P10–P90: ").append(p(row.lower)).append(" – ").append(p(row.upper)).append(" • ").append(row.explanation()).append('\n');
        }
        return out.append(plan.audit).toString();
    }
}

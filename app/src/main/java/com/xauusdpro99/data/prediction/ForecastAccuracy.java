package com.xauusdpro99.data.prediction;
import java.util.*;

/** Descriptive historical accuracy only from immutable locked forecasts and settled actual labels. */
final class ForecastAccuracy {
    enum Context { BULLISH, BEARISH, OPPOSED, UNCONFIRMED, UNKNOWN }
    static Context context(String evidence){
        if(evidence==null)return Context.UNKNOWN;
        int start=evidence.lastIndexOf("; H1 ");if(start<0)return Context.UNKNOWN;
        String tail=evidence.substring(start+5);
        int sep=tail.indexOf(", H4 ");if(sep<0)return Context.UNKNOWN;
        String h1=tail.substring(0,sep),h4=tail.substring(sep+5);
        int end=h4.indexOf(';');if(end>=0)h4=h4.substring(0,end);
        if(!validTrend(h1)||!validTrend(h4))return Context.UNKNOWN;
        if("belum terkonfirmasi".equals(h1)||"belum terkonfirmasi".equals(h4))return Context.UNCONFIRMED;
        if(!h1.equals(h4))return Context.OPPOSED;
        return "bullish".equals(h1)?Context.BULLISH:Context.BEARISH;
    }
    private static boolean validTrend(String s){return "bullish".equals(s)||"bearish".equals(s)||"belum terkonfirmasi".equals(s);}
    private static boolean direction(String s){return "BULLISH".equals(s)||"BEARISH".equals(s);}
    private static boolean actual(String s){return direction(s)||"DOJI".equals(s);}
    static final class Count {
        int total,pending,missing,invalid,mixed,bull,bullHit,bear,bearHit,doji,dojiHit;
        void add(String prediction,String result,int n){
            if(n<=0)return;total+=n;
            if("PENDING".equals(result)){pending+=n;return;}
            if("MISSING".equals(result)){missing+=n;return;}
            if(!actual(result)){invalid+=n;return;}
            if("MIXED".equals(prediction)){mixed+=n;return;}
            if("BULLISH".equals(prediction)){bull+=n;if(prediction.equals(result))bullHit+=n;return;}
            if("BEARISH".equals(prediction)){bear+=n;if(prediction.equals(result))bearHit+=n;return;}
            if("DOJI".equals(prediction)){doji+=n;if(prediction.equals(result))dojiHit+=n;return;}
            invalid+=n;
        }
        int directionCount(){return bull+bear;}
        int directionHit(){return bullHit+bearHit;}
        int closedCount(){return directionCount()+doji+mixed;}
    }
    final Count all=new Count();
    final EnumMap<Context,Count> byContext=new EnumMap<>(Context.class);
    ForecastAccuracy(){for(Context c:Context.values())byContext.put(c,new Count());}
    void add(String p,String r,String evidence,int n){all.add(p,r,n);byContext.get(context(evidence)).add(p,r,n);}
    static String rate(int hit,int n){
        if(n==0)return "belum teruji (0 sampel)";
        return String.format(Locale.US,"%.1f%% (%d/%d)%s",100.0*hit/n,hit,n,n<30?" [sampel kecil]":"");
    }
    static String contextName(Context c){switch(c){
        case BULLISH:return "H1/H4 BULLISH";case BEARISH:return "H1/H4 BEARISH";case OPPOSED:return "H1/H4 berbeda arah";case UNCONFIRMED:return "H1/H4 belum terkonfirmasi";default:return "Konteks tidak tercatat";
    }}
    String report(){
        StringBuilder out=new StringBuilder("AKURASI HISTORIS (hasil candle tertutup)\n");
        out.append("Arah bullish/bearish: ").append(rate(all.directionHit(),all.directionCount())).append('\n');
        out.append("BULLISH: ").append(rate(all.bullHit,all.bull)).append(" | BEARISH: ").append(rate(all.bearHit,all.bear)).append('\n');
        out.append("DOJI terpisah: ").append(rate(all.dojiHit,all.doji)).append('\n');
        out.append("Cakupan prediksi arah: ").append(rate(all.directionCount(),all.closedCount())).append('\n');
        out.append("Catatan: ").append(all.total).append(" | MIXED tertutup ").append(all.mixed).append(" | menunggu ").append(all.pending).append(" | data hilang ").append(all.missing).append(" | invalid ").append(all.invalid).append('\n');
        out.append("Menurut konteks tren saat prediksi dikunci:\n");
        for(Context c:Context.values()){
            Count count=byContext.get(c);if(count.total==0)continue;
            out.append(contextName(c)).append(": arah ").append(rate(count.directionHit(),count.directionCount())).append(" | DOJI ").append(rate(count.dojiHit,count.doji)).append(" | MIXED ").append(count.mixed).append(" | menunggu/hilang ").append(count.pending+count.missing).append('\n');
        }
        return out.toString();
    }
}

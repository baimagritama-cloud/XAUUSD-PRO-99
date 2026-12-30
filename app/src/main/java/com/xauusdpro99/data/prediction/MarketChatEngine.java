package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

/** Local, read-only market interpreter. No network, order, voice or forecast publication. */
public final class MarketChatEngine {
    private MarketChatEngine(){}
    private static final Pattern FRAME=Pattern.compile("(?<![A-Z0-9])([MHDW])\\s*(\\d{1,2})(?![A-Z0-9])");
    private static final Pattern FRAME_RANGE=Pattern.compile("(?<![A-Z0-9])([MHDW]\\s*\\d{1,2})\\s*(?:[-–—]|SAMPAI|HINGGA|S/D)\\s*([MHDW]\\s*\\d{1,2})(?![A-Z0-9])");
    private static final Pattern LONG_FRAME=Pattern.compile("(?<![0-9])(\\d{1,3})\\s*(MENIT|JAM|HARI|MINGGU)\\b");
    private static final Pattern TOPIC=Pattern.compile("ANALI[SZ]|ANALISA|TRE[NM]|PRED|HARGA|NAIK|TURUN|BREAK|SUPPORT|RESIST|DEMAND|SUPPLY|SUPLA|ZONA|VOLATIL|PROB|AKURASI|CANDLE|INDIKATOR|RSI|EMA|ADX|ATR|ICHIMOKU|TARGET|KAPAN|BERAPA|RETEST|BULL|BEAR|SIDEWAY|MIXED|KONFIRM|ARAH|JAM|WAKTU|PASAR|MARKET|PIVOT|LANJUT|MOMENTUM|BOS|CHOCH|BAGAIMANA");
    private static final DateTimeFormatter WIB=DateTimeFormatter.ofPattern("dd MMM HH:mm:ss 'WIB'",new Locale("id","ID")).withZone(ZoneId.of("Asia/Jakarta"));
    public static final class Question {
        public final List<CandleTimeframe> frames;
        public final boolean hourly, understood;
        public final String unsupported;
        public final Integer m5HorizonMinutes;
        Question(Set<CandleTimeframe> frames,boolean hourly,boolean understood,String unsupported,Integer m5HorizonMinutes){
            this.frames=Collections.unmodifiableList(new ArrayList<>(frames));this.hourly=hourly;this.understood=understood;this.unsupported=unsupported;this.m5HorizonMinutes=m5HorizonMinutes;
        }
    }
    public static Question parse(String raw,CandleTimeframe previous){
        String q=raw==null?"":raw.trim().toUpperCase(Locale.ROOT);
        LinkedHashSet<CandleTimeframe> frames=new LinkedHashSet<>();
        String unsupported=null;
        Matcher m=FRAME.matcher(q);
        Matcher range=FRAME_RANGE.matcher(q);
        while(m.find()){
            String token=m.group(1)+m.group(2);
            try{
                CandleTimeframe a=CandleTimeframe.valueOf(token);
                // Expand each range in place; keep unrelated explicit frames and other ranges.
                if(range.region(m.start(),q.length()).lookingAt()){
                    CandleTimeframe b=CandleTimeframe.valueOf(range.group(2).replaceAll("\\s",""));
                    for(CandleTimeframe tf:CandleTimeframe.values())if(tf.ordinal()>=Math.min(a.ordinal(),b.ordinal())&&tf.ordinal()<=Math.max(a.ordinal(),b.ordinal()))frames.add(tf);
                }else frames.add(a);
            }catch(IllegalArgumentException e){
                // An invalid range endpoint is flagged by its own explicit token.
                try{frames.add(CandleTimeframe.valueOf(token));}catch(IllegalArgumentException invalid){unsupported=token;}
            }
        }
        boolean explicit=!frames.isEmpty()||unsupported!=null;
        Matcher l=LONG_FRAME.matcher(q);
        while(l.find()){
            String before=q.substring(0,l.start()),after=q.substring(l.end());
            boolean named=before.matches("(?s).*\\b(?:TIMEFRAME|TIME FRAME|TF|CANDLE)\\s*$");
            boolean duration=before.matches("(?s).*\\b(?:DALAM|SELAMA|UNTUK|SETELAH|SEBELUM|SEKITAR|KURANG LEBIH|HINGGA|SAMPAI|DALAM WAKTU|JANGKA WAKTU)\\s*$")
                ||after.matches("(?s)^\\s*(?:LAGI|KE DEPAN|MENDATANG|BERIKUTNYA|KEDEPAN|TERAKHIR)\\b.*");
            // "M15 dalam 1 jam" is an M15 question, not a request for H1.
            if(!named&&(explicit||duration))continue;
            String unit=l.group(2);
            String token=("MENIT".equals(unit)?"M":"JAM".equals(unit)?"H":"HARI".equals(unit)?"D":"W")+l.group(1);
            try{frames.add(CandleTimeframe.valueOf(token));}catch(IllegalArgumentException ignored){/* unsupported duration is not an explicit TF */}
        }
        boolean all=q.matches("(?s).*\\b(?:SEMUA|SELURUH|SETIAP|12)\\s+(?:TIMEFRAME|TIME FRAME|TF)\\b.*")
            ||q.matches("(?s)^(?:(?:ANALISIS|ANALISA|PREDIKSI)\\s+)?(?:SEMUA|SELURUH)\\s*$");
        boolean hourlyWords=q.matches("(?s).*\\b(?:PER|TIAP|SETIAP)\\s+JAM\\b.*")||q.matches("(?s).*\\bHARIAN\\b.*\\bJAM\\b.*");
        // "hari ini" is a date qualifier, never an implicit hourly report.
        boolean hourly=hourlyWords&&(frames.isEmpty()||frames.contains(CandleTimeframe.D1)||all)&&unsupported==null;
        if(hourly)frames.add(CandleTimeframe.D1);
        if(all)frames.addAll(Arrays.asList(CandleTimeframe.values()));
        boolean understood=!frames.isEmpty()||TOPIC.matcher(q).find();
        if(frames.isEmpty()&&understood){
            boolean daily=q.matches("(?s).*\\b(?:HARIAN|DAILY)\\b.*");
            frames.add(daily?CandleTimeframe.D1:previous==null?CandleTimeframe.M1:previous);
        }
        Integer horizon=null;
        if(frames.size()==1&&frames.contains(CandleTimeframe.M5)){
            // Named timeframe ("analisis 5 menit") is not a requested forecast duration.
            Matcher d=LONG_FRAME.matcher(q);
            Set<Integer> durations=new LinkedHashSet<>();
            while(d.find()){
                String before=q.substring(0,d.start()),after=q.substring(d.end());
                boolean named=before.matches("(?s).*\\b(?:TIMEFRAME|TIME FRAME|TF|CANDLE)\\s*$");
                boolean temporal=before.matches("(?s).*\\b(?:DALAM|SELAMA|UNTUK|SETELAH|SEKITAR|HINGGA|SAMPAI|JANGKA WAKTU)\\s*$")||
                        after.matches("(?s)^\\s*(?:LAGI|KE DEPAN|MENDATANG|BERIKUTNYA|KEDEPAN)\\b.*");
                boolean direct=explicit||temporal;
                if(named||!direct)continue;
                int value=Integer.parseInt(d.group(1));String unit=d.group(2);
                durations.add(value*("MENIT".equals(unit)?1:"JAM".equals(unit)?60:"HARI".equals(unit)?1440:10080));
            }
            if(durations.size()==1)horizon=durations.iterator().next();
        }
        return new Question(frames,hourly,understood,unsupported,horizon);
    }
    public static String help(){return "Saya membaca mesin analisis XAUUSD BAIM PRO. Coba: Analisis M15 lengkap; kapan breakout H1; target naik/turun H4; posisi zona; prediksi D1 per jam; atau analisis semua timeframe.";}
    public static final class Quote {
        public final long now, sourceAt, receiptAt;
        public final double bid,ask,mid,spread;
        public final String source;
        public final boolean live;
        public Quote(long now,long sourceAt,long receiptAt,double bid,double ask,double mid,double spread,String source,boolean live){
            this.now=now;this.sourceAt=sourceAt;this.receiptAt=receiptAt;this.bid=bid;this.ask=ask;this.mid=mid;this.spread=spread;this.source=source;this.live=live;
        }
        public boolean fresh(long at){
            return live&&sourceAt>0&&receiptAt>=sourceAt&&now>=receiptAt&&at>=now&&at-sourceAt<=15_000L&&at-receiptAt<=15_000L
                &&positive(bid)&&positive(ask)&&positive(mid)&&Double.isFinite(spread)&&spread>=0&&ask>=bid&&mid>=bid&&mid<=ask&&Math.abs((ask-bid)-spread)<=.01;
        }
    }
    public static final class Prediction {
        public final String direction, model, probability, evidence, type;
        public final double target,anchor,conditionalStart;
        public final long issued,expires;
        public final boolean touched, tracked;
        private final Map<Integer,Prediction> m5Horizons;
        public Prediction(String direction,String model,String probability,String evidence,String type,double target,double anchor,double conditionalStart,long issued,long expires,boolean touched){
            this(direction,model,probability,evidence,type,target,anchor,conditionalStart,issued,expires,touched,true);
        }
        public Prediction(String direction,String model,String probability,String evidence,String type,double target,double anchor,double conditionalStart,long issued,long expires,boolean touched,boolean tracked){
            this.direction=direction;this.model=model;this.probability=probability;this.evidence=evidence;this.type=type;this.target=target;this.anchor=anchor;this.conditionalStart=conditionalStart;this.issued=issued;this.expires=expires;this.touched=touched;this.tracked=tracked;this.m5Horizons=Collections.emptyMap();
        }
        private Prediction(Map<Integer,Prediction> horizons){
            this.direction="";this.model=null;this.probability=null;this.evidence=null;this.type="M5 horizons";
            this.target=Double.NaN;this.anchor=Double.NaN;this.conditionalStart=Double.NaN;
            this.issued=0;this.expires=0;this.touched=false;this.tracked=false;
            Map<Integer,Prediction> copy=new LinkedHashMap<>();
            for(int minutes:new int[]{10,15,30})if(horizons.get(minutes)!=null)copy.put(minutes,horizons.get(minutes));
            this.m5Horizons=Collections.unmodifiableMap(copy);
        }
        public static Prediction m5Horizons(Map<Integer,Prediction> rows){return new Prediction(rows);}
        boolean current(long now){return issued>0&&issued<=now&&expires>now;}
    }
    public static final class Level {
        public final double price;
        public final String label;
        public final boolean upperTrigger,lowerTrigger;
        public Level(double price,String label,boolean upperTrigger,boolean lowerTrigger){this.price=price;this.label=label;this.upperTrigger=upperTrigger;this.lowerTrigger=lowerTrigger;}
    }
    public static final class Zone {
        public final double lower,upper;
        public final boolean supply;
        public final String state;
        public Zone(double lower,double upper,boolean supply,String state){this.lower=lower;this.upper=upper;this.supply=supply;this.state=state;}
    }
    public static final class Bar {
        public final long start;
        public final double open,high,low,close;
        public Bar(long start,double open,double high,double low,double close){this.start=start;this.open=open;this.high=high;this.low=low;this.close=close;}
        boolean valid(){return start>0&&positive(open)&&positive(high)&&positive(low)&&positive(close)&&low<=Math.min(open,close)&&high>=Math.max(open,close);}
    }
    public static final class Frame {
        public final CandleTimeframe tf;
        public final String status,grade,details,event,context;
        public final long lastClose,nextClose;
        public final List<Level> levels;
        public final List<Zone> zones;
        public final List<Bar> bars;
        public final Prediction prediction;
        public Frame(CandleTimeframe tf,String status,String grade,String details,String event,String context,long lastClose,long nextClose,List<Level> levels,List<Zone> zones,List<Bar> bars,Prediction prediction){
            this.tf=tf;this.status=status;this.grade=grade;this.details=details;this.event=event;this.context=context;this.lastClose=lastClose;this.nextClose=nextClose;
            this.levels=Collections.unmodifiableList(new ArrayList<>(levels));this.zones=Collections.unmodifiableList(new ArrayList<>(zones));this.bars=Collections.unmodifiableList(new ArrayList<>(bars));this.prediction=prediction;
        }
    }
    static final int TIMING_HORIZON=4, TIMING_MIN=20, MIN_HITS=5;
    static final class Timing {
        final int n,hits,q25,q75;
        Timing(int n,int hits,int q25,int q75){this.n=n;this.hits=hits;this.q25=q25;this.q75=q75;}
        boolean sufficient(){return n>=TIMING_MIN&&hits>=MIN_HITS;}
    }
    /** Historical same-source distance replay, using nonoverlapping 4-bar outcomes and only past ranges.
     * No predictive probability or market-session schedule is inferred. */
    static Timing timing(List<Bar> bars,long step,double distance,boolean up,boolean closeOnly,long cutoff){
        if(bars==null||bars.size()<19||step<=0||!positive(distance))return new Timing(0,0,0,0);
        int last=bars.size()-1;
        if(!contiguous(bars,last-14,last,step,cutoff))return new Timing(0,0,0,0);
        double scale=averageTR(bars,last);
        if(!positive(scale))return new Timing(0,0,0,0);
        double ratio=distance/scale;
        if(!positive(ratio))return new Timing(0,0,0,0);
        ArrayList<Integer> hits=new ArrayList<>();int n=0;
        // Each outcome window is disjoint; the current candle cannot appear in historical outcomes.
        for(int i=last-TIMING_HORIZON-1;i>=14;i-=TIMING_HORIZON){
            if(!contiguous(bars,i-14,i+TIMING_HORIZON,step,cutoff))continue;
            double atr=averageTR(bars,i);
            if(!positive(atr))continue;
            double threshold=bars.get(i).close+(up?1:-1)*ratio*atr;
            if(!positive(threshold))continue;
            n++;
            for(int j=1;j<=TIMING_HORIZON;j++){
                Bar bar=bars.get(i+j);double v=closeOnly?bar.close:up?bar.high:bar.low;
                if((up&&v>threshold)||(!up&&v<threshold)||(!closeOnly&&v==threshold)){hits.add(j);break;}
            }
        }
        Collections.sort(hits);
        int h=hits.size();
        return new Timing(n,h,h==0?0:hits.get((h-1)/4),h==0?0:hits.get(((h-1)*3+3)/4));
    }
    private static boolean contiguous(List<Bar> bars,int a,int b,long step,long cutoff){
        if(a<0||b>=bars.size()||a>b)return false;
        for(int i=a;i<=b;i++){
            Bar bar=bars.get(i);
            if(bar==null||!bar.valid()||bar.start+step>cutoff||(i>a&&bar.start-bars.get(i-1).start!=step))return false;
        }
        return true;
    }
    private static double averageTR(List<Bar> x,int i){
        double sum=0;
        for(int j=i-13;j<=i;j++){Bar b=x.get(j);double prev=x.get(j-1).close;sum+=Math.max(b.high-b.low,Math.max(Math.abs(b.high-prev),Math.abs(b.low-prev)));}
        return sum/14d;
    }
    static Level nearest(List<Level> levels,double from,boolean up,boolean trigger){
        Level best=null;
        for(Level l:levels){
            if(l==null||!positive(l.price)||(trigger&&!(up?l.upperTrigger:l.lowerTrigger)))continue;
            if(up?l.price<=from:l.price>=from)continue;
            if(best==null||(up?l.price<best.price:l.price>best.price))best=l;
        }
        return best;
    }
    static Zone nearestZone(List<Zone> zones,boolean supply,double mid){
        Zone best=null;double dist=Double.POSITIVE_INFINITY;
        for(Zone z:zones)if(z.supply==supply&&positive(z.lower)&&positive(z.upper)&&z.lower<z.upper){
            double d=mid<z.lower?z.lower-mid:mid>z.upper?mid-z.upper:0;
            if(d<dist){best=z;dist=d;}
        }
        return best;
    }
    private static String zone(Zone z,double mid){
        if(z==null)return "belum tersedia";
        return price(z.lower)+" – "+price(z.upper)+" ("+z.state+(mid>=z.lower&&mid<=z.upper?", harga berada di dalam":"")+")";
    }
    private static String timeEstimate(Timing t,CandleTimeframe tf,long from,boolean closeOnly){
        if(!t.sufficient())return "waktu belum dapat diestimasi; "+t.hits+"/"+t.n+" sampel mencapai jarak sebanding (min. "+TIMING_MIN+" sampel, "+MIN_HITS+" tercapai).";
        String clock=from<=0?"":"; kira-kira "+time(from+(long)(t.q25-1)*tf.durationMs)+" – "+time(from+(long)(closeOnly?t.q75-1:t.q75)*tf.durationMs)+" jika sesi kontinu";
        return "referensi historis "+t.q25+"–"+t.q75+" candle "+tf+" setelah acuan"+clock+" (IQR kasus tercapai; "+t.hits+"/"+t.n+" dalam "+TIMING_HORIZON+" candle). Bukan jadwal atau kepastian waktu.";
    }
    private static void scenario(StringBuilder out,Frame f,Quote q,boolean up){
        Level trigger=nearest(f.levels,q.mid,up,true);
        out.append(up?"NAIK: ":"TURUN: ");
        if(trigger==null){out.append("batas breakout terkonfirmasi belum tersedia.\n");return;}
        out.append("jika candle ").append(f.tf).append(" close ").append(up?"di atas ":"di bawah ").append(price(trigger.price)).append(" (").append(trigger.label).append(")");
        Level target=nearest(f.levels,trigger.price,up,false);
        out.append(", target teknis berikutnya ").append(target==null?"belum tersedia":price(target.price)+" ("+target.label+")").append(".\n");
        out.append("Waktu breakout: ").append(timeEstimate(timing(f.bars,f.tf.durationMs,Math.abs(trigger.price-q.mid),up,true,q.now),f.tf,f.nextClose,true)).append('\n');
        if(target!=null)out.append("Waktu sentuhan target dari harga acuan: ").append(timeEstimate(timing(f.bars,f.tf.durationMs,Math.abs(target.price-q.mid),up,false,q.now),f.tf,q.now,false)).append('\n');
        out.append("Invalidasi skenario: setelah breakout, candle kembali close ").append(up?"di bawah/tepat pada ":"di atas/tepat pada ").append(price(trigger.price)).append(".\n");
    }
    public static String answer(Question question,Quote quote,List<Frame> frames,String hourly,long evaluatedAt){
        if(question==null||!question.understood)return help();
        if(question.unsupported!=null)return "Timeframe "+question.unsupported+" tidak tersedia. Gunakan M1, M2, M3, M5, M15, M30, H1, H4, H8, H12, D1, atau W1.";
        if(question.m5HorizonMinutes!=null&&question.m5HorizonMinutes!=10&&question.m5HorizonMinutes!=15&&question.m5HorizonMinutes!=30)return "Horizon M5 "+question.m5HorizonMinutes+" menit belum tersedia. Gunakan 10, 15, atau 30 menit dari close M5 terakhir.";
        if(quote==null||!quote.fresh(evaluatedAt))return "DATA LIVE BELUM VALID. Harga BiQuote belum segar atau bid/ask tidak lengkap. Analisis arah, target harga, breakout dan estimasi waktu aktif ditahan; coba lagi saat data LIVE kembali. Histori tidak dianggap harga LIVE.";
        StringBuilder out=new StringBuilder("XAUUSD • SNAPSHOT ").append(time(quote.now)).append("\nMid ").append(price(quote.mid)).append(" • Bid ").append(price(quote.bid)).append(" • Ask ").append(price(quote.ask)).append(" • Spread ").append(price(quote.spread)).append("\nSumber BiQuote").append(quote.source==null?"":" / "+quote.source).append(" • tick ").append(time(quote.sourceAt)).append(" • diterima ").append(time(quote.receiptAt)).append("\n");
        for(CandleTimeframe tf:question.frames){
            Frame f=null;for(Frame a:frames)if(a.tf==tf){f=a;break;}
            out.append("\n━━ ").append(tf).append(" ━━\n");
            if(f==null){out.append("Data analisis belum tersedia.\n");continue;}
            out.append(f.status).append('\n');
            if(f.lastClose<=0)continue;
            out.append("Close terakhir: ").append(time(f.lastClose)).append(" | Tren: ").append(f.grade).append('\n');
            if(f.nextClose>quote.now)out.append(tf==CandleTimeframe.M5?"Pembaruan close M5 berikut: ":"Evaluasi close candle berikut: ").append(time(f.nextClose)).append(tf==CandleTimeframe.M5?" (bukan akhir horizon prediksi).\n":" (bukan jam breakout pasti).\n");
            if(f.details!=null&&!f.details.isEmpty())out.append(f.details).append('\n');
            if(f.context!=null&&!f.context.isEmpty())out.append(f.context).append('\n');
            out.append("Supply terdekat: ").append(zone(nearestZone(f.zones,true,quote.mid),quote.mid)).append("\nDemand terdekat: ").append(zone(nearestZone(f.zones,false,quote.mid),quote.mid)).append('\n');
            if(f.event!=null&&!f.event.isEmpty())out.append(f.event).append('\n');
            Prediction p=f.prediction;
            if(tf==CandleTimeframe.M5&&p!=null&&!p.m5Horizons.isEmpty()){
                out.append("Horizon M5 dihitung dari close terakhir ").append(time(f.lastClose)).append(", bukan dari jam chat. Arah akhir dapat didahului pullback.\n");
                for(int minutes:new int[]{10,15,30}){
                    if(question.m5HorizonMinutes!=null&&question.m5HorizonMinutes!=minutes)continue;
                    Prediction row=p.m5Horizons.get(minutes);
                    if(row!=null&&row.current(quote.now))renderPrediction(out,row);
                    else out.append("Prediksi M5 ").append(minutes).append(" menit: belum tersedia (Prob. —).\n");
                }
                out.append("Prob. analog adalah frekuensi historis, bukan jaminan atau bukti lulus 60%.\n");
            }else if(tf==CandleTimeframe.M5&&question.m5HorizonMinutes!=null){
                // A legacy single-candle reading is not the requested longer horizon.
                out.append("Prediksi M5 ").append(question.m5HorizonMinutes).append(" menit: belum tersedia (Prob. —).\n");
            }else if(p!=null&&p.current(quote.now))renderPrediction(out,p);
            else out.append("Prediksi terkunci: belum tersedia (Prob. —). Skenario di bawah bukan sinyal arah.\n");
            scenario(out,f,quote,true);scenario(out,f,quote,false);
        }
        if(question.hourly)out.append("\nPREDIKSI D1 PER JAM\n").append(hourly==null?"Data sesi atau sampel H1 belum cukup.":hourly).append('\n');
        return out.append("\nEstimasi berdasarkan bukti yang tersedia saat snapshot. Bukan jaminan harga/waktu atau sinyal BUY/SELL.").toString();
    }
    private static void renderPrediction(StringBuilder out,Prediction p){
        out.append("Prediksi ").append(p.type).append(": ").append(p.direction);
        if(positive(p.target))out.append(" → ").append(price(p.target)).append(!p.tracked?" • target bersyarat (khusus chat)":p.touched?" • SUDAH TERSENTUH":" • BELUM TERSENTUH");
        else out.append(" • target belum valid");
        out.append(" | ").append(p.probability==null?"Prob. —":p.probability).append(" (hasil uji, bukan jaminan).\n");
        if(positive(p.anchor))out.append("Acuan ").append(price(p.anchor)).append("; ");
        if(positive(p.conditionalStart))out.append("awal bersyarat ").append(price(p.conditionalStart)).append("; ");
        out.append(p.tracked?"diterbitkan ":"dihitung ").append(time(p.issued)).append(", horizon sampai ").append(time(p.expires)).append(".\n");
        if(p.model!=null)out.append("Model: ").append(p.model).append(". ");
        if(p.evidence!=null)out.append(p.evidence);
        out.append('\n');
    }
    public static boolean positive(double n){return Double.isFinite(n)&&n>0;}
    public static String price(double value){if(!Double.isFinite(value))return "—";java.text.DecimalFormat f=new java.text.DecimalFormat("0.00###",java.text.DecimalFormatSymbols.getInstance(Locale.US));return f.format(value);}
    public static String time(long value){return value>0?WIB.format(Instant.ofEpochMilli(value)):"—";}
}


package com.xauusdpro99.data.prediction;

import java.util.List;

/** Causal calendar caution context. Percentage modulation requires empirical evidence. */
public final class NewsConfidenceContext {
    public enum Impact { HIGH, MEDIUM, LOW, UNKNOWN }
    public enum Risk { UNAVAILABLE, NO_KNOWN_WINDOW, CAUTION, HIGH_CAUTION }
    public static final class Event {
        public final long release,updated;
        public final Impact impact;
        public final boolean cancelled,actualKnown;
        public Event(long release,long updated,Impact impact,boolean cancelled,boolean actualKnown){
            this.release=release;this.updated=updated;this.impact=impact;this.cancelled=cancelled;this.actualKnown=actualKnown;
        }
    }
    public static final class Result {
        public final Risk risk;
        public final int relevant;
        public final boolean before,after,actualKnown;
        Result(Risk risk,int n,boolean before,boolean after,boolean actualKnown){
            this.risk=risk;relevant=n;this.before=before;this.after=after;this.actualKnown=actualKnown;
        }
        public String label(){
            if(risk==Risk.UNAVAILABLE)return "Kalender tidak tersedia/stale; risiko news belum terukur.";
            if(risk==Risk.NO_KNOWN_WINDOW)return "Tidak ada jendela news yang diketahui pada kalender ini; bukan jaminan bebas risiko.";
            return (risk==Risk.HIGH_CAUTION?"RISIKO NEWS TINGGI":"WASPADA NEWS")+
                " | "+relevant+" event | "+(before&&after?"sebelum dan sesudah jadwal":before?"menjelang jadwal":"sesudah jadwal")+
                (after?(actualKnown?" | actual tersedia (sebagian/semua)":" | actual belum terbukti"):"")+
                " | keyakinan perlu ditinjau; persentase tidak diubah tanpa uji empiris.";
        }
    }
    private NewsConfidenceContext(){}
    public static Result evaluate(boolean live,long snapshotAt,List<Event> events,long now){
        if(!live||snapshotAt<=0||snapshotAt>now||now-snapshotAt>30*60_000L||events==null||events.isEmpty())
            return new Result(Risk.UNAVAILABLE,0,false,false,false);
        Risk risk=Risk.NO_KNOWN_WINDOW;
        int n=0;boolean before=false,after=false,actual=false,unverified=false;
        for(Event e:events){
            if(e==null||e.cancelled||e.release<=0||e.impact==null||e.impact==Impact.LOW)continue;
            long width=(e.impact==Impact.HIGH?30:15)*60_000L;
            long delta=e.release-now;
            if(delta < -width||delta>width)continue;
            if(e.updated<=0||e.updated>now){unverified=true;continue;}
            n++;before|=delta>0;after|=delta<=0;actual|=delta<=0&&e.actualKnown;
            if(e.impact==Impact.HIGH)risk=Risk.HIGH_CAUTION;
            else if(risk==Risk.NO_KNOWN_WINDOW)risk=Risk.CAUTION;
        }
        return new Result(unverified&&risk==Risk.NO_KNOWN_WINDOW?Risk.UNAVAILABLE:risk,n,before,after,actual);
    }
}

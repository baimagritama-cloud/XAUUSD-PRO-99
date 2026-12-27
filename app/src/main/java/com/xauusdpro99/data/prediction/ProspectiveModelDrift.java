package com.xauusdpro99.data.prediction;

import java.util.*;

/** Prospective paired-outcome drift monitor. Pure evidence and advisory fallback; no trading gate changes. */
public final class ProspectiveModelDrift {
    public static final int WINDOW=60, MIN_PAIRS=30;
    public static final double MIN_COVERAGE=.70, MIN_DROP=.10;
    private static final int MAX_ROWS=50000;
    private ProspectiveModelDrift(){}
    public static final class Scope {
        public final String scope,timeframe,regime,source,incumbentVersion,candidateVersion;
        public final int lead,clockHour;
        public Scope(String scope,String timeframe,String regime,String source,String incumbentVersion,String candidateVersion,int lead,int clockHour){
            this.scope=scope;this.timeframe=timeframe;this.regime=regime;this.source=source;this.incumbentVersion=incumbentVersion;this.candidateVersion=candidateVersion;this.lead=lead;this.clockHour=clockHour;
        }
        public static Scope from(ProspectiveDirectionEvidence.Row r){return new Scope(r.scope,r.timeframe,r.regime,r.source,r.incumbentVersion,r.candidateVersion,r.lead,r.clockHour);}
        private boolean valid(){
            if(!text(timeframe)||!text(regime)||!text(incumbentVersion)||!text(candidateVersion)||!text(scope)||!text(source)||incumbentVersion.equals(candidateVersion))return false;
            if(!source.equals("BIQUOTE_NATIVE_MID")&&!source.equals("BIQUOTE_AGG_M1_MID")&&!source.equals("BIQUOTE_AGG_H4_MID"))return false;
            return scope.equals("D1_HOUR")?lead>=0&&lead<=23&&clockHour>=0&&clockHour<=23:scope.equals("NEXT_CLOSE")||scope.equals("AUDIT_NEXT_CLOSE");
        }
        private static boolean text(String s){return s!=null&&!s.trim().isEmpty();}
        @Override public boolean equals(Object o){if(!(o instanceof Scope))return false;Scope s=(Scope)o;return lead==s.lead&&clockHour==s.clockHour&&Objects.equals(scope,s.scope)&&Objects.equals(timeframe,s.timeframe)&&Objects.equals(regime,s.regime)&&Objects.equals(source,s.source)&&Objects.equals(incumbentVersion,s.incumbentVersion)&&Objects.equals(candidateVersion,s.candidateVersion);}
        @Override public int hashCode(){return Objects.hash(scope,timeframe,regime,source,incumbentVersion,candidateVersion,lead,clockHour);}
        @Override public String toString(){return scope+" "+timeframe+" "+regime+" "+source+" "+lead+"/"+clockHour+" "+incumbentVersion+"→"+candidateVersion;}
    }
    /** Must be supplied from an immutable, genuinely activated model decision, not generated from this report.
     * A confirmed rollback latch must be persisted by the caller; only fresh certification may clear it. */
    public static final class Certification {
        public final Scope scope;public final long certifiedAt;
        public final boolean incumbentValidated,candidateValidated,alreadyRolledBack;
        public Certification(Scope scope,long certifiedAt,boolean incumbentValidated,boolean candidateValidated,boolean alreadyRolledBack){this.scope=scope;this.certifiedAt=certifiedAt;this.incumbentValidated=incumbentValidated;this.candidateValidated=candidateValidated;this.alreadyRolledBack=alreadyRolledBack;}
    }
    public enum State { INVALID_INPUT, UNVALIDATED, ROLLBACK_LATCHED, INSUFFICIENT_REFERENCE, INSUFFICIENT_RECENT, LOW_COVERAGE, CONFIRMED_DRIFT, PAIRED_UNDERPERFORMANCE, INDICATION_ONLY, NO_LARGE_DECLINE_OBSERVED }
    public enum Action { AUDIT_ONLY, KEEP_CURRENT_POLICY, USE_VALIDATED_INCUMBENT, SUPPRESS_UNVALIDATED_CHALLENGER }
    public static final class Metrics {
        public final int registered,actualKnown,paired,unknown,abstained,conflicts,overlap,incumbentHits,candidateHits,candidateWins,incumbentWins;
        private Metrics(int registered,int actualKnown,int paired,int unknown,int abstained,int conflicts,int overlap,int incumbentHits,int candidateHits,int candidateWins,int incumbentWins){this.registered=registered;this.actualKnown=actualKnown;this.paired=paired;this.unknown=unknown;this.abstained=abstained;this.conflicts=conflicts;this.overlap=overlap;this.incumbentHits=incumbentHits;this.candidateHits=candidateHits;this.candidateWins=candidateWins;this.incumbentWins=incumbentWins;}
        public double coverage(){return registered==0?Double.NaN:(double)paired/registered;}
        public double candidateRate(){return paired==0?Double.NaN:(double)candidateHits/paired;}
        public double incumbentRate(){return paired==0?Double.NaN:(double)incumbentHits/paired;}
        @Override public String toString(){return "pasangan="+paired+"/"+registered+", kandidat="+candidateHits+"/"+paired+", incumbent="+incumbentHits+"/"+paired+", menang kandidat="+candidateWins+", menang incumbent="+incumbentWins+", aktual tak diketahui="+unknown+", abstain="+abstained+", konflik duplikat="+conflicts+", overlap="+overlap;}
    }
    private static final Metrics EMPTY=new Metrics(0,0,0,0,0,0,0,0,0,0,0);
    public static final class Decision {
        public final State state;public final Action action;public final Metrics reference,recent;
        public final boolean latchRollback;public final double declinePp,pairedLossTail;
        private Decision(State state,Action action,Metrics reference,Metrics recent,boolean latchRollback){this.state=state;this.action=action;this.reference=reference;this.recent=recent;this.latchRollback=latchRollback;this.declinePp=100*(reference.candidateRate()-recent.candidateRate());this.pairedLossTail=lossTail(recent.incumbentWins,recent.candidateWins);}
        public String report(){return state+" | "+action+" | referensi "+reference+" | terbaru "+recent+" | penurunan "+(Double.isFinite(declinePp)?String.format(Locale.US,"%.1f pp",declinePp):"—")+". Cakupan hanya peluang terdaftar matang, bukan jadwal pasar yang diharapkan. Audit deskriptif; bukan probabilitas profit.";}
    }
    private static Action fallback(Scope s,Certification c){if("AUDIT_NEXT_CLOSE".equals(s.scope))return Action.AUDIT_ONLY;return c!=null&&c.incumbentValidated?Action.USE_VALIDATED_INCUMBENT:Action.SUPPRESS_UNVALIDATED_CHALLENGER;}
    private static Action unchanged(Scope s){return "AUDIT_NEXT_CLOSE".equals(s.scope)?Action.AUDIT_ONLY:Action.KEEP_CURRENT_POLICY;}
    public static Decision evaluate(Scope scope,List<ProspectiveDirectionEvidence.Row> rows,long asOf,Certification cert){
        if(scope==null||!scope.valid()||rows==null||rows.size()>MAX_ROWS||asOf<=0)return new Decision(State.INVALID_INPUT,Action.KEEP_CURRENT_POLICY,EMPTY,EMPTY,false);
        if(cert==null||!scope.equals(cert.scope)||cert.certifiedAt<=0||cert.certifiedAt>asOf||!cert.candidateValidated)return new Decision(State.UNVALIDATED,unchanged(scope),EMPTY,window(scope,rows,0,asOf),false);
        Metrics reference=window(scope,rows,0,cert.certifiedAt),recent=window(scope,rows,cert.certifiedAt,asOf);
        if(cert.alreadyRolledBack)return new Decision(State.ROLLBACK_LATCHED,fallback(scope,cert),reference,recent,true);
        if(reference.paired<MIN_PAIRS||reference.coverage()<MIN_COVERAGE)return new Decision(State.INSUFFICIENT_REFERENCE,fallback(scope,cert),reference,recent,false);
        if(recent.registered<MIN_PAIRS)return new Decision(State.INSUFFICIENT_RECENT,unchanged(scope),reference,recent,false);
        if(recent.coverage()<MIN_COVERAGE)return new Decision(State.LOW_COVERAGE,fallback(scope,cert),reference,recent,false);
        if(recent.paired<MIN_PAIRS)return new Decision(State.INSUFFICIENT_RECENT,unchanged(scope),reference,recent,false);
        double decline=reference.candidateRate()-recent.candidateRate(),relative=recent.incumbentRate()-recent.candidateRate();
        boolean temporal=decline>=MIN_DROP&&wilson(reference.candidateHits,reference.paired,false)>wilson(recent.candidateHits,recent.paired,true);
        boolean pairedLoss=relative>=MIN_DROP&&lossTail(recent.incumbentWins,recent.candidateWins)<=.025;
        if(temporal||pairedLoss)return new Decision(temporal?State.CONFIRMED_DRIFT:State.PAIRED_UNDERPERFORMANCE,fallback(scope,cert),reference,recent,!"AUDIT_NEXT_CLOSE".equals(scope.scope));
        return new Decision(decline>=MIN_DROP||relative>=MIN_DROP?State.INDICATION_ONLY:State.NO_LARGE_DECLINE_OBSERVED,unchanged(scope),reference,recent,false);
    }
    private static final class Target implements Comparable<Target>{
        final long open,close;Target(long open,long close){this.open=open;this.close=close;}
        @Override public int compareTo(Target t){int c=Long.compare(close,t.close);return c==0?Long.compare(open,t.open):c;}
    }
    private static final class Record {final ProspectiveDirectionEvidence.Row row;boolean conflict;Record(ProspectiveDirectionEvidence.Row row){this.row=row;}}
    /** Selection by event-time target; settlement and issuance must be visible at that cutoff. */
    private static Metrics window(Scope scope,List<ProspectiveDirectionEvidence.Row> rows,long from,long cutoff){
        TreeMap<Target,Record> byTarget=new TreeMap<>();
        for(ProspectiveDirectionEvidence.Row r:rows){
            if(r==null||!scope.equals(Scope.from(r))||r.issuedAt<=0||r.issuedAt<from||r.issuedAt>=cutoff||
                    r.targetOpen<=0||r.targetClose<=r.targetOpen||r.targetClose<=r.issuedAt||r.targetClose>cutoff)continue;
            Target target=new Target(r.targetOpen,r.targetClose);Record previous=byTarget.get(target);
            if(previous==null)byTarget.put(target,new Record(r));else previous.conflict=true;
        }
        int registered=0,known=0,paired=0,unknown=0,abstained=0,conflicts=0,overlap=0,ih=0,ch=0,cw=0,iw=0;
        long nextOpen=Long.MAX_VALUE;
        for(Map.Entry<Target,Record> e:byTarget.descendingMap().entrySet()){
            if(registered>=WINDOW)break;
            if(e.getKey().close>nextOpen){overlap++;continue;}
            nextOpen=e.getKey().open;registered++;
            Record rec=e.getValue();ProspectiveDirectionEvidence.Row r=rec.row;
            if(rec.conflict){conflicts++;unknown++;continue;}
            if(r.settledAt<r.targetClose||r.settledAt>cutoff||r.actual< -1||r.actual>1){unknown++;continue;}
            known++;if(!direction(r.incumbent)||!direction(r.candidate)){abstained++;continue;}
            paired++;boolean i=r.incumbent==r.actual,c=r.candidate==r.actual;
            if(i)ih++;if(c)ch++;if(c&&!i)cw++;if(i&&!c)iw++;
        }
        return new Metrics(registered,known,paired,unknown,abstained,conflicts,overlap,ih,ch,cw,iw);
    }
    private static boolean direction(int d){return d==1||d==-1;}
    private static double wilson(int hits,int n,boolean upper){
        if(n<=0)return Double.NaN;double p=(double)hits/n,z=1.96,z2=z*z;
        return (p+z2/(2*n)+(upper?1:-1)*z*Math.sqrt(p*(1-p)/n+z2/(4d*n*n)))/(1+z2/n);
    }
    private static double lossTail(int incumbentWins,int candidateWins){
        int n=incumbentWins+candidateWins;if(n==0)return 1;
        double p=Math.pow(.5,n),tail=0;for(int k=0;k<=n;k++){if(k>=incumbentWins)tail+=p;if(k<n)p*=((double)n-k)/(k+1);}return Math.min(1,tail);
    }
}

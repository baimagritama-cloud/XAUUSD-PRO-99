package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Automatic evidence review for the advisory direction lane. The production
 * forecast, target, notification, and BUY/SELL engines have no consumer here.
 * A certification/rollback is for the independent shadow policy only. */
public final class ProspectiveSelectionMonitor {
    private static final String PREFS="prospective_shadow_selection_v1";
    private static final long INTERVAL=300_000L;
    private static volatile Context app;
    private static long lastReview;
    private ProspectiveSelectionMonitor(){}
    static void initialize(Context context){if(context!=null)app=context.getApplicationContext();}
    static synchronized void reviewDue(){
        Context c=app;if(c==null)return;
        long elapsed=SystemClock.elapsedRealtime();
        if(lastReview!=0&&elapsed-lastReview<INTERVAL)return;
        lastReview=Math.max(1L,elapsed);
        try{review(c,System.currentTimeMillis(),true);}
        catch(RuntimeException e){Log.w("ProspectiveSelection","SHADOW_POLICY_REVIEW_FAILED",e);}
    }
    private enum Mode { CURRENT_UNCHANGED, SHADOW_CHALLENGER, SHADOW_INCUMBENT, WITHHOLD }
    /** A frozen advisory choice for this issuance. Never a trade or a notification. */
    static final class Choice {
        final String model;final int direction;final long policyAt;
        Choice(String model,int direction,long policyAt){this.model=model;this.direction=direction;this.policyAt=policyAt;}
    }
    static Choice choice(ProspectiveDirectionEvidence.Row row){
        Context c=app;
        if(c==null||row==null||row.issuedAt<=0)return new Choice("WITHHELD",0,0);
        try{
            String raw=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(key(ProspectiveModelSelection.Scope.from(row)),null);
            return choiceForState(row,raw);
        }catch(RuntimeException invalid){return new Choice("WITHHELD",0,0);}
    }
    static Choice choiceForState(ProspectiveDirectionEvidence.Row row,String raw){
            State state=State.decode(raw,row.issuedAt);
            if(state==null)return new Choice("INCUMBENT_UNCHANGED:"+row.incumbentVersion,row.incumbent,0);
            if(state.certifiedAt<=0||state.decidedAt>row.issuedAt)return new Choice("WITHHELD",0,0);
            if(state.mode==Mode.SHADOW_CHALLENGER&&!state.latched)return new Choice(row.candidateVersion,row.candidate,state.decidedAt);
            if(state.mode==Mode.SHADOW_INCUMBENT&&state.incumbentValidated)return new Choice(row.incumbentVersion,row.incumbent,state.decidedAt);
            return new Choice("WITHHELD",0,state.decidedAt);
    }
    private static final class State {
        final long certifiedAt,decidedAt;
        final boolean incumbentValidated,latched;
        final Mode mode;
        State(long certifiedAt,long decidedAt,boolean incumbentValidated,boolean latched,Mode mode){
            this.certifiedAt=certifiedAt;this.decidedAt=decidedAt;this.incumbentValidated=incumbentValidated;this.latched=latched;this.mode=mode;
        }
        String encode(){return certifiedAt+"|"+decidedAt+"|"+incumbentValidated+"|"+latched+"|"+mode.name();}
        static State decode(String value,long now){
            if(value==null)return null;
            try{
                String[] p=value.split("\\|",-1);if(p.length!=5)throw new IllegalArgumentException();
                long at=Long.parseLong(p[0]),decided=Long.parseLong(p[1]);
                if(at<=0||decided<at||decided>now||(!"true".equals(p[2])&&!"false".equals(p[2]))||(!"true".equals(p[3])&&!"false".equals(p[3])))throw new IllegalArgumentException();
                return new State(at,decided,Boolean.parseBoolean(p[2]),Boolean.parseBoolean(p[3]),Mode.valueOf(p[4]));
            }catch(RuntimeException invalid){return new State(0,now,false,true,Mode.WITHHOLD);}
        }
    }
    private static String key(ProspectiveModelSelection.Scope s){
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for(String x:Arrays.asList(s.kind,s.timeframe,s.regime,s.source,s.incumbentVersion,s.challengerVersion,Integer.toString(s.lead),Integer.toString(s.clockHour))){
                byte[] bytes=x.getBytes(StandardCharsets.UTF_8);digest.update(Integer.toString(bytes.length).getBytes(StandardCharsets.US_ASCII));digest.update((byte)':');digest.update(bytes);
            }
            StringBuilder out=new StringBuilder("scope_");for(byte b:digest.digest())out.append(String.format(Locale.US,"%02x",b&255));return out.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static Mode fallback(State cert,ProspectiveModelDrift.Decision d){
        return cert.incumbentValidated&&d.recent.paired>=ProspectiveModelDrift.MIN_PAIRS
            &&d.recent.coverage()>=ProspectiveModelDrift.MIN_COVERAGE
            &&ProspectiveModelSelection.wilsonLower(d.recent.incumbentHits,d.recent.paired)>=.60
            ?Mode.SHADOW_INCUMBENT:Mode.WITHHOLD;
    }
    public static synchronized String report(Context ctx,long now){
        initialize(ctx);return review(ctx,now,false);
    }
    private static String review(Context c,long now,boolean persist){
        List<ProspectiveDirectionEvidence.Row> evidence=ProspectiveDirectionLedger.evidence(now);
        Map<ProspectiveModelSelection.Scope,List<ProspectiveDirectionEvidence.Row>> cohorts=new LinkedHashMap<>();
        for(ProspectiveDirectionEvidence.Row r:evidence)if(r!=null&&r.issuedAt<=now)
            cohorts.computeIfAbsent(ProspectiveModelSelection.Scope.from(r),k->new ArrayList<>()).add(r);
        List<ProspectiveModelSelection.Scope> scopes=new ArrayList<>(cohorts.keySet());
        scopes.sort(Comparator.comparing(ProspectiveModelSelection.Scope::toString));
        SharedPreferences prefs=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        StringBuilder out=new StringBuilder();
        if(!persist)out.append(ProspectiveDirectionLedger.report(now)).append("\nSELEKSI + DETEKSI PENURUNAN MODEL (SHADOW)\n")
            .append("Seleksi otomatis hanya pada mesin audit arah terpisah. Tidak mengubah ramalan tayang, target, suara, hard gate atau probabilitas profit. Sertifikasi diperlukan; rollback tidak aktif ulang otomatis.\n");
        int eligible=0,latched=0,details=0;
        Map<String,int[]> summary=new LinkedHashMap<>();
        for(ProspectiveModelSelection.Scope scope:scopes){
            List<ProspectiveDirectionEvidence.Row> rows=cohorts.get(scope);
            ProspectiveModelSelection.Result stats=ProspectiveModelSelection.evaluate(scope,rows,now);
            String k=key(scope),stored=prefs.getString(k,null);
            State state=State.decode(stored,now);
            // Eligibility comes from chronologically separated, actually issued
            // and settled outcomes, never from historical replay/point estimate.
            if(state==null&&stats.eligibleForResearch&&persist){
                state=new State(now,now,stats.incumbentValidated,false,Mode.SHADOW_CHALLENGER);
                if(!prefs.edit().putString(k,state.encode()).commit())state=null;
            }
            ProspectiveModelDrift.Scope ds=ProspectiveModelDrift.Scope.from(rows.get(0));
            ProspectiveModelDrift.Certification cert=state==null||state.certifiedAt<=0?null:
                new ProspectiveModelDrift.Certification(ds,state.certifiedAt,state.incumbentValidated,true,state.latched);
            ProspectiveModelDrift.Decision drift=ProspectiveModelDrift.evaluate(ds,rows,now,cert);
            if(state!=null&&state.certifiedAt>0&&persist){
                boolean latch=state.latched||drift.latchRollback||drift.state==ProspectiveModelDrift.State.CONFIRMED_DRIFT||drift.state==ProspectiveModelDrift.State.PAIRED_UNDERPERFORMANCE;
                boolean unsafe=latch||!stats.eligibleForResearch||drift.state==ProspectiveModelDrift.State.LOW_COVERAGE||
                    drift.state==ProspectiveModelDrift.State.INSUFFICIENT_REFERENCE||drift.state==ProspectiveModelDrift.State.INVALID_INPUT;
                Mode mode=unsafe?fallback(state,drift):Mode.SHADOW_CHALLENGER;
                if(mode!=state.mode||latch!=state.latched){
                    State next=new State(state.certifiedAt,now,state.incumbentValidated,latch,mode);
                    if(prefs.edit().putString(k,next.encode()).commit())state=next;
                    else state=new State(state.certifiedAt,now,false,true,Mode.WITHHOLD);
                }
            }
            Mode policy=state==null?Mode.CURRENT_UNCHANGED:state.mode;
            if(state!=null&&state.latched)latched++;
            if(policy==Mode.SHADOW_CHALLENGER)eligible++;
            int[] count=summary.computeIfAbsent(scope.timeframe.equals("D1")&&scope.kind.equals("D1_HOUR")?"D1 per jam":scope.timeframe,x->new int[3]);count[0]++;
            if(policy==Mode.SHADOW_CHALLENGER)count[1]++;if(state!=null&&state.latched)count[2]++;
            if(!persist&&details<48){
                details++;
                out.append(stats.render()).append("  Kebijakan audit tersimpan: ").append(policy)
                    .append(state==null?" | belum tersertifikasi":state.latched?" | ROLLBACK TERKUNCI":" | hanya shadow").append('\n');
                out.append("  ").append(drift.report()).append('\n');
            }
        }
        if(persist)Log.i("ProspectiveSelection","PROSPECTIVE_SHADOW_POLICY cohorts="+scopes.size()+" eligible="+eligible+" rollback="+latched);
        else {
            out.append("\nRingkasan kohort (termasuk detail di luar batas tampilan):\n");
            for(Map.Entry<String,int[]> e:summary.entrySet())out.append(e.getKey()).append(" | kohort ").append(e.getValue()[0])
                .append(" | pilihan kandidat ").append(e.getValue()[1]).append(" | rollback ").append(e.getValue()[2]).append('\n');
            if(scopes.size()>details)out.append("Detail dibatasi ").append(details).append('/').append(scopes.size()).append(" kohort; ringkasan mencakup semuanya.\n");
            if(scopes.isEmpty())out.append("Menunggu market LIVE dan hasil yang benar-benar selesai. Tidak ada model baru dipilih.\n");
        }
        return out.toString();
    }
}

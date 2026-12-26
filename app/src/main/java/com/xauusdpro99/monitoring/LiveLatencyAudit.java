package com.xauusdpro99.monitoring;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Process-local bounded diagnostics, not part of any market/voice admission decision.
 * Monotonic timestamps refer to a validated BiQuote receipt and the actual analysis or TTS callback.
 * OHLC analysis can start before the reference quote is selected; it is not a causal tick-trigger.
 */
public final class LiveLatencyAudit {
    static final int LIMIT=256;
    static final long MAX_QUOTE_NS=15_000_000_000L, MAX_CALLBACK_NS=60_000_000_000L;
    public static final class Analysis {
        public final long epoch, receiptNs, receivedWallMs, startedNs, confirmedNs;
        public final String lane;
        public final int events;
        private Analysis(long epoch,long receiptNs,long wall,long started,long confirmed,String lane,int events){
            this.epoch=epoch;this.receiptNs=receiptNs;receivedWallMs=wall;startedNs=started;confirmedNs=confirmed;this.lane=lane;this.events=events;
        }
    }
    private static final class Pending {
        final Analysis a;
        final long requestNs;
        final String label;
        Pending(Analysis a,long requestNs,String label){this.a=a;this.requestNs=requestNs;this.label=label;}
    }
    private static final class VoiceResult {
        final Pending p;
        final long startedNs,ttsRequestNs;
        final String status;
        VoiceResult(Pending p,long ns,long ttsNs,String status){this.p=p;startedNs=ns;ttsRequestNs=ttsNs;this.status=status;}
    }
    private static final class Popup {
        final Analysis a;
        final long returnedNs;
        final boolean posted;
        Popup(Analysis a,long returnedNs,boolean posted){this.a=a;this.returnedNs=returnedNs;this.posted=posted;}
    }
    public interface VoiceObserver { void result(String lane,long requestNs,long receiptToStartNs); }
    private final Consumer<String> sink;
    private final VoiceObserver observer;
    private final ArrayDeque<Analysis> analyses=new ArrayDeque<>();
    private final ArrayDeque<VoiceResult> voices=new ArrayDeque<>();
    private final ArrayDeque<Popup> popups=new ArrayDeque<>();
    private final LinkedHashMap<Long,Pending> pending=new LinkedHashMap<>();
    private long sequence;
    public LiveLatencyAudit(Consumer<String> sink){this(sink,null);}
    public LiveLatencyAudit(Consumer<String> sink,VoiceObserver observer){this.sink=sink;this.observer=observer;}
    private void emit(String s){if(sink!=null)try{sink.accept(s);}catch(RuntimeException ignored){}}
    private static <T> void append(ArrayDeque<T> q,T item){if(q.size()>=LIMIT)q.removeFirst();q.addLast(item);}
    public synchronized Analysis analysis(boolean fresh,long epoch,long receivedNs,long receivedWallMs,long startedNs,long confirmedNs,String lane,int events){
        if(!fresh||receivedNs<=0||receivedWallMs<=0||startedNs<=0||confirmedNs<startedNs
                ||confirmedNs<receivedNs||confirmedNs-receivedNs>MAX_QUOTE_NS||lane==null||events<0)return null;
        Analysis a=new Analysis(epoch,receivedNs,receivedWallMs,startedNs,confirmedNs,lane,events);
        append(analyses,a);
        emit("LIVE_LATENCY_ANALYSIS lane="+lane+" epoch="+epoch+" quote_received_ms="+receivedWallMs
                +" quote_receive_ns="+receivedNs+" analysis_start_ns="+startedNs+" confirm_ns="+confirmedNs
                +" receipt_to_confirm_ns="+(confirmedNs-receivedNs)+" analysis_ns="+(confirmedNs-startedNs)+" events="+events);
        return a;
    }
    public synchronized void popup(Analysis a,long returnedNs,boolean posted){
        if(a==null||returnedNs<a.confirmedNs)return;
        append(popups,new Popup(a,returnedNs,posted));
        emit("LIVE_LATENCY_POPUP lane="+a.lane+" quote_receive_ns="+a.receiptNs
                +" confirm_to_return_ns="+(returnedNs-a.confirmedNs)+" posted="+posted);
    }
    public synchronized long requestVoice(Analysis a,long requestNs,String label){
        expire(requestNs);
        if(a==null||requestNs<a.confirmedNs||requestNs-a.receiptNs>MAX_QUOTE_NS)return -1;
        if(pending.size()>=LIMIT){
            Map.Entry<Long,Pending> oldest=pending.entrySet().iterator().next();
            finish(oldest.getKey(),oldest.getValue(),0,0,"CAPACITY_NO_CALLBACK");
        }
        long id=++sequence;
        pending.put(id,new Pending(a,requestNs,label));
        emit("LIVE_LATENCY_VOICE_REQUEST id="+id+" lane="+a.lane+" epoch="+a.epoch
                +" quote_receive_ns="+a.receiptNs+" confirm_ns="+a.confirmedNs+" request_ns="+requestNs+" label="+label);
        return id;
    }
    /** Only call from the real TTS onStart callback, with its monotonic timestamp. */
    public synchronized void voiceStarted(long id,long callbackNs,long ttsRequestNs,long currentEpoch){
        Pending p=pending.get(id);
        if(p==null||callbackNs<p.requestNs)return;
        if(callbackNs-p.requestNs>MAX_CALLBACK_NS){finish(id,p,0,0,"NO_CALLBACK_WITHIN_60S");return;}
        if(currentEpoch!=p.a.epoch){finish(id,p,0,0,"EPOCH_CHANGED_AT_CALLBACK");return;}
        finish(id,p,callbackNs,ttsRequestNs>=p.requestNs&&ttsRequestNs<=callbackNs?ttsRequestNs:0L,"START_CALLBACK");
    }
    private void finish(long id,Pending p,long ns,long ttsNs,String status){
        pending.remove(id);
        append(voices,new VoiceResult(p,ns,ttsNs,status));
        if(observer!=null)try{observer.result(p.a.lane,p.requestNs,ns>0?ns-p.a.receiptNs:-1L);}catch(RuntimeException ignored){}
        String extra=ns>0?" callback_ns="+ns+" request_to_start_ns="+(ns-p.requestNs)
                +" confirm_to_start_ns="+(ns-p.a.confirmedNs)+" receipt_to_start_ns="+(ns-p.a.receiptNs):"";
        if(ttsNs>0)extra+=" tts_request_ns="+ttsNs+" request_to_tts_ns="+(ttsNs-p.requestNs)+" tts_to_start_ns="+(ns-ttsNs);
        emit("LIVE_LATENCY_VOICE_RESULT id="+id+" lane="+p.a.lane+" status="+status+extra+" label="+p.label);
    }
    public synchronized void expire(long nowNs){
        for(Long id:new ArrayList<>(pending.keySet())){
            Pending p=pending.get(id);
            if(nowNs>=p.requestNs&&nowNs-p.requestNs>MAX_CALLBACK_NS)finish(id,p,0,0,"NO_CALLBACK_WITHIN_60S");
        }
    }
    public synchronized void close(long nowNs){
        expire(nowNs);
        for(Long id:new ArrayList<>(pending.keySet()))finish(id,pending.get(id),0,0,"SERVICE_STOP_NO_CALLBACK");
    }
    private static String stats(ArrayList<Long> ns){
        if(ns.isEmpty())return "n=0 (belum ada sampel)";
        Collections.sort(ns);
        int i=(int)Math.ceil(ns.size()*.95)-1;
        return "n="+ns.size()+", p95="+ms(ns.get(i))+" ms, max="+ms(ns.get(ns.size()-1))+" ms";
    }
    private static String ms(long ns){return String.format(java.util.Locale.US,"%.2f",ns/1_000_000d);}
    public synchronized String summary(long nowNs){
        expire(nowNs);
        StringBuilder b=new StringBuilder("AUDIT LATENSI LIVE — Background Monitoring (maks. 256 sampel terakhir per jenis; sesi service ini).\n");
        b.append("OHLC/forecast memakai tick LIVE sebagai referensi, bukan pemicu setiap analisis. Callback TTS bukan bukti suara terdengar.\n");
        for(String lane:new String[]{"OHLC_EVAL","LIVE_ZONE","FAST_FORECAST","M1_PREVIEW","M1_CONFIRMED"}){
            ArrayList<Long> receipt=new ArrayList<>(),work=new ArrayList<>(),popup=new ArrayList<>(),dispatch=new ArrayList<>();
            ArrayList<Long> queue=new ArrayList<>(),end=new ArrayList<>(),queueBell=new ArrayList<>(),ttsEngine=new ArrayList<>();
            int missing=0,waiting=0,popupFailed=0,events=0;
            for(Analysis a:analyses)if(lane.equals(a.lane)){receipt.add(a.confirmedNs-a.receiptNs);work.add(a.confirmedNs-a.startedNs);events+=a.events;}
            for(Popup p:popups)if(lane.equals(p.a.lane)){if(p.posted)popup.add(p.returnedNs-p.a.confirmedNs);else popupFailed++;}
            for(VoiceResult v:voices)if(lane.equals(v.p.a.lane)){
                if(v.startedNs>0){dispatch.add(v.p.requestNs-v.p.a.confirmedNs);queue.add(v.startedNs-v.p.requestNs);end.add(v.startedNs-v.p.a.receiptNs);
                    if(v.ttsRequestNs>0){queueBell.add(v.ttsRequestNs-v.p.requestNs);ttsEngine.add(v.startedNs-v.ttsRequestNs);}}
                else missing++;
            }
            for(Pending p:pending.values())if(lane.equals(p.a.lane))waiting++;
            b.append("\n").append(lane).append(" • event=").append(events)
             .append("\nReceipt → selesai: ").append(stats(receipt)).append("\nDurasi analisis: ").append(stats(work))
             .append("\nSelesai → popup berhasil: ").append(stats(popup)).append(" • gagal=").append(popupFailed)
             .append("\nSelesai → permintaan TTS: ").append(stats(dispatch))
             .append("\nPermintaan voice → tts.speak (antrean/bel): ").append(stats(queueBell))
             .append("\ntts.speak → callback TTS: ").append(stats(ttsEngine))
             .append("\nPermintaan → callback TTS: ").append(stats(queue))
             .append("\nReceipt → callback TTS: ").append(stats(end))
             .append("\nCallback belum ada: ").append(waiting).append(" • tidak terverifikasi: ").append(missing).append("\n");
        }
        b.append("\nAudit terhubung untuk alert pasar/service, voice forecast cepat dan M1 mandiri; posisi zona mandiri, D1 hourly, NEWS dan fallback UI belum dihubungkan.");
        return b.toString();
    }
}

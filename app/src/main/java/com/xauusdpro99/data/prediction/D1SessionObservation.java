package com.xauusdpro99.data.prediction;

/**
 * Observation only: an explicit provider CLOSED followed by a fresh explicit OPEN.
 * A missing quote, app startup, reconnect, or D1 bucket rollover is not an opening.
 * We report the observed interval, not an official exchange or broker calendar.
 */
public final class D1SessionObservation {
    static final long MAX_OBSERVATION_GAP=90_000L;
    private static final long LIVE_MAX_AGE=15_000L;
    private long lastReceived, lastClosed, openingSource, openingObserved, openingLower, version;
    private boolean live;
    public static final class Snapshot {
        public final long version,source,observed,lower,lastReceived;
        public final boolean live;
        Snapshot(long v,long s,long o,long l,long r,boolean live){
            version=v;source=s;observed=o;lower=l;lastReceived=r;this.live=live;
        }
        public boolean sameLiveSession(Snapshot prior){return live&&prior!=null&&prior.live&&version==prior.version;}
        public boolean observedOpening(){return source>0&&observed>0&&lower>0;}
        public long firstSlot(long bucket,long hour){return observedOpening()?Math.max(bucket,Math.floorDiv(source,hour)*hour):bucket;}
        /** Forecast horizon only, NOT the provider session end. Keep the observed start over UTC midnight. */
        public long conditionalWindow(long bucket,long hour,long now){
            if(!observedOpening()||!live||hour<=0)return bucket;
            long opened=Math.floorDiv(source,hour)*hour;
            return opened<=now&&now-opened<24*hour?opened:bucket;
        }
    }
    public synchronized void disconnect(){
        if(lastReceived!=0||live||lastClosed!=0){version++;lastReceived=0;lastClosed=0;openingSource=openingObserved=openingLower=0;live=false;}
    }
    public synchronized void tick(String marketState,boolean freshLive,long received,Long source,long now){
        if(received<=0||received>now||now-received>15_000L||received<=lastReceived)return;
        // A stale LIVE interval must not revive an old plan or queued voice.
        if(lastReceived>0&&received-lastReceived>(live?LIVE_MAX_AGE:MAX_OBSERVATION_GAP))disconnect();
        lastReceived=received;
        if("closed".equalsIgnoreCase(marketState)){
            if(live||lastClosed==0)version++;
            live=false;openingSource=openingObserved=openingLower=0;lastClosed=received;return;
        }
        if(!freshLive){
            if(live||lastClosed!=0)version++;
            live=false;lastClosed=0;openingSource=openingObserved=openingLower=0;return;
        }
        if(!live){
            version++;
            if("open".equalsIgnoreCase(marketState)&&lastClosed>0&&received-lastClosed<=MAX_OBSERVATION_GAP&&
                    source!=null&&source>0&&source>=received-15_000L&&source<=received+2_000L&&source>=lastClosed-2_000L){
                openingSource=source;openingObserved=received;openingLower=lastClosed;
            }
            lastClosed=0;live=true;
        }
    }
    public synchronized Snapshot snapshot(long now){
        boolean current=live&&lastReceived>0&&now>=lastReceived&&now-lastReceived<=LIVE_MAX_AGE;
        return new Snapshot(version,openingSource,openingObserved,openingLower,lastReceived,current);
    }
}

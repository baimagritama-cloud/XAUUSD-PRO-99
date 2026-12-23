package com.xauusdpro99.voice;
/** Shared state across mutually exclusive service and Activity. Stale data is not an exit. */
final class ZonePresenceCadence {
    static final long STABLE_MS=1000L,RETRY_MS=15000L,MIN_INTERVAL_MS=15000L;
    private static final class Side {
        int observed=-1,announced;
        long stableAt,offeredAt=-1,lastAccepted=-1,token;
    }
    private final Side demand=new Side(),supply=new Side();
    private long sequence;
    private Side side(boolean isSupply){return isSupply?supply:demand;}
    synchronized void reset(){
        for(Side s:new Side[]{demand,supply}){
            s.observed=-1;s.announced=0;s.stableAt=0;s.offeredAt=-1;s.lastAccepted=-1;s.token=++sequence;
        }
    }
    synchronized void suspend(){
        for(Side s:new Side[]{demand,supply}){s.observed=-1;s.offeredAt=-1;s.token=++sequence;}
    }
    synchronized ZonePresenceSpeech offer(boolean isSupply,int mask,int validMask,long elapsed){
        Side s=side(isSupply);
        mask&=validMask;
        if(validMask==0)return null;
        if(s.observed!=mask){s.observed=mask;s.stableAt=elapsed;s.offeredAt=-1;s.token=++sequence;return null;}
        if(elapsed<s.stableAt||elapsed-s.stableAt<STABLE_MS)return null;
        if((s.announced&~validMask)!=0)return null;
        if(mask==0){s.announced=0;return null;}
        if(mask==s.announced)return null;
        if(s.lastAccepted>=0&&elapsed-s.lastAccepted<MIN_INTERVAL_MS)return null;
        if(s.offeredAt>=0&&elapsed-s.offeredAt<RETRY_MS)return null;
        s.offeredAt=elapsed;s.token=++sequence;
        return new ZonePresenceSpeech(isSupply,mask,s.token);
    }
    synchronized boolean pending(ZonePresenceSpeech message,long elapsed){
        Side s=side(message.supply);
        return s.token==message.token&&s.observed==message.mask&&s.announced!=message.mask&&s.offeredAt>=0&&elapsed>=s.offeredAt&&elapsed-s.offeredAt<=RETRY_MS;
    }
    synchronized void accepted(ZonePresenceSpeech message,long elapsed){
        if(!pending(message,elapsed))return;
        Side s=side(message.supply);s.announced=message.mask;s.lastAccepted=elapsed;s.offeredAt=-1;
    }
}

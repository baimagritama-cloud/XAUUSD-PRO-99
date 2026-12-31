package com.xauusdpro99.data.prediction;

import java.util.*;

/** Active immutable per-origin M5 target receipts. Disk remains the authority across process restart. */
final class M5TargetReceiptBook {
    static final class Entry {
        final String kind,direction;
        final long window,issued,end;
        final double target;
        Entry(String kind,String direction,long window,long issued,long end,double target){
            this.kind=kind;this.direction=direction;this.window=window;this.issued=issued;this.end=end;this.target=target;
        }
        String key(){return kind+":"+window;}
        boolean valid(){
            int m="M5_HORIZON_10".equals(kind)?10:"M5_HORIZON_15".equals(kind)?15:"M5_HORIZON_30".equals(kind)?30:0;
            return m>0&&window>0&&window%300_000L==0&&issued>=window&&issued-window<300_000L&&
                end-window==m*60_000L&&issued<end&&ForecastTargetTouch.price(target)&&
                ("BULLISH".equals(direction)||"BEARISH".equals(direction));
        }
        boolean matches(Entry b){return b!=null&&key().equals(b.key())&&issued==b.issued&&end==b.end&&
            direction.equals(b.direction)&&Double.compare(target,b.target)==0;}
    }
    private final Map<String,Entry> active=new LinkedHashMap<>();
    private final Map<String,Entry> inFlight=new HashMap<>();
    synchronized boolean remember(Entry e,long now){
        prune(now);
        if(e==null||!e.valid()||e.end<=now||active.containsKey(e.key()))return false;
        active.put(e.key(),e);return true;
    }
    /** The persisted immutable row wins over a duplicate in-memory issue after restart. */
    synchronized void restore(Entry e,long now){
        prune(now);
        if(e==null||!e.valid()||e.end<=now)return;
        Entry old=active.get(e.key());
        if(old==null||!old.matches(e)){active.put(e.key(),e);inFlight.remove(e.key());}
    }
    synchronized List<Entry> reserveHits(Long source,long now,double mid){
        prune(now);List<Entry> result=new ArrayList<>();
        for(Entry e:active.values())if(!inFlight.containsKey(e.key())&&
                ForecastTargetTouch.eligible(e.issued,e.end,source,now)&&ForecastTargetTouch.reached(e.direction,e.target,mid)){
            inFlight.put(e.key(),e);result.add(e);
        }
        return result;
    }
    synchronized void completed(Entry e,boolean durableOrNoLongerActive){
        if(inFlight.get(e.key())==e)inFlight.remove(e.key());
        if(durableOrNoLongerActive&&active.get(e.key())==e)active.remove(e.key());
    }
    synchronized void discard(Entry e){
        if(e!=null&&active.get(e.key())==e){active.remove(e.key());inFlight.remove(e.key());}
    }
    private void prune(long now){
        Iterator<Map.Entry<String,Entry>> it=active.entrySet().iterator();
        while(it.hasNext()){
            Map.Entry<String,Entry> p=it.next();
            if(p.getValue().end<=now){inFlight.remove(p.getKey());it.remove();}
        }
    }
}

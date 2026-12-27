package com.xauusdpro99;

/** Use the touch event clock, not processing/render latency, to classify motion. */
final class DockHoldGesture {
    enum Decision { WAIT, SCROLL, HOLD }
    static Decision classify(long down,long event,int holdMs,float dx,float dy,int slop) {
        if(event>=down&&event-down>=Math.max(1,holdMs))return Decision.HOLD;
        return dx*dx+dy*dy>=Math.max(1,slop)*(float)Math.max(1,slop)?Decision.SCROLL:Decision.WAIT;
    }
    private DockHoldGesture(){}
}

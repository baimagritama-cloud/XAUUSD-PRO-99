package com.xauusdpro99.voice;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.ArrayList;
import java.util.List;
/** Informational position only, not a directional or entry signal. */
public final class ZonePresenceSpeech {
    final boolean supply;
    final int mask;
    final long token;
    ZonePresenceSpeech(boolean supply,int mask,long token){this.supply=supply;this.mask=mask;this.token=token;}
    public List<String> frameNames(){
        List<String> frames=new ArrayList<>();
        for(CandleTimeframe tf:CandleTimeframe.values())if((mask&(1<<tf.ordinal()))!=0)frames.add(tf.name());
        return frames;
    }
    public String text(){
        List<String> frames=frameNames();
        if(frames.isEmpty())return null;
        String joined=frames.size()==1?frames.get(0):String.join(", ",frames.subList(0,frames.size()-1))+" dan "+frames.get(frames.size()-1);
        return "Sekarang harga berada di area "+(supply?"supply":"demand")+" "+joined+".";
    }
}

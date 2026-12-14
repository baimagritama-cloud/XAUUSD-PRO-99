package com.xauusdpro99;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Offline candidate parser only. Never promotes imported quotes to LIVE. */
public final class LocalHistoryCandidate {
    private LocalHistoryCandidate() {}
    public static final class Bar {
        public final long timestamp;
        private final double[] prices;
        Bar(long timestamp, double[] prices) { this.timestamp=timestamp; this.prices=prices.clone(); }
        public double price(int index) { return prices[index]; }
    }
    private static final String[] KEYS={"o","h","l","c","ao","ah","al","ac"};
    public static List<Bar> read(InputStream input, int seconds, long closedBefore) throws IOException {
        ArrayList<Bar> bars=new ArrayList<>();
        readEach(input,seconds,closedBefore,bars::add);
        return Collections.unmodifiableList(bars);
    }

    interface BarSink { void accept(Bar bar); }

    /** Bounded-memory parser; caller must roll back all sink writes on any failure. */
    static int readEach(InputStream input,int seconds,long closedBefore,BarSink sink) throws IOException {
        if(seconds<=0 || closedBefore<=0 || input==null || sink==null) throw new IllegalArgumentException();
        int count=0;
        long previous=-1;
        try(JsonReader reader=new JsonReader(new InputStreamReader(new GZIPInputStream(input),StandardCharsets.UTF_8))) {
            reader.beginArray();
            while(reader.hasNext()) {
                if(count>=600000) throw new IOException("Candidate size limit");
                long ts=-1; boolean seenTs=false;
                double[] p=new double[8]; Arrays.fill(p,Double.NaN);
                reader.beginObject();
                while(reader.hasNext()) {
                    String key=reader.nextName();
                    if(key.equals("ts")) {
                        if(seenTs) throw new IOException("Duplicate timestamp field");
                        seenTs=true; ts=reader.nextLong();
                    } else {
                        int i=Arrays.asList(KEYS).indexOf(key);
                        if(i<0) reader.skipValue();
                        else {
                            if(!Double.isNaN(p[i])) throw new IOException("Duplicate OHLC field");
                            p[i]=reader.nextDouble();
                            if(!Double.isFinite(p[i]) || p[i]<=0) throw new IOException("Invalid price");
                        }
                    }
                }
                reader.endObject();
                if(ts<=0 || ts<=previous || ts%seconds!=0 || ts>closedBefore-seconds) throw new IOException("Invalid or unclosed timestamp");
                for(double v:p) if(!Double.isFinite(v)||v<=0) throw new IOException("Missing OHLC");
                for(int i=0;i<8;i+=4) if(p[i+2]>Math.min(p[i],p[i+3]) || p[i+1]<Math.max(p[i],p[i+3])) throw new IOException("Invalid OHLC geometry");
                for(int i=0;i<4;i++) if(p[i]>p[i+4]) throw new IOException("Crossed candidate BID/ASK");
                sink.accept(new Bar(ts,p)); count++; previous=ts;
            }
            reader.endArray();
            if(reader.peek()!=JsonToken.END_DOCUMENT || count==0) throw new IOException("Invalid candidate document");
        } catch(IllegalStateException|NumberFormatException e) { throw new IOException("Invalid candidate JSON",e); }
        return count;
    }
}

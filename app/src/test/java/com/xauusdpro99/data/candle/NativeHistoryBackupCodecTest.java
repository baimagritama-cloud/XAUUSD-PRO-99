package com.xauusdpro99.data.candle;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import static org.junit.Assert.*;

public class NativeHistoryBackupCodecTest {
    private static final long NOW=1800000000000L;
    private static Candle bar(CandleTimeframe tf,long offset,double close,String source,boolean open,long receipt) {
        long ts=NOW-NOW%tf.durationMs-offset*tf.durationMs;
        return new Candle("XAUUSD",tf,ts,2000,2010,1990,close,1.25,7,open,source,receipt);
    }
    private static Candle nativeBar(CandleTimeframe tf,long offset,double close) {
        return bar(tf,offset,close,NativeHistoryBackupCodec.SQLITE_SOURCE,false,NOW);
    }
    private byte[] write(Candle... bars)throws IOException {
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        Iterator<Candle> iterator=Arrays.asList(bars).iterator();
        NativeHistoryBackupCodec.write(output,NOW,()->iterator.hasNext()?iterator.next():null);
        return output.toByteArray();
    }
    private void rejects(byte[] bytes,long time) throws Exception {
        try {NativeHistoryBackupCodec.read(new ByteArrayInputStream(bytes),time,null);fail("invalid snapshot accepted");}
        catch(IOException expected){}
    }
    @Test public void exactMultiTimeframeRoundTrip()throws Exception {
        byte[] bytes=write(nativeBar(CandleTimeframe.M1,3,2001),nativeBar(CandleTimeframe.M1,1,2005),
                nativeBar(CandleTimeframe.H4,1,2003));
        List<Candle> rows=new ArrayList<>();
        NativeHistoryBackupCodec.Summary summary=NativeHistoryBackupCodec.read(new ByteArrayInputStream(bytes),NOW,rows::add);
        assertEquals(NOW,summary.capturedAt);assertEquals(3,summary.rows);assertEquals(32,summary.checksum.length);
        assertEquals(CandleTimeframe.H4,rows.get(2).timeframe);assertEquals(2005,rows.get(1).close,0);
        assertEquals(1.25,rows.get(0).volume,0);assertEquals(7,rows.get(0).tickVolume);
        assertEquals(NOW,rows.get(1).receivedAtMs);assertFalse(rows.get(0).isOpen);
        assertEquals(NativeHistoryBackupCodec.SQLITE_SOURCE,rows.get(0).source);
    }
    @Test public void rejectsChecksumTruncationTrailingAndFutureClock()throws Exception {
        byte[] bytes=write(nativeBar(CandleTimeframe.M1,1,2001));
        byte[] tampered=bytes.clone();tampered[tampered.length-1]^=1;
        rejects(tampered,NOW);rejects(Arrays.copyOf(bytes,bytes.length-1),NOW);
        rejects(Arrays.copyOf(bytes,bytes.length+1),NOW);rejects(bytes,NOW-1);
    }
    @Test public void rejectsNonNativeCandidateRunningAndInvalidReceipt()throws Exception {
        for(Candle c:Arrays.asList(
                bar(CandleTimeframe.M1,1,2001,"EVTradeLabs BID",false,NOW),
                nativeBar(CandleTimeframe.M2,1,2001),
                bar(CandleTimeframe.M1,0,2001,NativeHistoryBackupCodec.SQLITE_SOURCE,true,NOW),
                bar(CandleTimeframe.M1,1,2001,NativeHistoryBackupCodec.SQLITE_SOURCE,false,NOW-120000),
                bar(CandleTimeframe.M1,1,2001,NativeHistoryBackupCodec.SQLITE_SOURCE,false,NOW+1),
                nativeBar(CandleTimeframe.M1,1,Double.NaN))) {
            try {write(c);fail("invalid row accepted");}catch(IOException expected){}
        }
    }
    @Test public void rejectsDuplicatesReversedKeysAndEmptyHistory()throws Exception {
        Candle a=nativeBar(CandleTimeframe.M1,2,2001),b=nativeBar(CandleTimeframe.M1,1,2002);
        try {write(a,a);fail("duplicate");}catch(IOException expected){}
        try {write(b,a);fail("reverse");}catch(IOException expected){}
        try {write(nativeBar(CandleTimeframe.H4,1,2001),a);fail("reverse TF");}catch(IOException expected){}
        try {write();fail("empty");}catch(IOException expected){}
    }
}

package com.xauusdpro99.data.structure;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class ZonePresenceSnapshotTest {
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,long now,boolean stale){
        long open=now-Math.floorMod(now,tf.durationMs)-tf.durationMs;
        CandleEngine engine=new CandleEngine(tf);
        Candle bar=new Candle("XAUUSD",tf,open,3600,3603,3597,3600,0,0,false,"BiQuote OHLC REST",now);
        engine.replaceFromServer(Collections.singletonList(bar),now,"BiQuote OHLC REST");
        return engine.snapshot(stale?now+Math.max(120000L,tf.durationMs*2L)+1:now);
    }
    private static SupplyDemandEngine.Zone zone(CandleTimeframe tf,SupplyDemandEngine.ZoneType kind,long now,SupplyDemandEngine.ZoneStatus status){
        return new SupplyDemandEngine.Zone("fixture",tf.name(),kind,3601,3599,now-1000,0,status,0,now,"fixture");
    }
    @Test public void onlyCurrentValidatedMembershipAndNoDependenceOnAlertClaims(){
        long now=1800000000000L;
        Map<CandleTimeframe,CandleEngine.Snapshot> bars=new EnumMap<>(CandleTimeframe.class);
        Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:Arrays.asList(CandleTimeframe.M5,CandleTimeframe.M15,CandleTimeframe.H1,CandleTimeframe.H4)){
            bars.put(tf,snapshot(tf,now,tf==CandleTimeframe.H4));
            SupplyDemandEngine.ZoneType side=tf==CandleTimeframe.H1?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND;
            zones.put(tf,new SupplyDemandEngine.Result(tf.name(),Arrays.asList(zone(tf,side,now,SupplyDemandEngine.ZoneStatus.FRESH),
                    zone(tf,side==SupplyDemandEngine.ZoneType.DEMAND?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND,now,SupplyDemandEngine.ZoneStatus.INVALIDATED)),Collections.emptyList(),now,"VALID CLOSED OHLC"));
        }
        MarketAlertEngine.Input input=new MarketAlertEngine.Input(bars,null,null,zones,null,null,now);
        MarketAlertEngine engine=new MarketAlertEngine();
        List<MarketAlertEngine.Alert> alerts=engine.evaluateLiveZones(input,3600,now);
        MarketAlertEngine.ZonePresence first=engine.currentZonePresence(input,3600,now);
        assertNotNull(first);
        assertEquals((1<<CandleTimeframe.M5.ordinal())|(1<<CandleTimeframe.M15.ordinal()),first.demandMask);
        assertEquals(1<<CandleTimeframe.H1.ordinal(),first.supplyMask);
        assertEquals(first.demandMask|first.supplyMask,first.validMask);
        int footerMask=0;
        for(CandleTimeframe tf:CandleTimeframe.values())if(MarketAlertEngine.zoneInputFresh(input,tf,now))footerMask|=1<<tf.ordinal();
        assertEquals("Footer must use the same eligible LIVE inputs as notification membership",first.validMask,footerMask);
        assertFalse(MarketAlertEngine.zoneInputFresh(null,CandleTimeframe.M5,now));
        assertFalse(MarketAlertEngine.zoneInputFresh(input,CandleTimeframe.M5,now-1));
        assertFalse(MarketAlertEngine.zoneInputFresh(input,CandleTimeframe.M5,now+CandleTimeframe.M5.durationMs+1));
        assertFalse(MarketAlertEngine.zoneInputFresh(input,CandleTimeframe.H4,now));
        assertFalse(MarketAlertEngine.validZone(zone(CandleTimeframe.M5,SupplyDemandEngine.ZoneType.DEMAND,now,SupplyDemandEngine.ZoneStatus.INVALIDATED),CandleTimeframe.M5,now));
        for(MarketAlertEngine.Alert alert:alerts)engine.acknowledgeLiveZoneClaim(alert,now);
        assertTrue(engine.evaluateLiveZones(input,3600,now+1000).isEmpty());
        assertEquals(first.demandMask,engine.currentZonePresence(input,3600,now+1000).demandMask);
        assertNull(engine.currentZonePresence(input,3600,now+7000));
        assertNull(engine.currentZonePresence(input,3602,now+1000));
        assertNull(engine.currentZonePresence(null,3600,now+1000));
        engine.evaluateLiveZones(input,3602,now+2000);
        assertEquals(0,engine.currentZonePresence(input,3602,now+2000).demandMask);
        assertEquals(0,engine.currentZonePresence(input,3602,now+2000).supplyMask);
    }
}

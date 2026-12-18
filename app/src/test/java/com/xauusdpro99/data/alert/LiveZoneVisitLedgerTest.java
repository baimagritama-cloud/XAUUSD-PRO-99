package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveZoneVisitLedgerTest {
 @Test public void rejectedAttemptRetriesWithoutLosingApproach(){
  LiveZoneVisitLedger l=new LiveZoneVisitLedger();
  assertEquals("dari atas",l.candidate("M3:DEMAND","zoneA","dari atas",1000,0));
  assertNull(l.candidate("M3:DEMAND","zoneA","dari dalam area",5999,0));
  assertEquals("dari atas",l.candidate("M3:DEMAND","zoneA","dari dalam area",6000,0));
  assertFalse(l.acknowledge("M3:DEMAND","zoneA",1000,6001));
  assertTrue(l.acknowledge("M3:DEMAND","zoneA",6000,6001));
  assertNull(l.candidate("M3:DEMAND","zoneA","dari dalam area",20000,0));
 }
 @Test public void reentryAndNewIdentityRespectDurableCooldown(){
  LiveZoneVisitLedger l=new LiveZoneVisitLedger();
  assertNotNull(l.candidate("M5:SUPPLY","zoneA","dari bawah",1000,60000));
  assertTrue(l.acknowledge("M5:SUPPLY","zoneA",1000,1001));
  l.leave("M5:SUPPLY");
  assertNull(l.candidate("M5:SUPPLY","zoneB","dari bawah",2000,60000));
  assertEquals("dari bawah",l.candidate("M5:SUPPLY","zoneB","dari dalam area",61001,60000));
  assertNotNull(l.candidate("M15:SUPPLY","zoneC","dari bawah",61001,60000));
 }
 @Test public void staleAnalysisOrGapResetsVisitNotDurableCooldown(){
  LiveZoneVisitLedger l=new LiveZoneVisitLedger();
  assertNotNull(l.candidate("H1:DEMAND","zoneA","dari atas",1000,60000));
  assertTrue(l.acknowledge("H1:DEMAND","zoneA",1000,1001));
  l.resetVisits();assertNull(l.currentIdentity("H1:DEMAND"));
  assertNull(l.candidate("H1:DEMAND","zoneA","belum terkonfirmasi",3000,60000));
  assertEquals("belum terkonfirmasi",l.candidate("H1:DEMAND","zoneA","dari atas",61001,60000));
  l.retain(java.util.Collections.emptySet());assertNull(l.currentIdentity("H1:DEMAND"));
 }
 @Test public void identityChangeCannotAcknowledgeOldVisit(){
  LiveZoneVisitLedger l=new LiveZoneVisitLedger();
  assertNotNull(l.candidate("M1:SUPPLY","old","dari bawah",1000,0));
  assertNotNull(l.candidate("M1:SUPPLY","new","dari dalam area",1001,0));
  assertFalse(l.acknowledge("M1:SUPPLY","old",1000,1002));
  assertTrue(l.acknowledge("M1:SUPPLY","new",1001,1002));
 }
}

package com.xauusdpro99.data.structure;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.structure.MarketStructureEngine.*;
public class StructureTransitionTest {
 private Swing swing(SwingType t,Label l,int n){return new Swing(t,l,100,n,n,n,n);}
 @Test public void bearishToBullishRequiresBothSwingLabels(){
  List<Swing> s=new ArrayList<>();
  s.add(swing(SwingType.SWING_HIGH,Label.LH,1));
  s.add(swing(SwingType.SWING_LOW,Label.LL,2));
  s.add(swing(SwingType.SWING_LOW,Label.HL,3));
  assertEquals(Transition.BEARISH_WEAKENING,MarketStructureEngine.detectTransition(s,Collections.emptyList()));
  s.add(swing(SwingType.SWING_HIGH,Label.HH,4));
  assertEquals(Transition.CONFIRMED_BULLISH,MarketStructureEngine.detectTransition(s,Collections.emptyList()));
  s.add(swing(SwingType.SWING_HIGH,Label.LH,5));
  assertEquals(Transition.BULLISH_WEAKENING,MarketStructureEngine.detectTransition(s,Collections.emptyList()));
  s.add(swing(SwingType.SWING_LOW,Label.LL,6));
  assertEquals(Transition.CONFIRMED_BEARISH,MarketStructureEngine.detectTransition(s,Collections.emptyList()));
 }
 @Test public void latestBreakAndTransitionRejectOppositeDirection(){
  List<Event> events=Arrays.asList(new Event(EventType.BOS_BEARISH,100,99,1,""),new Event(EventType.CHOCH_BULLISH,100,101,2,""));
  assertTrue(MarketStructureEngine.latestBreakSupports(events,true));
  assertFalse(MarketStructureEngine.latestBreakSupports(events,false));
  assertTrue(MarketStructureEngine.transitionOpposes(Transition.POTENTIAL_BULLISH,false));
  assertTrue(MarketStructureEngine.transitionOpposes(Transition.CONFIRMED_BEARISH,true));
  assertFalse(MarketStructureEngine.transitionOpposes(Transition.NONE,true));
  assertFalse(MarketStructureEngine.transitionOpposes(Transition.BEARISH_WEAKENING,false));
 }
}

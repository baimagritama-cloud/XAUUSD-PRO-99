package com.xauusdpro99.notification;
import static org.junit.Assert.*;import org.junit.Test;
public class NotificationPolicyTest{
 @Test public void blocksStaleAndDisabled(){NotificationPolicy p=new NotificationPolicy();assertFalse(p.accept("BOS","H1",1000000,false,true,5));assertFalse(p.accept("BOS","H1",1000000,true,false,5));}
 @Test public void cooldownSuppressesDuplicates(){NotificationPolicy p=new NotificationPolicy();assertTrue(p.accept("BOS","H1",1000000,true,true,5));assertFalse(p.accept("BOS","H1",1299999,true,true,5));assertTrue(p.accept("BOS","H1",1300000,true,true,5));}

 @Test public void zeroCooldownStillRejectsIdenticalTimestampAcrossAllFrames(){
  NotificationPolicy p=new NotificationPolicy();
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   assertTrue(p.accept("BOS",tf.name(),1000000,true,true,0));
   assertFalse(p.accept("BOS",tf.name(),1000000,true,true,0));
   assertFalse(p.accept("BOS",tf.name(),999999,true,true,0));
   assertTrue(p.accept("BOS",tf.name(),1000001,true,true,0));
   assertTrue(p.accept("CHOCH",tf.name(),1000001,true,true,0));
  }
 }
}

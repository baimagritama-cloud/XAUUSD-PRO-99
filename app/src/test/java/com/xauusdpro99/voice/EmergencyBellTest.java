package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class EmergencyBellTest {
 @Test public void fourTonePreviewHasExactDurationAndSilentSeparators(){
  short[] a=EmergencyBell.pcm();assertEquals(11200,a.length);
  for(int ms:new int[]{150,160,320,330,490,500})assertEquals(0,a[ms*16]);
  for(int ms:new int[]{12,182,352,522}){boolean audible=false;for(int i=ms*16;i<(ms+10)*16;i++)if(Math.abs(a[i])>1000)audible=true;assertTrue(audible);}
 }
}

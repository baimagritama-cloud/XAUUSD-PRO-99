package com.xauusdpro99.voice;
/** Original four-tone emergency chime, matching the selected preview. */
final class EmergencyBell {
 static final int RATE=16000,DURATION_MS=700;
 static short[] pcm(){
  short[] out=new short[RATE*DURATION_MS/1000];
  int[] hz={1400,900,1400,900}, start={0,170,340,510}, duration={150,150,150,190};
  for(int k=0;k<hz.length;k++){
   int n=RATE*duration[k]/1000, offset=RATE*start[k]/1000;
   for(int i=0;i<n;i++){
    double t=(double)i/RATE, d=duration[k]/1000.0;
    double gain=t<.012?.001*Math.pow(230,t/.012):.23*Math.pow(.001/.23,(t-.012)/(d-.012));
    out[offset+i]=(short)Math.round(32767*gain*Math.sin(2*Math.PI*hz[k]*t));
   }
  }
  return out;
 }
}

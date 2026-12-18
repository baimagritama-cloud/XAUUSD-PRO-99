package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.structure.MarketStructureEngine.Transition;
/** Classification from validated closed H1/H4 only; relative signs refer to the local alert. */
public final class HigherTimeframeContext {
 public enum State {
  ALIGNED("kelanjutan searah H1 dan H4"), H4_REVERSAL("pembalikan struktur H4 terkonfirmasi, didukung H1"),
  H1_REVERSAL("pembalikan struktur H1 terkonfirmasi, searah H4"),
  CORRECTION("koreksi lokal terhadap H1 dan H4, bukan pembalikan tren utama"),
  SPLIT("arah H1 dan H4 bertentangan, bukan konfirmasi tren utama"),
  PARTIAL("konfirmasi H1/H4 belum lengkap");
  public final String label; State(String s){label=s;}
  public boolean confirmed(){return this==ALIGNED||this==H4_REVERSAL||this==H1_REVERSAL;}
 }
 static boolean reversal(Transition t,boolean bull){return t==(bull?Transition.CONFIRMED_BULLISH:Transition.CONFIRMED_BEARISH);}
 static boolean recentReversal(long confirmedAt,long now,long duration){return confirmedAt>0&&now>=confirmedAt&&duration>0&&now-confirmedAt<2*duration;}
 public static State classify(boolean bull,int h1,int h4,Transition t1,Transition t4){
  if(h1==0||h4==0)return State.PARTIAL;
  if(h1!=h4)return State.SPLIT;
  if(h1<0)return State.CORRECTION;
  if(reversal(t4,bull))return State.H4_REVERSAL;
  if(reversal(t1,bull))return State.H1_REVERSAL;
  return State.ALIGNED;
 }
 private HigherTimeframeContext(){}
}

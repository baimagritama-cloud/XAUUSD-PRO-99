package com.xauusdpro99.data.prediction;
import java.util.*;
public class PathLivePrefixTest{
 public static void main(String[] args){
  var a=new CandlePathEngine.Quote(1000,1100,10);
  var b=new CandlePathEngine.Quote(2000,2200,11);
  var c=new CandlePathEngine.Quote(3000,3200,12);
  if(!PathLiveStartV2.prefix(List.of(a,b,c),2200).equals(List.of(a,b)))throw new AssertionError("future receipt");
  if(!PathLiveStartV2.prefix(List.of(a,b,c),1000).isEmpty())throw new AssertionError("no receipt");
  if(!PathLiveStartV2.prefix(List.of(a,b,c),3200).equals(List.of(a,b,c)))throw new AssertionError("all due");
  if(a.valid(7000))throw new AssertionError("stale");
  if(b.valid(2100))throw new AssertionError("receipt late");
  System.out.println("5 PASS: receipt prefix, empty prefix, exact cutoff, stale, future receipt");
 }
}

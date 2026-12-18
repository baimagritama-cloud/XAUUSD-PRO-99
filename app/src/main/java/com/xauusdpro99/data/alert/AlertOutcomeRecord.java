package com.xauusdpro99.data.alert;

import java.util.*;

/** Parses only the diagnostic tracker's own marker format; never a signal or transaction. */
final class AlertOutcomeRecord {
 static final List<String> SLOTS=Collections.unmodifiableList(Arrays.asList("B1","B3","M1","M2","M3","M60","M240"));
 final String key,slot,result,payload;
 AlertOutcomeRecord(String key,String slot,String result,String payload){this.key=key;this.slot=slot;this.result=result;this.payload=payload;}
 static List<AlertOutcomeRecord> parse(String marker){
  if(marker==null)return Collections.emptyList();
  String[] words=marker.split(" ");
  if(words.length<2)return Collections.emptyList();
  Map<String,String> fields=new HashMap<>();
  for(int i=1;i<words.length;i++){int eq=words[i].indexOf('=');if(eq>0)fields.put(words[i].substring(0,eq),words[i].substring(eq+1));}
  String key=fields.get("key");
  if(key==null||!key.matches("(NOTIFY_RETURN|TTS_START):(M3|M5|M15):[^: ]+:[0-9]+:[^: ]+"))return Collections.emptyList();
  try{if(Long.parseLong(key.split(":")[3])<=0)return Collections.emptyList();}catch(NumberFormatException e){return Collections.emptyList();}
  List<AlertOutcomeRecord> out=new ArrayList<>();
  switch(words[0]){
   case "EXPOSURE":out.add(new AlertOutcomeRecord(key,"EXPOSURE","OBSERVED",marker));break;
   case "OUTCOME":case "OUTCOME_HORIZON":{
    String result=fields.get("executableResult");
    if(!Arrays.asList("CORRECT","WRONG","FLAT").contains(result))break;
    String slot=words[0].equals("OUTCOME")?"B"+fields.get("horizon"):"M"+fields.get("minutes");
    if(SLOTS.contains(slot))out.add(new AlertOutcomeRecord(key,slot,result,marker));
    break;
   }
   case "OUTCOME_INCOMPLETE":case "OUTCOME_HORIZON_INCOMPLETE":
    if(!fields.containsKey("reason"))break;
    addIncomplete(out,key,"B",fields.get("horizon"),marker);
    addIncomplete(out,key,"M",fields.get("minutes"),marker);
    addIncomplete(out,key,"M",fields.get("fixedMinutes"),marker);
    break;
  }
  return out;
 }
 private static void addIncomplete(List<AlertOutcomeRecord> out,String key,String prefix,String list,String marker){
  if(list==null)return;
  for(String n:list.split(",")){String slot=prefix+n;if(SLOTS.contains(slot))out.add(new AlertOutcomeRecord(key,slot,"INCOMPLETE",marker));}
 }
}

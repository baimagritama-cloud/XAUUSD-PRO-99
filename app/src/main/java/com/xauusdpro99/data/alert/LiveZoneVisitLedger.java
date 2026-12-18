package com.xauusdpro99.data.alert;
import java.util.*;

/** A detection is not a durable notification claim. Bounded state: one visit per TF/side. */
final class LiveZoneVisitLedger {
 static final long RETRY_MS=5000L;
 private static final class Visit {
  final String identity,approach;long lastAttempt;boolean claimed;
  Visit(String identity,String approach){this.identity=identity;this.approach=approach;}
 }
 private final Map<String,Visit> visits=new HashMap<>();
 private final Map<String,Long> lastClaims=new HashMap<>();
 static boolean noticeDue(boolean claimed,Long last,long now,long cooldown){
  return !claimed&&(last==null||(now>last&&now-last>=cooldown));
 }
 String currentIdentity(String key){Visit v=visits.get(key);return v==null?null:v.identity;}
 void leave(String key){visits.remove(key);}
 void retain(Set<String> observed){visits.keySet().retainAll(observed);}
 void resetVisits(){visits.clear();}
 String candidate(String key,String identity,String approach,long now,long cooldown){
  Visit visit=visits.get(key);
  if(visit==null||!visit.identity.equals(identity)){visit=new Visit(identity,approach);visits.put(key,visit);}
  if(!noticeDue(visit.claimed,lastClaims.get(key),now,cooldown))return null;
  if(visit.lastAttempt>0&&(now<=visit.lastAttempt||now-visit.lastAttempt<RETRY_MS))return null;
  visit.lastAttempt=now;
  return visit.approach;
 }
 boolean acknowledge(String key,String identity,long attemptAt,long claimAt){
  Visit visit=visits.get(key);
  if(visit==null||visit.claimed||!visit.identity.equals(identity)||visit.lastAttempt!=attemptAt||claimAt<attemptAt)return false;
  visit.claimed=true;lastClaims.put(key,claimAt);return true;
 }
}

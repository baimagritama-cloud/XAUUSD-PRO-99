package com.xauusdpro99.notification;
import java.util.HashMap;
import java.util.Map;
/** Pure policy layer for freshness and cooldown checks. */
public final class NotificationPolicy{
 private final Map<String,Long> lastDelivered=new HashMap<>();
 public synchronized boolean accept(String type,String timeframe,long now,boolean fresh,boolean enabled,int minutes){if(!fresh||!enabled||type==null||timeframe==null||now<=0)return false;long cd=Math.max(0,Math.min(1440,minutes))*60000L;String key=type+":"+timeframe;Long p=lastDelivered.get(key);if(p!=null&&(now<=p||now-p<cd))return false;lastDelivered.put(key,now);return true;}
}
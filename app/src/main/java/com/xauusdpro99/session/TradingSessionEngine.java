package com.xauusdpro99.session;

import java.time.*;
import java.util.*;

/** Indicative forex sessions, not exchange-specific gold trading hours. */
public final class TradingSessionEngine {
    public static final class Window {
        public final String name;
        public final Instant open, close;
        Window(String name, Instant open, Instant close) {
            this.name=name; this.open=open; this.close=close;
        }
    }
    private static final String[][] SESSIONS={
        {"Sydney","Australia/Sydney","08:00","17:00"},
        {"Tokyo","Asia/Tokyo","09:00","18:00"},
        {"London","Europe/London","08:00","17:00"},
        {"New York","America/New_York","08:00","17:00"}
    };
    public List<Window> windows(Instant now) {
        List<Window> result=new ArrayList<>();
        for(String[] s:SESSIONS){
            ZoneId zone=ZoneId.of(s[1]);
            LocalDate date=now.atZone(zone).toLocalDate();
            for(int offset=-1;offset<=1;offset++){
                LocalDate d=date.plusDays(offset);
                if(d.getDayOfWeek()==DayOfWeek.SATURDAY||d.getDayOfWeek()==DayOfWeek.SUNDAY)continue;
                result.add(new Window(s[0],d.atTime(LocalTime.parse(s[2])).atZone(zone).toInstant(),
                    d.atTime(LocalTime.parse(s[3])).atZone(zone).toInstant()));
            }
        }
        List<Window> overlaps=new ArrayList<>();
        for(int i=0;i<result.size();i++)for(int j=i+1;j<result.size();j++){
            Window a=result.get(i),b=result.get(j);
            if(a.name.equals(b.name))continue;
            Instant start=a.open.isAfter(b.open)?a.open:b.open;
            Instant end=a.close.isBefore(b.close)?a.close:b.close;
            if(start.isBefore(end))overlaps.add(new Window(a.name+"–"+b.name,start,end));
        }
        result.addAll(overlaps);
        return result;
    }
    public static final class Alert {
        public final String id, message;
        public final Instant time;
        Alert(Window w,boolean opening,int minutes){
            time=(opening?w.open:w.close).minusSeconds(minutes*60L);
            id=w.name+":"+w.open+":"+opening+":"+minutes;
            message="Sesi "+w.name+(minutes==0?(opening?" telah dibuka.":" telah berakhir."):
                " akan "+(opening?"dibuka":"berakhir")+" dalam "+minutes+" menit.");
        }
    }
    /** Caller supplies verified holiday/market availability policy before delivery. */
    public List<Alert> due(Instant now, Duration tolerance){
        if(tolerance.isNegative()||tolerance.compareTo(Duration.ofMinutes(5))>0)
            throw new IllegalArgumentException("Invalid tolerance");
        List<Alert> out=new ArrayList<>();
        for(Window w:windows(now))for(boolean opening:new boolean[]{true,false})
            for(int minutes:new int[]{30,15,0}){
                Alert a=new Alert(w,opening,minutes);
                if(!a.time.isAfter(now)&&!a.time.isBefore(now.minus(tolerance)))out.add(a);
            }
        out.sort(Comparator.comparing(a->a.time));
        return out;
    }
}

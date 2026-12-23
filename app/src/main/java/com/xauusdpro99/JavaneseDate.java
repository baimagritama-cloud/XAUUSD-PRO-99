package com.xauusdpro99;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Civil-date (WIB midnight) Javanese calendar, BMKG Asapon convention.
 * Does not substitute Hijri dates for the distinct Jawa calendar.
 * Anchor: BMKG Almanak 2026, p.18 — 17 June 2026 = Rabu Kliwon, 1 Sura 1960 Be.
 * BMKG p.5 defines the windu year lengths, including the irregular Dal months.
 * The present kurup ends at 1986 Jimakir; do not project its rule past that range.
 */
public final class JavaneseDate {
    private JavaneseDate() {}
    private static final LocalDate ANCHOR=LocalDate.of(2026,6,17);
    private static final ZoneId WIB=ZoneId.of("Asia/Jakarta");
    private static final String[] DAYS={"Senin","Selasa","Rabu","Kamis","Jumat","Sabtu","Minggu"};
    private static final String[] PASARAN={"Legi","Pahing","Pon","Wage","Kliwon"};
    // Rajab is the requested display spelling of the Javanese seventh month (Rejeb).
    private static final String[] MONTHS={"Sura","Sapar","Mulud","Bakdamulud","Jumadilawal",
            "Jumadilakhir","Rajab","Ruwah","Pasa","Sawal","Dulkangidah","Besar"};
    private static final int[] DAL_MONTHS={30,30,29,29,29,29,30,29,30,29,30,30};

    private static int monthLength(int year,int month){
        int windu=Math.floorMod(year-1867,8);
        if(windu==4)return DAL_MONTHS[month];
        if(month==11&&(windu==1||windu==3||windu==7)&&year!=1986)return 30;
        return month%2==0?30:29;
    }
    private static int yearLength(int year){
        int total=0;
        for(int m=0;m<12;m++)total+=monthLength(year,m);
        return total;
    }

    public static String formatReceivedAt(long receivedAt){
        if(receivedAt<=0)return "—";
        return format(Instant.ofEpochMilli(receivedAt).atZone(WIB).toLocalDate());
    }

    public static String formatTickerReceivedAt(long receivedAt){
        if(receivedAt<=0)return "—";
        return format(Instant.ofEpochMilli(receivedAt).atZone(WIB).toLocalDate(),true);
    }

    public static String format(LocalDate date){return format(date,false);}

    private static String format(LocalDate date,boolean ticker){
        if(date==null||date.getYear()<1936||date.getYear()>2053)return "—";
        long days=ChronoUnit.DAYS.between(ANCHOR,date);
        long remaining=days;
        int year=1960;
        while(remaining<0){
            if(--year<1867)return "—";
            remaining+=yearLength(year);
        }
        while(remaining>=yearLength(year)){
            remaining-=yearLength(year);
            if(++year>1986)return "—";
        }
        int month=0;
        while(remaining>=monthLength(year,month)){
            remaining-=monthLength(year,month);
            month++;
        }
        int weekday=date.getDayOfWeek().getValue()-1;
        int pasaran=Math.floorMod((int)(days%5)+4,5);
        String weton=DAYS[weekday]+" "+PASARAN[pasaran];
        if(!ticker)return weton+" • "+(remaining+1)+" "+MONTHS[month];
        // The Jawa year shares the Hijri year number +512 in this kurup; the lunar
        // day above remains the distinct Javanese date requested by the user.
        String civil=date.format(java.time.format.DateTimeFormatter.ofPattern("dd MMMM uuuu",new java.util.Locale("id","ID")));
        return civil+" ("+weton+") - "+(remaining+1)+" "+MONTHS[month]+" - "+(year-512)+" H";
    }
}

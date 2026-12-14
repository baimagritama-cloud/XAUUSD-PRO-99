package com.xauusdpro99;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.*;
import java.util.*;

/** Declared session schedule, not evidence of provider authorization.
 * Format is bounded UTF-8 TSV; digest is over the exact supplied bytes. */
public final class LocalHistoryWeeklyManifest {
    private static final int MAX_BYTES=512*1024;
    public final String source,reference,sha256;
    public final SortedMap<Long,List<Long>> weeks;
    private LocalHistoryWeeklyManifest(String source,String reference,String digest,SortedMap<Long,List<Long>> weeks) {
        this.source=source;this.reference=reference;this.sha256=digest;
        TreeMap<Long,List<Long>> copy=new TreeMap<>();
        for(Map.Entry<Long,List<Long>> row:weeks.entrySet())
            copy.put(row.getKey(),Collections.unmodifiableList(new ArrayList<>(row.getValue())));
        this.weeks=Collections.unmodifiableSortedMap(copy);
    }
    public static LocalHistoryWeeklyManifest read(InputStream input) throws IOException {
        if(input==null)throw new IllegalArgumentException("Missing schedule stream");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] chunk=new byte[8192];int n;
        while((n=input.read(chunk))!=-1) {
            if(n==0)continue;
            if(bytes.size()>MAX_BYTES-n)throw new IOException("Schedule size limit");
            bytes.write(chunk,0,n);
        }
        byte[] raw=bytes.toByteArray();
        String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
        try(BufferedReader reader=new BufferedReader(new StringReader(text))){
            if(!"XAUUSD_WEEKLY_CANDIDATE_V1".equals(reader.readLine()))throw new IOException("Unknown schedule format");
            String source=field(reader.readLine(),"source");
            String reference=field(reader.readLine(),"reference");
            if(!source.matches("[A-Za-z0-9._-]{1,100}"))throw new IOException("Invalid source identifier");
            if(!"week_start_utc_epoch_s\tday_open_utc_epoch_s".equals(reader.readLine()))throw new IOException("Invalid schedule header");
            TreeMap<Long,List<Long>> weeks=new TreeMap<>();
            long previousWeek=-1,previousDay=-1;String row;
            while((row=reader.readLine())!=null){
                String[] fields=row.split("\t",-1);
                if(fields.length!=2)throw new IOException("Invalid schedule row");
                long week=parseEpoch(fields[0]),day=parseEpoch(fields[1]);
                if(week%86400L!=0 || day%86400L!=0 || week>Long.MAX_VALUE-604800L ||
                    day<week || day>week+518400L)throw new IOException("Invalid UTC session boundary");
                if(week!=previousWeek){
                    if(previousWeek>=0 && (week-previousWeek<604800L || (week-previousWeek)%604800L!=0))
                        throw new IOException("Overlapping or misaligned weeks");
                    if(weeks.size()>=2000)throw new IOException("Schedule week limit");
                    weeks.put(week,new ArrayList<>());
                    previousWeek=week;previousDay=-1;
                }
                if(day<=previousDay)throw new IOException("Duplicate or unordered day");
                weeks.get(week).add(day);previousDay=day;
            }
            if(weeks.isEmpty())throw new IOException("Empty schedule");
            return new LocalHistoryWeeklyManifest(source,reference,digest(raw),weeks);
        }
    }
    private static String field(String row,String name) throws IOException {
        if(row==null || !row.startsWith(name+"\t"))throw new IOException("Missing "+name);
        String value=row.substring(name.length()+1);
        if(value.trim().isEmpty() || value.length()>1024 || value.indexOf('\t')>=0)
            throw new IOException("Invalid "+name);
        for(int i=0;i<value.length();i++) if(Character.isISOControl(value.charAt(i)))throw new IOException("Invalid "+name);
        return value;
    }
    private static long parseEpoch(String value) throws IOException {
        if(!value.matches("[1-9][0-9]{0,18}"))throw new IOException("Invalid epoch");
        try{return Long.parseLong(value);}catch(NumberFormatException e){throw new IOException("Invalid epoch",e);}
    }
    private static String digest(byte[] raw) {
        try {
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(raw);
            StringBuilder out=new StringBuilder(64);
            for(byte b:hash)out.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
            return out.toString();
        }catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}

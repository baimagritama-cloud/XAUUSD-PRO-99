package com.xauusdpro99.data.history;

import java.net.URI;
import java.io.InputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;

/** Integrity and metadata checks only; never authenticates a provider or authorizes import. */
public final class HistoricalProvenanceValidator {
    private HistoricalProvenanceValidator() {}
    public enum Result { INVALID_METADATA, CHECKSUM_MISMATCH, HOLD_UNVERIFIED_ORIGIN }
    public static Result validate(String provider,String url,String version,String sha256,
            String retrievedAt,String unit,String timeframe,String side,InputStream original,long nowMs) throws IOException {
        if (!known(provider)||!known(version)||sha256==null||!sha256.matches("[0-9a-fA-F]{64}")||original==null)
            return Result.INVALID_METADATA;
        try {
            URI u=URI.create(url);
            if (!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null)
                return Result.INVALID_METADATA;
            if(retrievedAt==null||!retrievedAt.endsWith("Z")) return Result.INVALID_METADATA;
            long t=Instant.parse(retrievedAt).toEpochMilli();
            if(t<=0||t>nowMs) return Result.INVALID_METADATA;
        } catch(RuntimeException e){return Result.INVALID_METADATA;}
        if(!Arrays.asList("seconds","milliseconds").contains(unit)||
           !Arrays.asList("M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1").contains(timeframe)||
           !Arrays.asList("BID","ASK","MID","BID_ASK").contains(side)) return Result.INVALID_METADATA;
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[8192]; int n; boolean nonempty=false;
            while((n=original.read(buf))!=-1){if(n>0){md.update(buf,0,n);nonempty=true;}}
            if(!nonempty)return Result.INVALID_METADATA;
            StringBuilder hex=new StringBuilder();
            for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            return hex.toString().equalsIgnoreCase(sha256)?Result.HOLD_UNVERIFIED_ORIGIN:Result.CHECKSUM_MISMATCH;
        } catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static boolean known(String s){return s!=null&&!s.trim().isEmpty()&&!"UNKNOWN".equalsIgnoreCase(s.trim());}
}

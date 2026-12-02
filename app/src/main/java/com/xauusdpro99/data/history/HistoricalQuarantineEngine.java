package com.xauusdpro99.data.history;

import java.util.*;

public final class HistoricalQuarantineEngine {
    public enum Decision { REJECT_INVALID, HOLD_QUARANTINE, SKIP }
    public enum Reason {
        R_SCHEMA,R_INSTRUMENT,R_TIMESTAMP,R_ALIGNMENT,R_FUTURE,R_NOT_CLOSED,R_PRICE,R_OHLC,R_VOLUME,R_CHECKSUM,R_SYNTHETIC,
        H_SOURCE,H_CALENDAR,H_GAP,H_CONSTITUENTS,H_CONFLICT,H_TOLERANCE,H_REFERENCE,H_RIGHTS,H_APPROVAL,H_SENSITIVITY,
        S_IDENTICAL,S_NATIVE
    }
    public static Decision decide(Set<Reason> reasons) {
        Objects.requireNonNull(reasons);
        for (Reason r: reasons) if(r.name().startsWith("R_")) return Decision.REJECT_INVALID;
        for (Reason r: reasons) if(r.name().startsWith("S_")) return Decision.SKIP;
        return Decision.HOLD_QUARANTINE;
    }
    public static final class Event {
        public final String dataset, digest, locator, evidence, version;
        public final long auditedAt;
        public final Set<Reason> reasons;
        public final Decision decision;
        public Event(String dataset,String digest,String locator,String evidence,String version,long auditedAt,Set<Reason> reasons) {
            this.dataset=required(dataset);
            this.digest=required(digest).toLowerCase(Locale.ROOT);
            if(!this.digest.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("digest");
            this.locator=required(locator);
            this.evidence=required(evidence);
            this.version=required(version);
            if(auditedAt<=0) throw new IllegalArgumentException("audit time");
            this.auditedAt=auditedAt;
            EnumSet<Reason> copy=EnumSet.noneOf(Reason.class);
            copy.addAll(Objects.requireNonNull(reasons));
            if(copy.isEmpty()) copy.add(Reason.H_APPROVAL);
            this.reasons=Collections.unmodifiableSet(copy);
            this.decision=decide(copy);
        }
        private static String required(String s) {
            if(s==null||s.trim().isEmpty()) throw new IllegalArgumentException("missing provenance");
            return s;
        }
        public String reasonCodes() {
            StringJoiner j=new StringJoiner(",");
            for(Reason r:reasons) j.add(r.name());
            return j.toString();
        }
    }
}

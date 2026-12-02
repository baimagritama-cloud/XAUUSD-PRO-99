package com.xauusdpro99.data.history;

import java.util.EnumSet;

/** Preflight review only. No database writes or production import authorization. */
public final class HistoricalImportGate {
    private HistoricalImportGate() {}
    public enum Requirement { STRUCTURE, CALENDAR, COVERAGE, CONSTITUENTS, TOLERANCE, SENSITIVITY, NATIVE_PROTECTION, ROLLBACK }
    public enum Decision { REJECT, SKIP, HOLD, REVIEW_ONLY }
    public static Decision evaluate(HistoricalQuarantineEngine.Decision quarantine,
            HistoricalSourcePolicy.Decision source,
            HistoricalProvenanceValidator.Result provenance,
            HistoricalRightsPolicy.Decision rights,
            EnumSet<Requirement> verified,
            String datasetDigest, String consentDigest, boolean explicitConsent) {
        if(quarantine==HistoricalQuarantineEngine.Decision.REJECT_INVALID ||
           source==HistoricalSourcePolicy.Decision.REJECT ||
           provenance==HistoricalProvenanceValidator.Result.INVALID_METADATA ||
           provenance==HistoricalProvenanceValidator.Result.CHECKSUM_MISMATCH ||
           rights==HistoricalRightsPolicy.Decision.DENY) return Decision.REJECT;
        if(quarantine==HistoricalQuarantineEngine.Decision.SKIP ||
           source==HistoricalSourcePolicy.Decision.KEEP_EXISTING) return Decision.SKIP;
        if(quarantine==null || source==null || provenance==null ||
           rights!=HistoricalRightsPolicy.Decision.ELIGIBLE_FOR_OTHER_GATES ||
           verified==null || !verified.containsAll(EnumSet.allOf(Requirement.class)) ||
           !explicitConsent || datasetDigest==null || !datasetDigest.matches("[0-9a-f]{64}") ||
           !datasetDigest.equals(consentDigest)) return Decision.HOLD;
        // Current provenance validator cannot authenticate origin. No acceptance path.
        return Decision.HOLD;
    }
}

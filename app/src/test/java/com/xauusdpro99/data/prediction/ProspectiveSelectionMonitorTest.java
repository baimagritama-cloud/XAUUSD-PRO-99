package com.xauusdpro99.data.prediction;
import org.junit.Test;
import static org.junit.Assert.*;
public class ProspectiveSelectionMonitorTest {
    private static ProspectiveDirectionEvidence.Row row(){
        return new ProspectiveDirectionEvidence.Row("NEXT_CLOSE","M5","TREND_UP","BIQUOTE_NATIVE_MID",
            "old","new",0,-1,1,-1,3,11000,10000,310000,0,Double.NaN);
    }
    @Test public void noCertificateKeepsExistingUnvalidatedPolicy(){
        ProspectiveSelectionMonitor.Choice c=ProspectiveSelectionMonitor.choiceForState(row(),null);
        assertEquals("INCUMBENT_UNCHANGED:old",c.model);assertEquals(1,c.direction);assertEquals(0,c.policyAt);
    }
    @Test public void onlyPreviouslyCertifiedShadowChoiceMayBeFrozen(){
        ProspectiveSelectionMonitor.Choice c=ProspectiveSelectionMonitor.choiceForState(row(),"100|10000|false|false|SHADOW_CHALLENGER");
        assertEquals("new",c.model);assertEquals(-1,c.direction);assertEquals(10000,c.policyAt);
        c=ProspectiveSelectionMonitor.choiceForState(row(),"100|12000|false|false|SHADOW_CHALLENGER");
        assertEquals("WITHHELD",c.model);assertEquals(0,c.direction);assertEquals(0,c.policyAt);
    }
    @Test public void rollbackLatchNeverUsesCandidateEvenIfStateCorrupted(){
        ProspectiveSelectionMonitor.Choice c=ProspectiveSelectionMonitor.choiceForState(row(),"100|10000|true|true|SHADOW_CHALLENGER");
        assertEquals("WITHHELD",c.model);assertEquals(0,c.direction);
        c=ProspectiveSelectionMonitor.choiceForState(row(),"100|10000|true|true|SHADOW_INCUMBENT");
        assertEquals("old",c.model);assertEquals(1,c.direction);
        c=ProspectiveSelectionMonitor.choiceForState(row(),"100|10000|false|true|SHADOW_INCUMBENT");
        assertEquals("WITHHELD",c.model);assertEquals(0,c.direction);
    }
    @Test public void ambiguousOrInvalidStateFailsClosed(){
        assertEquals(0,ProspectiveSelectionMonitor.choiceForState(row(),"broken").direction);
        assertEquals(0,ProspectiveSelectionMonitor.choiceForState(row(),"100|99|true|false|SHADOW_CHALLENGER").direction);
    }
}

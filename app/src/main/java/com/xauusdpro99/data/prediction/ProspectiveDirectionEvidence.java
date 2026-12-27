package com.xauusdpro99.data.prediction;

import java.util.Locale;

/** Immutable paired evidence. PENDING and UNKNOWN are not outcomes.
 *  Neither a direction nor an empirical hit frequency is entry authorization. */
public final class ProspectiveDirectionEvidence {
    public static final String NEXT_CLOSE="NEXT_CLOSE", AUDIT_NEXT_CLOSE="AUDIT_NEXT_CLOSE", D1_HOUR="D1_HOUR";
    public static final String NATIVE="BIQUOTE_NATIVE_MID", AGG_M1="BIQUOTE_AGG_M1_MID", AGG_H4="BIQUOTE_AGG_H4_MID";
    public static final int UNKNOWN=2, PENDING=3;
    public static final String REGIME_MODEL="REGIME_PROSPECTIVE_V1";
    private ProspectiveDirectionEvidence(){}
    public static final class Row {
        public final String scope,timeframe,regime,source,incumbentVersion,candidateVersion;
        public final int lead,clockHour,incumbent,candidate,actual;
        public final long issuedAt,targetOpen,targetClose,settledAt;
        public final double candidateProbability;
        public final long incumbentIssuedAt,origin,originReceipt,actualReceipt;
        public final double atrReference,actualOpen,actualClose;
        public final String reason,actualSource,selectedModel;
        public final int selectedDirection;
        public final long policyAt;
        public Row(String scope,String timeframe,String regime,String source,String incumbentVersion,String candidateVersion,
                   int lead,int clockHour,int incumbent,int candidate,int actual,long issuedAt,long targetOpen,long targetClose,
                   long settledAt,double candidateProbability){
            this(scope,timeframe,regime,source,incumbentVersion,candidateVersion,lead,clockHour,incumbent,candidate,actual,
                issuedAt,targetOpen,targetClose,settledAt,candidateProbability,issuedAt,0,0,0,Double.NaN,Double.NaN,Double.NaN,"","");
        }
        public Row(String scope,String timeframe,String regime,String source,String incumbentVersion,String candidateVersion,
                   int lead,int clockHour,int incumbent,int candidate,int actual,long issuedAt,long targetOpen,long targetClose,
                   long settledAt,double candidateProbability,long incumbentIssuedAt,long origin,long originReceipt,long actualReceipt,
                   double atrReference,double actualOpen,double actualClose,String reason,String actualSource) {
            this(scope,timeframe,regime,source,incumbentVersion,candidateVersion,lead,clockHour,incumbent,candidate,actual,
                issuedAt,targetOpen,targetClose,settledAt,candidateProbability,incumbentIssuedAt,origin,originReceipt,actualReceipt,
                atrReference,actualOpen,actualClose,reason,actualSource,"WITHHELD",0,0);
        }
        public Row(String scope,String timeframe,String regime,String source,String incumbentVersion,String candidateVersion,
                   int lead,int clockHour,int incumbent,int candidate,int actual,long issuedAt,long targetOpen,long targetClose,
                   long settledAt,double candidateProbability,long incumbentIssuedAt,long origin,long originReceipt,long actualReceipt,
                   double atrReference,double actualOpen,double actualClose,String reason,String actualSource,
                   String selectedModel,int selectedDirection,long policyAt) {
            this.scope=scope;this.timeframe=timeframe;this.regime=regime;this.source=source;this.incumbentVersion=incumbentVersion;
            this.candidateVersion=candidateVersion;this.lead=lead;this.clockHour=clockHour;this.incumbent=incumbent;this.candidate=candidate;
            this.actual=actual;this.issuedAt=issuedAt;this.targetOpen=targetOpen;this.targetClose=targetClose;this.settledAt=settledAt;
            this.candidateProbability=candidateProbability;this.incumbentIssuedAt=incumbentIssuedAt;this.origin=origin;
            this.originReceipt=originReceipt;this.actualReceipt=actualReceipt;this.atrReference=atrReference;
            this.actualOpen=actualOpen;this.actualClose=actualClose;this.reason=reason;this.actualSource=actualSource;this.selectedModel=selectedModel;this.selectedDirection=selectedDirection;this.policyAt=policyAt;
        }
        public boolean directionalPair(){return directional(incumbent)&&directional(candidate);}
        public boolean known(){return actual>=-1&&actual<=1;}
    }
    public static boolean directional(int direction){return direction==-1||direction==1;}
    public static int direction(String label){
        return "BULLISH".equalsIgnoreCase(label)?1:"BEARISH".equalsIgnoreCase(label)?-1:0;
    }
    static String rate(int hits,int n){return n==0?"— (0/0)":String.format(Locale.US,"%.1f%% (%d/%d)",100d*hits/n,hits,n);}
}

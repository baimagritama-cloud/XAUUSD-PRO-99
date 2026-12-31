package com.xauusdpro99.data.prediction;
import org.junit.Test;
import static org.junit.Assert.*;
public class LivePathCalibrationTest {
    @Test public void cleanFirstSurvivesLaterGapButFullIsUnknown(){
        LivePathCalibration b=new LivePathCalibration(500000);
        b.add("M3",180000,2,1000,1100,181000,-1,-1,1,-1,1500,0,1600,1700,"INCOMPLETE");
        java.util.Map<String,LiveOutcomeCalibration.Result> r=b.evaluate();
        assertEquals(1,r.get(LivePathCalibration.key("M3",-1,"FIRST_MODEL")).hits);
        assertEquals(0,r.get(LivePathCalibration.key("M3",-1,"A_TO_B")).n);
        assertEquals(0,r.get(LivePathCalibration.key("M3",-1,"FIRST_NEAREST")).hits);
    }
    @Test public void noTouchIsFullFailureNotFirstFailure(){
        LivePathCalibration b=new LivePathCalibration(500000);
        b.add("M5",300000,2,1000,1100,301000,-1,0,1,0,0,0,0,302000,"NEITHER");
        java.util.Map<String,LiveOutcomeCalibration.Result> r=b.evaluate();
        assertEquals(0,r.get(LivePathCalibration.key("M5",-1,"FIRST_MODEL")).n);
        assertEquals(1,r.get(LivePathCalibration.key("M5",-1,"A_TO_B")).n);
        assertEquals(0,r.get(LivePathCalibration.key("M5",-1,"A_TO_B")).hits);
    }
    @Test public void firstAndFullTimeframeAndOrderAreSeparate(){
        LivePathCalibration b=new LivePathCalibration(2000000);
        b.add("M3",180000,2,1000,1100,181000,-1,-1,1,0,1500,1900,1600,2000,"BOTH_ORDERED");
        b.add("M15",900000,2,1000,1100,901000,1,-1,1,0,0,1500,1600,1700,"SECOND_BEFORE_FIRST");
        java.util.Map<String,LiveOutcomeCalibration.Result> r=b.evaluate();
        assertEquals(1,r.get(LivePathCalibration.key("M3",-1,"A_TO_B")).hits);
        assertEquals(0,r.get(LivePathCalibration.key("M15",1,"A_TO_B")).hits);
        assertEquals(0,r.get(LivePathCalibration.key("M15",1,"FIRST_MODEL")).hits);
        assertFalse(r.get(LivePathCalibration.key("M3",-1,"A_TO_B")).calibrated);
    }
    @Test public void oldUntimedAndFutureResultsNotCounted(){
        LivePathCalibration b=new LivePathCalibration(180000);
        b.add("M3",180000,2,1000,1100,181000,-1,-1,1,0,1500,1900,1600,2000,"BOTH_ORDERED");
        b.add("M3",180000,2,200000,200100,380000,-1,-1,1,0,200200,200300,0,0,"BOTH_ORDERED");
        assertEquals(0,b.evaluate().get(LivePathCalibration.key("M3",-1,"A_TO_B")).n);
        LivePathCalibration old=new LivePathCalibration(900000);
        old.add("M3",180000,2,1000,1100,181000,-1,-1,1,0,1500,1900,0,0,"BOTH_ORDERED");
        assertEquals(0,old.evaluate().get(LivePathCalibration.key("M3",-1,"FIRST_MODEL")).n);
        assertEquals(0,old.evaluate().get(LivePathCalibration.key("M3",-1,"A_TO_B")).n);
    }
}

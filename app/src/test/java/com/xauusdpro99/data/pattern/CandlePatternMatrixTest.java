package com.xauusdpro99.data.pattern;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** Rule-level fixtures, not live feed or APK acceptance. */
public class CandlePatternMatrixTest {
    private static final String[] BULL={"BULL_ENGULF","BULL_HARAMI","PIERCING","MORNING_STAR","THREE_SOLDIERS","HAMMER","INVERTED_HAMMER","DRAGONFLY","TWEEZER_BOTTOM","BULL_MARUBOZU","BULL_KICKER","THREE_INSIDE_UP","THREE_OUTSIDE_UP","BULL_PIN","BULL_REJECTION"};
    private static final String[] BEAR={"BEAR_ENGULF","BEAR_HARAMI","DARK_CLOUD","EVENING_STAR","THREE_CROWS","HANGING_MAN","SHOOTING_STAR","GRAVESTONE","TWEEZER_TOP","BEAR_MARUBOZU","BEAR_KICKER","THREE_INSIDE_DOWN","THREE_OUTSIDE_DOWN","BEAR_PIN","BEAR_REJECTION"};
    private static final double[][][] FIXTURES={
        {{105,106,99,100},{99,108,98,107}},
        {{105,106,99,100},{101,104,100,103}},
        {{105,106,99,100},{99,104.5,98.5,104}},
        {{110,111,99,100},{99,101,97,99.2},{100,108,99,107}},
        {{100,105,99,104},{103,108,102,107},{106,111,105,110}},
        {{105,106,103,104},{104,105,102,103},{103,104,101,102},{100,101.1,98.2,100.8}},
        {{105,106,103,104},{104,105,102,103},{103,104,101,102},{100,102.6,99.9,100.7}},
        {{102,103,100,101},{100,100.05,98,100}},
        {{105,106,99,100},{100,105,99,104}},
        {{102,103,100,101},{100,105,100,105}},
        {{105,106,99,100},{106,112,105,111}},
        {{105,106,99,100},{101,104,100,103},{103,107,102,106}},
        {{105,106,99,100},{99,108,98,107},{107,111,106,110}},
        {{102,103,100,101},{100,100.85,97.5,100.7}},
        {{102,103,100,101},{100,100.75,97,100.7}}
    };
    @Test public void allThirtyRulesAcrossNineSupportedTimeframes() throws Exception {
        Class<?> rule=Class.forName(CandlePatternEngine.class.getName()+"$P");
        Method matches=CandlePatternEngine.class.getDeclaredMethod("matches",rule,List.class,int.class,double.class);
        matches.setAccessible(true);
        int count=0;
        List<String> failures=new ArrayList<>();
        for(CandleTimeframe tf:CandleTimeframe.values())if(CandlePatternEngine.supportsTimeframe(tf))for(int j=0;j<BULL.length;j++)for(int side=0;side<2;side++){
            String name=side==0?BULL[j]:BEAR[j];
            Object selected=null;
            for(Object e:rule.getEnumConstants())if(((Enum<?>)e).name().equals(name))selected=e;
            assertNotNull(name,selected);
            List<Candle> bars=new ArrayList<>();
            for(double[] v:FIXTURES[j]){
                double o=v[0],h=v[1],l=v[2],c=v[3];
                if(side==1){o=200-o;double oldH=h;h=200-l;l=200-oldH;c=200-c;}
                bars.add(new Candle("XAUUSD",tf,tf.durationMs*bars.size(),o,h,l,c,0,0,false,"UNIT TEST",0));
            }
            if(!(Boolean)matches.invoke(null,selected,bars,bars.size()-1,2.0))failures.add(tf+" positive "+name);
            List<Candle> neutral=new ArrayList<>();
            for(int i=0;i<4;i++)neutral.add(new Candle("XAUUSD",tf,tf.durationMs*i,100,101,99,100,0,0,false,"UNIT TEST",0));
            if((Boolean)matches.invoke(null,selected,neutral,3,2.0))failures.add(tf+" neutral "+name);
            count++;
        }
        assertEquals(270,count);
        assertTrue(failures.toString(),failures.isEmpty());
    }
}

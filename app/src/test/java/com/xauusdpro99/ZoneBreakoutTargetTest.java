package com.xauusdpro99;

import org.junit.Test;
import static org.junit.Assert.*;

public class ZoneBreakoutTargetTest {
    @Test public void choosesNearestStrictlyBeyondDisplayedBoundary(){
        double up=ZoneBreakoutTarget.nearer(3655.02,true,Double.NaN,3669.97);
        up=ZoneBreakoutTarget.nearer(3655.02,true,up,3660.00);
        up=ZoneBreakoutTarget.nearer(3655.02,true,up,3655.024);
        up=ZoneBreakoutTarget.nearer(3655.02,true,up,3650.00);
        assertEquals(3660.00,up,0.0);
        double down=ZoneBreakoutTarget.nearer(3625.50,false,Double.NaN,3618.00);
        down=ZoneBreakoutTarget.nearer(3625.50,false,down,3620.00);
        down=ZoneBreakoutTarget.nearer(3625.50,false,down,3625.499);
        down=ZoneBreakoutTarget.nearer(3625.50,false,down,3630.00);
        assertEquals(3620.00,down,0.0);
    }
    @Test public void missingOrWrongSideNeverInventsTarget(){
        assertTrue(Double.isNaN(ZoneBreakoutTarget.nearer(3600,true,Double.NaN,Double.NaN)));
        assertTrue(Double.isNaN(ZoneBreakoutTarget.nearer(3600,false,Double.NaN,0)));
        assertTrue(Double.isNaN(ZoneBreakoutTarget.nearer(3600,true,Double.NaN,3600)));
        assertTrue(Double.isNaN(ZoneBreakoutTarget.nearer(Double.NaN,true,3700,3800)));
        assertEquals("Jika candle close di atas 3655.02, target belum valid.",ZoneBreakoutTarget.description(3655.02,true,Double.NaN));
        assertEquals("Jika candle close di bawah 3625.50, target belum valid.",ZoneBreakoutTarget.description(3625.50,false,3630.00));
    }
    @Test public void conditionalCloseTextUsesExactTwoDecimalPrices(){
        assertEquals("Jika candle close di atas 3655.02, potensi naik ke 3669.97.",ZoneBreakoutTarget.description(3655.02,true,3669.97));
        assertEquals("Jika candle close di bawah 3625.50, potensi turun ke 3618.00.",ZoneBreakoutTarget.description(3625.50,false,3618.00));
    }
}

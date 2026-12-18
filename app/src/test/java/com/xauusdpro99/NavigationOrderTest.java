package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;

public class NavigationOrderTest {
    @Test public void invalidPreferenceFallsBackToSixDefaultPages(){
        for(String s:new String[]{null,"","0,1,2,3,4","0,1,2,3,4,4","0,1,2,3,4,6","0,1,x,3,4,5","0,1,2,3,4,5,"})
            assertArrayEquals(NavigationOrder.defaults(),NavigationOrder.decode(s));
    }
    @Test public void everySourceCanMoveToEveryDestinationAndRoundTrip(){
        for(int from=0;from<6;from++)for(int to=0;to<6;to++){
            int[] original=NavigationOrder.defaults();
            int[] moved=NavigationOrder.move(original,from,to);
            assertEquals(from,moved[to]);
            assertArrayEquals(moved,NavigationOrder.decode(NavigationOrder.encode(moved)));
            assertArrayEquals(new int[]{0,1,2,3,4,5},original);
        }
    }
    @Test public void portraitDefaultRemainsOriginalAfterLandscapeMove(){
        assertArrayEquals(new int[]{1,2,3,4,5,0},NavigationOrder.move(NavigationOrder.defaults(),0,5));
        assertArrayEquals(new int[]{0,1,2,3,4,5},NavigationOrder.defaults());
    }
}

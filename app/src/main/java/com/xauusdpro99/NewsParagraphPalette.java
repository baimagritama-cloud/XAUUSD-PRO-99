package com.xauusdpro99;

import java.util.ArrayList;
import java.util.List;

/** Display-only news paragraph palette; never denotes event impact or price direction. */
public final class NewsParagraphPalette {
    public static final String SEPARATOR="\n--------------------------------\n";
    private static final int DASHBOARD=0xFFFFD166;
    private static final int[] EVENTS={
        0xFF69DFFF,0xFFCDA0FF,0xFF74F5DB,0xFFFFB482,
        0xFF91BAFF,0xFFFF9ED6,0xFFB8F38D,0xFFFF9E9E,
        0xFF8FF1FF,0xFFEAB6FF,0xFF9BF5B8,0xFFFFE5A3,
        0xFFB6C4FF,0xFFF2A9BD,0xFFC6EBEF,0xFFE2B8A1
    };
    private NewsParagraphPalette(){}
    public static int colorForParagraph(int index){
        return index<=0?DASHBOARD:EVENTS[(index-1)%EVENTS.length];
    }
    public static List<Integer> paragraphStarts(String text){
        List<Integer> starts=new ArrayList<>();
        if(text.isEmpty())return starts;
        starts.add(0);
        int from=0,next;
        while((next=text.indexOf(SEPARATOR,from))>=0){
            if(next>0)starts.add(next);
            from=next+SEPARATOR.length();
        }
        return starts;
    }
}

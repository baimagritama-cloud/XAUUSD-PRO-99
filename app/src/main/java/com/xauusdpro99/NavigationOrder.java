package com.xauusdpro99;

import java.util.Arrays;

/** Stable page identities remain independent of the ordering of their landscape controls. */
final class NavigationOrder {
    static final int COUNT=6;
    private NavigationOrder(){}
    static int[] defaults(){return new int[]{0,1,2,3,4,5};}
    static int[] decode(String saved){
        if(saved==null)return defaults();
        String[] values=saved.split(",",-1);
        if(values.length!=COUNT)return defaults();
        int[] out=new int[COUNT];boolean[] seen=new boolean[COUNT];
        try{
            for(int i=0;i<COUNT;i++){
                int id=Integer.parseInt(values[i]);
                if(id<0||id>=COUNT||seen[id])return defaults();
                seen[id]=true;out[i]=id;
            }
        }catch(NumberFormatException ex){return defaults();}
        return out;
    }
    static String encode(int[] order){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<order.length;i++){if(i>0)out.append(',');out.append(order[i]);}
        return out.toString();
    }
    static int[] move(int[] source,int from,int to){
        int[] copy=Arrays.copyOf(source,source.length);
        if(from<0||to<0||from>=copy.length||to>=copy.length||from==to)return copy;
        int id=copy[from];
        if(from<to)System.arraycopy(copy,from+1,copy,from,to-from);
        else System.arraycopy(copy,to,copy,to+1,from-to);
        copy[to]=id;
        return copy;
    }
}

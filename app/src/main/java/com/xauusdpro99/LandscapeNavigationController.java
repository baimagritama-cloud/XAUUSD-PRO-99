package com.xauusdpro99;

import android.content.ClipData;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.DragEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import java.util.IdentityHashMap;

/** Local long-press drag and drop, installed exclusively in landscape. */
final class LandscapeNavigationController {
    static final String PREFS="landscape_navigation";
    static final String ORDER="page_order_v1";
    private final LinearLayout row;
    private final HorizontalScrollView scroll;
    private final SharedPreferences prefs;
    private final IdentityHashMap<View,Integer> identities=new IdentityHashMap<>();
    private View dragged;
    private float originalAlpha;
    private int scrollDirection;
    private boolean scrollPosted;
    private final Runnable edgeScroll=new Runnable(){
        @Override public void run(){
            scrollPosted=false;
            if(dragged==null||scrollDirection==0)return;
            int before=scroll.getScrollX();
            scroll.scrollBy(dp(24)*scrollDirection,0);
            if(scroll.getScrollX()!=before)scheduleScroll();
        }
    };
    LandscapeNavigationController(LinearLayout row,HorizontalScrollView scroll,SharedPreferences prefs){
        this.row=row;this.scroll=scroll;this.prefs=prefs;
    }
    void install(){
        if(row.getChildCount()!=NavigationOrder.COUNT)return;
        View[] buttons=new View[NavigationOrder.COUNT];
        ViewGroup.LayoutParams[] params=new ViewGroup.LayoutParams[NavigationOrder.COUNT];
        for(int i=0;i<buttons.length;i++){
            buttons[i]=row.getChildAt(i);params[i]=buttons[i].getLayoutParams();
            identities.put(buttons[i],i);
            buttons[i].setOnLongClickListener(this::beginDrag);
        }
        int[] order=NavigationOrder.decode(prefs.getString(ORDER,null));
        row.removeAllViews();
        for(int page:order)row.addView(buttons[page],params[page]);
        row.setOnDragListener(this::onDrag);
    }
    private int dp(float n){return Math.round(n*row.getResources().getDisplayMetrics().density);}
    private boolean beginDrag(View pressed){
        if(dragged!=null||!identities.containsKey(pressed))return false;
        dragged=pressed;originalAlpha=pressed.getAlpha();
        ClipData data=ClipData.newPlainText("Navigation page","");
        View.DragShadowBuilder shadow=new View.DragShadowBuilder(pressed);
        boolean started=Build.VERSION.SDK_INT>=24
                ?pressed.startDragAndDrop(data,shadow,this,0)
                :pressed.startDrag(data,shadow,this,0);
        if(started)pressed.setAlpha(.55f);
        else dragged=null;
        return started;
    }
    private boolean onDrag(View ignored,DragEvent event){
        if(event.getLocalState()!=this||dragged==null)return false;
        switch(event.getAction()){
            case DragEvent.ACTION_DRAG_STARTED:return true;
            case DragEvent.ACTION_DRAG_LOCATION:
                float viewportX=event.getX()-scroll.getScrollX();
                scrollDirection=viewportX<dp(32)?-1:viewportX>scroll.getWidth()-dp(32)?1:0;
                scheduleScroll();
                return true;
            case DragEvent.ACTION_DRAG_EXITED:stopScroll();return true;
            case DragEvent.ACTION_DROP:
                stopScroll();
                int from=row.indexOfChild(dragged);
                int to=targetIndex(event.getX());
                if(from>=0&&to>=0&&from!=to){
                    int[] order=new int[row.getChildCount()];
                    for(int i=0;i<order.length;i++)order[i]=identities.get(row.getChildAt(i));
                    ViewGroup.LayoutParams lp=dragged.getLayoutParams();
                    row.removeViewAt(from);row.addView(dragged,to,lp);
                    prefs.edit().putString(ORDER,NavigationOrder.encode(NavigationOrder.move(order,from,to))).apply();
                    android.util.Log.i("ChartUiTest","LANDSCAPE_NAV_REORDER "+from+"->"+to);
                }
                return true;
            case DragEvent.ACTION_DRAG_ENDED:
                stopScroll();
                dragged.setAlpha(originalAlpha);dragged=null;
                return true;
            default:return true;
        }
    }
    private int targetIndex(float x){
        for(int i=0;i<row.getChildCount();i++)if(x<row.getChildAt(i).getRight())return i;
        return row.getChildCount()-1;
    }
    private void scheduleScroll(){
        if(scrollDirection!=0&&!scrollPosted){scrollPosted=true;row.postDelayed(edgeScroll,75L);}
    }
    private void stopScroll(){
        scrollDirection=0;scrollPosted=false;row.removeCallbacks(edgeScroll);
    }
}

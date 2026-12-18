package com.xauusdpro99;

import android.content.ClipData;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import java.util.IdentityHashMap;

/** Landscape-only reorder: normal scroll/tap, optional direct touch move, and long-press drag. */
final class LandscapeNavigationController {
    static final String PREFS="landscape_navigation";
    static final String ORDER="page_order_v1";
    private final LinearLayout row;
    private final HorizontalScrollView scroll;
    private final SharedPreferences prefs;
    private final IdentityHashMap<View,Integer> identities=new IdentityHashMap<>();
    private View dragged, touchCandidate;
    private boolean editing, directDrag;
    private float startRawX, lastRawX, originalTranslationX, originalTranslationZ;
    private int startScrollX;
    private final int[] viewportLocation=new int[2], rowLocation=new int[2];
    private float originalAlpha;
    private int scrollDirection;
    private boolean scrollPosted;
    private final Runnable edgeScroll=new Runnable(){
        @Override public void run(){
            scrollPosted=false;
            if(dragged==null||scrollDirection==0)return;
            int before=scroll.getScrollX();
            scroll.scrollBy(dp(24)*scrollDirection,0);
            if(directDrag)updateTouchPreview();
            if(scroll.getScrollX()!=before)scheduleScroll();
        }
    };
    LandscapeNavigationController(LinearLayout row,HorizontalScrollView scroll,SharedPreferences prefs){
        this.row=row;this.scroll=scroll;this.prefs=prefs;
    }
    void install(Button editButton){
        if(row.getChildCount()!=NavigationOrder.COUNT)return;
        View[] buttons=new View[NavigationOrder.COUNT];
        ViewGroup.LayoutParams[] params=new ViewGroup.LayoutParams[NavigationOrder.COUNT];
        for(int i=0;i<buttons.length;i++){
            buttons[i]=row.getChildAt(i);params[i]=buttons[i].getLayoutParams();
            identities.put(buttons[i],i);
            buttons[i].setOnLongClickListener(this::beginDrag);
            buttons[i].setOnTouchListener(this::onTouch);
        }
        int[] order=NavigationOrder.decode(prefs.getString(ORDER,null));
        row.removeAllViews();
        for(int page:order)row.addView(buttons[page],params[page]);
        row.setOnDragListener(this::onDrag);
        editButton.setOnClickListener(v->{
            if(dragged!=null&&!directDrag)return;
            finishTouch(false,0,0);
            editing=!editing;
            editButton.setText(editing?"SELESAI":"ATUR");
            editButton.setSelected(editing);
            editButton.setContentDescription(editing?"SELESAI ATUR NAVIGASI":"ATUR NAVIGASI");
            if(editing)android.widget.Toast.makeText(row.getContext(),"Geser kotak ke posisi baru, lalu lepaskan. Geser ke tepi untuk menggulir.",android.widget.Toast.LENGTH_SHORT).show();
        });
        row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){finishTouch(false,0,0);stopScroll();}
        });
    }
    private int dp(float n){return Math.round(n*row.getResources().getDisplayMetrics().density);}
    private boolean beginDrag(View pressed){
        if(editing||dragged!=null||!identities.containsKey(pressed))return false;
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
                moveDragged(dragged,targetIndex(event.getX()),"long-press");
                return true;
            case DragEvent.ACTION_DRAG_ENDED:
                stopScroll();
                dragged.setAlpha(originalAlpha);dragged=null;
                return true;
            default:return true;
        }
    }
    private boolean onTouch(View button,MotionEvent event){
        if(!editing)return false; // Preserve normal Android click, scroll and long-press.
        if(event.getPointerCount()!=1){finishTouch(false,0,0);return true;}
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(dragged!=null)return true;
                touchCandidate=button;
                startRawX=lastRawX=event.getRawX();
                startScrollX=scroll.getScrollX();
                scroll.requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if(touchCandidate!=button)return true;
                lastRawX=event.getRawX();
                if(!directDrag&&Math.abs(lastRawX-startRawX)>=ViewConfiguration.get(row.getContext()).getScaledTouchSlop()){
                    dragged=button;directDrag=true;originalAlpha=button.getAlpha();
                    originalTranslationX=button.getTranslationX();originalTranslationZ=button.getTranslationZ();
                    button.setAlpha(.82f);button.setTranslationZ(originalTranslationZ+dp(12));
                }
                if(directDrag){
                    updateTouchPreview();
                    scroll.getLocationOnScreen(viewportLocation);
                    float x=lastRawX-viewportLocation[0];
                    scrollDirection=x<dp(32)?-1:x>scroll.getWidth()-dp(32)?1:0;
                    scheduleScroll();
                }
                return true;
            case MotionEvent.ACTION_UP:
                finishTouch(true,event.getRawX(),event.getRawY());return true;
            case MotionEvent.ACTION_CANCEL:
                finishTouch(false,0,0);return true;
            default:return true;
        }
    }
    private void updateTouchPreview(){
        if(directDrag&&dragged!=null)
            dragged.setTranslationX(originalTranslationX+lastRawX-startRawX+scroll.getScrollX()-startScrollX);
    }
    private void finishTouch(boolean allowDrop,float rawX,float rawY){
        if(touchCandidate==null&&!directDrag)return;
        stopScroll();
        if(directDrag&&dragged!=null){
            scroll.getLocationOnScreen(viewportLocation);
            boolean inside=rawX>=viewportLocation[0]&&rawX<=viewportLocation[0]+scroll.getWidth()
                    &&rawY>=viewportLocation[1]&&rawY<=viewportLocation[1]+scroll.getHeight();
            row.getLocationOnScreen(rowLocation);
            int to=allowDrop&&inside?targetIndex(rawX-rowLocation[0]):-1;
            dragged.setTranslationX(originalTranslationX);dragged.setTranslationZ(originalTranslationZ);
            dragged.setAlpha(originalAlpha);
            // Removing a child during ACTION_UP can synchronously dispatch CANCEL.
            // Clear touch state first and keep a local reference to the moving button.
            View moving=dragged;
            dragged=null;directDrag=false;touchCandidate=null;
            scroll.requestDisallowInterceptTouchEvent(false);
            if(to>=0)moveDragged(moving,to,"direct-touch");
            return;
        }
        touchCandidate=null;
        scroll.requestDisallowInterceptTouchEvent(false);
    }
    private void moveDragged(View moving,int to,String method){
        int from=row.indexOfChild(moving);
        if(from<0||to<0||from==to)return;
        int[] order=new int[row.getChildCount()];
        for(int i=0;i<order.length;i++)order[i]=identities.get(row.getChildAt(i));
        ViewGroup.LayoutParams lp=moving.getLayoutParams();
        row.removeViewAt(from);row.addView(moving,to,lp);
        prefs.edit().putString(ORDER,NavigationOrder.encode(NavigationOrder.move(order,from,to))).apply();
        android.util.Log.i("ChartUiTest","LANDSCAPE_NAV_REORDER "+from+"->"+to+" method="+method);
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

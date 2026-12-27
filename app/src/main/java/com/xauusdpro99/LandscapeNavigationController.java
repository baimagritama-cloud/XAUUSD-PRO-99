package com.xauusdpro99;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.util.IdentityHashMap;

/** Landscape-only free placement, with a fixed edit/reset control and normal scrolling when docked. */
final class LandscapeNavigationController {
    static final String PREFS="landscape_navigation";
    static final String ORDER="page_order_v1";
    static final String FLOAT_PREFIX="floating_page_v1_";
    private final LinearLayout row;
    private final HorizontalScrollView scroll;
    private final FrameLayout overlay;
    private final SharedPreferences prefs;
    private final IdentityHashMap<View,Integer> identities=new IdentityHashMap<>();
    private final View[] buttons=new View[NavigationOrder.COUNT];
    private final LinearLayout.LayoutParams[] dockParams=new LinearLayout.LayoutParams[NavigationOrder.COUNT];
    private Button editButton, resetButton;
    private View nativeDragged, candidate, dockDown;
    private long dockDownAt;
    private float dockDownX,dockDownY;
    private boolean dockHold;
    private float candidateAlpha, downX, downY, offsetX, offsetY;
    private int ghostWidth,ghostHeight;
    private ImageView ghost;
    private Bitmap ghostBitmap;
    private boolean editing;
    private int nativeScrollDirection;
    private final Runnable nativeEdgeScroll=new Runnable(){
        @Override public void run(){
            if(nativeDragged==null||nativeScrollDirection==0)return;
            int before=scroll.getScrollX();scroll.scrollBy(dp(24)*nativeScrollDirection,0);
            if(scroll.getScrollX()!=before)row.postDelayed(this,75L);
        }
    };
    private final int[] location=new int[2];

    LandscapeNavigationController(LinearLayout row,HorizontalScrollView scroll,FrameLayout overlay,SharedPreferences prefs){
        this.row=row;this.scroll=scroll;this.overlay=overlay;this.prefs=prefs;
    }
    void install(Button edit,Button reset){
        if(row.getChildCount()!=NavigationOrder.COUNT)return;
        editButton=edit;resetButton=reset;
        for(int i=0;i<buttons.length;i++){
            buttons[i]=row.getChildAt(i);
            dockParams[i]=new LinearLayout.LayoutParams((LinearLayout.LayoutParams)buttons[i].getLayoutParams());
            identities.put(buttons[i],i);
            buttons[i].setOnLongClickListener(this::beginNativeDrag);
            buttons[i].setOnTouchListener(this::onTouch);
        }
        restoreDock();
        edit.setOnClickListener(v->setEditing(!editing));
        reset.setOnClickListener(v->resetAll());
        overlay.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol||b-t!=ob-ot)overlay.post(this::restoreFloating);
        });
        overlay.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){cancelTouch();}
        });
    }
    private int dp(float n){return Math.round(n*row.getResources().getDisplayMetrics().density);}
    private void setEditing(boolean enabled){
        if(nativeDragged!=null)return;
        cancelTouch();
        editing=enabled;
        editButton.setText(enabled?"SELESAI":"");
        editButton.setSelected(enabled);
        editButton.setContentDescription(enabled?"SELESAI ATUR NAVIGASI":"ATUR NAVIGASI");
        resetButton.setVisibility(enabled?View.VISIBLE:View.GONE);
        overlay.post(this::restoreFloating);
        if(enabled)android.widget.Toast.makeText(row.getContext(),"Geser menu ke lokasi bebas di layar. RESET mengembalikan barisan.",android.widget.Toast.LENGTH_SHORT).show();
    }
    private void restoreDock(){
        row.removeAllViews();
        for(int page:NavigationOrder.decode(prefs.getString(ORDER,null))){
            View button=buttons[page];
            if(button==null)continue;
            if(button.getParent()==overlay)overlay.removeView(button);
            button.setTranslationX(0);button.setTranslationY(0);button.setTranslationZ(0);
            row.addView(button,new LinearLayout.LayoutParams(dockParams[page]));
        }
    }
    private void resetAll(){
        cancelTouch();
        SharedPreferences.Editor editor=prefs.edit();
        for(int i=0;i<buttons.length;i++)editor.remove(FLOAT_PREFIX+i);
        editor.apply();
        restoreDock();
    }
    private float[] readPosition(int page){
        String saved=prefs.getString(FLOAT_PREFIX+page,null);
        if(saved==null)return null;
        try{
            String[] parts=saved.split(",",-1);
            if(parts.length!=2)return null;
            float x=Float.parseFloat(parts[0]),y=Float.parseFloat(parts[1]);
            if(!Float.isFinite(x)||!Float.isFinite(y)||x<0||x>1||y<0||y>1)return null;
            return new float[]{x,y};
        }catch(NumberFormatException ex){return null;}
    }
    private int width(View v){
        if(v.getWidth()>0)return v.getWidth();
        v.measure(View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(dp(40),View.MeasureSpec.EXACTLY));
        return Math.max(dp(40),v.getMeasuredWidth());
    }
    private void restoreFloating(){
        if(candidate!=null||nativeDragged!=null||overlay.getWidth()<=0||overlay.getHeight()<=0)return;
        // Measure before moving any button so a shrinking dock cannot affect sizes.
        int[] widths=new int[buttons.length];
        for(int i=0;i<buttons.length;i++)widths[i]=width(buttons[i]);
        for(int i=0;i<buttons.length;i++){
            float[] pos=readPosition(i);
            if(pos==null)continue;
            int w=Math.min(widths[i],overlay.getWidth()),h=Math.min(dp(40),overlay.getHeight());
            float[] point=safePoint(pos[0]*Math.max(0,overlay.getWidth()-w),pos[1]*Math.max(0,overlay.getHeight()-h),w,h);
            place(buttons[i],point[0],point[1],w,h);
        }
    }
    private float[] safePoint(float x,float y,int w,int h){
        float maxX=Math.max(0,overlay.getWidth()-w),maxY=Math.max(0,overlay.getHeight()-h);
        x=Math.max(0,Math.min(maxX,x));y=Math.max(0,Math.min(maxY,y));
        // Never cover the fixed edit and reset controls; everything else is movable.
        overlay.getLocationOnScreen(location);int ox=location[0],oy=location[1];
        if(editButton!=null&&editButton.getWidth()>0){
            editButton.getLocationOnScreen(location);
            // Reserve the reset slot even when hidden, so it remains reachable
            // immediately when edit mode is entered.
            float left=location[0]-ox-dp(66),top=location[1]-oy;
            float right=location[0]-ox+editButton.getWidth(),bottom=top+editButton.getHeight();
            if(x<right&&x+w>left&&y<bottom&&y+h>top){
                if(bottom<=maxY)y=bottom;
                else if(top-h>=0)y=top-h;
                else x=Math.max(0,left-w);
            }
        }
        return new float[]{x,y};
    }
    private void place(View button,float x,float y,int w,int h){
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w,h);
        lp.gravity=android.view.Gravity.TOP|android.view.Gravity.LEFT;
        lp.leftMargin=Math.round(x);lp.topMargin=Math.round(y);
        if(button.getParent()==overlay)button.setLayoutParams(lp);
        else {
            if(button.getParent() instanceof ViewGroup)((ViewGroup)button.getParent()).removeView(button);
            overlay.addView(button,lp);
        }
        button.setTranslationX(0);button.setTranslationY(0);
        button.setTranslationZ(dp(3));
    }
    private boolean onTouch(View button,MotionEvent event){
        if(!editing)return onDockTouch(button,event);
        if(event.getPointerCount()!=1){cancelTouch();return true;}
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(candidate!=null||nativeDragged!=null)return true;
                candidate=button;candidateAlpha=button.getAlpha();
                downX=event.getRawX();downY=event.getRawY();
                button.getLocationOnScreen(location);
                offsetX=downX-location[0];offsetY=downY-location[1];
                if(button.getParent()!=null)button.getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if(candidate!=button)return true;
                float dx=event.getRawX()-downX,dy=event.getRawY()-downY;
                int slop=ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
                if(ghost==null&&dx*dx+dy*dy>=slop*slop)startGhost(button);
                if(ghost!=null)moveGhost(event.getRawX(),event.getRawY());
                return true;
            case MotionEvent.ACTION_UP:
                if(candidate==button&&ghost!=null)commitDrop(event.getRawX(),event.getRawY());
                else cancelTouch();
                return true;
            case MotionEvent.ACTION_CANCEL:cancelTouch();return true;
            default:return true;
        }
    }
    private void startGhost(View button){
        ghostWidth=Math.max(1,Math.min(button.getWidth(),overlay.getWidth()));
        ghostHeight=Math.max(1,Math.min(button.getHeight(),overlay.getHeight()));
        ghostBitmap=Bitmap.createBitmap(ghostWidth,ghostHeight,Bitmap.Config.ARGB_8888);
        button.draw(new Canvas(ghostBitmap));
        ghost=new ImageView(row.getContext());
        ghost.setImageBitmap(ghostBitmap);ghost.setAlpha(.90f);
        ghost.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ghost.setTranslationZ(dp(24));
        overlay.addView(ghost,new FrameLayout.LayoutParams(ghostWidth,ghostHeight));
        button.setAlpha(.25f);
    }
    private float[] dropPoint(float rawX,float rawY){
        overlay.getLocationOnScreen(location);
        return safePoint(rawX-location[0]-offsetX,rawY-location[1]-offsetY,ghostWidth,ghostHeight);
    }
    private void moveGhost(float rawX,float rawY){
        float[] p=dropPoint(rawX,rawY);
        ghost.setTranslationX(p[0]);ghost.setTranslationY(p[1]);
    }
    private void commitDrop(float rawX,float rawY){
        overlay.getLocationOnScreen(location);
        if(rawX<location[0]||rawX>location[0]+overlay.getWidth()||
                rawY<location[1]||rawY>location[1]+overlay.getHeight()){cancelTouch();return;}
        View moved=candidate;int page=identities.get(moved),w=ghostWidth,h=ghostHeight;
        float[] p=dropPoint(rawX,rawY);
        // Clear the touch before reparenting: removeView can send a synchronous CANCEL.
        cancelTouch();
        place(moved,p[0],p[1],w,h);
        float x=p[0]/Math.max(1,overlay.getWidth()-w),y=p[1]/Math.max(1,overlay.getHeight()-h);
        prefs.edit().putString(FLOAT_PREFIX+page,x+","+y).apply();
        android.util.Log.i("ChartUiTest","LANDSCAPE_NAV_FREE_MOVE page="+page+" x="+x+" y="+y);
    }
    private void cancelTouch(){
        clearDockTouch();
        View previous=candidate;candidate=null;
        if(previous!=null){
            previous.setAlpha(candidateAlpha);
            if(previous.getParent()!=null)previous.getParent().requestDisallowInterceptTouchEvent(false);
        }
        if(ghost!=null){overlay.removeView(ghost);ghost.setImageDrawable(null);ghost=null;}
        ghostBitmap=null; // ImageView no longer references it; let the renderer/GC release it safely.
    }
    // A docked long-press is tracked inside the app (not OS DragShadow).
    // Slow GPU frames may delay platform drag dispatch; the input timestamps
    // still distinguish a hold from a quick swipe. Edit mode is independent.
    private boolean onDockTouch(View button,MotionEvent e){
        if(button.getParent()!=row)return false;
        if(e.getPointerCount()!=1){boolean held=dockHold;clearDockTouch();return held;}
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                clearDockTouch();
                if(row.getChildCount()!=NavigationOrder.COUNT)return false;
                dockDown=button;dockDownAt=e.getDownTime();dockDownX=e.getRawX();dockDownY=e.getRawY();
                // Hold the first motion until its real event duration distinguishes
                // a horizontal scroll from a long press. Release promptly on swipe.
                row.requestDisallowInterceptTouchEvent(true);
                return false;
            case MotionEvent.ACTION_MOVE:
                if(dockDown!=button)return false;
                float dx=e.getRawX()-dockDownX,dy=e.getRawY()-dockDownY;
                int slop=ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
                boolean moved=dx*dx+dy*dy>=slop*slop;
                if(!dockHold){
                    DockHoldGesture.Decision decision=DockHoldGesture.classify(dockDownAt,e.getEventTime(),
                            ViewConfiguration.getLongPressTimeout(),dx,dy,slop);
                    if(decision==DockHoldGesture.Decision.HOLD){
                        beginDockHold(button);
                    }else if(decision==DockHoldGesture.Decision.SCROLL){
                        button.cancelLongPress();clearDockTouch();return false;
                    }
                }
                if(dockHold){
                    if(moved&&ghost==null)startGhost(button);
                    if(ghost!=null)moveGhost(e.getRawX(),e.getRawY());
                    scroll.getLocationOnScreen(location);
                    float x=e.getRawX()-location[0];
                    int direction=x<dp(32)?-1:x>scroll.getWidth()-dp(32)?1:0;
                    if(direction!=nativeScrollDirection){
                        row.removeCallbacks(nativeEdgeScroll);nativeScrollDirection=direction;
                        if(direction!=0)row.postDelayed(nativeEdgeScroll,75L);
                    }
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
                if(dockDown!=button)return false;
                if(dockHold){
                    finishDockDrop(e.getRawX(),e.getRawY());
                    return true;
                }
                clearDockTouch();return false;
            case MotionEvent.ACTION_CANCEL:
                boolean held=dockHold;clearDockTouch();return held;
            default:return dockHold;
        }
    }
    private boolean beginDockHold(View button){
        if(editing||dockDown!=button||row.getChildCount()!=NavigationOrder.COUNT)return false;
        if(dockHold)return true;
        dockHold=true;nativeDragged=button;
        candidate=button;candidateAlpha=button.getAlpha();
        button.getLocationOnScreen(location);
        offsetX=dockDownX-location[0];offsetY=dockDownY-location[1];
        button.setPressed(false);button.cancelLongPress();
        row.requestDisallowInterceptTouchEvent(true);
        android.util.Log.i("ChartUiTest","LANDSCAPE_DOCK_HOLD page="+identities.get(button));
        return true;
    }
    private void finishDockDrop(float rawX,float rawY){
        View dragged=dockDown;
        int from=row.indexOfChild(dragged),to=-1;
        row.getLocationOnScreen(location);
        float x=rawX-location[0],y=rawY-location[1];
        scroll.getLocationOnScreen(location);
        boolean inside=rawX>=location[0]&&rawX<=location[0]+scroll.getWidth()
                &&y>=0&&y<=row.getHeight();
        if(inside){
            to=row.getChildCount()-1;
            for(int i=0;i<row.getChildCount();i++)if(x<row.getChildAt(i).getRight()){to=i;break;}
        }
        clearDockTouch();
        if(from>=0&&to>=0&&from!=to){
            int[] order=new int[row.getChildCount()];
            for(int i=0;i<order.length;i++)order[i]=identities.get(row.getChildAt(i));
            ViewGroup.LayoutParams lp=dragged.getLayoutParams();
            row.removeViewAt(from);row.addView(dragged,to,lp);
            String saved=NavigationOrder.encode(NavigationOrder.move(order,from,to));
            prefs.edit().putString(ORDER,saved).apply();
            android.util.Log.i("ChartUiTest","LANDSCAPE_DOCK_REORDER from="+from+" to="+to+" order="+saved);
        }
    }
    private void clearDockTouch(){
        View previous=dockDown;boolean held=dockHold;
        dockDown=null;dockHold=false;
        nativeDragged=null;nativeScrollDirection=0;row.removeCallbacks(nativeEdgeScroll);
        if(previous!=null){
            row.requestDisallowInterceptTouchEvent(false);
            if(held){
                previous.setAlpha(candidateAlpha);previous.setPressed(false);candidate=null;
                if(ghost!=null){overlay.removeView(ghost);ghost.setImageDrawable(null);ghost=null;}
                ghostBitmap=null;
            }
        }
    }
    private boolean beginNativeDrag(View pressed){return beginDockHold(pressed);}
}

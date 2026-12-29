package com.xauusdpro99;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.ScrollView;

/** Keep the end of an expanding live report visible only when the reader
 * was already at its end. Preserve ordinary scrolling and interior positions. */
final class EndAnchoredScrollView extends ScrollView {
    private boolean touchActive;

    EndAnchoredScrollView(Context context) { super(context); }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)touchActive=true;
        try{return super.dispatchTouchEvent(event);}
        finally{
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)touchActive=false;
        }
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        // The prior laid-out child geometry (not the incoming measured height)
        // identifies whether the user was at the end immediately before reflow.
        boolean keepEnd=!touchActive&&getChildCount()==1&&getScrollY()>0&&!canScrollVertically(1);
        super.onLayout(changed,l,t,r,b);
        if(keepEnd&&getChildCount()==1)scrollTo(getScrollX(),getChildAt(0).getHeight());
    }
}

package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A single fixed-height text track. No scroll/layout work touches the live chart. */
public final class TimestampTickerView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private String line="—";
    private long epoch=SystemClock.uptimeMillis();

    public TimestampTickerView(Context context) {
        super(context);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(12f*getResources().getDisplayMetrics().scaledDensity);
        paint.setShadowLayer(dp(1.6f),0,0,0xD0FFFFFF);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(line);
    }

    private float dp(float v){return v*getResources().getDisplayMetrics().density;}

    public void setDateLine(String value){
        String next=value==null||value.isEmpty()?"—":value;
        if(line.equals(next))return;
        line=next;
        epoch=SystemClock.uptimeMillis();
        setContentDescription(line);
        invalidate();
    }

    String dateLine(){return line;}

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(h>0)paint.setTextSize(Math.min(12f*getResources().getDisplayMetrics().scaledDensity,h*.72f));
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(getWidth()<=0||getHeight()<=0)return;
        Paint.FontMetrics metrics=paint.getFontMetrics();
        float baseline=getHeight()/2f-(metrics.ascent+metrics.descent)/2f;
        int save=canvas.save();
        canvas.clipRect(0,0,getWidth(),getHeight());
        if("—".equals(line)){
            canvas.drawText(line,dp(2),baseline,paint);
        }else{
            float period=Math.max(1f,paint.measureText(line)+dp(46));
            double elapsed=Math.max(0,SystemClock.uptimeMillis()-epoch);
            float offset=dp(4)-(float)((elapsed*dp(23)/1000.0)%period);
            for(float x=offset-period;x<getWidth();x+=period)canvas.drawText(line,x,baseline,paint);
        }
        canvas.restoreToCount(save);
        if(!"—".equals(line)&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(50L);
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)invalidate();
    }
}

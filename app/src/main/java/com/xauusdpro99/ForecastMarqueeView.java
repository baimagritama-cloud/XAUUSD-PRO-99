package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.widget.TextView;

/** One fixed-height native text track; the full forecast remains accessible as TextView text.
 * Drawing uses only the final text of each render (including the M1 preview), so repeated
 * intermediate updates do not restart the scroll. No chart/layout work is performed per frame. */
final class ForecastMarqueeView extends TextView {
    private String lastDrawn="";
    private long epoch;
    private final Paint trackPaint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect glyphBounds=new Rect();
    ForecastMarqueeView(Context context){
        super(context);
        setSingleLine(true);
        setLines(1);
        setIncludeFontPadding(false);
        setTypeface(Typeface.DEFAULT_BOLD);
        setPadding(0,0,0,0);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    static float offsetAt(long elapsed,float speed,float period){
        if(period<=0||!Float.isFinite(period))return 0;
        return -(float)((Math.max(0L,elapsed)*(double)speed/1000d)%period);
    }
    static float trackPeriod(float width,float textWidth,float gap){
        return Math.max(1f,width+textWidth+gap);
    }
    @Override protected void onDraw(Canvas canvas){
        String line=getText().toString();
        long now=SystemClock.uptimeMillis();
        if(!lastDrawn.equals(line)){lastDrawn=line;epoch=now;}
        drawTrack(canvas,line,now-epoch);
        if(!line.isEmpty()&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE)
            postInvalidateDelayed(50L);
    }
    void drawTrack(Canvas canvas,String line,long elapsed){
        if(line.isEmpty()||getWidth()<=0||getHeight()<=0)return;
        // Center the larger bold glyphs by actual ink bounds, not font line padding.
        // Fit unusually tall glyphs or accessibility font sizes without touching layout.
        Paint paint=trackPaint;paint.set(getPaint());
        paint.setColor(getCurrentTextColor());paint.setTextAlign(Paint.Align.LEFT);
        paint.getTextBounds(line,0,line.length(),glyphBounds);
        float available=Math.max(1f,getHeight()-dp(1));
        if(glyphBounds.height()>available){
            paint.setTextSize(paint.getTextSize()*available/glyphBounds.height());
            paint.getTextBounds(line,0,line.length(),glyphBounds);
        }
        float baseline=getHeight()/2f-(glyphBounds.top+glyphBounds.bottom)/2f;
        // One occurrence at a time, with space before the next right-edge entry.
        float period=trackPeriod(getWidth(),paint.measureText(line),dp(24));
        float x=offsetAt(elapsed,dp(25),period);
        int save=canvas.save();
        canvas.clipRect(0,0,getWidth(),getHeight());
        for(;x<getWidth();x+=period)canvas.drawText(line,x,baseline,paint);
        canvas.restoreToCount(save);
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)invalidate();
    }
}

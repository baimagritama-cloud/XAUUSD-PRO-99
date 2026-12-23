package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** A single fixed-height text track. No scroll/layout work touches the live chart. */
public final class TimestampTickerView extends View {
    private static final int GOLD=0xFFFFD36E;
    private static final int[] METALLIC_GOLD={0xFFE7AC40,0xFFFFF2BC,0xFFCA8524,0xFFFFD56A,0xFFFFEAB0};
    private static final float[] GOLD_STOPS={0f,.29f,.54f,.72f,1f};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private String line="—";
    private long epoch=SystemClock.uptimeMillis();

    public TimestampTickerView(Context context) {
        super(context);
        paint.setColor(GOLD);
        paint.setTextSize(12f*getResources().getDisplayMetrics().scaledDensity);
        paint.setShadowLayer(dp(1.2f),0,0,0xB0C58A20);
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
    boolean hasMetallicGoldPaint(){return paint.getColor()==GOLD&&paint.getShader() instanceof LinearGradient;}

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(h>0){
            paint.setTextSize(Math.min(12f*getResources().getDisplayMetrics().scaledDensity,h*.72f));
            Paint.FontMetrics metrics=paint.getFontMetrics();
            float baseline=h/2f-(metrics.ascent+metrics.descent)/2f;
            // Vertical gold highlights remain fixed on the glyphs while the line moves.
            paint.setShader(new LinearGradient(0,baseline+metrics.ascent,0,baseline+metrics.descent,
                    METALLIC_GOLD,GOLD_STOPS,Shader.TileMode.CLAMP));
        }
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

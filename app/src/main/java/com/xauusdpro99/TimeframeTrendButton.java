package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.widget.Button;

/** Keep the native timeframe button identity and accessibility click bounds; paint a separate trend row. */
final class TimeframeTrendButton extends Button {
    private final String timeframe;
    private final Paint trendPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private String trend="belum terkonfirmasi";
    private String badge="belum pasti";
    private float badgeBaseline;
    TimeframeTrendButton(Context c,String timeframe){
        super(c);
        this.timeframe=timeframe;
        setText(timeframe);
        trendPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        updateDescription();
    }
    void setTrend(String value){
        String next;
        switch(value==null?"":value){
            case "bullish":case "bearish":case "sideways":next=value;break;
            default:next="belum terkonfirmasi";
        }
        if(trend.equals(next))return;
        trend=next;badge=trend.equals("belum terkonfirmasi")?"belum pasti":trend;
        updateDescription();
        invalidate();
    }
    private void updateDescription(){
        if(Build.VERSION.SDK_INT>=30)setStateDescription("Trend "+trend);
        else setContentDescription(timeframe+", trend "+trend);
    }
    String trendLabel(){return trend;}
    String badgeText(){return badge;}
    int badgeColor(){
        switch(trend){
            case "bullish":return 0xFF70FFB5;
            case "bearish":return 0xFFFFA2AC;
            case "sideways":return 0xFFFFE17A;
            default:return 0xFFCCD6E5;
        }
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        trendPaint.setTextSize(10f*getResources().getDisplayMetrics().scaledDensity);
        float width=Math.max(1,getWidth()-dp(8));
        float measured=trendPaint.measureText(badge);
        if(measured>width)trendPaint.setTextSize(trendPaint.getTextSize()*width/measured);
        // Reserve the lower row inside the existing 40dp button, independent of selected marker.
        if(trendPaint.getTextSize()>dp(11))trendPaint.setTextSize(dp(11));
        trendPaint.setColor(badgeColor());
        trendPaint.setTextAlign(Paint.Align.CENTER);
        badgeBaseline=getHeight()-dp(4)-trendPaint.descent();
        canvas.drawText(badge,getWidth()/2f,badgeBaseline,trendPaint);
    }
    boolean badgeFits(){
        return badgeBaseline>0&&trendPaint.measureText(badge)<=getWidth()-dp(7)&&
                badgeBaseline+trendPaint.descent()<=getHeight()&&
                badgeBaseline+trendPaint.ascent()>=getBaseline()+getPaint().descent();
    }
}

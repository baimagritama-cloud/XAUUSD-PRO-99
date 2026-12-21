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
    private TimeframeTrendPalette palette=TimeframeTrendPalette.UNKNOWN;
    private float badgeBaseline;
    private boolean minuteForecast;
    TimeframeTrendButton(Context c,String timeframe){
        super(c);
        this.timeframe=timeframe;
        setText(timeframe);
        trendPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        updateDescription();
        applyTrendBackground();
    }
    void setTrend(String value){setBadge(value,false);}
    void setMinuteForecast(String value){setBadge(value,true);}
    private void setBadge(String value,boolean forecast){
        TimeframeTrendPalette next=TimeframeTrendPalette.from(value);
        if(palette==next&&minuteForecast==forecast)return;
        palette=next;
        minuteForecast=forecast;
        updateDescription();
        applyTrendBackground();
        invalidate();
    }
    private void updateDescription(){
        String role=minuteForecast?"Prediksi candle ":"Trend ";
        if(Build.VERSION.SDK_INT>=30)setStateDescription(role+palette.accessible);
        else setContentDescription(timeframe+", "+role+palette.accessible);
    }
    String trendLabel(){return palette.label;}
    String badgeText(){return minuteForecast?"PRED. "+palette.badge:palette.badge;}
    int badgeColor(){return palette.badgeColor;}
    void applyTrendBackground(){
        // Only the selected outline is gold; the fill always retains the current market state.
        int l=getPaddingLeft(),t=getPaddingTop(),r=getPaddingRight(),b=getPaddingBottom();
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_selected},surface(true));
        states.addState(new int[]{},surface(false));
        setBackgroundTintList(null);
        setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF),states,null));
        setPadding(l,t,r,b);
    }
    private android.graphics.drawable.GradientDrawable surface(boolean selected){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{palette.top,palette.bottom});
        d.setCornerRadius(dp(7));
        d.setStroke(Math.round(dp(2)),palette.border(selected));
        return d;
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        trendPaint.setTextSize(10f*getResources().getDisplayMetrics().scaledDensity);
        float width=Math.max(1,getWidth()-dp(8));
        String badge=badgeText();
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
        return badgeBaseline>0&&trendPaint.measureText(badgeText())<=getWidth()-dp(7)&&
                badgeBaseline+trendPaint.descent()<=getHeight()&&
                badgeBaseline+trendPaint.ascent()>=getBaseline()+getPaint().descent();
    }
}

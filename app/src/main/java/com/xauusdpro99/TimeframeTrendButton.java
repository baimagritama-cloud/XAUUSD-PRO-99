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
    private final boolean expanded;
    private boolean compactDashboard;
    private String trendRow="Tren MIXED",forecastRow="Pred. menunggu data";
    private int forecastColor=0xFFEAF2FF;
    TimeframeTrendButton(Context c,String timeframe){
        super(c);
        this.timeframe=timeframe;
        this.expanded="M15".equals(timeframe)||"H1".equals(timeframe)||"H4".equals(timeframe)||"D1".equals(timeframe);
        setText(timeframe);
        trendPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        updateDescription();
        applyTrendBackground();
    }
    void setCompactDashboard(boolean compact){compactDashboard=compact;applyTrendBackground();invalidate();}
    String outlookText(){return expanded?trendRow+" | "+forecastRow:badgeText();}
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
    void setCardOutlook(String trend,String prediction,int color){
        if(!expanded||(trendRow.equals(trend)&&forecastRow.equals(prediction)&&forecastColor==color))return;
        trendRow=trend;
        forecastRow=prediction;
        forecastColor=color;
        updateDescription();
        invalidate();
    }
    private void updateDescription(){
        String role=minuteForecast?"Prediksi candle ":"Trend ";
        String detail=expanded?trendRow+", "+forecastRow+("D1".equals(timeframe)?", sesi berikutnya, tahan untuk prediksi D1 per jam":""):role+palette.accessible;
        if(Build.VERSION.SDK_INT>=30)setStateDescription(detail);
        else setContentDescription(timeframe+", "+detail);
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
    private android.graphics.drawable.Drawable surface(boolean selected){
        return new RoboticFrameDrawable(getResources().getDisplayMetrics().density,
                selected&&compactDashboard?0xFF5CEAFF:palette.border(selected),palette.top,palette.bottom);
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(expanded&&!compactDashboard){
            drawCardRow(canvas,trendRow,badgeColor(),getHeight()-dp(25));
            badgeBaseline=getHeight()-dp(11);
            drawCardRow(canvas,forecastRow,forecastColor,badgeBaseline);
            return;
        }
        trendPaint.setTextSize((compactDashboard?8.5f:9f)*getResources().getDisplayMetrics().scaledDensity);
        float width=Math.max(1,getWidth()-dp(compactDashboard?12:8));
        String badge=badgeText();
        float measured=trendPaint.measureText(badge);
        if(measured>width)trendPaint.setTextSize(trendPaint.getTextSize()*width/measured);
        // Reserve the lower row inside the existing 40dp button, independent of selected marker.
        if(trendPaint.getTextSize()>dp(11))trendPaint.setTextSize(dp(11));
        trendPaint.setColor(badgeColor());
        trendPaint.setTextAlign(Paint.Align.CENTER);
        badgeBaseline=getHeight()-dp(8)-trendPaint.descent();
        canvas.drawText(badge,getWidth()/2f,badgeBaseline,trendPaint);
    }
    private void drawCardRow(Canvas canvas,String text,int color,float baseline){
        trendPaint.setTextSize(Math.min(dp(11),10f*getResources().getDisplayMetrics().scaledDensity));
        float measured=trendPaint.measureText(text);
        float available=Math.max(1,getWidth()-dp(10));
        if(measured>available)trendPaint.setTextSize(trendPaint.getTextSize()*available/measured);
        trendPaint.setColor(color);
        trendPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(text,getWidth()/2f,baseline,trendPaint);
    }
    boolean badgeFits(){
        if(expanded&&!compactDashboard)return badgeBaseline>0&&getBaseline()+getPaint().descent()<getHeight()-dp(29)&&
                trendPaint.measureText(forecastRow)<=getWidth()-dp(9)&&badgeBaseline+trendPaint.descent()<=getHeight();
        return badgeBaseline>0&&trendPaint.measureText(badgeText())<=getWidth()-dp(7)&&
                badgeBaseline+trendPaint.descent()<=getHeight()&&
                badgeBaseline+trendPaint.ascent()>=getBaseline()+getPaint().descent();
    }
}

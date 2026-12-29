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
    private TimeframeTrendPalette palette=TimeframeTrendPalette.DATA_UNAVAILABLE;
    private float badgeBaseline, statusBaseline;
    private final android.graphics.Path trendTriangle=new android.graphics.Path();
    private boolean minuteForecast;
    private final boolean expanded;
    private boolean compactDashboard;
    private String trendRow="Tren DATA BELUM CUKUP",forecastRow="Pred. menunggu data";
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
    String outlookText(){return expanded||"M5".equals(timeframe)?trendRow+" | "+forecastRow:badgeText();}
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
        if((!expanded&&!"M5".equals(timeframe))||(trendRow.equals(trend)&&forecastRow.equals(prediction)&&forecastColor==color))return;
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
    int badgeColor(){return palette==TimeframeTrendPalette.BULLISH||palette==TimeframeTrendPalette.POTENTIAL_BULLISH?0xFF56EF72:palette==TimeframeTrendPalette.BEARISH||palette==TimeframeTrendPalette.POTENTIAL_BEARISH?0xFFFF657B:0xFFFFD166;}
    String displayBadge(){
        switch(palette){
            case BULLISH:return "▲";
            case BEARISH:return "▼";
            case POTENTIAL_BULLISH:return "POT. ▲";
            case POTENTIAL_BEARISH:return "POT. ▼";
            case SIDEWAYS:return "SIDWAY";
            case WEAK:return "BUKTI KRG";
            case DATA_UNAVAILABLE:return "DATA KRG";
            default:return "MIXED";
        }
    }
    boolean directional(){return palette==TimeframeTrendPalette.BULLISH||palette==TimeframeTrendPalette.BEARISH;}
    static int triangleAlpha(long uptime){return Math.floorMod(uptime,1200L)<600L?255:55;}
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
        long now=android.os.SystemClock.uptimeMillis();
        trendPaint.setTextSize(Math.min(dp(11),(compactDashboard?8.5f:9f)*getResources().getDisplayMetrics().scaledDensity));
        if(expanded&&!compactDashboard){
            statusBaseline=getHeight()-dp(25);
            drawStatusAt(canvas,statusBaseline,now);
            badgeBaseline=getHeight()-dp(11);
            drawCardRow(canvas,forecastRow,forecastColor,badgeBaseline);
        }else{
            statusBaseline=getHeight()-dp(8)-trendPaint.descent();
            badgeBaseline=statusBaseline;
            drawStatusAt(canvas,statusBaseline,now);
        }
        if(directional()&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE)
            postInvalidateDelayed(600L-Math.floorMod(now,600L));
    }
    void drawStatusAt(Canvas canvas,float baseline,long uptime){
        trendPaint.setColor(badgeColor());
        if(directional()){
            // Filled geometric arrow: no directional words, and no glyph/font dependency.
            float cx=getWidth()/2f,half=Math.min(dp(5),Math.max(1f,(getWidth()-dp(12))/2f));
            float top=baseline-dp(8),bottom=baseline;
            trendTriangle.reset();
            boolean up=palette==TimeframeTrendPalette.BULLISH;
            trendTriangle.moveTo(cx,up?top:bottom);
            trendTriangle.lineTo(cx-half,up?bottom:top);
            trendTriangle.lineTo(cx+half,up?bottom:top);
            trendTriangle.close();
            trendPaint.setAlpha(triangleAlpha(uptime));
            canvas.drawPath(trendTriangle,trendPaint);
            trendPaint.setAlpha(255);
        }else{
            String label=displayBadge();
            float width=Math.max(1,getWidth()-dp(12));
            float measured=trendPaint.measureText(label);
            if(measured>width)trendPaint.setTextSize(trendPaint.getTextSize()*width/measured);
            trendPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(label,getWidth()/2f,baseline,trendPaint);
        }
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)invalidate();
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
        float top=directional()?statusBaseline-dp(8):statusBaseline+trendPaint.ascent();
        float width=directional()?dp(10):trendPaint.measureText(displayBadge());
        return statusBaseline>0&&width<=getWidth()-dp(7)&&
                statusBaseline+trendPaint.descent()<=getHeight()&&
                top>=getBaseline()+getPaint().descent();
    }
}

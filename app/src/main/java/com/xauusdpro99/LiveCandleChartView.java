package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;
import com.xauusdpro99.data.candle.Candle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Lightweight native candlestick chart; keeps a dedicated right-side price scale clear of candles. */
public final class LiveCandleChartView extends View {
    public static final class Zone {
        public final double lower, upper;
        public final boolean demand;
        public final String label;
        public Zone(double lower,double upper,boolean demand,String label){this.lower=lower;this.upper=upper;this.demand=demand;this.label=label;}
    }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint borderPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path borderPath=new Path(), borderSegment=new Path();
    private final android.graphics.PathMeasure borderMeasure=new android.graphics.PathMeasure();
    private void drawRunningBorder(Canvas canvas,float left,float top,float right,float bottom){
        borderPath.reset();
        borderPath.addRoundRect(new RectF(left,top,right,bottom),dp(5),dp(5),Path.Direction.CW);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1));
        borderPaint.setColor(0xFF9C771F);
        canvas.drawPath(borderPath,borderPaint);
        borderMeasure.setPath(borderPath,true);
        float length=borderMeasure.getLength();
        if(length<=0)return;
        float start=length*(android.os.SystemClock.uptimeMillis()%4000L)/4000f;
        float end=start+length*.12f;
        borderSegment.reset();
        borderMeasure.getSegment(start,Math.min(end,length),borderSegment,true);
        if(end>length)borderMeasure.getSegment(0,end-length,borderSegment,true);
        borderPaint.setStrokeCap(Paint.Cap.ROUND);
        borderPaint.setStrokeWidth(dp(3));
        borderPaint.setColor(0x66FFB300);
        canvas.drawPath(borderSegment,borderPaint);
        borderPaint.setStrokeWidth(dp(1.5f));
        borderPaint.setColor(0xFFFFE66D);
        canvas.drawPath(borderSegment,borderPaint);
        if(isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(100L);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)invalidate();
    }
    private List<Candle> candles=Collections.emptyList();
    private List<Zone> zones=Collections.emptyList();
    private double support=Double.NaN,resistance=Double.NaN;
    private String timeframe="M1",ema="OFF";
    private float lastX,downX,downY;
    private boolean gestureMoved;
    private int panBars=0, visibleBars=300;
    private float dragRemainder;
    private double pinchStartSpan;
    private int pinchStartBars, pinchFirstId=-1, pinchSecondId=-1;
    private int pinchMoveCount;
    private long lastPlotTapAt;
    private float lastPlotTapX,lastPlotTapY;
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    private float priceGutter(float width){return Math.min(dp(156),width*.40f);}
    private float levelLabelX(float right){return right+Math.min(dp(52),priceGutter(getWidth())*.43f);}
    private final List<Float> labelRows=new ArrayList<>();
    private int omittedLabels;
    private final List<String> fullLabels=new ArrayList<>();
    private String levelFooter="";
    private List<String> openedLevelLabels=Collections.emptyList();
    private final int bg=0xFF0B1220, grid=0xFF263244, up=0xFF20C997, down=0xFFFF5C70;
    public LiveCandleChartView(Context c){super(c);setContentDescription("LIVE_CANDLE_CHART");setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);setClickable(true);setBackgroundColor(bg);setMinimumHeight((int)dp(100)); }
    public void setData(List<Candle> data,List<Zone> z,String tf,double s,double r){
        candles=data==null?Collections.emptyList():new ArrayList<>(data);
        zones=z==null?Collections.emptyList():new ArrayList<>(z);
        String next=tf==null?"--":tf;if(!next.equals(timeframe))panBars=0;timeframe=next;clampPan();support=s;resistance=r;
        invalidate();
    }
    // Read-only viewport diagnostics for instrumentation; read on the UI thread.
    private void clampPan(){panBars=Math.max(0,Math.min(Math.max(0,candles.size()-visibleBars),panBars));}
    int chartLabelCount(){return fullLabels.size();}
    int chartRenderedLabelCount(){return labelRows.size();}
    int chartOmittedLabelCount(){return omittedLabels;}
    String chartLevelFooter(){return levelFooter;}
    List<String> chartFullLabels(){return new ArrayList<>(fullLabels);}
    List<String> chartOpenedLevelLabels(){return new ArrayList<>(openedLevelLabels);}
    float chartLabelColumnWidth(){return getWidth()-levelLabelX(getWidth()-priceGutter(getWidth()))-dp(2);}
    boolean chartLabelRowsSeparated(){for(int i=0;i<labelRows.size();i++)for(int j=i+1;j<labelRows.size();j++)if(Math.abs(labelRows.get(i)-labelRows.get(j))<dp(10))return false;return true;}
    int chartVisibleBars(){return visibleBars;}
    int chartPanBars(){return panBars;}
    int chartClosedCount(){return candles.size();}
    int chartEmaRenderedPoints(){return emaRenderedPoints;}
    int chartTipGlowCount(){return tipGlowCount;}
    String chartEmaSelection(){return ema;}
    private int emaRenderedPoints,tipGlowCount;
    public void setEma(String value){ema=value==null?"OFF":value;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);emaRenderedPoints=0;tipGlowCount=0;labelRows.clear();fullLabels.clear();omittedLabels=0;levelFooter="";float w=getWidth(),h=getHeight();if(w<80||h<100)return;
        float left=dp(6),right=w-priceGutter(w),top=dp(20),bottom=h-dp(25);if(right<=left||bottom<=top)return;float plotW=right-left,plotH=bottom-top;
        p.setColor(0xFFB9C7D8);p.setTextSize(dp(10));p.setStyle(Paint.Style.FILL);String header=timeframe+"  |  "+candles.size()+" CLOSED CANDLES  |  DRAG / PINCH / DOUBLE TAP RESET";
        if(p.measureText(header)>w-left-dp(4))header=timeframe+" | "+candles.size()+" CLOSED CANDLES";
        if(p.measureText(header)>w-left-dp(4))header=timeframe+" | "+candles.size()+" BARS";
        c.drawText(header,left,dp(13),p);
        for(int i=0;i<=4;i++){float y=top+plotH*i/4f;p.setColor(grid);p.setStrokeWidth(1);c.drawLine(left,y,right,y,p);}
        if(candles.isEmpty()){p.setColor(0xFFB9C7D8);p.setTextSize(14);c.drawText("DATA UNAVAILABLE — menunggu OHLC",left+8,top+plotH/2,p);drawRunningBorder(c,left,top,right,bottom);return;}
        int end=Math.max(0,candles.size()-panBars),start=Math.max(0,end-visibleBars);if(end<=start)end=Math.min(candles.size(),start+1);
        double min=Double.MAX_VALUE,max=-Double.MAX_VALUE;
        for(int i=start;i<end;i++){Candle b=candles.get(i);min=Math.min(min,b.low);max=Math.max(max,b.high);}
        for(Zone z:zones){min=Math.min(min,z.lower);max=Math.max(max,z.upper);}
        if(Double.isFinite(support))min=Math.min(min,support);if(Double.isFinite(resistance))max=Math.max(max,resistance);
        double pad=Math.max((max-min)*.08,.01);min-=pad;max+=pad;final double range=max-min;
        for(int i=0;i<5;i++){double v=max-range*i/4d;float y=map(v,min,max,top,bottom);p.setColor(0xFF9AA9BC);p.setTextSize(dp(10));String price=String.format(Locale.US,"%.2f",v);float available=levelLabelX(right)-right-dp(5);float measured=p.measureText(price);if(available>0&&measured>available)p.setTextSize(p.getTextSize()*available/measured);if(available>0)c.drawText(price,right+dp(3),y+dp(3),p);}
        // Paint all zones first, then reserve label rows for S/R and both zone directions.
        for(Zone z:zones){float y1=map(z.upper,min,max,top,bottom),y2=map(z.lower,min,max,top,bottom);p.setColor(z.demand?0x3320A8FF:0x33FF5268);c.drawRect(left,Math.min(y1,y2),right,Math.max(y1,y2),p);}
        if(Double.isFinite(resistance))level(c,left,right,map(resistance,min,max,top,bottom),0xFFFF6677,"R "+String.format(Locale.US,"%.2f",resistance),top,bottom);
        if(Double.isFinite(support))level(c,left,right,map(support,min,max,top,bottom),0xFF55B8FF,"S "+String.format(Locale.US,"%.2f",support),top,bottom);
        List<Zone> demandZones=new ArrayList<>(), supplyZones=new ArrayList<>();
        for(Zone z:zones)(z.demand?demandZones:supplyZones).add(z);
        for(int i=0;i<Math.max(demandZones.size(),supplyZones.size());i++){
            if(i<supplyZones.size())zoneLabel(c,supplyZones.get(i),right,min,max,top,bottom);
            if(i<demandZones.size())zoneLabel(c,demandZones.get(i),right,min,max,top,bottom);
        }
        float step=plotW/Math.max(1,(end-start));float body=Math.max(0.5f,Math.min(8f,step*.62f));
        for(int i=start;i<end;i++){
            Candle b=candles.get(i);
            float x=left+(i-start+.5f)*step;
            float yh=map(b.high,min,max,top,bottom),yl=map(b.low,min,max,top,bottom),yo=map(b.open,min,max,top,bottom),yc=map(b.close,min,max,top,bottom);
            boolean bullish=b.close>=b.open;
            int color=bullish?0xFF00DA76:0xFFFF3858;
            float y0=Math.min(yo,yc),y1=Math.max(Math.max(yo,yc),y0+1);
            boolean latest=i==candles.size()-1;
            float glow=Math.min(step*.22f,latest?4f:2.5f);
            p.setStyle(Paint.Style.FILL);
            // Bounded translucent layers avoid per-candle blur allocations and preserve spacing.
            if(glow>=.6f){
                for(int layer=2;layer>=1;layer--){
                    float spread=glow*layer/2f;
                    p.setColor((color&0x00FFFFFF)|((latest?(layer==2?32:72):(layer==2?18:42))<<24));
                    c.drawRect(x-body/2-spread,y0-spread,x+body/2+spread,y1+spread,p);
                }
            }
            p.setColor(bullish?0xFF70FFB5:0xFFFF8798);
            p.setStrokeWidth(1.2f);c.drawLine(x,yh,x,yl,p);
            p.setColor(color);c.drawRect(x-body/2,y0,x+body/2,y1,p);
        }
        c.save();c.clipRect(left,top,right,bottom);drawEma(c,start,end,left,step,min,max,top,bottom);
        // Paint after all candle bodies/wicks and EMA so the light remains visible even in dense views.
        drawCandleTipGlows(c,start,end,left,step,min,max,top,bottom);
        c.restore();
        p.setColor(0xFF9AA9BC);p.setTextSize(dp(9));SimpleDateFormat fmt=new SimpleDateFormat("MM-dd HH:mm",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));float lastRight=-1;for(int j=0;j<3;j++){int i=start+(end-start-1)*j/2;String t=fmt.format(new Date(candles.get(i).openTimeMs));float x=Math.max(left,Math.min(right-p.measureText(t),left+(i-start+.5f)*step-p.measureText(t)/2));if(x>lastRight+dp(3)){c.drawText(t,x,bottom+dp(12),p);lastRight=x+p.measureText(t);}}c.drawText("UTC | "+(end-start)+"/"+candles.size()+" bars",left,bottom+dp(23),p);if(!fullLabels.isEmpty())drawLevelFooter(c,right,bottom);
        drawRunningBorder(c,left,top,right,bottom);
    }
    private void drawCandleTipGlows(Canvas c,int start,int end,float left,float step,double min,double max,float top,float bottom){
        float density=getResources().getDisplayMetrics().density;
        float radius=CandleTipGlowStyle.radius(step,density);
        float core=CandleTipGlowStyle.coreRadius(radius);
        long phase=android.os.SystemClock.uptimeMillis();
        p.setStyle(Paint.Style.FILL);
        for(int i=start;i<end;i++){
            Candle b=candles.get(i);
            float x=left+(i-start+.5f)*step;
            float high=map(b.high,min,max,top,bottom),low=map(b.low,min,max,top,bottom);
            boolean bullish=b.close>=b.open;
            int tint=bullish?0x0000F799:0x00FF4968;
            int shine=bullish?0xFFCFFFF0:0xFFFFD5DF;
            int alpha=CandleTipGlowStyle.haloAlpha(i,phase);
            drawCandleTip(c,x,high,radius,core,tint,shine,alpha);
            drawCandleTip(c,x,low,radius,core,tint,shine,alpha);
        }
    }
    private void drawCandleTip(Canvas c,float x,float y,float radius,float core,int tint,int shine,int alpha){
        // Two translucent layers plus a bright persistent center; no shadow/blur allocation per candle.
        p.setColor(tint|(alpha<<24));c.drawCircle(x,y,radius,p);
        if(radius*.67f>core){p.setColor(tint|(Math.min(230,alpha+76)<<24));c.drawCircle(x,y,radius*.67f,p);}
        p.setColor(shine);c.drawCircle(x,y,core,p);
        tipGlowCount++;
    }
    private void drawLevelFooter(Canvas c,float right,float bottom){
        p.setColor(0xFFB9C7D8);p.setTextSize(dp(9));
        float x=right+dp(3),width=getWidth()-x-dp(2);
        String counts=labelRows.size()+"/"+fullLabels.size();
        String footer="LEVEL "+counts+" | TAP";
        if(p.measureText(footer)>width)footer=counts+" | TAP";
        if(p.measureText(footer)>width)footer=counts+" TAP";
        if(p.measureText(footer)>width)return;
        levelFooter=footer;
        c.drawText(footer,x,bottom+dp(15),p);
    }
    private void drawEma(Canvas c,int start,int end,float left,float step,double min,double max,float top,float bottom){
        int period;try{period=Integer.parseInt(ema);}catch(Exception ex){return;}if(period<2)return;
        double[] closes=new double[end];for(int i=0;i<end;i++)closes[i]=candles.get(i).close;
        double[] values=com.xauusdpro99.data.indicator.IndicatorEngine.emaSeries(closes,period);Path path=new Path();boolean begun=false;
        for(int i=start;i<end;i++){double value=values[i];if(Double.isFinite(value)){emaRenderedPoints++;float x=left+(i-start+.5f)*step,y=map(value,min,max,top,bottom);if(!begun){path.moveTo(x,y);begun=true;}else path.lineTo(x,y);}}
        p.setColor(0xFFFFD166);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
    }
    private void level(Canvas c,float l,float r,float y,int color,String label,float top,float bottom){p.setColor(color);p.setStrokeWidth(1.2f);p.setStyle(Paint.Style.STROKE);c.drawLine(l,y,r,y,p);p.setStyle(Paint.Style.FILL);label(c,label,levelLabelX(r),y,top,bottom);}
    private void zoneLabel(Canvas c,Zone z,float right,double min,double max,float top,float bottom){
        p.setColor(z.demand?0xFF55B8FF:0xFFFF7888);
        String full=String.format(Locale.US,"%s %.2f–%.2f",z.label==null?(z.demand?"DEMAND":"SUPPLY"):z.label,z.lower,z.upper);
        String compact=String.format(Locale.US,"%s %.2f",z.label==null?(z.demand?"D":"S"):z.label,z.demand?z.upper:z.lower);
        label(c,full,compact,levelLabelX(right),map(z.upper,min,max,top,bottom)+dp(10),top,bottom);
    }
    private void label(Canvas c,String value,float x,float desired,float top,float bottom){
        label(c,value,value,x,desired,top,bottom);
    }
    private void label(Canvas c,String value,String compact,float x,float desired,float top,float bottom){
        if(value==null)return;fullLabels.add(value);p.setTextSize(dp(9));float spacing=dp(12),best=Float.NaN,dist=Float.MAX_VALUE;
        for(float y=top+dp(9);y<=bottom;y+=spacing){boolean free=true;for(float used:labelRows)if(Math.abs(used-y)<spacing*.9f){free=false;break;}if(free&&Math.abs(y-desired)<dist){best=y;dist=Math.abs(y-desired);}}
        if(Float.isNaN(best)){omittedLabels++;return;}float width=getWidth()-x-dp(2);if(width<p.measureText("…")){omittedLabels++;return;}String t=p.measureText(value)<=width?value:compact;if(p.measureText(t)>width){while(t.length()>0&&p.measureText(t+"…")>width)t=t.substring(0,t.length()-1);t=t+"…";}c.drawText(t,x,best,p);labelRows.add(best);
    }
    private float map(double v,double min,double max,float top,float bottom){return bottom-(float)((v-min)/(max-min))*(bottom-top);}
    private double pointerSpan(MotionEvent e,int first,int second){return Math.hypot(e.getX(first)-e.getX(second),e.getY(first)-e.getY(second));}
    // Rebase only at pointer transitions, never round incremental scale factors.
    private void beginPinch(MotionEvent e,int excluded){
        int first=-1,second=-1;
        for(int i=0;i<e.getPointerCount();i++){if(i==excluded)continue;if(first<0)first=i;else{second=i;break;}}
        if(second<0){pinchFirstId=pinchSecondId=-1;pinchStartSpan=0;return;}
        pinchFirstId=e.getPointerId(first);pinchSecondId=e.getPointerId(second);
        pinchStartSpan=pointerSpan(e,first,second);pinchStartBars=visibleBars;pinchMoveCount=0;
    }
    private void updatePinch(MotionEvent e){
        int first=e.findPointerIndex(pinchFirstId),second=e.findPointerIndex(pinchSecondId);
        if(first<0||second<0){beginPinch(e,-1);return;}
        double span=pointerSpan(e,first,second);
        if(!Double.isFinite(span)||span<=0)return; // retain the last valid viewport on coincident fingers
        if(pinchStartSpan<dp(8)){if(span>=dp(8)){pinchStartSpan=span;pinchStartBars=visibleBars;}return;}
        int next=ChartPinchZoom.visibleBars(pinchStartBars,pinchStartSpan,span);
        if(next!=visibleBars){visibleBars=next;clampPan();invalidate();}
        pinchMoveCount++;
    }
    private void endPinch(){
        if(pinchFirstId>=0&&pinchSecondId>=0)android.util.Log.i("ChartPinch","PINCH_VIEWPORT start="+pinchStartBars+" end="+visibleBars+" moves="+pinchMoveCount);
        pinchFirstId=pinchSecondId=-1;pinchStartSpan=0;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);endPinch();lastX=e.getX();downX=lastX;downY=e.getY();gestureMoved=false;dragRemainder=0;return true;}
        if(action==MotionEvent.ACTION_CANCEL){endPinch();if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);gestureMoved=true;dragRemainder=0;return true;}
        if(action==MotionEvent.ACTION_POINTER_DOWN){gestureMoved=true;endPinch();beginPinch(e,-1);return true;}
        if(action==MotionEvent.ACTION_POINTER_UP){
            updatePinch(e);endPinch();beginPinch(e,e.getActionIndex());
            for(int i=0;i<e.getPointerCount();i++)if(i!=e.getActionIndex()){lastX=e.getX(i);break;}
            dragRemainder=0;return true;
        }
        if(action==MotionEvent.ACTION_MOVE){
            if(e.getPointerCount()>=2){gestureMoved=true;updatePinch(e);return true;}
            if(Math.abs(e.getX()-downX)>=dp(8)||Math.abs(e.getY()-downY)>=dp(8))gestureMoved=true;
            float dx=e.getX()-lastX;lastX=e.getX();
            if(!candles.isEmpty()){dragRemainder+=dx/Math.max(1,(getWidth()-priceGutter(getWidth())-dp(6))/Math.min(visibleBars,candles.size()));int shift=(int)dragRemainder;dragRemainder-=shift;panBars+=shift;clampPan();invalidate();}return true;
        }
        if(action==MotionEvent.ACTION_UP){endPinch();if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);}
        if(action==MotionEvent.ACTION_UP&&!gestureMoved&&Math.abs(e.getX()-downX)<dp(8)&&Math.abs(e.getY()-downY)<dp(8)&&downX<getWidth()-priceGutter(getWidth())){
            long now=e.getEventTime();
            if(lastPlotTapAt>0&&now-lastPlotTapAt<=android.view.ViewConfiguration.getDoubleTapTimeout()&&Math.abs(downX-lastPlotTapX)<dp(32)&&Math.abs(downY-lastPlotTapY)<dp(32)){visibleBars=300;panBars=0;lastPlotTapAt=0;invalidate();}
            else{lastPlotTapAt=now;lastPlotTapX=downX;lastPlotTapY=downY;}
            return true;
        }
        if(action==MotionEvent.ACTION_UP&&!gestureMoved&&Math.abs(e.getX()-downX)<dp(8)&&Math.abs(e.getY()-downY)<dp(8)&&downX>getWidth()-priceGutter(getWidth())&&!fullLabels.isEmpty()){performClick();openedLevelLabels=new ArrayList<>(fullLabels);new android.app.AlertDialog.Builder(getContext()).setTitle("Chart levels").setMessage(android.text.TextUtils.join("\n",openedLevelLabels)).setPositiveButton("OK",null).show();}
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}

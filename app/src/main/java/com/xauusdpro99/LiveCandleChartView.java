package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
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
        private String fullText,compactText;
        public Zone(double lower,double upper,boolean demand,String label){this.lower=lower;this.upper=upper;this.demand=demand;this.label=label;}
        private String fullText(){
            if(fullText==null)fullText=String.format(Locale.US,"%s %.2f–%.2f",label==null?(demand?"DEMAND":"SUPPLY"):label,lower,upper);
            return fullText;
        }
        private String compactText(){
            if(compactText==null)compactText=String.format(Locale.US,"%s %.2f",label==null?(demand?"D":"S"):label,demand?upper:lower);
            return compactText;
        }
    }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint borderPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path borderPath=new Path(),emaPath=new Path(),ichimokuPath=new Path();
    /** Thin plot outline inside the raised chart chassis; never clips candles. */
    private void drawStaticBorder(Canvas canvas,float left,float top,float right,float bottom){
        RoboticFrameDrawable.outline(canvas,borderPaint,borderPath,left,top,right,bottom,
                getResources().getDisplayMetrics().density,0xFF9C771F,255);
    }
    // Only one pending pulse callback, even while tick/gesture invalidations
    // arrive between animation frames. Stop when detached or hidden.
    private boolean pulsePending;
    private final Runnable pulse=new Runnable(){
        @Override public void run(){pulsePending=false;if(shouldPulse())invalidate();}
    };
    private boolean shouldPulse(){return isAttachedToWindow()&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE&&!candles.isEmpty();}
    private void schedulePulse(){
        if(shouldPulse()&&!pulsePending){pulsePending=true;postDelayed(pulse,100L);}
    }
    private void stopPulse(){removeCallbacks(pulse);pulsePending=false;}
    @Override protected void onDetachedFromWindow(){stopPulse();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)invalidate();else stopPulse();
    }
    private final ChartRenderMemo memo=new ChartRenderMemo();
    private List<Candle> candles=Collections.emptyList();
    private List<Zone> zones=Collections.emptyList();
    private final List<Zone> demandZones=new ArrayList<>(),supplyZones=new ArrayList<>();
    private final List<ZoneLines> zoneLines=new ArrayList<>();
    private Zone selectedZone;
    private boolean selectedUpper;
    private float zonePlotLeft,zonePlotRight,zonePlotTop,zonePlotBottom;
    private float zonePriceLabelLeft,zonePriceLabelRight;
    private final List<String> displayedZonePrices=new ArrayList<>(2);
    private String displayedZoneBreakout="";
    private boolean zoneBreakoutFits;
    private String zoneBreakoutFitDetail="";

    private static final class ZoneLines {
        final Zone zone;
        final float upperY,lowerY;
        ZoneLines(Zone zone,float upperY,float lowerY){this.zone=zone;this.upperY=upperY;this.lowerY=lowerY;}
    }

    private static boolean sameZone(Zone a,Zone b){
        return a!=null&&b!=null&&a.demand==b.demand&&Double.compare(a.lower,b.lower)==0&&Double.compare(a.upper,b.upper)==0;
    }
    private static boolean sameZones(List<Zone> a,List<Zone> b){
        if(a==b)return true;
        if(b==null)return a.isEmpty();
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++){
            Zone x=a.get(i),y=b.get(i);
            if(x==y)continue;
            if(!sameZone(x,y)||!java.util.Objects.equals(x.label,y.label))return false;
        }
        return true;
    }
    private boolean stillHasZone(Zone zone){
        for(Zone current:zones)if(sameZone(zone,current))return true;
        return false;
    }
    private static boolean validZone(Zone zone){
        return zone!=null&&Double.isFinite(zone.lower)&&Double.isFinite(zone.upper)&&zone.lower<zone.upper;
    }
    private double support=Double.NaN,resistance=Double.NaN;
    private double livePrice=Double.NaN;
    private long liveReceivedAt;
    static final int LIVE_LINE_NEON_WHITE=0xFFFFFFFF;
    private static final int LIVE_BADGE_TOSCA=0xFF00FFD5;
    static final int LIVE_PRICE_NEUTRAL=0xFFEAF2FF,LIVE_PRICE_UP=0xFF56EF72,LIVE_PRICE_DOWN=0xFFFF5365;
    static final int LIVE_PRICE_SIDEWAYS=0xFFFFE44F;
    private int livePriceColor=LIVE_PRICE_NEUTRAL,largeLivePriceColor=LIVE_PRICE_NEUTRAL;
    private float liveLineY=Float.NaN,liveLabelLeft=Float.NaN,liveLabelRight=Float.NaN;
    private String liveLabelText="";
    /** Independent LIVE mid-price overlay; never creates a candle or changes the viewport. */
    public void setLivePrice(double price,long receivedAt){
        boolean valid=Double.isFinite(price)&&price>0&&receivedAt>0;
        double next=valid?price:Double.NaN;
        long nextAt=valid?receivedAt:0L;
        int nextColor=LIVE_PRICE_NEUTRAL,largeNextColor=LIVE_PRICE_NEUTRAL;
        if(valid&&Double.isFinite(livePrice)&&liveReceivedAt>0&&receivedAt>=liveReceivedAt&&receivedAt-liveReceivedAt<=15_000L){
            // Match the visible two-decimal quote: an unchanged displayed price
            // retains the previous color instead of flickering on sub-cent ticks.
            long before=Math.round(livePrice*100d),after=Math.round(next*100d);
            nextColor=after>before?LIVE_PRICE_UP:after<before?LIVE_PRICE_DOWN:livePriceColor;
            // A new validated tick with the same displayed price is sideways for
            // the large digits. Re-rendering the identical observation is not a new tick.
            boolean sameObservation=receivedAt==liveReceivedAt&&Double.compare(next,livePrice)==0;
            largeNextColor=sameObservation?largeLivePriceColor:
                    after>before?LIVE_PRICE_UP:after<before?LIVE_PRICE_DOWN:LIVE_PRICE_SIDEWAYS;
        }
        boolean changed=Double.compare(livePrice,next)!=0||livePriceColor!=nextColor||
                liveReceivedAt==0&&nextAt>0||liveReceivedAt>0&&nextAt==0;
        livePrice=next;liveReceivedAt=nextAt;livePriceColor=nextColor;largeLivePriceColor=largeNextColor;
        if(changed)invalidate();
    }
    private boolean hasLivePrice(long now){
        return replayBoundary<0&&Double.isFinite(livePrice)&&livePrice>0&&liveReceivedAt>0&&
                now>=liveReceivedAt&&now-liveReceivedAt<=15_000L;
    }
    float chartLiveLineY(){return liveLineY;}
    int chartLivePriceColor(){return livePriceColor;}
    int largeLivePriceColor(){return largeLivePriceColor;}
    String chartLiveLabelText(){return liveLabelText;}
    boolean chartLiveLabelOutsidePlot(){return !liveLabelText.isEmpty()&&liveLabelLeft>=getWidth()-priceGutter(getWidth())&&liveLabelRight<=levelLabelX(getWidth()-priceGutter(getWidth()));}

    private int replayBoundary=-1;
    private double replayPrice=Double.NaN;
    public void setReplayMarker(int before,double price){
        if(replayBoundary==before&&Double.compare(replayPrice,price)==0)return;
        replayBoundary=before;replayPrice=price;invalidate();
    }
    private String timeframe="M1",ema="OFF";
    private boolean ichimokuEnabled;
    private int ichimokuPoints,ichimokuCloudSegments,ichimokuFutureSlots;
    private boolean ichimokuFullCloud;
    private float lastX,downX,downY;
    private boolean gestureMoved;
    private int panBars=0, visibleBars=ChartPinchZoom.MAX_BARS;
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
    private String openedLevelMessage="";
    private java.lang.ref.WeakReference<android.app.AlertDialog> openedLevelDialog=new java.lang.ref.WeakReference<>(null);
    String chartOpenedLevelMessage(){return openedLevelMessage;}
    /** Read-only native dialog evidence for the compact UI audit. Never scrolls or modifies the dialog. */
    int[] chartOpenedLevelScrollMetrics(){
        android.app.AlertDialog dialog=openedLevelDialog.get();
        if(dialog==null||!dialog.isShowing())return null;
        android.widget.TextView text=dialog.findViewById(android.R.id.message);
        if(text==null||text.getLayout()==null||text.getLineCount()==0)return null;
        android.view.ViewParent parent=text.getParent();
        while(parent!=null&&!(parent instanceof android.widget.ScrollView))parent=parent.getParent();
        if(!(parent instanceof android.widget.ScrollView))return null;
        android.widget.ScrollView scroll=(android.widget.ScrollView)parent;
        android.graphics.Rect viewport=new android.graphics.Rect();
        if(!scroll.getGlobalVisibleRect(viewport)||viewport.height()<=0)return null;
        int[] location=new int[2],scrollLocation=new int[2];text.getLocationOnScreen(location);scroll.getLocationOnScreen(scrollLocation);
        int finalBottom=location[1]+text.getTotalPaddingTop()+text.getLayout().getLineBottom(text.getLineCount()-1);
        return new int[]{scroll.getScrollY(),viewport.height(),scroll.canScrollVertically(1)?1:0,Math.max(0,finalBottom-(scrollLocation[1]+scroll.getHeight()-scroll.getPaddingBottom())),text.getLineCount()};
    }
    private final int bg=0xFF0B1220, grid=0xFF263244, up=0xFF20C997, down=0xFFFF5C70;
    public LiveCandleChartView(Context c){super(c);setContentDescription("LIVE_CANDLE_CHART");setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);setClickable(true);setBackground(new RoboticFrameDrawable(getResources().getDisplayMetrics().density,0xFF9C771F,bg,bg));setMinimumHeight((int)dp(100)); }
    public void setData(List<Candle> data,List<Zone> z,String tf,double s,double r){
        boolean candlesChanged=memo.update(data);
        candles=memo.candles();
        boolean zonesChanged=!sameZones(zones,z);
        if(zonesChanged){
            zones=z==null?Collections.emptyList():new ArrayList<>(z);
            demandZones.clear();supplyZones.clear();
            for(Zone zone:zones)if(validZone(zone))(zone.demand?demandZones:supplyZones).add(zone);
        }
        String next=tf==null?"--":tf;
        boolean tfChanged=!next.equals(timeframe);
        if(tfChanged){panBars=0;selectedZone=null;zoneLines.clear();lastPlotTapAt=0;}
        if(candles.isEmpty()||(selectedZone!=null&&!stillHasZone(selectedZone)))selectedZone=null;
        boolean levelsChanged=Double.compare(support,s)!=0||Double.compare(resistance,r)!=0;
        timeframe=next;clampPan();support=s;resistance=r;
        if(candlesChanged||zonesChanged||tfChanged||levelsChanged)invalidate();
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
    List<String> chartDisplayedZonePrices(){return new ArrayList<>(displayedZonePrices);}
    String chartDisplayedZoneBreakout(){return displayedZoneBreakout;}
    boolean chartZoneBreakoutFits(){return zoneBreakoutFits;}
    String chartZoneBreakoutFitDetail(){return zoneBreakoutFitDetail;}
    List<String> chartAllZoneBreakoutDetails(){return allZoneBreakoutDetails();}
    boolean chartZonePricesStayOnLeft(){
        return displayedZonePrices.size()==2&&zonePriceLabelLeft>zonePlotLeft&&
                zonePriceLabelRight<=(zonePlotLeft+zonePlotRight)*.5f;
    }
    float chartZoneBoundaryY(int index,boolean upper){
        ZoneLines line=zoneLines.get(index);
        return upper?line.upperY:line.lowerY;
    }
    String chartEmaSelection(){return ema;}
    private int emaRenderedPoints,tipGlowCount;
    private float bodyWidth,lastBodyHeight;
    private double plottedPriceRange;
    float chartBodyWidth(){return bodyWidth;}
    float chartLastBodyHeight(){return lastBodyHeight;}
    double chartPlottedPriceRange(){return plottedPriceRange;}
    public void setEma(String value){String next=value==null?"OFF":value;if(!next.equals(ema)){ema=next;invalidate();}}
    public void setIchimoku(boolean enabled){if(ichimokuEnabled!=enabled){ichimokuEnabled=enabled;invalidate();}}
    boolean chartIchimokuEnabled(){return ichimokuEnabled;}
    int chartIchimokuPoints(){return ichimokuPoints;}
    int chartIchimokuCloudSegments(){return ichimokuCloudSegments;}
    int chartIchimokuFutureSlots(){return ichimokuFutureSlots;}
    boolean chartIchimokuFullCloud(){return ichimokuFullCloud;}
    int chartIchimokuBuildCount(){return memo.ichimokuBuilds();}
    int chartGeometryBuildCount(){return memo.geometryBuilds();}
    int chartEmaBuildCount(){return memo.emaBuilds();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);liveLineY=liveLabelLeft=liveLabelRight=Float.NaN;liveLabelText="";emaRenderedPoints=0;ichimokuPoints=ichimokuCloudSegments=ichimokuFutureSlots=0;ichimokuFullCloud=false;tipGlowCount=0;bodyWidth=lastBodyHeight=0;plottedPriceRange=Double.NaN;labelRows.clear();fullLabels.clear();omittedLabels=0;levelFooter="";zoneLines.clear();displayedZonePrices.clear();displayedZoneBreakout="";zoneBreakoutFits=false;zoneBreakoutFitDetail="";zonePriceLabelLeft=zonePriceLabelRight=Float.NaN;float w=getWidth(),h=getHeight();if(w<80||h<100)return;
        float left=dp(6),right=w-priceGutter(w),top=dp(20)+(ichimokuEnabled&&h>=dp(145)?dp(11):0),bottom=h-dp(30);if(right<=left||bottom<=top)return;float plotW=right-left,plotH=bottom-top;
        p.setColor(0xFFB9C7D8);p.setTextSize(dp(10));p.setStyle(Paint.Style.FILL);String header=timeframe+"  |  "+candles.size()+" CLOSED CANDLES  |  DRAG / PINCH / DOUBLE TAP RESET";
        if(ichimokuEnabled)header=timeframe+" | "+candles.size()+" CLOSED CANDLES | ICHIMOKU 9/26/52";
        if(p.measureText(header)>w-left-dp(4))header=timeframe+" | "+candles.size()+" CLOSED CANDLES";
        if(p.measureText(header)>w-left-dp(4))header=timeframe+" | "+candles.size()+" BARS";
        c.drawText(header,left,dp(13),p);
        for(int i=0;i<=4;i++){float y=top+plotH*i/4f;p.setColor(grid);p.setStrokeWidth(1);c.drawLine(left,y,right,y,p);}
        p.setColor(0x4020A6D7);
        for(int i=1;i<11;i++){float x=left+plotW*i/11f;c.drawLine(x,top,x,bottom,p);}
        if(candles.isEmpty()){p.setColor(0xFFB9C7D8);p.setTextSize(14);c.drawText("DATA UNAVAILABLE — menunggu OHLC",left+8,top+plotH/2,p);drawStaticBorder(c,left,top,right,bottom);return;}
        int end=Math.max(0,candles.size()-panBars),start=Math.max(0,end-visibleBars);if(end<=start)end=Math.min(candles.size(),start+1);
        IchimokuOverlay overlay=ichimokuEnabled?memo.ichimoku():null;
        int forward=overlay==null?0:overlay.futureSlots(start,end);
        ichimokuFutureSlots=forward;
        ichimokuFullCloud=overlay!=null&&overlay.fullCloudAvailable();
        if(overlay!=null)drawIchimokuLegend(c,left,right,top,overlay);
        ChartRenderMemo.Bounds bounds=memo.bounds(start,end);
        double min=bounds.min,max=bounds.max;
        // Overview includes all levels. Once zoomed, fit the visible candles instead of
        // flattening their bodies to fit far-away zones. Levels remain in the side list.
        if(visibleBars>=ChartPinchZoom.MAX_BARS){
            for(Zone z:zones)if(validZone(z)){min=Math.min(min,z.lower);max=Math.max(max,z.upper);}
            if(Double.isFinite(support))min=Math.min(min,support);if(Double.isFinite(resistance))max=Math.max(max,resistance);
            if(overlay!=null){double[] ext=overlay.includeVisibleRange(start,end+forward,min,max);min=ext[0];max=ext[1];}
        }
        if(replayBoundary>=0&&Double.isFinite(replayPrice)){min=Math.min(min,replayPrice);max=Math.max(max,replayPrice);}
        boolean showLive=hasLivePrice(System.currentTimeMillis());
        // With the newest candles visible, the real quote must remain in range.
        // While browsing older bars, preserve their scale instead of stretching it.
        if(showLive&&panBars==0){min=Math.min(min,livePrice);max=Math.max(max,livePrice);}
        double pad=Math.max((max-min)*.08,.01);min-=pad;max+=pad;final double range=max-min;plottedPriceRange=range;
        float liveBadgeCenter=Float.NaN;
        String offscreen="";
        if(showLive){
            if(livePrice>max){offscreen="↑";liveBadgeCenter=top+dp(12);}
            else if(livePrice<min){offscreen="↓";liveBadgeCenter=bottom-dp(12);}
            else{
                liveLineY=map(livePrice,min,max,top,bottom);
                liveBadgeCenter=Math.max(top+dp(12),Math.min(bottom-dp(12),liveLineY));
            }
        }
        for(int i=0;i<5;i++){double v=max-range*i/4d;float y=map(v,min,max,top,bottom);
            if(showLive&&Math.abs(y-liveBadgeCenter)<dp(16))continue;
            p.setColor(0xFF9AA9BC);p.setTextSize(dp(10));String price=String.format(Locale.US,"%.2f",v);float available=levelLabelX(right)-right-dp(5);float measured=p.measureText(price);if(available>0&&measured>available)p.setTextSize(p.getTextSize()*available/measured);if(available>0)c.drawText(price,right+dp(3),y+dp(3),p);}
        // Paint all zones first, then reserve label rows for S/R and both zone directions.
        zonePlotLeft=left;zonePlotRight=right;zonePlotTop=top;zonePlotBottom=bottom;
        c.save();c.clipRect(left,top,right,bottom);
        for(Zone z:zones){
            if(!validZone(z))continue;
            float upperY=map(z.upper,min,max,top,bottom),lowerY=map(z.lower,min,max,top,bottom);
            zoneLines.add(new ZoneLines(z,upperY,lowerY));
            p.setColor(z.demand?0x3320A8FF:0x33FF5268);
            c.drawRect(left,upperY,right,lowerY,p);
            p.setColor(z.demand?0x9944ACFF:0x99FF667A);
            p.setStrokeWidth(dp(.85f));
            c.drawLine(left,upperY,right,upperY,p);
            c.drawLine(left,lowerY,right,lowerY,p);
        }
        c.restore();
        if(Double.isFinite(resistance))level(c,left,right,map(resistance,min,max,top,bottom),0xFFFF6677,"R "+String.format(Locale.US,"%.2f",resistance),top,bottom);
        if(Double.isFinite(support))level(c,left,right,map(support,min,max,top,bottom),0xFF55B8FF,"S "+String.format(Locale.US,"%.2f",support),top,bottom);
        for(int i=0;i<Math.max(demandZones.size(),supplyZones.size());i++){
            if(i<supplyZones.size())zoneLabel(c,supplyZones.get(i),right,min,max,top,bottom);
            if(i<demandZones.size())zoneLabel(c,demandZones.get(i),right,min,max,top,bottom);
        }
        float step=plotW/Math.max(1,(end-start+forward));float body=Math.max(0.5f,Math.min(dp(96),step*.62f));bodyWidth=body;
        ChartRenderMemo.Geometry geometry=memo.geometry(start,end,left,step,min,max,top,bottom);
        c.save();c.clipRect(left,top,right,bottom);
        if(overlay!=null){
            drawIchimokuCloud(c,overlay,start,end+forward,left,step,min,max,top,bottom);
        }
        if(Float.isFinite(liveLineY))drawNeonLiveLine(c,left,liveLineY,right,liveLineY);
        for(int i=start;i<end;i++){
            Candle b=candles.get(i);
            int j=i-start;
            float x=geometry.x[j];
            float yh=geometry.high[j],yl=geometry.low[j],yo=geometry.open[j],yc=geometry.close[j];
            boolean bullish=b.close>=b.open;
            int color=bullish?0xFF00DA76:0xFFFF3858;
            float y0=Math.min(yo,yc),y1=Math.max(Math.max(yo,yc),y0+1);
            if(i==end-1)lastBodyHeight=y1-y0;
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
        drawEma(c,start,end,left,step,min,max,top,bottom);
        if(overlay!=null)drawIchimokuLines(c,overlay,start,end+forward,left,step,min,max,top,bottom);
        // Paint after all candle bodies/wicks and EMA so the light remains visible even in dense views.
        drawCandleTipGlows(c,geometry,step);
        if(replayBoundary>=0&&Double.isFinite(replayPrice)){
            p.setColor(0xFFFFD740);p.setStrokeWidth(dp(1.5f));
            float markerY=map(replayPrice,min,max,top,bottom);c.drawLine(left,markerY,right,markerY,p);
            if(replayBoundary>=start&&replayBoundary<=end){float markerX=Math.min(right-dp(1),left+(replayBoundary-start)*step);c.drawLine(markerX,top,markerX,bottom,p);}
        }
        c.restore();
        p.setColor(0xFF9AA9BC);p.setTextSize(dp(9));float lastRight=-1;for(int j=0;j<3;j++){int i=start+(end-start-1)*j/2;String t=memo.timeLabel(i);float x=Math.max(left,Math.min(right-p.measureText(t),left+(i-start+.5f)*step-p.measureText(t)/2));if(x>lastRight+dp(3)){c.drawText(t,x,bottom+dp(12),p);lastRight=x+p.measureText(t);}}c.drawText("UTC | "+(end-start)+"/"+candles.size()+" bars",left,bottom+dp(20),p);if(!fullLabels.isEmpty())drawLevelFooter(c,right,bottom);
        drawSelectedZonePrices(c,left,right,top,bottom);
        drawStaticBorder(c,left,top,right,bottom);
        if(showLive)drawLivePriceLabel(c,right,liveBadgeCenter,offscreen);
        // Only the existing white tip halo softly pulses; the outline itself never animates.
        schedulePulse();
    }
    /** A steady white core with a bounded translucent halo, confined to the existing plot clip. */
    private void drawNeonLiveLine(Canvas c,float x1,float y1,float x2,float y2){
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x50FFFFFF);p.setStrokeWidth(dp(4f));c.drawLine(x1,y1,x2,y2,p);
        p.setColor(LIVE_LINE_NEON_WHITE);p.setStrokeWidth(dp(2f));c.drawLine(x1,y1,x2,y2,p);
    }
    private void drawLivePriceLabel(Canvas c,float right,float center,String offscreen){
        float x=right+dp(1),end=levelLabelX(right)-dp(1),width=end-x;
        if(!Float.isFinite(center)||width<dp(12))return;
        String number=String.format(Locale.US,"%.2f",livePrice);
        String heading="LIVE"+offscreen;
        p.setStyle(Paint.Style.FILL);
        if(Float.isFinite(liveLineY))drawNeonLiveLine(c,right,liveLineY,x,center);
        p.setColor(0xFF101C30);
        c.drawRoundRect(x,center-dp(11),end,center+dp(11),dp(3),dp(3),p);
        p.setColor(LIVE_BADGE_TOSCA);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));
        c.drawRoundRect(x,center-dp(11),end,center+dp(11),dp(3),dp(3),p);
        p.setStyle(Paint.Style.FILL);p.setTextSize(dp(8));
        if(p.measureText(heading)>width-dp(3))p.setTextSize(p.getTextSize()*(width-dp(3))/p.measureText(heading));
        c.drawText(heading,x+(width-p.measureText(heading))*.5f,center-dp(3),p);
        p.setColor(livePriceColor);p.setTextSize(dp(10));
        if(p.measureText(number)>width-dp(3))p.setTextSize(p.getTextSize()*(width-dp(3))/p.measureText(number));
        c.drawText(number,x+(width-p.measureText(number))*.5f,center+dp(8),p);
        liveLabelText=number;liveLabelLeft=x;liveLabelRight=end;
    }
    // A conditional target is the nearest *existing* opposing level beyond the
    // touched boundary in the currently displayed closed-candle timeframe.
    private double zoneBreakoutTarget(Zone selected,boolean upper){
        double boundary=upper?selected.upper:selected.lower;
        double nearest=ZoneBreakoutTarget.nearer(boundary,upper,Double.NaN,upper?resistance:support);
        for(Zone candidate:zones){
            if(!validZone(candidate)||sameZone(candidate,selected))continue;
            if(upper&&!candidate.demand)
                nearest=ZoneBreakoutTarget.nearer(boundary,true,nearest,candidate.lower);
            else if(!upper&&candidate.demand)
                nearest=ZoneBreakoutTarget.nearer(boundary,false,nearest,candidate.upper);
        }
        return nearest;
    }
    // The existing levels dialog also lists both conditions for every zone,
    // including coincident/off-screen lines that cannot individually be tapped.
    private List<String> allZoneBreakoutDetails(){
        List<String> details=new ArrayList<>();
        for(Zone z:zones){
            if(!validZone(z))continue;
            String kind=z.demand?"DEMAND":"SUPPLY";
            details.add(String.format(Locale.US,"%s %.2f–%.2f\n%s\n%s",kind,z.lower,z.upper,
                    ZoneBreakoutTarget.description(z.upper,true,zoneBreakoutTarget(z,true)),
                    ZoneBreakoutTarget.description(z.lower,false,zoneBreakoutTarget(z,false))));
        }
        return details;
    }
    private void drawSelectedZonePrices(Canvas c,float left,float right,float top,float bottom){
        if(selectedZone==null)return;
        for(ZoneLines lines:zoneLines){
            if(!sameZone(lines.zone,selectedZone))continue;
            int color=lines.zone.demand?0xFF5CBDFF:0xFFFF7788;
            boolean upperVisible=lines.upperY>=top&&lines.upperY<=bottom;
            boolean lowerVisible=lines.lowerY>=top&&lines.lowerY<=bottom;
            if(!upperVisible&&!lowerVisible)return;
            p.setColor(color);
            p.setStrokeWidth(dp(1.3f));
            if(upperVisible)c.drawLine(left,lines.upperY,right,lines.upperY,p);
            if(lowerVisible)c.drawLine(left,lines.lowerY,right,lines.lowerY,p);
            String kind=lines.zone.demand?"D":"S";
            String upper=kind+" "+String.format(Locale.US,"%.2f",lines.zone.upper);
            String lower=kind+" "+String.format(Locale.US,"%.2f",lines.zone.lower);
            double boundary=selectedUpper?lines.zone.upper:lines.zone.lower;
            double target=zoneBreakoutTarget(lines.zone,selectedUpper);
            List<String> upperRows=new ArrayList<>(Collections.singletonList(upper));
            List<String> lowerRows=new ArrayList<>(Collections.singletonList(lower));
            List<String> selectedRows=selectedUpper?upperRows:lowerRows;
            selectedRows.add("Jika close di "+(selectedUpper?"atas":"bawah"));
            if(Double.isFinite(target)){
                selectedRows.add("Potensi "+(selectedUpper?"naik":"turun")+" ke");
                selectedRows.add(String.format(Locale.US,"%.2f",target));
            }else{
                selectedRows.add("Target belum valid");
            }
            // Size the two linked callouts together to fit short landscape plots.
            // Latest candles remain clear: neither chip extends beyond the left half.
            float x=left+dp(5),maxWidth=(right-left)*.5f-dp(6),available=maxWidth-dp(8);
            if(available<dp(8))return;
            float count=upperRows.size()+lowerRows.size();
            float factor=Math.min(1f,(bottom-top)/(dp(11)*count+dp(10)));
            float lineHeight=dp(11)*factor,pad=dp(2)*factor,gap=dp(2)*factor;
            float font=dp(10)*factor;
            // Android glyph advances may be quantized after changing text size.
            // Fit using actual measured widths, not a single proportional estimate.
            float fitted=ChartCalloutFit.fit(font,available,size->{
                p.setTextSize(size);
                return measureZoneRows(upperRows,lowerRows);
            });
            p.setTextSize(fitted);
            float maxText=measureZoneRows(upperRows,lowerRows);
            float width=Math.min(maxWidth,maxText+dp(8));
            float upperH=upperRows.size()*lineHeight+2*pad,lowerH=lowerRows.size()*lineHeight+2*pad;
            zonePriceLabelLeft=x;
            zonePriceLabelRight=x+width;
            float upperTop=Math.max(top,Math.min(bottom-upperH-lowerH-gap,lines.upperY-upperH*.5f));
            float lowerTop=Math.max(upperTop+upperH+gap,Math.min(bottom-lowerH,lines.lowerY-lowerH*.5f));
            if(!selectedUpper&&lowerTop>lines.lowerY-lowerH*.5f&&lines.lowerY-lowerH*.5f>=top+upperH+gap){
                lowerTop=lines.lowerY-lowerH*.5f;
                upperTop=Math.min(upperTop,lowerTop-upperH-gap);
            }
            drawZonePrice(c,upperRows,x,width,Math.max(top,Math.min(bottom,lines.upperY)),upperTop,upperH,lineHeight,pad,color,
                    Double.isFinite(target)?LIVE_PRICE_UP:LIVE_PRICE_SIDEWAYS);
            drawZonePrice(c,lowerRows,x,width,Math.max(top,Math.min(bottom,lines.lowerY)),lowerTop,lowerH,lineHeight,pad,color,
                    Double.isFinite(target)?LIVE_PRICE_DOWN:LIVE_PRICE_SIDEWAYS);
            displayedZonePrices.add(upper);
            displayedZonePrices.add(lower);
            displayedZoneBreakout=ZoneBreakoutTarget.description(boundary,selectedUpper,target);
            zoneBreakoutFits=upperTop>=top-.5f&&lowerTop>=upperTop+upperH-.5f&&lowerTop+lowerH<=bottom+.5f&&
                    x+width<=(left+right)*.5f+.5f&&maxText<=available+.5f;
            zoneBreakoutFitDetail="plot="+left+","+top+".."+right+","+bottom+
                    " upper="+upperTop+"+"+upperH+" lower="+lowerTop+"+"+lowerH+
                    " x="+x+" width="+width+" text="+maxText+"/"+available+" font="+fitted;
            break;
        }
    }
    private float measureZoneRows(List<String> upperRows,List<String> lowerRows){
        float max=0;
        for(String row:upperRows)max=Math.max(max,p.measureText(row));
        for(String row:lowerRows)max=Math.max(max,p.measureText(row));
        return max;
    }
    private void drawZonePrice(Canvas c,List<String> rows,float x,float width,float lineY,float labelTop,float height,float lineHeight,float pad,int color,int noteColor){
        float firstCenter=labelTop+pad+lineHeight*.5f;
        p.setColor(color);
        p.setStrokeWidth(dp(1));
        c.drawLine(x-dp(4),lineY,x,firstCenter,p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF101C30);
        c.drawRoundRect(x,labelTop,x+width,labelTop+height,dp(4),dp(4),p);
        for(int i=0;i<rows.size();i++){
            p.setColor(i==0?color:noteColor);
            float center=firstCenter+i*lineHeight;
            c.drawText(rows.get(i),x+dp(4),center-(p.ascent()+p.descent())*.5f,p);
        }
    }
    private boolean toggleZoneAt(float x,float y){
        if(x<zonePlotLeft||x>=zonePlotRight||y<zonePlotTop||y>zonePlotBottom)return false;
        ZoneLines nearest=null;
        float best=dp(7);
        boolean upper=false;
        for(ZoneLines line:zoneLines){
            if(!stillHasZone(line.zone))continue;
            float topDelta=line.upperY>=zonePlotTop&&line.upperY<=zonePlotBottom?Math.abs(y-line.upperY):Float.POSITIVE_INFINITY;
            float bottomDelta=line.lowerY>=zonePlotTop&&line.lowerY<=zonePlotBottom?Math.abs(y-line.lowerY):Float.POSITIVE_INFINITY;
            float delta=Math.min(topDelta,bottomDelta);
            if(delta<=best){nearest=line;best=delta;upper=topDelta<=bottomDelta;}
        }
        if(nearest==null)return false;
        // Tapping the same boundary again hides it; the other boundary of the
        // same zone switches its directional close condition without hiding both prices.
        selectedZone=sameZone(nearest.zone,selectedZone)&&upper==selectedUpper?null:nearest.zone;
        selectedUpper=upper;
        lastPlotTapAt=0;
        performClick();
        invalidate();
        return true;
    }
    private void drawCandleTipGlows(Canvas c,ChartRenderMemo.Geometry geometry,float step){
        float density=getResources().getDisplayMetrics().density;
        float radius=CandleTipGlowStyle.radius(step,density);
        float core=CandleTipGlowStyle.coreRadius(radius);
        long phase=android.os.SystemClock.uptimeMillis();
        p.setStyle(Paint.Style.FILL);
        for(int i=geometry.start;i<geometry.end;i++){
            int j=i-geometry.start;
            float x=geometry.x[j],high=geometry.high[j],low=geometry.low[j];
            int alpha=CandleTipGlowStyle.haloAlpha(i,phase);
            drawCandleTip(c,x,high,radius,core,alpha);
            drawCandleTip(c,x,low,radius,core,alpha);
        }
    }
    private void drawCandleTip(Canvas c,float x,float y,float radius,float core,int alpha){
        // White-only light at both tips; green/red candle body and wick colors remain untouched.
        p.setColor(CandleTipGlowStyle.haloColor(alpha));c.drawCircle(x,y,radius,p);
        if(radius*.67f>core){p.setColor(CandleTipGlowStyle.haloColor(Math.min(230,alpha+76)));c.drawCircle(x,y,radius*.67f,p);}
        p.setColor(CandleTipGlowStyle.coreColor());c.drawCircle(x,y,core,p);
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
    private static final int TENKAN_COLOR=0xFF38DFF5,KIJUN_COLOR=0xFFFFAB4A,SPAN_A_COLOR=0xFF63E890,
            SPAN_B_COLOR=0xFFF0A2DD,CHIKOU_COLOR=0xFFB47BFF;
    private void drawIchimokuLegend(Canvas c,float left,float right,float top,IchimokuOverlay overlay){
        if(top<dp(30))return; // compact plot: do not take additional candle height
        String[] labels={"T9","K26","A+26","B52+26","C−26"};
        int[] colors={TENKAN_COLOR,KIJUN_COLOR,SPAN_A_COLOR,SPAN_B_COLOR,CHIKOU_COLOR};
        p.setStyle(Paint.Style.FILL);p.setTextSize(dp(8.5f));
        float total=0;
        for(String label:labels)total+=p.measureText(label)+dp(9);
        String status=overlay.fullCloudAvailable()?" KUMO":" HISTORI KUMO KURANG";
        total+=p.measureText(status);
        float available=right-left-dp(3);
        if(total>available&&available>0)p.setTextSize(Math.max(dp(6),p.getTextSize()*available/total));
        float x=left, y=top-dp(3);
        for(int i=0;i<labels.length;i++){
            if(x+p.measureText(labels[i])>right)break;
            p.setColor(colors[i]);c.drawText(labels[i],x,y,p);x+=p.measureText(labels[i])+dp(6);
        }
        p.setColor(0xFFB9C7D8);
        if(x+p.measureText(status)<=right)c.drawText(status,x,y,p);
    }
    private void drawIchimokuCloud(Canvas c,IchimokuOverlay o,int start,int end,float left,float step,double min,double max,float top,float bottom){
        p.setStyle(Paint.Style.FILL);
        for(int i=start;i+1<end&&i+1<o.spanA.length;i++){
            double a=o.spanA[i],b=o.spanB[i],a2=o.spanA[i+1],b2=o.spanB[i+1];
            if(!Double.isFinite(a)||!Double.isFinite(b)||!Double.isFinite(a2)||!Double.isFinite(b2))continue;
            float x=left+(i-start+.5f)*step,x2=x+step;
            float ya=map(a,min,max,top,bottom),yb=map(b,min,max,top,bottom);
            float ya2=map(a2,min,max,top,bottom),yb2=map(b2,min,max,top,bottom);
            boolean bull=a>=b,bull2=a2>=b2;
            if(bull!=bull2){
                double delta=a-b,delta2=a2-b2;
                float fraction=(float)(delta/(delta-delta2));
                float crossX=x+fraction*(x2-x),crossY=ya+fraction*(ya2-ya);
                fillKumo(c,x,ya,yb,crossX,crossY,crossY,bull);
                fillKumo(c,crossX,crossY,crossY,x2,ya2,yb2,bull2);
            }else fillKumo(c,x,ya,yb,x2,ya2,yb2,bull);
            ichimokuCloudSegments++;
        }
    }
    private void fillKumo(Canvas c,float x,float a,float b,float next,float a2,float b2,boolean bull){
        Path path=ichimokuPath;path.reset();path.moveTo(x,a);path.lineTo(next,a2);path.lineTo(next,b2);path.lineTo(x,b);path.close();
        p.setColor(bull?0x3B35CE79:0x3BFF576D);c.drawPath(path,p);
    }
    private void drawIchimokuLines(Canvas c,IchimokuOverlay o,int start,int end,float left,float step,double min,double max,float top,float bottom){
        drawIchimokuLine(c,o.tenkan,TENKAN_COLOR,start,end,left,step,min,max,top,bottom);
        drawIchimokuLine(c,o.kijun,KIJUN_COLOR,start,end,left,step,min,max,top,bottom);
        drawIchimokuLine(c,o.spanA,SPAN_A_COLOR,start,end,left,step,min,max,top,bottom);
        drawIchimokuLine(c,o.spanB,SPAN_B_COLOR,start,end,left,step,min,max,top,bottom);
        drawIchimokuLine(c,o.chikou,CHIKOU_COLOR,start,end,left,step,min,max,top,bottom);
        p.setStyle(Paint.Style.FILL);
    }
    private void drawIchimokuLine(Canvas c,double[] values,int color,int start,int end,float left,float step,double min,double max,float top,float bottom){
        Path path=ichimokuPath;path.reset();boolean begun=false;
        for(int i=start;i<end&&i<values.length;i++){
            if(!Double.isFinite(values[i])){begun=false;continue;}
            float x=left+(i-start+.5f)*step,y=map(values[i],min,max,top,bottom);
            if(begun)path.lineTo(x,y);else path.moveTo(x,y);
            begun=true;ichimokuPoints++;
        }
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1f,dp(.85f)));p.setColor(color);c.drawPath(path,p);
    }
    private void drawEma(Canvas c,int start,int end,float left,float step,double min,double max,float top,float bottom){
        int period;try{period=Integer.parseInt(ema);}catch(Exception ex){return;}if(period<2)return;
        double[] values=memo.emaValues(period);Path path=emaPath;path.reset();boolean begun=false;
        for(int i=start;i<end;i++){double value=values[i];if(Double.isFinite(value)){emaRenderedPoints++;float x=left+(i-start+.5f)*step,y=map(value,min,max,top,bottom);if(!begun){path.moveTo(x,y);begun=true;}else path.lineTo(x,y);}}
        p.setColor(0xFFFFD166);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
    }
    private void level(Canvas c,float l,float r,float y,int color,String label,float top,float bottom){p.setColor(color);p.setStrokeWidth(1.2f);p.setStyle(Paint.Style.STROKE);if(y>=top&&y<=bottom)c.drawLine(l,y,r,y,p);p.setStyle(Paint.Style.FILL);label(c,label,levelLabelX(r),y,top,bottom);}
    private void zoneLabel(Canvas c,Zone z,float right,double min,double max,float top,float bottom){
        p.setColor(z.demand?0xFF55B8FF:0xFFFF7888);
        String full=z.fullText();
        String compact=z.compactText();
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
    private float map(double v,double min,double max,float top,float bottom){return ChartRenderMemo.map(v,min,max,top,bottom);}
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
            if(!candles.isEmpty()){float plotWidth=getWidth()-priceGutter(getWidth())-dp(6);int shown=Math.min(visibleBars,candles.size());int f=ichimokuEnabled&&panBars==0?memo.ichimoku().futureSlots(candles.size()-shown,candles.size()):0;float pixelsPerBar=plotWidth/Math.max(1,shown+f);dragRemainder+=dx/Math.max(1,Math.min(pixelsPerBar,Math.min(dp(72),plotWidth*.35f)));int shift=(int)dragRemainder;dragRemainder-=shift;int before=panBars;panBars+=shift;clampPan();if(panBars!=before)invalidate();}return true;
        }
        if(action==MotionEvent.ACTION_UP){endPinch();if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);}
        if(action==MotionEvent.ACTION_UP&&!gestureMoved&&Math.abs(e.getX()-downX)<dp(8)&&Math.abs(e.getY()-downY)<dp(8)&&downX<getWidth()-priceGutter(getWidth())){
            if(e.getEventTime()-e.getDownTime()<android.view.ViewConfiguration.getLongPressTimeout()&&toggleZoneAt(e.getX(),e.getY()))return true;
            long now=e.getEventTime();
            if(lastPlotTapAt>0&&now-lastPlotTapAt<=android.view.ViewConfiguration.getDoubleTapTimeout()&&Math.abs(downX-lastPlotTapX)<dp(32)&&Math.abs(downY-lastPlotTapY)<dp(32)){visibleBars=ChartPinchZoom.MAX_BARS;panBars=0;lastPlotTapAt=0;invalidate();}
            else{lastPlotTapAt=now;lastPlotTapX=downX;lastPlotTapY=downY;}
            return true;
        }
        if(action==MotionEvent.ACTION_UP&&!gestureMoved&&Math.abs(e.getX()-downX)<dp(8)&&Math.abs(e.getY()-downY)<dp(8)&&downX>getWidth()-priceGutter(getWidth())&&!fullLabels.isEmpty()){performClick();openedLevelLabels=new ArrayList<>(fullLabels);openedLevelMessage=android.text.TextUtils.join("\n",openedLevelLabels)+"\n\nKeterangan close setiap batas ("+timeframe+")\n"+android.text.TextUtils.join("\n\n",allZoneBreakoutDetails());openedLevelDialog=new java.lang.ref.WeakReference<>(new android.app.AlertDialog.Builder(getContext()).setTitle("Chart levels").setMessage(openedLevelMessage).setPositiveButton("OK",null).show());}
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}

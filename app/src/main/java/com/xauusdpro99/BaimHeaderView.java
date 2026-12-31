package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.view.View;

/** Fixed-size animated brand. Animation only invalidates drawing, never remeasures the header. */
public final class BaimHeaderView extends View {
    static final String BRAND = "BAIM PRO";
    static final String SUBTITLE = "Robotic XAUUSD Trading Analyzer";
    static final String SHOLAWAT = "صَلَّى اللَّهُ عَلَىٰ مُحَمَّدٍ";
    private static final long SCROLL_MS = 9000L;
    private static final long TWINKLE_MS = 1500L;
    private final Paint brand = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Bitmap brandArtwork;
    private final Bitmap sholawatArtwork;
    private final RoboticFrameDrawable logoChassis, sholawatChassis, pressureChassis;
    private final RectF pressureTrack=new RectF();
    private final Paint pressurePaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final android.graphics.Rect pressureInk=new android.graphics.Rect();
    private String pressureFrame="M1";
    private int buyPressure=-1,sellPressure=-1;
    private final RectF sholawatBounds = new RectF();
    private final RectF brandBounds = new RectF();
    private final TextPaint arabic = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint sparkle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final RectF oBounds = new RectF();
    private final RectF textTrack = new RectF();
    private StaticLayout arabicLayout;
    private float startX, endX, textY, starRadius;
    private final long animationEpoch = SystemClock.uptimeMillis();

    public BaimHeaderView(Context context, Typeface displayFont) {
        super(context);
        float density=getResources().getDisplayMetrics().density;
        logoChassis=new RoboticFrameDrawable(density,0xFF41C7F3,0xFF18384A,0xFF06101B);
        sholawatChassis=new RoboticFrameDrawable(density,0xFFFFC75A,0xFF172638,0xFF07111B);
        pressureChassis=new RoboticFrameDrawable(density,0xFF41C7F3,0xFF172638,0xFF07111B);
        pressurePaint.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        pressurePaint.setTextAlign(Paint.Align.CENTER);
        brandArtwork=BitmapFactory.decodeResource(getResources(),R.drawable.baim_robotics_logo);
        sholawatArtwork=BitmapFactory.decodeResource(getResources(),R.drawable.sholawat_robotic_gold);
        arabic.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        arabic.setColor(0xFFFFFFFF);
        setContentDescription(BRAND + " • " + SUBTITLE + " • " + SHOLAWAT);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
    private float sp(float value) { return value * getResources().getDisplayMetrics().scaledDensity; }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh);
        arabicLayout=null;
        sholawatBounds.setEmpty();
        star.reset();
        oBounds.setEmpty();
        textTrack.setEmpty();
        brandBounds.setEmpty();
        logoChassis.setBounds(0,0,0,0);
        sholawatChassis.setBounds(0,0,0,0);pressureChassis.setBounds(0,0,0,0);pressureTrack.setEmpty();
        if (w<=0 || h<=0) return;

        // Approved logo artwork is drawn as a single, aspect-preserving lockup.
        // Its subtitle is already aligned to the full wordmark; star is drawn separately.
        if(brandArtwork==null)return;
        float aspect=brandArtwork.getWidth()/(float)brandArtwork.getHeight();
        float x=dp(6),maxWidth=Math.max(1f,w*.52f-x);
        float logoWidth=Math.min(maxWidth,h*.66f*aspect),logoHeight=logoWidth/aspect;
        float top=Math.max(dp(2),(h-logoHeight)/2f-dp(2));
        brandBounds.set(x,top,x+logoWidth,top+logoHeight);
        // Exact normalized bounds of the final O's hollow in the approved cropped artwork.
        oBounds.set(x+logoWidth*.889f,top+logoHeight*.203f,
                x+logoWidth*.959f,top+logoHeight*.574f);
        float cx=oBounds.centerX(), cy=oBounds.centerY();
        starRadius=Math.max(0f,Math.min(oBounds.width(),oBounds.height())*.32f);
        for (int i=0;i<10;i++) {
            double angle=-Math.PI/2+i*Math.PI/5;
            float radius=i%2==0?starRadius:starRadius*.42f;
            float starX=cx+(float)Math.cos(angle)*radius,starY=cy+(float)Math.sin(angle)*radius;
            if(i==0)star.moveTo(starX,starY); else star.lineTo(starX,starY);
        }
        star.close();

        // Keep the logo separate; scroll across the entire interior of the adjacent panel.
        float brandRight=brandBounds.right;
        int split=Math.min(w,Math.round(brandRight+dp(6)));
        logoChassis.setBounds(0,0,split,h);
        // Split only the original Arabic panel; the approved logo and header height stay fixed.
        int pressureLeft=split+(w-split)/2;
        sholawatChassis.setBounds(split,0,pressureLeft,h);
        pressureChassis.setBounds(pressureLeft,0,w,h);
        // Reserve the real glass face rather than the outer chassis: the
        // native #1056 screenshot showed SELL over the raised lower bevel.
        // Match RoboticFrameDrawable's scale and keep clear of the corners.
        float u=Math.min(dp(1.30f),Math.min(w-pressureLeft,h)/37f);
        if(u>0 && w-pressureLeft>23f*u && h>19f*u)
            pressureTrack.set(pressureLeft+11.5f*u,7.8f*u,w-11.5f*u,h-11.2f*u);
        float left=split+dp(4),right=pressureLeft-dp(4);
        float available=right-left;
        // Arabic remains legible while scrolling through the narrower pane; clipping is intentional.
        float originalAvailable=Math.max(available,w-dp(4)-left);
        float artworkTextWidth=Math.max(available*.78f,Math.min(originalAvailable*.78f,dp(130)));
        if(available<dp(12)) return;
        textTrack.set(left,dp(2),right,h-dp(5));
        if(sholawatArtwork!=null){
            // Use the exact approved silver glyph faces and gold edge artwork;
            // preserve proportions and the pre-existing animation track.
            float arabicAspect=sholawatArtwork.getWidth()/(float)sholawatArtwork.getHeight();
            int width=Math.max(1,(int)Math.floor(Math.min(artworkTextWidth,h*.66f*arabicAspect)));
            float height=width/arabicAspect;
            textY=textTrack.centerY()-height/2f-dp(.5f);
            sholawatBounds.set(0,0,width,height);
            startX=right;
            endX=left-width;
            return;
        }
        // Accessible native Arabic fallback, if the approved resource cannot be decoded.
        arabic.setTextSize(Math.min(sp(19),h*.53f));
        float desired=Layout.getDesiredWidth(SHOLAWAT,arabic);
        float maxTextWidth=artworkTextWidth;
        if(desired>maxTextWidth)arabic.setTextSize(arabic.getTextSize()*maxTextWidth/desired);
        int layoutWidth=Math.max(1,(int)Math.ceil(Layout.getDesiredWidth(SHOLAWAT,arabic))+2);
        arabic.setShadowLayer(dp(2.2f),0,0,0xCAFFFFFF);
        arabicLayout=StaticLayout.Builder.obtain(SHOLAWAT,0,SHOLAWAT.length(),arabic,layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setIncludePad(true).setMaxLines(1).build();
        if(arabicLayout.getHeight()>textTrack.height()){
            arabic.setTextSize(arabic.getTextSize()*textTrack.height()/arabicLayout.getHeight()*.94f);
            layoutWidth=Math.max(1,(int)Math.ceil(Layout.getDesiredWidth(SHOLAWAT,arabic))+2);
            arabicLayout=StaticLayout.Builder.obtain(SHOLAWAT,0,SHOLAWAT.length(),arabic,layoutWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setIncludePad(true).setMaxLines(1).build();
        }
        startX=right;
        endX=left-layoutWidth;
        textY=textTrack.centerY()-arabicLayout.getHeight()/2f;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        logoChassis.draw(canvas);sholawatChassis.draw(canvas);pressureChassis.draw(canvas);
        if(brandArtwork!=null&&!brandBounds.isEmpty())canvas.drawBitmap(brandArtwork,null,brandBounds,brand);
        long elapsed=Math.max(0L,SystemClock.uptimeMillis()-animationEpoch);
        if(starRadius>0){
            double phase=(elapsed%TWINKLE_MS)/(double)TWINKLE_MS;
            double pulse=.07+.93*Math.pow(.5+.5*Math.cos(phase*Math.PI*2),2);
            int alpha=(int)Math.round(255*pulse);
            sparkle.setColor((alpha<<24)|0xFFFFFF);
            sparkle.setShadowLayer(dp(1.4f),0,0,(alpha<<24)|0xFFFFFF);
            canvas.drawPath(star,sparkle);
        }
        if((arabicLayout!=null||!sholawatBounds.isEmpty())&&!textTrack.isEmpty()){
            float phase=(elapsed%SCROLL_MS)/(float)SCROLL_MS;
            float x=startX+(endX-startX)*phase;
            int clip=canvas.save();
            canvas.clipRect(textTrack);
            canvas.translate(x,textY);
            if(sholawatArtwork!=null&&!sholawatBounds.isEmpty())canvas.drawBitmap(sholawatArtwork,null,sholawatBounds,brand);
            else if(arabicLayout!=null)arabicLayout.draw(canvas);
            canvas.restoreToCount(clip);
        }
        drawPressure(canvas);
        // No View.setText, requestLayout, touch interception, or monitoring timer changes.
        if(isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(50L);
    }

    void setPressure(String frame,int buy,int sell){
        String f=frame==null?"—":frame;
        boolean valid=buy>=0&&sell>=0&&buy<=100&&sell<=100&&buy+sell==100;
        if(!valid){buy=-1;sell=-1;}
        if(pressureFrame.equals(f)&&buyPressure==buy&&sellPressure==sell)return;
        pressureFrame=f;buyPressure=buy;sellPressure=sell;invalidate();
    }
    private String buyText(){return "BUY:"+(buyPressure>=0?buyPressure+"%":"—");}
    private String sellText(){return "SELL:"+(sellPressure>=0?sellPressure+"%":"—");}
    private String pressureTitle(){return "TEKANAN "+pressureFrame;}
    private float fittedSize(String value,float requested,float maxWidth,float maxHeight){
        pressurePaint.setTextSize(requested);
        pressurePaint.getTextBounds(value,0,value.length(),pressureInk);
        float width=Math.max(pressurePaint.measureText(value),pressureInk.width());
        float height=pressureInk.height();
        // Reserve a small rasterization margin while sizing to actual painted
        // glyphs instead of the font's unused descender/ascender envelope.
        float pad=Math.min(dp(.45f),Math.min(maxWidth,maxHeight)*.06f);
        float scale=Math.min(1f,Math.min(width>0?(maxWidth-2*pad)/width:1f,height>0?(maxHeight-2*pad)/height:1f));
        return requested*Math.max(0f,scale);
    }
    private void pressureLine(Canvas c,String value,float x,float center,float size,int color){
        pressurePaint.setTextSize(size);
        pressurePaint.setColor(color);
        pressurePaint.getTextBounds(value,0,value.length(),pressureInk);
        c.drawText(value,x,center-(pressureInk.top+pressureInk.bottom)/2f,pressurePaint);
    }
    private void drawPressure(Canvas c){
        if(pressureTrack.isEmpty())return;
        int clip=c.save();c.clipRect(pressureTrack);
        float width=pressureTrack.width(),height=pressureTrack.height(),x=pressureTrack.centerX();
        float gap=Math.min(dp(3),width*.07f),cell=(width-gap)/2f;
        float row=height/3f;
        float stackedSize=Math.min(fittedSize("BUY:100%",sp(13),width,row*.93f),
                fittedSize("SELL:100%",sp(13),width,row*.93f));
        // #1057 native screenshot: wide panel still used three tiny lines
        // because the previous absolute sp threshold was unreachable in
        // the short glass face. Use two rows if their actual glyphs are at
        // least as legible as stacked ones. Give the values the larger row.
        float twoRowSize=Math.min(fittedSize("BUY:100%",sp(14),cell,height*.57f),
                fittedSize("SELL:100%",sp(14),cell,height*.57f));
        if(width>=height*1.6f&&twoRowSize>=stackedSize){
            pressureLine(c,pressureTitle(),x,pressureTrack.top+height*.20f,
                    fittedSize(pressureTitle(),sp(10),width,height*.39f),0xFFFFD166);
            pressureLine(c,buyText(),pressureTrack.left+cell*.5f,pressureTrack.top+height*.70f,twoRowSize,0xFF56EF72);
            pressureLine(c,sellText(),pressureTrack.right-cell*.5f,pressureTrack.top+height*.70f,twoRowSize,0xFFFF657B);
        }else{
            pressureLine(c,pressureTitle(),x,pressureTrack.top+row*.5f,
                    fittedSize(pressureTitle(),sp(8),width,row*.93f),0xFFFFD166);
            pressureLine(c,buyText(),x,pressureTrack.top+row*1.5f,stackedSize,0xFF56EF72);
            pressureLine(c,sellText(),x,pressureTrack.top+row*2.5f,stackedSize,0xFFFF657B);
        }
        c.restoreToCount(clip);
    }
    @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(getContentDescription()+" • "+pressureTitle()+" • "+buyText()+" • "+sellText()+" • tekanan indikator +DI/−DI, bukan probabilitas transaksi");
    }
    RectF pressurePanelTrack(){return new RectF(pressureTrack);}
    String pressureBuyText(){return buyText();}
    String pressureSellText(){return sellText();}
    String pressureFrameText(){return pressureTitle();}
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)invalidate();
    }

    // Native geometry evidence for instrumentation; not used by market logic.
    RectF brandArtworkBounds(){return new RectF(brandBounds);}
    boolean hasApprovedArtwork(){return brandArtwork!=null&&brandArtwork.getWidth()==980&&brandArtwork.getHeight()==172;}
    RectF starGlyphBounds(){return new RectF(oBounds);}
    float starRadius(){return starRadius;}
    RectF runningTextTrack(){return new RectF(textTrack);}
    float runningStartX(){return startX;}
    float runningEndX(){return endX;}
    float runningTextTop(){return textY;}
    float runningTextBottom(){return textY+(!sholawatBounds.isEmpty()?sholawatBounds.height():arabicLayout==null?0:arabicLayout.getHeight());}
    boolean hasApprovedSholawatArtwork(){return sholawatArtwork!=null&&sholawatArtwork.getWidth()==1100&&sholawatArtwork.getHeight()==198;}
    int runningTextWidth(){return !sholawatBounds.isEmpty()?Math.round(sholawatBounds.width()):arabicLayout==null?0:arabicLayout.getWidth();}
}

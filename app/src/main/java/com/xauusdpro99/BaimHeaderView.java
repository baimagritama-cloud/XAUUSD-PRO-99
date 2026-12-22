package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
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
    static final String SHOLAWAT = "صَلَّى اللَّهُ عَلَىٰ مُحَمَّدٍ";
    private static final long SCROLL_MS = 9000L;
    private static final long TWINKLE_MS = 1500L;
    private final Paint brand = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint arabic = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint sparkle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final RectF oBounds = new RectF();
    private final RectF textTrack = new RectF();
    private StaticLayout arabicLayout;
    private float brandX, brandBaseline, startX, endX, textY, starRadius;
    private final long animationEpoch = SystemClock.uptimeMillis();

    public BaimHeaderView(Context context, Typeface displayFont) {
        super(context);
        brand.setTypeface(displayFont);
        brand.setColor(0xFFFFD740);
        arabic.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        arabic.setColor(0xFFFFFFFF);
        setContentDescription(BRAND + " • " + SHOLAWAT);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
    private float sp(float value) { return value * getResources().getDisplayMetrics().scaledDensity; }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh);
        arabicLayout=null;
        star.reset();
        oBounds.setEmpty();
        textTrack.setEmpty();
        if (w<=0 || h<=0) return;

        brandX=dp(3);
        brand.setTextSize(Math.min(sp(18),h*.68f));
        float brandCap=Math.max(1f,w*.38f-brandX);
        float brandWidth=brand.measureText(BRAND);
        if (brandWidth>brandCap) brand.setTextSize(brand.getTextSize()*brandCap/brandWidth);
        Paint.FontMetrics fm=brand.getFontMetrics();
        brandBaseline=h/2f-(fm.ascent+fm.descent)/2f;

        // Find the actual last glyph with the same Orbitron paint used to draw the title.
        Rect glyph=new Rect();
        brand.getTextBounds("O",0,1,glyph);
        float oLeft=brandX+brand.measureText("BAIM PR");
        oBounds.set(oLeft+glyph.left,brandBaseline+glyph.top,oLeft+glyph.right,brandBaseline+glyph.bottom);
        float cx=oBounds.centerX(), cy=oBounds.centerY();
        starRadius=Math.max(0f,Math.min(oBounds.width(),oBounds.height())*.23f);
        for (int i=0;i<10;i++) {
            double angle=-Math.PI/2+i*Math.PI/5;
            float radius=i%2==0?starRadius:starRadius*.42f;
            float x=cx+(float)Math.cos(angle)*radius,y=cy+(float)Math.sin(angle)*radius;
            if(i==0)star.moveTo(x,y); else star.lineTo(x,y);
        }
        star.close();

        // Reserve a permanent gap after the entire title; the running text fades before it.
        float brandRight=brandX+brand.measureText(BRAND);
        float left=brandRight+Math.max(dp(16),w*.06f),right=w-dp(6);
        float available=right-left;
        if(available<dp(12)) return;
        textTrack.set(left,0,right,h);
        arabic.setTextSize(Math.min(sp(19),h*.58f));
        float desired=Layout.getDesiredWidth(SHOLAWAT,arabic);
        float maxTextWidth=available*.78f;
        if(desired>maxTextWidth)arabic.setTextSize(arabic.getTextSize()*maxTextWidth/desired);
        int layoutWidth=Math.max(1,(int)Math.ceil(Layout.getDesiredWidth(SHOLAWAT,arabic))+2);
        arabic.setShadowLayer(dp(2.2f),0,0,0xCAFFFFFF);
        arabicLayout=StaticLayout.Builder.obtain(SHOLAWAT,0,SHOLAWAT.length(),arabic,layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setIncludePad(true).setMaxLines(1).build();
        if(arabicLayout.getHeight()>h){
            arabic.setTextSize(arabic.getTextSize()*h/arabicLayout.getHeight()*.94f);
            layoutWidth=Math.max(1,(int)Math.ceil(Layout.getDesiredWidth(SHOLAWAT,arabic))+2);
            arabicLayout=StaticLayout.Builder.obtain(SHOLAWAT,0,SHOLAWAT.length(),arabic,layoutWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setIncludePad(true).setMaxLines(1).build();
        }
        startX=Math.max(left,right-layoutWidth);
        endX=Math.max(left,startX-dp(96));
        textY=(h-arabicLayout.getHeight())/2f;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawText(BRAND,brandX,brandBaseline,brand);
        long elapsed=Math.max(0L,SystemClock.uptimeMillis()-animationEpoch);
        if(starRadius>0){
            double phase=(elapsed%TWINKLE_MS)/(double)TWINKLE_MS;
            double pulse=.07+.93*Math.pow(.5+.5*Math.cos(phase*Math.PI*2),2);
            int alpha=(int)Math.round(255*pulse);
            sparkle.setColor((alpha<<24)|0xFFFFFF);
            sparkle.setShadowLayer(dp(1.4f),0,0,(alpha<<24)|0xFFFFFF);
            canvas.drawPath(star,sparkle);
        }
        if(arabicLayout!=null&&!textTrack.isEmpty()){
            float phase=(elapsed%SCROLL_MS)/(float)SCROLL_MS;
            float opacity=Math.max(0f,Math.min(1f,Math.min(phase/.07f,(1f-phase)/.16f)));
            float x=startX+(endX-startX)*phase;
            int clip=canvas.save();
            canvas.clipRect(textTrack);
            int layer=canvas.saveLayerAlpha(textTrack,(int)(255*opacity));
            canvas.translate(x,textY);
            arabicLayout.draw(canvas);
            canvas.restoreToCount(layer);
            canvas.restoreToCount(clip);
        }
        // No View.setText, requestLayout, touch interception, or monitoring timer changes.
        if(isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(50L);
    }

    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)invalidate();
    }

    // Native geometry evidence for instrumentation; not used by market logic.
    RectF starGlyphBounds(){return new RectF(oBounds);}
    float starRadius(){return starRadius;}
    RectF runningTextTrack(){return new RectF(textTrack);}
    float runningStartX(){return startX;}
    float runningEndX(){return endX;}
    int runningTextWidth(){return arabicLayout==null?0:arabicLayout.getWidth();}
}

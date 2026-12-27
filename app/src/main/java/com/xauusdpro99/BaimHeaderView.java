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
    private final RoboticFrameDrawable logoChassis, sholawatChassis;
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
        sholawatChassis.setBounds(0,0,0,0);
        if (w<=0 || h<=0) return;

        // Approved logo artwork is drawn as a single, aspect-preserving lockup.
        // Its subtitle is already aligned to the full wordmark; star is drawn separately.
        if(brandArtwork==null)return;
        float aspect=brandArtwork.getWidth()/(float)brandArtwork.getHeight();
        float x=dp(6),maxWidth=Math.max(1f,w*.52f-x);
        float logoWidth=Math.min(maxWidth,h*.77f*aspect),logoHeight=logoWidth/aspect;
        float top=(h-logoHeight)/2f-dp(1);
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

        // Reserve a permanent gap after the entire title; the running text fades before it.
        float brandRight=brandBounds.right;
        int split=Math.min(w,Math.round(brandRight+dp(6)));
        logoChassis.setBounds(0,0,split,h);
        sholawatChassis.setBounds(split,0,w,h);
        float left=brandRight+Math.max(dp(16),w*.06f),right=w-dp(8);
        float available=right-left;
        if(available<dp(12)) return;
        textTrack.set(left,0,right,h);
        if(sholawatArtwork!=null){
            // Use the exact approved silver glyph faces and gold edge artwork;
            // preserve proportions and the pre-existing animation track.
            float arabicAspect=sholawatArtwork.getWidth()/(float)sholawatArtwork.getHeight();
            int width=Math.max(1,(int)Math.floor(Math.min(available*.78f,h*.76f*arabicAspect)));
            float height=width/arabicAspect;
            textY=(h-height)/2f;
            sholawatBounds.set(0,0,width,height);
            startX=Math.max(left,right-width);
            endX=Math.max(left,startX-dp(96));
            return;
        }
        // Accessible native Arabic fallback, if the approved resource cannot be decoded.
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
        logoChassis.draw(canvas);sholawatChassis.draw(canvas);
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
            float opacity=Math.max(0f,Math.min(1f,Math.min(phase/.07f,(1f-phase)/.16f)));
            float x=startX+(endX-startX)*phase;
            int clip=canvas.save();
            canvas.clipRect(textTrack);
            int layer=canvas.saveLayerAlpha(textTrack,(int)(255*opacity));
            canvas.translate(x,textY);
            if(sholawatArtwork!=null&&!sholawatBounds.isEmpty())canvas.drawBitmap(sholawatArtwork,null,sholawatBounds,brand);
            else if(arabicLayout!=null)arabicLayout.draw(canvas);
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
    RectF brandArtworkBounds(){return new RectF(brandBounds);}
    boolean hasApprovedArtwork(){return brandArtwork!=null&&brandArtwork.getWidth()==980&&brandArtwork.getHeight()==172;}
    RectF starGlyphBounds(){return new RectF(oBounds);}
    float starRadius(){return starRadius;}
    RectF runningTextTrack(){return new RectF(textTrack);}
    float runningStartX(){return startX;}
    float runningEndX(){return endX;}
    boolean hasApprovedSholawatArtwork(){return sholawatArtwork!=null&&sholawatArtwork.getWidth()==1100&&sholawatArtwork.getHeight()==198;}
    int runningTextWidth(){return !sholawatBounds.isEmpty()?Math.round(sholawatBounds.width()):arabicLayout==null?0:arabicLayout.getWidth();}
}

package com.xauusdpro99;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Static robotic panel skin. Only draws pixels: no extra padding, intrinsic size,
 * animation, clipping of child views or touch-area changes.
 */
final class RoboticFrameDrawable extends Drawable {
    private final int edge, top, bottom;
    private final float density;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Path path=new Path();
    private Shader fill;
    private int alpha=255;
    private ColorFilter filter;

    RoboticFrameDrawable(float density,int edge,int top,int bottom) {
        this.density=density;this.edge=edge;this.top=top;this.bottom=bottom;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        fill=bounds.height()>0?new LinearGradient(0,bounds.top,0,bounds.bottom,
                top,bottom,Shader.TileMode.CLAMP):null;
    }

    @Override public void draw(Canvas canvas) {
        Rect b=getBounds();
        if(b.width()<2||b.height()<2)return;
        float unit=Math.min(density,Math.min(b.width(),b.height())/12f);
        float cut=Math.min(6f*unit,Math.min(b.width(),b.height())*.24f);
        polygon(path,b.left+.5f*unit,b.top+.5f*unit,b.right-.5f*unit,b.bottom-.5f*unit,cut);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(top);
        paint.setAlpha(alpha);paint.setColorFilter(filter);paint.setShader(fill);
        canvas.drawPath(path,paint);
        paint.setShader(null);
        outline(canvas,paint,path,b.left,b.top,b.right,b.bottom,density,edge,alpha);
    }

    /** Shared by the chart; never fill or clip the candle plotting area. */
    static void outline(Canvas canvas,Paint p,Path path,float l,float t,float r,float b,
                        float density,int edge,int alpha) {
        float w=r-l,h=b-t;
        if(w<2||h<2)return;
        float u=Math.min(density,Math.min(w,h)/12f);
        float inset=.75f*u,cut=Math.min(6f*u,Math.min(w,h)*.24f);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.MITER);
        p.setStrokeCap(Paint.Cap.BUTT);p.setStrokeWidth(1.4f*u);
        p.setColor(edge);p.setAlpha(alpha);
        polygon(path,l+inset,t+inset,r-inset,b-inset,cut);
        canvas.drawPath(path,p);
        float inner=2.6f*u;
        p.setStrokeWidth(.6f*u);p.setColor(edge);p.setAlpha(Math.round(alpha*.58f));
        polygon(path,l+inner,t+inner,r-inner,b-inner,Math.max(u,cut-1.8f*u));
        canvas.drawPath(path,p);
        // Tiny machined titanium accents at opposing chamfers, confined to the border band.
        float start=cut+inset,end=Math.min(w*.37f,start+8f*u);
        if(end>start+u){
            p.setStrokeWidth(1.15f*u);p.setColor(0xFFC7CFDB);p.setAlpha(Math.round(alpha*.85f));
            canvas.drawLine(l+start,t+inset,l+end,t+inset,p);
            canvas.drawLine(r-end,b-inset,r-start,b-inset,p);
        }
        p.setStyle(Paint.Style.FILL);p.setAlpha(255);
    }

    private static void polygon(Path p,float l,float t,float r,float b,float cut){
        float c=Math.max(0f,Math.min(cut,Math.min(r-l,b-t)*.5f));
        p.reset();p.moveTo(l+c,t);p.lineTo(r-c,t);p.lineTo(r,t+c);
        p.lineTo(r,b-c);p.lineTo(r-c,b);p.lineTo(l+c,b);p.lineTo(l,b-c);p.lineTo(l,t+c);p.close();
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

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
 * Raised gold-titanium chassis with a colored inset glass face. Its machined
 * facets, lower sidewall and shadow are painted inside the existing bounds.
 * No layout padding, animation, software layer, bitmap, or extra touch area.
 * Geometry and shaders are rebuilt only when the bounds change.
 */
final class RoboticFrameDrawable extends Drawable {
    private final int edge, top, bottom;
    private final float density;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Path chassis=new Path(),rim=new Path(),recess=new Path(),face=new Path();
    private final Path shadowBand=new Path(),chassisBand=new Path(),rimBand=new Path(),recessBand=new Path();
    private Shader metal,bevel,glass;
    private float u;
    private int alpha=255;
    private ColorFilter filter;
    private boolean ready;

    RoboticFrameDrawable(float density,int edge,int top,int bottom) {
        this.density=density;this.edge=edge;this.top=top;this.bottom=bottom;
    }

    @Override protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        float w=b.width(),h=b.height();
        ready=w>=2&&h>=2;
        if(!ready)return;
        // Scale down in short ticker/badge panels, retaining clear text.
        u=Math.min(density,Math.min(w,h)/23f);
        float l=b.left,r=b.right,t=b.top,bt=b.bottom;
        float cut=Math.min(8f*u,Math.min(w,h)*.25f);
        polygon(chassis,l+.6f*u,t+.2f*u,r-.6f*u,bt-1.05f*u,cut);
        polygon(rim,l+.6f*u,t+.2f*u,r-.6f*u,bt-3.7f*u,cut);
        polygon(recess,l+3.7f*u,t+2.9f*u,r-3.7f*u,bt-4.8f*u,Math.max(u,cut-2.5f*u));
        polygon(face,l+4.6f*u,t+3.65f*u,r-4.6f*u,bt-5.5f*u,Math.max(u,cut-3.4f*u));
        // Paint non-overlapping bands rather than five entire opaque panels.
        // Avoid full-surface overdraw on the chart and long scrolling reports.
        ring(chassisBand,chassis,rim);
        ring(rimBand,rim,recess);
        ring(recessBand,recess,face);
        // Shadow is the portion of its offset shape outside the chassis.
        polygon(shadowBand,l+.5f*u,bt-4.5f*u,r-.5f*u,bt-.2f*u,Math.min(cut,2f*u));
        metal=new LinearGradient(0,t,0,bt,new int[]{
                0xFFFFF4C8,0xFFAC761C,0xFF623C0A,0xFFB88020,0xFF402609},
                new float[]{0f,.25f,.70f,.88f,1f},Shader.TileMode.CLAMP);
        // Thin bright facets, broad middle gold and dark lower sidewall.
        bevel=new LinearGradient(0,t,0,bt-3.7f*u,new int[]{
                0xFFFFF5CB,0xFFD99B28,0xFFFDE285,0xFF9E6812,0xFFFFD66B,0xFF8D5A0D},
                new float[]{0f,.10f,.19f,.67f,.88f,1f},Shader.TileMode.CLAMP);
        boolean large=h>110f*u;
        glass=new LinearGradient(0,t+3.65f*u,0,bt-5.5f*u,new int[]{
                mix(top,0xFFDBF4FF,large?.07f:.27f),top,mix(top,bottom,.50f),bottom,mix(bottom,edge,.18f)},
                new float[]{0f,large?.025f:.13f,.48f,.86f,1f},Shader.TileMode.CLAMP);
    }

    @Override public void draw(Canvas canvas) {
        if(!ready)return;
        fill(canvas,shadowBand,0xD900050B,null);
        fill(canvas,chassisBand,Color.WHITE,metal);
        fill(canvas,rimBand,Color.WHITE,bevel);
        fill(canvas,recessBand,0xFF291B0B,null);
        fill(canvas,face,Color.WHITE,glass);
        // Cyan/green/purple etc. carry semantic emphasis inside the universal gold chassis.
        stroke(canvas,face,edge,.85f*u,.92f);
        stroke(canvas,rim,0xFFFFF1B2,.55f*u,.90f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
    }
    private void fill(Canvas c,Path path,int color,Shader shader){
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);
        paint.setAlpha(Math.round(alpha*Color.alpha(color)/255f));paint.setColorFilter(filter);
        paint.setShader(shader);c.drawPath(path,paint);paint.setShader(null);
    }
    private void stroke(Canvas c,Path path,int color,float width,float opacity){
        paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);
        paint.setStrokeJoin(Paint.Join.MITER);paint.setColor(color);
        paint.setAlpha(Math.round(alpha*opacity));paint.setColorFilter(filter);c.drawPath(path,paint);
    }
    private static void ring(Path out,Path outer,Path inner){
        out.set(outer);out.addPath(inner);out.setFillType(Path.FillType.EVEN_ODD);
    }
    private static int mix(int a,int b,float f){
        return Color.rgb(Math.round(Color.red(a)*(1-f)+Color.red(b)*f),
                Math.round(Color.green(a)*(1-f)+Color.green(b)*f),
                Math.round(Color.blue(a)*(1-f)+Color.blue(b)*f));
    }

    /** Thin internal plot ruler only. Raised chassis is the chart's background,
     * so candles, levels, and gestures never encounter a thick overlay. */
    static void outline(Canvas canvas,Paint p,Path path,float l,float t,float r,float b,
                        float density,int edge,int alpha) {
        float w=r-l,h=b-t;
        if(w<2||h<2)return;
        float u=Math.min(density,Math.min(w,h)/12f);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.MITER);
        p.setStrokeCap(Paint.Cap.BUTT);p.setStrokeWidth(1.1f*u);
        p.setColor(edge);p.setAlpha(alpha);
        polygon(path,l+.65f*u,t+.65f*u,r-.65f*u,b-.65f*u,Math.min(5f*u,h*.24f));
        canvas.drawPath(path,p);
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

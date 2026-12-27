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
    private final Path chassis=new Path(),rim=new Path(),recess=new Path(),face=new Path(),specular=new Path(),lowerFacet=new Path();
    private final Path shadowBand=new Path(),chassisBand=new Path(),rimBand=new Path(),recessBand=new Path();
    private Shader metal,bevel,glass,shine;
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
        // Machined gold extrusion inspired by the approved thick-panel artwork:
        // bright top lip, dark offset sidewall, double beveled face and cyan glass.
        // Thin ticker bars scale the entire chassis, not just its bottom edge.
        u=Math.min(density*1.30f,Math.min(w,h)/37f);
        float l=b.left,r=b.right,t=b.top,bt=b.bottom;
        float cut=Math.min(11.5f*u,Math.min(w,h)*.29f);
        polygon(chassis,l+.7f*u,t+.35f*u,r-.7f*u,bt-1.1f*u,cut);
        polygon(rim,l+.7f*u,t+.35f*u,r-.7f*u,bt-7.1f*u,cut);
        polygon(recess,l+4.2f*u,t+3.4f*u,r-4.2f*u,bt-8.2f*u,Math.max(u,cut-2.8f*u));
        polygon(face,l+5.6f*u,t+4.8f*u,r-5.6f*u,bt-9.1f*u,Math.max(u,cut-4.3f*u));
        ring(chassisBand,chassis,rim);
        ring(rimBand,rim,recess);
        ring(recessBand,recess,face);
        polygon(shadowBand,l+1.5f*u,bt-5.1f*u,r-1.5f*u,bt-.15f*u,Math.min(cut,2.6f*u));
        // Distinct lower edge catches warm light before the dark extruded heel.
        lowerFacet.reset();
        lowerFacet.moveTo(l+cut,bt-6.9f*u);lowerFacet.lineTo(r-cut,bt-6.9f*u);
        lowerFacet.lineTo(r-cut-1.3f*u,bt-5.2f*u);lowerFacet.lineTo(l+cut+1.3f*u,bt-5.2f*u);lowerFacet.close();
        metal=new LinearGradient(0,t,0,bt,new int[]{
                0xFFFFF6CE,0xFFF6B63C,0xFF8B510B,0xFF553008,
                0xFFDAA02A,0xFF946017,0xFF301B08,0xFF100C09},
                new float[]{0f,.10f,.36f,.68f,.83f,.89f,.96f,1f},Shader.TileMode.CLAMP);
        bevel=new LinearGradient(0,t,0,bt-7.1f*u,new int[]{
                0xFFFFFEF0,0xFFFFD66C,0xFFB97107,0xFF6C4008,0xFFFFD36B,
                0xFFFFF2A7,0xFFB87A10,0xFFFFDF77},
                new float[]{0f,.075f,.19f,.52f,.79f,.88f,.95f,1f},Shader.TileMode.CLAMP);
        boolean large=h>110f*u;
        glass=new LinearGradient(0,t+4.8f*u,0,bt-9.1f*u,new int[]{
                mix(edge,0xFFF0FFFF,large?.22f:.62f),
                mix(top,edge,large?.12f:.40f),mix(top,0xFF02060A,.55f),
                mix(bottom,0xFF000306,.45f),mix(bottom,edge,large?.12f:.46f)},
                new float[]{0f,large?.025f:.14f,.40f,.78f,1f},Shader.TileMode.CLAMP);
        // Narrow glass reflections only, leaving the core dark enough for text.
        specular.reset();
        float y=t+5.65f*u;
        specular.moveTo(l+cut,y+1.0f*u);specular.lineTo(l+cut+2.8f*u,y);
        specular.lineTo(r-cut-2.8f*u,y);specular.lineTo(r-cut,y+1.0f*u);
        specular.lineTo(r-cut-1.4f*u,y+1.7f*u);specular.lineTo(l+cut+1.4f*u,y+1.7f*u);specular.close();
        shine=new LinearGradient(l,t,r,t,new int[]{0x00FFFFFF,0xE8ECFFFF,0x10FFFFFF,0x08FFFFFF,0xD9EAFFFF,0x00FFFFFF},
                new float[]{0f,.13f,.32f,.68f,.88f,1f},Shader.TileMode.CLAMP);

    }

    @Override public void draw(Canvas canvas) {
        if(!ready)return;
        fill(canvas,shadowBand,0xD900050B,null);
        fill(canvas,chassisBand,Color.WHITE,metal);
        fill(canvas,lowerFacet,0xFFC18A2A,null);
        fill(canvas,rimBand,Color.WHITE,bevel);
        fill(canvas,recessBand,0xFF291B0B,null);
        fill(canvas,face,Color.WHITE,glass);
        // Cyan/green/purple etc. carry semantic emphasis inside the universal gold chassis.
        stroke(canvas,recess,0xFFFBE7AB,.55f*u,.98f);
        stroke(canvas,face,edge,1.05f*u,.98f);
        fill(canvas,specular,0xFFFFFFFF,shine);
        stroke(canvas,rim,0xFFFFF7C8,.62f*u,.98f);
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

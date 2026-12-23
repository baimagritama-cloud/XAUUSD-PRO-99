package com.xauusdpro99;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.widget.TextView;

/** Metallic coloring of the real quote text only; native TextView layout and font remain intact. */
public final class MetallicLivePriceView extends TextView {
    private static final int[] GOLD={0xFFEAB33E,0xFFFFF2C0,0xFFD09825,0xFFFFDA73,0xFFFFE5A1};
    private static final int[] GREEN={0xFF28C86A,0xFFCAFFD9,0xFF1FA457,0xFF62F89C,0xFFACFFD2};
    private static final int[] RED={0xFFE43953,0xFFFFC0C5,0xFFC92A44,0xFFFF7080,0xFFFFB7BE};
    private static final int[] YELLOW={0xFFFFDA32,0xFFFFFFB4,0xFFD1B500,0xFFFFED46,0xFFFFFF96};
    private static final float[] STOPS={0f,.27f,.52f,.74f,1f};
    private int directionColor=LiveCandleChartView.LIVE_PRICE_NEUTRAL;
    private int shaderDirection=0;
    private float shaderTop=Float.NaN,shaderBottom=Float.NaN;

    public MetallicLivePriceView(Context context){
        super(context);
        setTextColor(0xFFFFD740);
    }

    void setDirectionColor(int color){
        int next=color==LiveCandleChartView.LIVE_PRICE_UP||color==LiveCandleChartView.LIVE_PRICE_DOWN||color==LiveCandleChartView.LIVE_PRICE_SIDEWAYS?
                color:LiveCandleChartView.LIVE_PRICE_NEUTRAL;
        if(next==directionColor)return;
        directionColor=next;
        setTextColor(next==LiveCandleChartView.LIVE_PRICE_UP?0xFF56EF72:
                next==LiveCandleChartView.LIVE_PRICE_DOWN?0xFFFF5365:
                next==LiveCandleChartView.LIVE_PRICE_SIDEWAYS?0xFFFFE44F:0xFFFFD740);
        invalidate();
    }

    int directionColor(){return directionColor;}
    boolean hasMetallicShader(){return getPaint().getShader() instanceof LinearGradient;}

    @Override protected void onDraw(Canvas canvas){
        Paint.FontMetrics fm=getPaint().getFontMetrics();
        // TextView translates its canvas by compound padding; the layout baseline
        // is the actual glyph coordinate inside that translated canvas.
        float baseline=getLayout()!=null&&getLayout().getLineCount()>0?getLayout().getLineBaseline(0):-fm.ascent;
        float top=baseline+fm.ascent,bottom=baseline+fm.descent;
        if(bottom>top&&(directionColor!=shaderDirection||top!=shaderTop||bottom!=shaderBottom||!hasMetallicShader())){
            int[] colors=directionColor==LiveCandleChartView.LIVE_PRICE_UP?GREEN:
                    directionColor==LiveCandleChartView.LIVE_PRICE_DOWN?RED:
                    directionColor==LiveCandleChartView.LIVE_PRICE_SIDEWAYS?YELLOW:GOLD;
            getPaint().setShader(new LinearGradient(0,top,0,bottom,colors,STOPS,Shader.TileMode.CLAMP));
            shaderDirection=directionColor;shaderTop=top;shaderBottom=bottom;
        }
        super.onDraw(canvas);
    }
}

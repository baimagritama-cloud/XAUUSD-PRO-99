package com.xauusdpro99;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.xauusdpro99.voice.VoiceEngine;
/** Native decorative assistant; observes actual TTS callbacks, never generates alerts. */
public final class RobotAssistantView extends View {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 public RobotAssistantView(Context c){super(c);setContentDescription("Asisten suara XAUUSD");}
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);String speech=VoiceEngine.visualSpeechText();boolean talking=!speech.isEmpty();
  String lower=speech.toLowerCase(java.util.Locale.ROOT);
  int accent=lower.contains("bearish")||lower.contains("sinyal sell")?0xFFFF5268:lower.contains("bullish")||lower.contains("sinyal buy")?0xFF00FF88:0xFFFFD740;
  long now=android.os.SystemClock.uptimeMillis();
  c.save();c.scale(getWidth()/64f,getHeight()/48f);
  p.setColor(0xFF101B29);c.drawRoundRect(8,4,56,39,12,12,p);
  p.setColor(0xFFFFC107);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);c.drawRoundRect(8,4,56,39,12,12,p);p.setStyle(Paint.Style.FILL);
  c.drawRoundRect(3,15,9,29,3,3,p);c.drawRoundRect(55,15,61,29,3,3,p);
  p.setColor(0xFF020A14);c.drawRoundRect(13,9,51,34,8,8,p);
  p.setColor(talking?accent:0xFF5DEBFF);float eye=now%4200<150?1:4;
  c.drawRoundRect(20,15,26,15+eye*2,3,3,p);c.drawRoundRect(38,15,44,15+eye*2,3,3,p);
  float mouth=talking?2+(float)(3*Math.abs(Math.sin(now/95.0))):1;
  c.drawRoundRect(27,28-mouth,37,28+mouth,3,3,p);
  p.setColor(accent);c.drawRoundRect(21,41,43,46,2,2,p);c.restore();
  if(isShown()&&hasWindowFocus())postInvalidateDelayed(talking?100:250);
 }
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)invalidate();}
}

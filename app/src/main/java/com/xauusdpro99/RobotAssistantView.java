package com.xauusdpro99;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.xauusdpro99.voice.VoiceEngine;
/** Native shaded assistant. Speech animation observes TTS, never generates alerts. */
public final class RobotAssistantView extends View {
 private float smoothedLevel;
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
 private final LinearGradient gold=new LinearGradient(0,0,55,44,new int[]{0xFFFFF1A0,0xFFB47712,0xFFFFD740,0xFF66400A},null,Shader.TileMode.CLAMP);
 private final LinearGradient shell=new LinearGradient(0,2,0,42,new int[]{0xFFB9D0E0,0xFF263C51,0xFF08121F},null,Shader.TileMode.CLAMP);
 private final RadialGradient visor=new RadialGradient(32,15,28,new int[]{0xFF193C55,0xFF020710},null,Shader.TileMode.CLAMP);
 public RobotAssistantView(Context c){super(c);setContentDescription("Asisten suara XAUUSD; ketuk untuk membaca notifikasi aktif");setOnClickListener(v->{String speech=VoiceEngine.visualSpeechText();new android.app.AlertDialog.Builder(getContext()).setTitle("Asisten suara XAUUSD").setMessage(speech.isEmpty()?"Siaga — menunggu notifikasi suara.":speech).setPositiveButton("Tutup",null).show();});}
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);String speech=VoiceEngine.visualSpeechText();boolean talking=!speech.isEmpty();
  String lower=speech.toLowerCase(java.util.Locale.ROOT);
  int accent=lower.contains("berita ekonomi")?0xFFFFD740:lower.contains("bearish")||lower.contains("sinyal sell")?0xFFFF5268:lower.contains("bullish")||lower.contains("sinyal buy")?0xFF00FF88:0xFFFFD740;
  long now=android.os.SystemClock.uptimeMillis();
  c.save();float scale=Math.min(getWidth()/64f,getHeight()/48f);c.translate((getWidth()-64*scale)/2,(getHeight()-48*scale)/2);c.scale(scale,scale);
  p.setShader(gold);c.drawOval(13,40,51,47,p);p.setShader(shell);c.drawRoundRect(20,31,44,45,7,7,p);
  p.setShader(gold);
  for(int side:new int[]{-1,1}){c.save();c.rotate(talking?(float)(side*12*Math.sin(now/260.0)):0,32+side*13,36);c.drawRoundRect(32+side*17-4,33,32+side*17+4,43,3,3,p);c.restore();}
  c.save();c.rotate(talking?(float)(3*Math.sin(now/400.0)):0,32,21);
  p.setShader(gold);c.drawRoundRect(7,2,57,37,13,13,p);c.drawRoundRect(3,13,10,28,3,3,p);c.drawRoundRect(54,13,61,28,3,3,p);
  p.setShader(shell);c.drawRoundRect(10,4,54,35,11,11,p);
  p.setShader(visor);c.drawRoundRect(13,8,51,32,8,8,p);p.setShader(null);
  p.setColor(talking?accent:0xFF5DEBFF);float eye=now%4200<150?1:4;
  c.drawRoundRect(20,14,26,14+eye*2,3,3,p);c.drawRoundRect(38,14,44,14+eye*2,3,3,p);
  String range=VoiceEngine.visualSpeechRange().toLowerCase(java.util.Locale.ROOT);
  float articulation=0;
  if(!range.isEmpty()){int index=(int)((now/95L)%range.length());char ch=range.charAt(index);articulation=ch=='a'?3.5f:ch=='o'||ch=='u'?2.5f:ch=='i'||ch=='e'?1.8f:Character.isLetter(ch)?0.8f:0f;}
  float mouth=talking?1+(range.isEmpty()?(float)(3*Math.abs(Math.sin(now/95.0))):articulation):1;
  float halfWidth=talking&&articulation==2.5f?3f:5f;c.drawRoundRect(32-halfWidth,27-mouth,32+halfWidth,27+mouth,3,3,p);c.restore();
  smoothedLevel=talking?.65f*smoothedLevel+.35f*VoiceEngine.visualSpeechLevel():0f;
  p.setColor(accent);for(int i=0;i<7;i++){float h=1+3*smoothedLevel*(.35f+.65f*(1-Math.abs(i-3)/3f));c.drawRoundRect(24+i*2.5f,40-h,25.5f+i*2.5f,40+h,.7f,.7f,p);}
  c.restore();
  if(isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(talking?100:250);
 }
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)invalidate();}
}

package com.xauusdpro99;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.xauusdpro99.voice.VoiceEngine;
/** Native shaded assistant. Speech animation observes TTS, never generates alerts. */
public final class RobotAssistantView extends View {
 private float smoothedLevel,gestureBlend,smoothedMouth=1f;
 private long lastFrameMs,speechStartedMs,rangeStartedMs,lastSpeechTransition;
 private long perfStartMs,perfDrawNs,perfMaxGapMs;
 private int perfFrames,perfSlowFrames;
 private String lastRange="", normalizedRange="";
 private long blinkStartedMs=-1,nextBlinkMs,lastRangeRevision;
 private boolean wasTalking;
 private String lastSpeech="";
 private int speechAccent=0xFFFFD740;
 private Expression expression=Expression.NEUTRAL;
 enum Expression { NEUTRAL, BULLISH, BEARISH, SIDEWAYS, CAUTION, NEWS }
 private final Runnable nextFrame=()->{if(isAttachedToWindow()&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE)invalidate();};
 private final Typeface emblemFont=Typeface.create("sans-serif-condensed",Typeface.BOLD);
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
 private final Path armorPath=new Path();
 private final LinearGradient armorMetal=new LinearGradient(12,1,49,44,new int[]{0xFFF8FFFF,0xFFCAD6DD,0xFF5D7383,0xFFF8FBFF,0xFF354453,0xFF101D28},new float[]{0f,.16f,.38f,.51f,.76f,1f},Shader.TileMode.CLAMP);
 private final LinearGradient helmetBlack=new LinearGradient(0,5,0,38,new int[]{0xFF142B3B,0xFF040A11,0xFF061722},null,Shader.TileMode.CLAMP);
 private final LinearGradient visorLight=new LinearGradient(10,14,49,22,new int[]{0xFF0B58A0,0xFF78F9FF,0xFFC9FFFF,0xFF16BFFF,0xFF073E7B},null,Shader.TileMode.CLAMP);
 private void armor(Canvas c,Shader shader,int solid,float... xy){
  armorPath.reset();armorPath.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)armorPath.lineTo(xy[i],xy[i+1]);armorPath.close();
  p.setStyle(Paint.Style.FILL);p.setShader(shader);p.setColor(solid);c.drawPath(armorPath,p);p.setShader(null);
 }
 private final LinearGradient gold=new LinearGradient(0,0,55,44,new int[]{0xFFFFF1A0,0xFFB47712,0xFFFFD740,0xFF66400A},null,Shader.TileMode.CLAMP);
 private final LinearGradient shell=new LinearGradient(0,2,0,42,new int[]{0xFFFFFFFF,0xFFE4EBF0,0xFF758695,0xFF26313C},null,Shader.TileMode.CLAMP);
 private final LinearGradient reflection=new LinearGradient(14,7,49,24,new int[]{0x66FFFFFF,0x12FFFFFF,0x00FFFFFF},null,Shader.TileMode.CLAMP);
 private final RadialGradient platformLight=new RadialGradient(32,44,30,new int[]{0x66FFD740,0x22FFD740,0x00FFD740},null,Shader.TileMode.CLAMP);
 private final RadialGradient visor=new RadialGradient(32,15,28,new int[]{0xFF193C55,0xFF020710},null,Shader.TileMode.CLAMP);
 private final android.view.GestureDetector tapDetector;
 private VoiceEngine prayerVoice;
 public RobotAssistantView(Context c){
  super(c);
  setContentDescription(com.xauusdpro99.voice.RobotPrayer.ROBOT_DESCRIPTION);
  setOnClickListener(v->showSpeechDialog());
  tapDetector=new android.view.GestureDetector(c,new android.view.GestureDetector.SimpleOnGestureListener(){
   @Override public boolean onDown(android.view.MotionEvent e){return true;}
   @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e){
    if(isAttachedToWindow()&&isShown())performClick();
    return true;
   }
   @Override public boolean onDoubleTap(android.view.MotionEvent e){
    if(isAttachedToWindow()&&isShown()&&prayerVoice!=null)prayerVoice.speakRobotPrayer();
    return true;
   }
   @Override public boolean onDoubleTapEvent(android.view.MotionEvent e){return true;}
  });
 }
 public void setPrayerVoice(VoiceEngine engine){prayerVoice=engine;}
 @Override public boolean onTouchEvent(android.view.MotionEvent event){tapDetector.onTouchEvent(event);return true;}
 @Override public boolean performClick(){return super.performClick();}
 private void showSpeechDialog(){
  String speech=VoiceEngine.visualSpeechText();
  android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(getContext()).setTitle("Asisten suara XAUUSD")
    .setMessage(speech.isEmpty()?"Siaga — menunggu notifikasi suara. Ketuk robot dua kali untuk doa dan sholawat.":speech)
    .setPositiveButton("Tutup",null);
  if(prayerVoice!=null&&prayerVoice.isRobotPrayerPending())
    dialog.setNegativeButton("Hentikan bacaan",(d,w)->prayerVoice.stopRobotPrayer());
  dialog.show();
 }
 @Override protected void onDraw(Canvas c){
  long drawStartNs=System.nanoTime();
  super.onDraw(c);VoiceEngine.VisualFrame voice=VoiceEngine.visualFrame();String speech=voice.text;boolean talking=!speech.isEmpty();
  long speechTransition=voice.transition;
  if(!speech.equals(lastSpeech)||speechTransition!=lastSpeechTransition){
  lastSpeechTransition=speechTransition;
  lastRange="";normalizedRange="";lastRangeRevision=0;rangeStartedMs=0;smoothedMouth=1f;
  speechStartedMs=android.os.SystemClock.uptimeMillis();
  lastSpeech=speech;
  String lower=speech.toLowerCase(java.util.Locale.ROOT);
  speechAccent=accentForSpeech(lower);
  expression=expressionForSpeech(lower);
  }
  int accent=talking?speechAccent:0xFF39D9FF;
  boolean bearish=talking&&accent==0xFFFF5268;
  boolean bullish=talking&&accent==0xFF00FF88;
  boolean news=talking&&expression==Expression.NEWS;
  boolean caution=talking&&expression==Expression.CAUTION;
  boolean sideways=talking&&expression==Expression.SIDEWAYS;
  long now=android.os.SystemClock.uptimeMillis();
  boolean previouslyTalking=wasTalking;
  if(talking&&!wasTalking)speechStartedMs=now;
  if(talking!=wasTalking){long transition=voice.transition;long observed=android.os.SystemClock.elapsedRealtime();if(transition>0&&observed>=transition)android.util.Log.i("RobotTiming","TTS_VISUAL_TRANSITION_OBSERVED_MS="+(observed-transition)+" talking="+talking); }
  wasTalking=talking;
  float dt=lastFrameMs==0?0:Math.min(250,now-lastFrameMs);
  if(talking){
   if(perfStartMs==0)perfStartMs=now;
   if(previouslyTalking&&lastFrameMs>0){long gap=now-lastFrameMs;perfMaxGapMs=Math.max(perfMaxGapMs,gap);if(gap>50)perfSlowFrames++;}
  }else if(perfStartMs!=0){reportPerformance(now);resetPerformance();}
  lastFrameMs=now;
  gestureBlend+=(talking?1f-gestureBlend:-gestureBlend)*Math.min(1f,dt/220f);
  if(!talking&&gestureBlend<.01f)gestureBlend=0;
  float elapsed=(now-speechStartedMs)/1000f;
  float audioLevel=talking?Math.max(0f,Math.min(1f,voice.level)):0f;
  smoothedLevel+=(audioLevel-smoothedLevel)*Math.min(1f,dt/120f);
  if(!talking&&smoothedLevel<.01f)smoothedLevel=0f;
  float gesture=gestureBlend*(.55f+.25f*smoothedLevel+.20f*(float)Math.sin(elapsed*2.4f));
  float availableWidth=getWidth()-getPaddingLeft()-getPaddingRight(),availableHeight=getHeight()-getPaddingTop()-getPaddingBottom();
  float scale=fitScale(availableWidth,availableHeight);
  if(scale<=0){scheduleNextFrame(talking);return;}
  c.save();c.translate(getPaddingLeft()+(availableWidth-64*scale)/2,getPaddingTop()+(availableHeight-48*scale)/2);c.scale(scale,scale);
  // Metallic armored bust, inspired by the approved futuristic helmet. Retain
  // the existing native TTS motion, eye expressions, tap and prayer semantics.
  p.setShader(platformLight);c.drawOval(1,39,63,48,p);p.setShader(null);
  armor(c,gold,Color.WHITE,4,46,10,36,23,31,41,31,55,36,62,46);
  armor(c,armorMetal,Color.WHITE,6,45,11,37,24,34,27,40,21,47,8,47);
  armor(c,armorMetal,Color.WHITE,58,45,53,37,40,34,37,40,43,47,56,47);
  armor(c,helmetBlack,Color.WHITE,23,34,32,37,41,34,39,47,25,47);
  armor(c,gold,Color.WHITE,23,40,32,43,41,40,39,46,25,46);
  c.save();c.rotate(gestureBlend*(float)(2.5*Math.sin(elapsed*2.1)),32,21);
  // Segmented silver/titanium head with gold trim and dark wrap-around visor.
  armor(c,gold,Color.WHITE,10,10,20,2,40,1,53,8,57,19,52,31,43,40,28,40,17,34,9,24);
  armor(c,armorMetal,Color.WHITE,12,10,22,3,39,3,51,9,54,18,50,30,42,37,28,38,19,32,11,24);
  armor(c,helmetBlack,Color.WHITE,16,10,23,7,41,7,49,13,47,24,39,29,22,27,14,21);
  armor(c,visorLight,Color.WHITE,15,17,24,20,39,19,49,15,48,19,40,23,24,24,15,21);
  armor(c,armorMetal,Color.WHITE,16,25,24,29,39,29,46,25,43,34,35,38,28,37,20,32);
  armor(c,helmetBlack,Color.WHITE,22,30,29,33,36,33,42,30,39,35,33,37,28,35);
  p.setShader(gold);c.drawCircle(49,19,9,p);p.setShader(shell);c.drawCircle(49,19,6.9f,p);p.setShader(null);p.setColor(0xFF061220);c.drawCircle(49,19,5.5f,p);p.setColor(accent);c.drawCircle(49,19,3.3f,p);
  p.setColor(0xFFFFECB0);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.8f);c.drawCircle(49,19,8.2f,p);p.setStyle(Paint.Style.FILL);
  p.setColor(0xFF5DEBFF);if(nextBlinkMs==0)nextBlinkMs=now+3200;
  if(blinkStartedMs<0&&now>=nextBlinkMs)blinkStartedMs=now;
  if(blinkStartedMs>=0&&now-blinkStartedMs>=150){blinkStartedMs=-1;nextBlinkMs=now+3400+(now%1300);}
  float eye=blinkStartedMs>=0?1:4;
  if(eye==1){c.drawRoundRect(19,19,27,20,1,1,p);c.drawRoundRect(37,19,45,20,1,1,p);}else{p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);if(caution){c.drawOval(19,14,27,23,p);c.drawOval(37,14,45,23,p);}else if(sideways){c.drawLine(19,19,27,19,p);c.drawLine(37,19,45,19,p);}else if(bearish){c.drawLine(19,17,27,20,p);c.drawLine(37,20,45,17,p);}else if(news){c.drawOval(20,15,26,22,p);c.drawOval(38,15,44,22,p);}else{c.drawArc(18,14,28,24,195,bullish?165:150,false,p);c.drawArc(36,14,46,24,195,bullish?165:150,false,p);}p.setStyle(Paint.Style.FILL);}
  String rawRange=talking?voice.range:"";
  long revision=talking?voice.revision:0L;
  if(!rawRange.equals(lastRange)||revision!=lastRangeRevision){lastRangeRevision=revision;lastRange=rawRange;normalizedRange=rawRange.toLowerCase(java.util.Locale.ROOT);rangeStartedMs=now;}
  String range=normalizedRange;
  if(!talking){lastRange="";rangeStartedMs=now;}
  float articulation=0;
  if(!range.isEmpty()){int index=(int)Math.min(range.length()-1,Math.max(0L,now-rangeStartedMs)/95L);char ch=range.charAt(index);articulation=ch=='a'?3.5f:ch=='o'||ch=='u'?2.5f:ch=='i'||ch=='e'?1.8f:Character.isLetter(ch)?0.8f:0f;}
  float mouth=mouthOpening(talking,range,now-rangeStartedMs,articulation);
  smoothedMouth+=(mouth-smoothedMouth)*Math.min(1f,dt/65f);
  if(!talking)smoothedMouth=1f;
  float halfWidth=talking&&articulation==2.5f?2.4f:3.5f;
  p.setColor(talking?accent:0xFF39BFE4);
  c.drawRoundRect(32-halfWidth,34-smoothedMouth*.55f,32+halfWidth,34+smoothedMouth*.55f,1.5f,1.5f,p);c.restore();
  if(!talking)smoothedLevel=0f;
  p.setColor(accent);for(int i=0;i<7;i++){float h=.6f+2*smoothedLevel*(.35f+.65f*(1-Math.abs(i-3)/3f));c.drawRoundRect(24+i*2.5f,44-h,25.5f+i*2.5f,44+h,.7f,.7f,p);}
  c.restore();
  if(talking){perfFrames++;perfDrawNs+=System.nanoTime()-drawStartNs;if(now-perfStartMs>=5000){reportPerformance(now);resetPerformance();}}
  scheduleNextFrame(talking);
 }
 // Range callbacks approximate playback position; synthesis PCM may arrive ahead of playback.
 private void reportPerformance(long now){
  long duration=now-perfStartMs;
  if(perfFrames<2||duration<250)return;
  android.util.Log.i("RobotTiming","ROBOT_DRAW_METRICS frames="+perfFrames+" durationMs="+duration+
   " fps="+((perfFrames-1)*1000f/duration)+" meanDrawMs="+(perfDrawNs/1000000.0/perfFrames)+
   " maxGapMs="+perfMaxGapMs+" gapsOver50Ms="+perfSlowFrames+" width="+getWidth()+" height="+getHeight());
 }
 private void resetPerformance(){perfStartMs=0;perfFrames=0;perfDrawNs=0;perfMaxGapMs=0;perfSlowFrames=0;}
 static float mouthOpening(boolean talking,String range,long elapsed,float articulation){
  if(!talking||range==null||range.isEmpty()||elapsed<0||elapsed>=Math.min(1200L,range.length()*95L))return 1f;
  return 1f+Math.max(0f,Math.min(3.5f,articulation));
 }
 static float fitScale(float width,float height){
  if(!Float.isFinite(width)||!Float.isFinite(height)||width<=0||height<=0)return 0;
  return Math.min(width/64f,height/48f);
 }
 static Expression expressionForSpeech(String speech){
  String lower=speech==null?"":speech.toLowerCase(java.util.Locale.ROOT);
  if(lower.contains("berita ekonomi"))return Expression.NEWS;
  if(lower.contains("sideways")||lower.contains("konsolidasi"))return Expression.SIDEWAYS;
  boolean bull=lower.contains("bullish")||lower.contains("sinyal buy");
  boolean bear=lower.contains("bearish")||lower.contains("sinyal sell");
  if((bull&&bear)||lower.contains("melemah")||lower.contains("perubahan struktur")||lower.contains("choch")||lower.contains("peringatan"))return Expression.CAUTION;
  return bull?Expression.BULLISH:bear?Expression.BEARISH:Expression.NEUTRAL;
 }
 static int accentForSpeech(String speech){
  String lower=speech==null?"":speech.toLowerCase(java.util.Locale.ROOT);
  Expression kind=expressionForSpeech(lower);
  if(kind==Expression.NEWS||kind==Expression.CAUTION||kind==Expression.SIDEWAYS)return 0xFFFFD740;
  boolean bull=lower.contains("bullish")||lower.contains("sinyal buy");
  boolean bear=lower.contains("bearish")||lower.contains("sinyal sell");
  if(bull==bear)return 0xFFFFD740;
  return bull?0xFF00FF88:0xFFFF5268;
 }
 static long frameDelay(boolean talking,float gesture,boolean blinking){
  return talking||gesture>0||blinking?33L:250L;
 }
 private void scheduleNextFrame(boolean talking){
  removeCallbacks(nextFrame);
  if(isAttachedToWindow()&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE)postDelayed(nextFrame,frameDelay(talking,gestureBlend,blinkStartedMs>=0));
 }
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();resetMotion();invalidate();}
 @Override protected void onVisibilityChanged(View changedView,int visibility){
  super.onVisibilityChanged(changedView,visibility);
  if(nextFrame==null)return;
  removeCallbacks(nextFrame);
  if(isShown()&&visibility==VISIBLE){resetMotion();invalidate();}else resetMotion();
 }
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);removeCallbacks(nextFrame);if(focused)invalidate();else resetMotion();}
 @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(nextFrame==null)return;removeCallbacks(nextFrame);if(visibility==VISIBLE)invalidate();else resetMotion();}
 private void resetMotion(){blinkStartedMs=-1;nextBlinkMs=0;lastSpeech="";lastSpeechTransition=0;expression=Expression.NEUTRAL;resetPerformance();lastFrameMs=0;smoothedMouth=1f;gestureBlend=0;smoothedLevel=0;wasTalking=false;lastRange="";rangeStartedMs=0;}
 @Override protected void onDetachedFromWindow(){removeCallbacks(nextFrame);resetMotion();super.onDetachedFromWindow();}
}

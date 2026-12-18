package com.xauusdpro99.data.alert;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.*;

/** Private, bounded receipt-time diagnostic ledger. No signal gates read this database. */
final class AlertOutcomeStore extends SQLiteOpenHelper {
 static final String DB="xauusd_alert_outcomes.db";
 private static final int MAX_EVENTS=1000;
 private int writes;
 AlertOutcomeStore(Context context){this(context,DB);}
 AlertOutcomeStore(Context context,String name){super(context.getApplicationContext(),name,null,1);}
 @Override public void onCreate(SQLiteDatabase db){
  db.execSQL("CREATE TABLE outcome_records (_id INTEGER PRIMARY KEY AUTOINCREMENT,event_key TEXT NOT NULL,slot TEXT NOT NULL,result TEXT NOT NULL,payload TEXT NOT NULL,recorded_at INTEGER NOT NULL,UNIQUE(event_key,slot))");
  db.execSQL("CREATE INDEX outcome_event ON outcome_records(event_key)");
 }
 @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
 private void insert(SQLiteDatabase db,AlertOutcomeRecord r,long now){
  ContentValues v=new ContentValues();v.put("event_key",r.key);v.put("slot",r.slot);v.put("result",r.result);v.put("payload",r.payload);v.put("recorded_at",now);
  db.insertWithOnConflict("outcome_records",null,v,SQLiteDatabase.CONFLICT_IGNORE);
 }
 void record(String marker){
  List<AlertOutcomeRecord> records=AlertOutcomeRecord.parse(marker);
  if(records.isEmpty())return;
  SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
  try{
   long now=System.currentTimeMillis();
   for(AlertOutcomeRecord r:records)insert(db,r,now);
   if(++writes%32==0)prune(db);
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 private void prune(SQLiteDatabase db){
  db.execSQL("DELETE FROM outcome_records WHERE event_key IN (SELECT event_key FROM outcome_records GROUP BY event_key ORDER BY MAX(_id) DESC LIMIT -1 OFFSET "+MAX_EVENTS+")");
 }
 /** At first process startup, previous exposures cannot resume using fabricated quotes. */
 void recoverInterrupted(){
  SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
  try{
   List<String> keys=new ArrayList<>();
   try(Cursor c=db.rawQuery("SELECT event_key FROM outcome_records WHERE slot='EXPOSURE'",null)){while(c.moveToNext())keys.add(c.getString(0));}
   long now=System.currentTimeMillis();
   for(String key:keys)for(String slot:AlertOutcomeRecord.SLOTS)
    insert(db,new AlertOutcomeRecord(key,slot,"INCOMPLETE","PROCESS_RESTART_UNOBSERVED"),now);
   prune(db);db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 int count(String key,String slot,String result){
  try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM outcome_records WHERE event_key=? AND slot=? AND result=?",new String[]{key,slot,result})){
   return c.moveToFirst()?c.getInt(0):0;
  }
 }
 private static String value(String payload,String field){
  for(String word:payload.split(" "))if(word.startsWith(field+"="))return word.substring(field.length()+1);
  return "--";
 }
 private static String number(String payload,String field){
  try{double n=Double.parseDouble(value(payload,field));return Double.isFinite(n)?String.format(Locale.US,"%.2f",n):"--";}catch(NumberFormatException e){return "--";}
 }
 private static String incompleteReason(String payload){
  if("PROCESS_RESTART_UNOBSERVED".equals(payload))return "proses aplikasi berhenti";
  switch(value(payload,"reason")){
   case "NO_FRESH_BID_ASK_AT_EXPOSURE":return "quote tidak segar";
   case "QUOTE_GAP":return "jeda quote";
   case "CONNECTION_NOT_LIVE":return "koneksi tidak LIVE";
   case "CAPACITY":return "batas kapasitas observasi";
   case "ENDPOINT_LATE":return "sampel terlambat";
   default:return "data tidak lengkap";
  }
 }
 private static String channel(String value){return "TTS_START".equals(value)?"Mulai suara":"Popup";}
 private static String outcome(String result){
  if("CORRECT".equals(result))return "searah";
  if("WRONG".equals(result))return "berlawanan";
  if("FLAT".equals(result))return "datar";
  return "belum lengkap";
 }
 String summary(){
  SQLiteDatabase db=getReadableDatabase();
  StringBuilder b=new StringBuilder("Audit lokal notifikasi M3, M5, M15.\nBerdasarkan harga bid/ask saat penerimaan, bukan hasil transaksi atau jaminan profit.\nPopup adalah waktu permintaan sistem; mulai suara adalah callback TTS, bukan bukti terdengar.\n");
  int observed=0,rows=0; Map<String,int[]> grouped=new TreeMap<>();
  try(Cursor c=db.rawQuery("SELECT event_key,slot,result FROM outcome_records",null)){
   while(c.moveToNext()){
    String[] parts=c.getString(0).split(":");String slot=c.getString(1),result=c.getString(2);
    if("EXPOSURE".equals(slot)){observed++;continue;} if(!slot.startsWith("M"))continue;
    rows++;String k=channel(parts[0])+" "+parts[1]+" | "+slot.substring(1)+" menit";
    int[] n=grouped.computeIfAbsent(k,x->new int[4]);n["CORRECT".equals(result)?0:"WRONG".equals(result)?1:"FLAT".equals(result)?2:3]++;
   }
  }
  int fixedForExposures=0;
  try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM outcome_records r WHERE r.slot LIKE 'M%' AND EXISTS (SELECT 1 FROM outcome_records e WHERE e.event_key=r.event_key AND e.slot='EXPOSURE')",null)){if(c.moveToFirst())fixedForExposures=c.getInt(0);}
  b.append("\nPaparan dengan quote valid: ").append(observed).append("\nHasil horizon tercatat: ").append(rows).append("\nHorizon masih menunggu: ").append(Math.max(0,observed*5-fixedForExposures)).append("\nRetensi: hingga sekitar 1.000 peristiwa terakhir.\n");
  if(grouped.isEmpty())return b.append("\nBelum ada hasil horizon yang tercatat. Tunggu data pasar aktual.").toString();
  b.append("\nSearah / Berlawanan / Datar / Belum lengkap\n");
  for(Map.Entry<String,int[]> row:grouped.entrySet()){int[] n=row.getValue();b.append(row.getKey()).append(": ").append(n[0]).append(" / ").append(n[1]).append(" / ").append(n[2]).append(" / ").append(n[3]).append('\n');}
  b.append("\n10 hasil terakhir (selisih harga, bukan keuntungan):\n");
  java.text.SimpleDateFormat date=new java.text.SimpleDateFormat("dd/MM HH:mm:ss 'WIB'",Locale.US);date.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
  try(Cursor c=db.rawQuery("SELECT event_key,slot,result,payload FROM outcome_records WHERE slot LIKE 'M%' ORDER BY _id DESC LIMIT 10",null)){
   while(c.moveToNext()){
    String[] parts=c.getString(0).split(":");String slot=c.getString(1),result=c.getString(2),payload=c.getString(3);
    b.append(date.format(new Date(Long.parseLong(parts[3])))).append(" | ").append(channel(parts[0])).append(" ").append(parts[1]).append(" | ").append(slot.substring(1)).append(" menit | ").append(outcome(result));
    if(!"INCOMPLETE".equals(result))b.append(" | perubahan ").append(number(payload,"executableMove")).append(" | maks. searah ").append(number(payload,"executableMFE")).append(" | maks. berlawanan ").append(number(payload,"executableMAE"));
    else b.append(" | ").append(incompleteReason(payload));
    b.append('\n');
   }
  }
  return b.toString();
 }
}

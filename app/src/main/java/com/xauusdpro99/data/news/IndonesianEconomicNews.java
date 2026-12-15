package com.xauusdpro99.data.news;
import java.util.Locale;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

/** Presentation only: provider identifiers and URLs never enter the notification. */
public final class IndonesianEconomicNews {
 private IndonesianEconomicNews(){}
 public static String name(String raw){
  String n=raw==null?"":raw.toLowerCase(Locale.ROOT);
  String label;
  if(n.contains("cpi")||n.contains("consumer price index"))label=n.contains("core")?"CPI inti":"CPI";
  else if(n.contains("nonfarm")||n.contains("non-farm")||n.matches(".*\\bnfp\\b.*"))label="NFP";
  else if(n.contains("fomc"))label="FOMC";
  else if(n.contains("ppi")||n.contains("producer price index"))label=n.contains("core")?"PPI inti":"PPI";
  else if(n.contains("gdp")||n.contains("gross domestic product"))label="GDP";
  else if(n.contains("pce")||n.contains("personal consumption expenditures"))label=n.contains("core")?"PCE inti":"PCE";
  else if(n.contains("pmi")||n.contains("purchasing managers"))label=(n.contains("ism")?"PMI ISM":"PMI")+(n.contains("manufacturing")?" manufaktur":n.contains("services")?" jasa":"");
  else if(n.contains("unemployment rate"))label="tingkat pengangguran";
  else if(n.contains("jobless claims"))label="klaim tunjangan pengangguran";
  else if(n.contains("interest rate")||n.contains("fed funds rate"))label="keputusan suku bunga";
  else if(n.contains("retail sales"))label="penjualan ritel";
  else if(n.contains("durable goods"))label="pesanan barang tahan lama";
  else if(n.contains("jolts"))label="JOLTS";
  else if(n.contains("adp"))label="ADP";
  else if(n.contains("average hourly earnings"))label="rata-rata upah per jam";
  else if(n.contains("consumer confidence"))label="kepercayaan konsumen";
  else if(n.contains("industrial production"))label="produksi industri";
  else label="data ekonomi";
  if(n.contains("m/m")||n.contains("mom"))label+=" bulanan";
  else if(n.contains("y/y")||n.contains("yoy"))label+=" tahunan";
  else if(n.contains("q/q")||n.contains("qoq"))label+=" triwulanan";
  return label;
 }
 public static String value(String raw){
  if(raw==null)return "belum tersedia";
  String v=raw.trim();
  if(!v.matches("[+-]?[0-9]+(?:[.,][0-9]+)*(?:\\s*[%KkMmBbTt])?"))return "belum tersedia";
  return v.replaceAll("(?i)k$"," ribu").replaceAll("(?i)m$"," juta").replaceAll("(?i)b$"," miliar").replaceAll("(?i)t$"," triliun").replace("%"," persen");
 }
 public static String title(EconomicNewsEngine.Alert a){return "Berita ekonomi — "+name(a.event.name)+" — "+phase(a.kind)+" — "+a.event.releaseAtMs;}
 private static String phase(EconomicNewsEngine.AlertKind k){
  switch(k){case MINUTES_120:return "dua jam sebelum rilis";case MINUTES_45:return "empat puluh lima menit sebelum rilis";case MINUTES_30:return "tiga puluh menit sebelum rilis";case RELEASE:return "waktu rilis";default:return "hasil aktual tersedia";}
 }
 public static String message(EconomicNewsEngine.Alert a){
  EconomicNewsEngine.Event e=a.event;
  SimpleDateFormat f=new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT);f.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
  String impact=e.impact==EconomicNewsEngine.Impact.HIGH?"tinggi":e.impact==EconomicNewsEngine.Impact.MEDIUM?"sedang":e.impact==EconomicNewsEngine.Impact.LOW?"rendah":"belum diketahui";
  String country="USD".equalsIgnoreCase(e.country)||"US".equalsIgnoreCase(e.country)||"United States".equalsIgnoreCase(e.country)?" Amerika Serikat":"";
  return phase(a.kind)+". "+name(e.name)+country+". jadwal rilis "+f.format(new Date(e.releaseAtMs))+" WIB. dampak "+impact+". data sebelumnya "+value(e.previous)+". perkiraan "+value(e.forecast)+". hasil aktual "+value(e.actual)+".";
 }
}

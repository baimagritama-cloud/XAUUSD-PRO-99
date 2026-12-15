package com.xauusdpro99.data.news;
import org.junit.Test;
import static org.junit.Assert.*;
public class IndonesianEconomicNewsTest {
 @Test public void namesAndValues(){
  assertEquals("CPI inti bulanan",IndonesianEconomicNews.name("Core CPI MoM https://example.com"));
  assertEquals("NFP",IndonesianEconomicNews.name("Nonfarm Payrolls"));
  assertEquals("data ekonomi",IndonesianEconomicNews.name("https://example.com"));
  assertEquals("190 ribu",IndonesianEconomicNews.value("190K"));
  assertEquals("belum tersedia",IndonesianEconomicNews.value("https://example.com"));
 }
 @Test public void noProviderInNotification(){
  EconomicNewsEngine.Event e=new EconomicNewsEngine.Event("id","CPI","USD","https://example.com",0,0,EconomicNewsEngine.Impact.HIGH,"2%","3%","4%",EconomicNewsEngine.EventStatus.RELEASED);
  EconomicNewsEngine.Alert a=new EconomicNewsEngine.Alert(e,EconomicNewsEngine.AlertKind.ACTUAL_AVAILABLE);
  String m=IndonesianEconomicNews.message(a);
  assertTrue(m.contains("CPI Amerika Serikat"));assertTrue(m.contains("hasil aktual 4 persen"));assertFalse(m.contains("example.com"));
 }
}

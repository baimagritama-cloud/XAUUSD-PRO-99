package com.xauusdpro99;

import org.junit.Test;
import java.time.Instant;
import java.time.LocalDate;
import static org.junit.Assert.assertEquals;

public class JavaneseDateTest {
    @Test public void matchesBmkgPublished2026And2027Almanaks(){
        assertEquals("Rabu Legi • 1 Pasa",JavaneseDate.format(LocalDate.of(2026,2,18)));
        assertEquals("Selasa Wage • 30 Besar",JavaneseDate.format(LocalDate.of(2026,6,16)));
        assertEquals("Rabu Kliwon • 1 Sura",JavaneseDate.format(LocalDate.of(2026,6,17)));
        assertEquals("Kamis Legi • 29 Jumadilakhir",JavaneseDate.format(LocalDate.of(2026,12,10)));
        assertEquals("Jumat Pahing • 1 Rajab",JavaneseDate.format(LocalDate.of(2026,12,11)));
        assertEquals("Rabu Wage • 13 Rajab",JavaneseDate.format(LocalDate.of(2026,12,23)));
        assertEquals("Kamis Kliwon • 14 Rajab",JavaneseDate.format(LocalDate.of(2026,12,24)));
        assertEquals("Sabtu Pon • 29 Besar",JavaneseDate.format(LocalDate.of(2027,6,5)));
        assertEquals("Minggu Wage • 1 Sura",JavaneseDate.format(LocalDate.of(2027,6,6)));
    }
    @Test public void usesActualReceivedWibDateAndDoesNotInventMissingData(){
        assertEquals("—",JavaneseDate.formatReceivedAt(0));
        assertEquals("—",JavaneseDate.formatTickerReceivedAt(0));
        assertEquals("22 Desember 2026 (Selasa Pon) - 12 Rajab - 1448 H",JavaneseDate.formatTickerReceivedAt(Instant.parse("2026-12-22T16:59:59.999Z").toEpochMilli()));
        assertEquals("23 Desember 2026 (Rabu Wage) - 13 Rajab - 1448 H",JavaneseDate.formatTickerReceivedAt(Instant.parse("2026-12-22T17:00:00Z").toEpochMilli()));
        assertEquals("06 Juni 2027 (Minggu Wage) - 1 Sura - 1449 H",JavaneseDate.formatTickerReceivedAt(Instant.parse("2027-06-06T00:00:00Z").toEpochMilli()));
        assertEquals("Selasa Pon • 12 Rajab",JavaneseDate.formatReceivedAt(Instant.parse("2026-12-22T16:59:59.999Z").toEpochMilli()));
        assertEquals("Rabu Wage • 13 Rajab",JavaneseDate.formatReceivedAt(Instant.parse("2026-12-22T17:00:00Z").toEpochMilli()));
        assertEquals("—",JavaneseDate.format(LocalDate.of(2054,1,1)));
    }
}

package com.xauusdpro99.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class RobotPrayerTest {
    @Test public void preservesAllUserPhrasesInExactOrderAndOnlyRequestedRepeats(){
        String[] expected={
          "Angudubilahiminasaitonirojim bismilahirohmanirohim",
          "Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh",
          "Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh",
          "Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh",
          "Astghfirullohalngadim","Astghfirullohalngadim","Astghfirullohalngadim",
          "Aassalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam",
          "Aassalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam",
          "Aassalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam",
          "Assalamungalaika ayuhannabiyu warohmatulohi wabarokatuh, Asalamungalaika wangala ngubadilahisolhin",
          "Inaloha wamalaikatahu yusolina ngala nabi, ya ayuhaladina amanu sholu ngalaihi wasalimu taslima, Ya alloh ya fatah ya alloh ya rozak ya alloh ya ghoniyu ya mughni, kalian berkahipun sholawat meniko, lancaraken rezeki kulo ingakng halal lan berkah",
          "Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad",
          "Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad",
          "Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad",
          "Solaloh ngala muhamad","Solaloh ngala muhamad","Solaloh ngala muhamad",
          "Alohuma soli wasalim ngala sayidina wal maulana muhamad wangala alihi wasohbihi wabaroka wasalam",
          "Amin ya robalngalamin"
        };
        assertEquals(String.join(". ",expected)+".",RobotPrayer.text());
        assertTrue("Must fit Android TTS single utterance limit",RobotPrayer.text().length()<4000);
    }
}

package com.xauusdpro99.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class RobotPrayerTest {
    @Test public void preservesAllUserPhrasesInExactOrderAndOnlyRequestedRepeats(){
        String[] expected={
          "Angudubilahiminasaitonirojim, bismilahirohmanirohim",
          "Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh",
          "Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh",
          "Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh",
          "Astahfirullohalngadim","Astahfirullohalngadim","Astahfirullohalngadim",
          "Assalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam",
          "Assalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam",
          "Assalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam",
          "Assalamungalaika ayuhannabiyu warohmatulohi wabarokatuh, Asalamungalaina wangala ngibadilahisolhin",
          "Inaloha wamalaikatahu yusolina ngala nabi, ya ayuhaladina amanu sholu ngalaihi wasalimu taslima, Ya alloh ya fatah, ya alloh ya rozak, ya alloh ya ghoniyu ya alloh ya mughni, kalian berkahipun sholawat meniko, lancaraken rezeki ingkang halal lan berkah, sehataken badan lan ruhani, kagem kulo, guru-guru kulo, keluargi kulo, rencang-rencang kulo, lan bahagia aken lan berkahi sedoyo mahlukipun panjenengan ingkang dohir lan ingkang batin, ingkang hak, ingkang sae, ingkang dipun ridhoi panjenengan ya alloh, ingkang wonten semesta raya lan ugi kagem semestanipun sekalian",
          "Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad",
          "Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad",
          "Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad",
          "Solaloh ngala muhamad","Solaloh ngala muhamad","Solaloh ngala muhamad",
          "Alohuma soli wasalim ngala sayidina wal maulana muhamad wangala alihi wasohbihi wabaroka wasalam",
          "Alohuma soli wasalim ngala sayidina wal maulana muhamad wangala alihi wasohbihi wabaroka wasalam",
          "Alohuma soli wasalim ngala sayidina wal maulana muhamad wangala alihi wasohbihi wabaroka wasalam",
          "Amin ya robalngalamin"
        };
        assertEquals(String.join(". ",expected)+".",RobotPrayer.text());
        assertTrue("Must fit Android TTS single utterance limit",RobotPrayer.text().length()<4000);
        assertTrue("Long prayer gets a dedicated bounded watchdog",RobotPrayer.completionTimeoutMs(RobotPrayer.text().length())>180000L);
        assertTrue("Prayer watchdog bounded",RobotPrayer.completionTimeoutMs(RobotPrayer.text().length())<=300000L);
    }
}

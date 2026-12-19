package com.xauusdpro99.voice;

/** User-supplied Indonesian/Javanese pronunciation. Repeat only the specified passages. */
public final class RobotPrayer {
    private RobotPrayer(){}
    public static final String ROBOT_DESCRIPTION="Asisten suara XAUUSD; ketuk untuk membaca notifikasi aktif; ketuk dua kali untuk doa dan sholawat";
    private static final String INTRO="Angudubilahiminasaitonirojim, bismilahirohmanirohim";
    private static final String SYAHADAT="Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh";
    private static final String ISTIGHFAR="Astahfirullohalngadim";
    private static final String SALAM_ROSUL="Assalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam";
    private static final String SALAM="Assalamungalaika ayuhannabiyu warohmatulohi wabarokatuh, Asalamungalaina wangala ngibadilahisolhin";
    private static final String DOA="Inaloha wamalaikatahu yusolina ngala nabi, ya ayuhaladina amanu sholu ngalaihi wasalimu taslima, Ya alloh ya fatah, ya alloh ya rozak, ya alloh ya ghoniyu ya alloh ya mughni, kalian berkahipun sholawat meniko, lancaraken rezeki ingkang halal lan berkah, sehataken badan lan ruhani, kagem kulo, guru-guru kulo, keluargi kulo, rencang-rencang kulo, lan bahagia aken lan berkahi sedoyo mahlukipun panjenengan ingkang dohir lan ingkang batin, ingkang hak, ingkang sae, ingkang dipun ridhoi panjenengan ya alloh, ingkang wonten semesta raya lan ugi kagem semestanipun sekalian";
    private static final String SHOLAWAT="Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad";
    private static final String SHOLAWAT_SHORT="Solaloh ngala muhamad";
    private static final String PENUTUP="Alohuma soli wasalim ngala sayidina wal maulana muhamad wangala alihi wasohbihi wabaroka wasalam";
    private static final String AMIN="Amin ya robalngalamin";
    public static String text(){
        StringBuilder out=new StringBuilder();
        append(out,INTRO,1);append(out,SYAHADAT,3);append(out,ISTIGHFAR,3);
        append(out,SALAM_ROSUL,3);append(out,SALAM,1);append(out,DOA,1);
        append(out,SHOLAWAT,3);append(out,SHOLAWAT_SHORT,3);append(out,PENUTUP,3);append(out,AMIN,1);
        return out.toString();
    }
    /** Extra time for the longer explicit recitation, never used by market alert watchdogs. */
    static long completionTimeoutMs(int chars){
        return Math.max(30000L, Math.min(300000L, 15000L+Math.max(0,chars)*200L));
    }
    private static void append(StringBuilder out,String phrase,int times){
        for(int i=0;i<times;i++){
            if(out.length()>0)out.append(' ');
            out.append(phrase).append('.');
        }
    }
}

package com.xauusdpro99.voice;

/** User-supplied Indonesian/Javanese pronunciation. Repeat only the specified passages. */
public final class RobotPrayer {
    private RobotPrayer(){}
    public static final String ROBOT_DESCRIPTION="Asisten suara XAUUSD; ketuk untuk membaca notifikasi aktif; ketuk dua kali untuk doa dan sholawat";
    private static final String INTRO="Angudubilahiminasaitonirojim bismilahirohmanirohim";
    private static final String SYAHADAT="Asyhaduala ilahailalloh wa asyhadu ana muhammadarosululloh";
    private static final String ISTIGHFAR="Astghfirullohalngadim";
    private static final String SALAM_ROSUL="Aassalamungalaika ya sayidi ya rosululloh sholalohu ngalaihi wassalam";
    private static final String SALAM="Assalamungalaika ayuhannabiyu warohmatulohi wabarokatuh, Asalamungalaika wangala ngubadilahisolhin";
    private static final String DOA="Inaloha wamalaikatahu yusolina ngala nabi, ya ayuhaladina amanu sholu ngalaihi wasalimu taslima, Ya alloh ya fatah ya alloh ya rozak ya alloh ya ghoniyu ya mughni, kalian berkahipun sholawat meniko, lancaraken rezeki kulo ingakng halal lan berkah";
    private static final String SHOLAWAT="Allohumma sholingala sayidina muhamad wangala ali sayidina muhamad";
    private static final String SHOLAWAT_SHORT="Solaloh ngala muhamad";
    private static final String PENUTUP="Alohuma soli wasalim ngala sayidina wal maulana muhamad wangala alihi wasohbihi wabaroka wasalam";
    private static final String AMIN="Amin ya robalngalamin";
    public static String text(){
        StringBuilder out=new StringBuilder();
        append(out,INTRO,1);append(out,SYAHADAT,3);append(out,ISTIGHFAR,3);
        append(out,SALAM_ROSUL,3);append(out,SALAM,1);append(out,DOA,1);
        append(out,SHOLAWAT,3);append(out,SHOLAWAT_SHORT,3);append(out,PENUTUP,1);append(out,AMIN,1);
        return out.toString();
    }
    private static void append(StringBuilder out,String phrase,int times){
        for(int i=0;i<times;i++){
            if(out.length()>0)out.append(' ');
            out.append(phrase).append('.');
        }
    }
}

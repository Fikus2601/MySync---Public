package cz.mysync.app;

import java.time.*;

final class VerifyRules {
    static final String VERIFIED="Hotovo";
    static final String CURRENT="Již aktuální";
    static final String LEGACY_VERIFIED="Synchronizováno a zpracováno";
    static final String DONE_MSG="Originální FIT byl úspěšně přenesen a zpracován.";
    static final String CURRENT_MSG="Originální FIT je již uložen a zpracován.";
    static final String PENDING_MSG="Originální FIT byl přijat, čeká na potvrzení zpracování.";
    static final String WAITING="Čeká na zpracování";
    static final String ERROR="Chyba zpracování";
    static final long DEADLINE=24L*60*60*1000;
    static long timestamp(String value){
        try{
            if(value==null||value.isEmpty()||"null".equals(value))return 0;
            if(!value.endsWith("Z")&&!value.matches(".*[+-][0-9]{2}:[0-9]{2}$"))value+="Z";
            return Instant.parse(value).toEpochMilli();
        }catch(Exception e){return 0;}
    }
    static boolean analyzed(long before,long after,long started,boolean unchanged){
        if(after<=0)return false;
        if(unchanged)return true;
        // Don't confuse the old, Garmin-filtered analysis with the new file.
        return before>0?after>before:after>=started-120000L;
    }
    static boolean success(String status){
        return VERIFIED.equals(status)||CURRENT.equals(status);
    }
    static String state(boolean analysisComplete,boolean unchanged,boolean explicitError,long started,long now){
        if(explicitError)return ERROR;
        if(analysisComplete)return unchanged?CURRENT:VERIFIED;
        return now-started>=DEADLINE?ERROR:WAITING;
    }
    static String legacyStatus(String status,String detail){
        if(LEGACY_VERIFIED.equals(status))return detail.startsWith("FIT již aktuální")?CURRENT:VERIFIED;
        return status;
    }
    static String legacyDetail(String status,String detail,boolean tracked){
        if(LEGACY_VERIFIED.equals(status))return legacyStatus(status,detail).equals(CURRENT)?CURRENT_MSG:DONE_MSG;
        if(VERIFIED.equals(status))return "Originální FIT byl přenesen (dřívější verze).";
        if(CURRENT.equals(status))return "Originální FIT byl již uložen (dřívější verze).";
        if(WAITING.equals(status))return PENDING_MSG;
        if(tracked&&ERROR.equals(status))return "Dřívější kontrola zpracování nebyla potvrzena.";
        return detail;
    }
    static boolean due(String status,long next,long now,boolean manual){
        return (WAITING.equals(status)||manual&&ERROR.equals(status))&&(manual||next<=now);
    }
    static long nextCheck(long now,int attempts){
        // No rapid polling: one check per sync, at most backoff from 1 to 60 minutes.
        return now+(Math.min(60,1L<<Math.max(0,Math.min(6,attempts-1)))*60000L);
    }
}

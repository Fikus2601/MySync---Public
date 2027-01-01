package cz.mysync.app;
import java.time.*;
import java.util.Locale;
final class SyncRules {
    enum Sport{
        RUN(1,"sport_run","Běh","Silnice, trail, běžecký pás"),
        CYCLE(2,"sport_cycle","Cyklistika","Silnice, MTB, gravel, trenažér, elektrokolo"),
        SWIM(4,"sport_swim","Plavání","Bazén a otevřená voda"),
        STRENGTH(8,"sport_strength","Silové cvičení","Posilovna a silový trénink"),
        WALK(16,"sport_walk","Chůze","Venkovní i vnitřní chůze");
        final int bit;final String key,label,hint;
        Sport(int bit,String key,String label,String hint){this.bit=bit;this.key=key;this.label=label;this.hint=hint;}
    }
    static final int DEFAULT_SPORTS=Sport.RUN.bit;
    static final int ALL_SPORTS=31;
    static boolean enabled(int mask,Sport sport){return sport!=null&&(mask&sport.bit)!=0;}
    static Sport intervalsSport(String type){
        switch(type){
            case "Run":case "TrailRun":case "VirtualRun":return Sport.RUN;
            case "Ride":case "VirtualRide":case "MountainBikeRide":case "GravelRide":
            case "EBikeRide":case "EMountainBikeRide":case "Handcycle":case "Velomobile":return Sport.CYCLE;
            case "Swim":case "OpenWaterSwim":return Sport.SWIM;
            case "WeightTraining":return Sport.STRENGTH;
            case "Walk":return Sport.WALK;
            default:return null;
        }
    }
    static Sport garminSport(String type){
        String s=type.toLowerCase(Locale.ROOT);
        if(s.equals("walking")||s.endsWith("_walking")||s.equals("walk"))return Sport.WALK;
        if(s.equals("running")||s.endsWith("_running")||s.equals("track_run")||s.equals("virtual_run"))return Sport.RUN;
        // Cycling includes all Garmin biking/cycling variants, not motorized or transition sports.
        if(!s.contains("motor")&&!s.contains("transition")&&!s.contains("multisport")&&
            (s.contains("cycling")||s.contains("biking")||s.contains("bike")||s.equals("virtual_ride")||s.equals("handcycle")||s.equals("cyclocross")||s.equals("bmx")||s.equals("spin")))return Sport.CYCLE;
        if(s.equals("swimming")||s.endsWith("_swimming")||s.equals("open_water_swim")||s.equals("pool_swim"))return Sport.SWIM;
        if(s.equals("strength_training")||s.equals("weight_training")||s.equals("strength"))return Sport.STRENGTH;
        return null;
    }
    static Sport fitSport(int sport,int subSport){
        // FIT SDK profile sport and sub_sport values (not Garmin Connect type IDs).
        if(sport==1)return Sport.RUN;
        if(sport==11)return Sport.WALK;
        if(sport==2||sport==21||(sport==4&&(subSport==5||subSport==6||subSport==88)))return Sport.CYCLE;
        if(sport==5)return Sport.SWIM;
        if((sport==10||sport==4)&&subSport==20)return Sport.STRENGTH;
        return null;
    }
    static boolean validId(String id){return id.matches("i[0-9]{1,14}");}
    static boolean validGarminId(String id){return id.matches("[0-9]{1,18}");}
    static boolean positive(double v){return Double.isFinite(v)&&v>0;}
    static boolean match(Fit f,Sport group,String utc,double meters,double elapsed,double moving){
        return mismatch(f,group,utc,meters,elapsed,moving)==null;
    }
    static String value(double number,String unit){
        return Double.isFinite(number)&&number>=0?String.format(Locale.forLanguageTag("cs-CZ"),"%.1f %s",number,unit):"chybí";
    }
    private static String stamp(long epoch){return epoch>0?Instant.ofEpochSecond(epoch).toString():"chybí";}
    // Pool swim FITs can contain a slightly longer session than the measured time stream.
    // Accept the record time range only if itself complete and consistent with the session.
    static boolean poolTimeline(Fit f,long intervalStart,double elapsed){
        if(f.group!=Sport.SWIM||f.subSport!=17||f.elapsedMs<=0||!positive(elapsed)||
            f.firstRecord<=0||f.lastRecord<=f.firstRecord)return false;
        long span=f.lastRecord-f.firstRecord;
        double session=f.elapsedMs/1000.0;
        return f.firstRecord>=f.start-3&&f.firstRecord<=f.start+60&&
            f.lastRecord<=f.start+Math.ceil(session)+5&&
            Math.abs(span-session)<=60&&
            Math.abs(intervalStart-f.firstRecord)<=3&&Math.abs(elapsed-span)<=5;
    }
    static String mismatch(Fit f,Sport group,String utc,double meters,double elapsed,double moving){
        if(group==null||f.group!=group)
            return "Typ sportu nesouhlasí: FIT "+(f.group==null?"neznámý":f.group.label)+" (sport "+f.sport+", podtyp "+f.subSport+"), Intervals "+(group==null?"neznámý":group.label)+".";
        final long intervalStart;
        try{
            if(utc.length()==19)utc+="Z";
            intervalStart=Instant.parse(utc).getEpochSecond();
        }catch(Exception e){return "Neplatný čas zahájení v Intervals: "+utc+".";}
        boolean poolMatch=poolTimeline(f,intervalStart,elapsed);
        if(Math.abs(intervalStart-f.start)>3&&!poolMatch)
            return "Začátek nesouhlasí: FIT "+stamp(f.start)+", Intervals "+stamp(intervalStart)+" (rozdíl "+Math.abs(intervalStart-f.start)+" s).";
        // Compare like with like: elapsed includes pauses; timer time doesn't.
        boolean useElapsed=positive(elapsed)&&f.elapsedMs>0;
        double expected=useElapsed?f.elapsedMs/1000.0:f.timerMs/1000.0;
        double actual=useElapsed?elapsed:moving;
        boolean duration=positive(actual)&&positive(expected)&&Math.abs(actual-expected)<=5;
        if(!duration&&!poolMatch){
            String record=f.group==Sport.SWIM&&f.subSport==17&&f.firstRecord>0&&f.lastRecord>f.firstRecord?
                " (záznam "+value(f.lastRecord-f.firstRecord,"s")+")":"";
            return "Doba trvání nesouhlasí: FIT "+value(expected,"s")+record+", Intervals "+value(actual,"s")+
                (positive(expected)&&positive(actual)?" (rozdíl "+value(Math.abs(expected-actual),"s")+")":"")+".";
        }
        if(group==Sport.STRENGTH)return null;
        if(group==Sport.WALK&&!positive(meters)&&f.distance<=0)return null;
        if(positive(meters)&&f.distance>0&&Math.abs(meters-f.distance/100.0)<=20)return null;
        // Indoor cycling can have no distance, but conflicting positive distances must never pass.
        if(group==Sport.CYCLE&&(!positive(meters)||f.distance<=0)){
            if(f.subSport==5||f.subSport==6||f.subSport==88||f.subSport==58)return null;
            if(!positive(meters)&&f.distance<=0)return null;
        }
        return "Vzdálenost nesouhlasí: FIT "+value(f.distance/100.0,"m")+", Intervals "+value(meters,"m")+
            (f.distance>=0&&Double.isFinite(meters)&&meters>=0?" (rozdíl "+value(Math.abs(meters-f.distance/100.0),"m")+")":"")+".";
    }
    static boolean inRange(String timestamp,LocalDate from,LocalDate to){
        try{LocalDate d=LocalDate.parse(timestamp.substring(0,10));return !d.isBefore(from)&&!d.isAfter(to);}
        catch(Exception e){return false;}
    }
    static boolean canSkip(boolean local,boolean force){return local&&!force;}
}

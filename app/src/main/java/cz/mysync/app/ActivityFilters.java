package cz.mysync.app;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Persist the selected filter, not the dates derived from a relative period. */
final class ActivityFilters {
    final int days,sport,state;
    final LocalDate from,to;
    ActivityFilters(int days,int sport,int state,String from,String to,LocalDate today){
        LocalDate a=null,b=null;
        if(days==0)try{
            a=LocalDate.parse(from);b=LocalDate.parse(to);
            if(b.isBefore(a)||b.isAfter(today)||ChronoUnit.DAYS.between(a,b)>365){a=null;b=null;}
        }catch(Exception ignored){a=null;b=null;}
        this.days=(days==0&&a!=null||days==1||days==7||days==30||days==90)?days:7;
        // 15 was the persisted "all supported sports" selection in 1.5.x.
        this.sport=sport==15?SyncRules.ALL_SPORTS:sport==0||sport==SyncRules.ALL_SPORTS||sport==1||sport==2||sport==4||sport==8||sport==16?sport:0;
        this.state=state>=0&&state<=2?state:0;
        this.from=this.days==0?a:null;this.to=this.days==0?b:null;
    }
    static int sportMask(int selection,int enabled){return selection==0?enabled:selection;}
    LocalDate to(LocalDate today){return days==0?to:today;}
    LocalDate from(LocalDate today){return days==0?from:today.minusDays(days-1);}
}

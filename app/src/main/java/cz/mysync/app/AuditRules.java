package cz.mysync.app;

import java.util.*;

final class AuditRules {
    static final int ALL_SPORTS=SyncRules.ALL_SPORTS;
    enum Status {
        VERIFIED("Hotovo"), WAITING("Čeká na zpracování"), MISSING("Chybí v Intervals"),
        UNVERIFIED("FIT neověřen"), ERROR("Chyba"), ONLY_INTERVALS("Pouze v Intervals");
        final String label;Status(String label){this.label=label;}
    }
    static final class Source {
        final String gid,id,name,date;
        final SyncRules.Sport sport;
        final double meters,seconds;
        final long analyzed;
        final boolean serverError,manual;
        Source(String gid,String id,String name,String date,SyncRules.Sport sport,double meters,double seconds,long analyzed,boolean serverError,boolean manual){
            this.gid=gid;this.id=id;this.name=name;this.date=date;this.sport=sport;
            this.meters=meters;this.seconds=seconds;this.analyzed=analyzed;this.serverError=serverError;this.manual=manual;
        }
    }
    static final class Row {
        final Source source;
        final boolean garmin,sportMatch;
        final int matches;
        final String id;
        final long analyzed,at;
        final boolean serverError;
        Row(Source source,boolean garmin,int matches,String id,boolean sportMatch,long analyzed,boolean serverError,long at){
            this.source=source;this.garmin=garmin;this.matches=matches;this.id=id;this.sportMatch=sportMatch;
            this.analyzed=analyzed;this.serverError=serverError;this.at=at;
        }
        boolean canSync(int mask){return garmin&&matches==1&&sportMatch&&SyncRules.validId(id)&&SyncRules.enabled(mask,source.sport);}
    }
    static List<Row> reconcile(List<Source> garmin,List<Source> intervals,long at){
        Map<String,List<Source>> byGid=new LinkedHashMap<>();
        for(Source s:intervals)if(SyncRules.validGarminId(s.gid)&&SyncRules.validId(s.id)){
            List<Source> list=byGid.computeIfAbsent(s.gid,k->new ArrayList<>());
            boolean duplicate=false;for(Source old:list)if(old.id.equals(s.id)){duplicate=true;break;}
            if(!duplicate)list.add(s);
        }
        List<Row> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(Source g:garmin){
            if(!SyncRules.validGarminId(g.gid)||!seen.add(g.gid)||g.manual||g.sport==null)continue;
            List<Source> found=byGid.getOrDefault(g.gid,Collections.emptyList());int n=found.size();
            Source i=n==1?found.get(0):null;
            out.add(new Row(g,true,n,i==null?"":i.id,i!=null&&i.sport==g.sport,i==null?0:i.analyzed,i!=null&&i.serverError,at));
        }
        for(Map.Entry<String,List<Source>> entry:byGid.entrySet()){
            if(seen.contains(entry.getKey()))continue;
            List<Source> list=entry.getValue();
            Source i=list.get(0);
            if(i.sport!=null)out.add(new Row(i,false,list.size(),list.size()==1?i.id:"",true,i.analyzed,i.serverError,at));
        }
        out.sort(Comparator.comparing((Row r)->r.source.date).reversed().thenComparing(r->r.source.gid));
        return out;
    }
    static Row singleTarget(Row selected,List<Row> fresh,int mask){
        if(!selected.canSync(mask))return null;
        for(Row row:fresh)if(row.source.gid.equals(selected.source.gid)&&row.id.equals(selected.id)&&
            row.source.sport==selected.source.sport&&row.canSync(mask))return row;
        return null;
    }
    // A receipt tied to both IDs is required; a generic analyzed timestamp or legacy "done" flag is not enough.
    static Status status(Row row,long proof,String ticketStatus,boolean transferError){
        if(!row.garmin)return Status.ONLY_INTERVALS;
        if(row.matches==0)return Status.MISSING;
        if(row.matches!=1||!row.sportMatch)return Status.ERROR;
        if(VerifyRules.ERROR.equals(ticketStatus))return Status.ERROR;
        if(VerifyRules.WAITING.equals(ticketStatus))return Status.WAITING;
        if(transferError)return Status.ERROR;
        if(row.serverError&&proof<=row.at)return Status.ERROR;
        if(proof>0&&(row.analyzed>0||proof>=row.at))return Status.VERIFIED;
        return Status.UNVERIFIED;
    }
    static final class Counts {
        int garmin,intervals,verified,waiting,missing,error,unverified,onlyIntervals;
        void add(Row row,Status status){
            if(!row.garmin){onlyIntervals++;return;}
            garmin++;
            if(row.matches>=1)intervals++;
            switch(status){
                case VERIFIED:verified++;break;
                case WAITING:waiting++;break;
                case MISSING:missing++;break;
                case ERROR:error++;break;
                case UNVERIFIED:unverified++;break;
                default:break;
            }
        }
        int percent(){return garmin==0?-1:(int)Math.round(100.0*verified/garmin);}
    }
}

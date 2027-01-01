package cz.mysync.app;

import org.json.*;

final class VerificationTicket {
    final String id,gid,name,date,group;
    final long baseline,started;
    final boolean unchanged;
    long next=0;
    int attempts=0;
    String status=VerifyRules.WAITING,reason=VerifyRules.PENDING_MSG;

    VerificationTicket(String id,String gid,String name,String date,SyncRules.Sport group,long baseline,long started,boolean unchanged){
        this.id=id;this.gid=gid;this.name=name;this.date=date;this.group=group.name();
        this.baseline=baseline;this.started=started;this.unchanged=unchanged;
    }
    VerificationTicket(JSONObject j)throws JSONException{
        id=j.getString("id");gid=j.getString("gid");name=j.getString("name");date=j.getString("date");
        group=j.getString("group");baseline=j.getLong("baseline");started=j.getLong("started");
        unchanged=j.getBoolean("unchanged");
        // Legacy tickets are retried without their former metric-specific conditions.
        if(j.optInt("schema")==1){
            next=j.optLong("next");attempts=j.optInt("attempts");status=j.optString("status",VerifyRules.WAITING);
            reason=j.optString("reason",VerifyRules.PENDING_MSG);
        }
        if(!SyncRules.validId(id)||!SyncRules.validGarminId(gid))throw new JSONException("Neplatné ID");
    }
    String key(){return "verify."+id+"."+gid;}
    JSONObject json()throws JSONException{
        return new JSONObject().put("schema",1).put("id",id).put("gid",gid).put("name",name).put("date",date)
            .put("group",group).put("baseline",baseline).put("started",started)
            .put("unchanged",unchanged).put("next",next).put("attempts",attempts).put("status",status).put("reason",reason);
    }
    String historyDetail(){return reason;}
}

package cz.mysync.app;

import org.json.*;
import java.util.*;

final class Verifier {
    static final int MAX_PER_ROUND=25;
    static final class Summary {
        int verified,errors,checked;boolean blocked;
        void add(Summary other){verified+=other.verified;errors+=other.errors;checked+=other.checked;blocked|=other.blocked;}
    }
    static boolean hasText(JSONObject a,String field){
        Object v=a.opt(field);
        if(v==null||v==JSONObject.NULL)return false;
        if(v instanceof JSONArray)return ((JSONArray)v).length()>0;
        if(v instanceof JSONObject)return ((JSONObject)v).length()>0;
        String s=String.valueOf(v).trim();
        return !s.isEmpty()&&!s.equals("null")&&!s.equals("[]")&&!s.equals("{}")&&!s.equals("false");
    }
    static boolean halt(Exception e){
        if(e instanceof Api.Problem){int c=((Api.Problem)e).code;return c==401||c==403||c==429;}
        return false;
    }
    static Summary check(Store s,Api api,VerificationTicket t,Engine.Stop stop,Engine.Progress p)throws Exception{
        Summary out=new Summary();if(stop.cancelled())return out;
        Engine.report(p,"Ověřuji zpracování: "+t.name+"…");
        boolean complete=false,explicitError=false,activityLoaded=false;
        String reason="";
        Exception failure=null;
        String previous=t.status;
        try{
            JSONObject a=api.activity(t.id);activityLoaded=true;
            SyncRules.Sport group=SyncRules.intervalsSport(a.optString("type"));
            if(!t.id.equals(a.optString("id"))||!t.gid.equals(a.optString("external_id"))||
                !"GARMIN_CONNECT".equals(a.optString("source"))||group==null||!t.group.equals(group.name())){
                explicitError=true;reason="Aktivita v Intervals již neodpovídá původnímu ID nebo sportu.";
            }else if(hasText(a,"icu_sync_error")){
                explicitError=true;reason="Intervals hlásí chybu synchronizace (icu_sync_error).";
            }else{
                complete=VerifyRules.analyzed(t.baseline,VerifyRules.timestamp(a.optString("analyzed")),t.started,t.unchanged);
                if(!complete)reason=VerifyRules.PENDING_MSG;
                else reason=t.unchanged?VerifyRules.CURRENT_MSG:VerifyRules.DONE_MSG;

            }
        }catch(Exception e){
            failure=e;reason="Ověření přes API se nezdařilo: "+Api.message(e);if(!activityLoaded&&e instanceof Api.Problem&&((Api.Problem)e).code==404)explicitError=true;
            out.blocked=!explicitError;
            // Do not falsely confirm processing merely because an HTTP request failed.
            complete=false;
        }
        if(stop.cancelled())return out;
        long now=System.currentTimeMillis();t.attempts++;
        t.status=VerifyRules.state(complete,t.unchanged,explicitError,t.started,now);
        if(VerifyRules.ERROR.equals(t.status)&&!explicitError&&now-t.started>=VerifyRules.DEADLINE)reason="Nepotvrzeno do 24 h. "+reason;
        t.reason=reason;t.next=VerifyRules.nextCheck(now,t.attempts);
        if(!VerifyRules.success(t.status)&&!VerifyRules.ERROR.equals(t.status))t.reason+=" Další kontrola při synchronizaci.";
        s.saveVerification(t);out.checked=1;
        if(VerifyRules.success(t.status))out.verified=1;
        if(VerifyRules.ERROR.equals(t.status)&&!VerifyRules.ERROR.equals(previous))out.errors=1;
        if(failure!=null&&halt(failure))throw failure;
        return out;
    }
    static Summary review(Store s,Api api,boolean manual,Engine.Stop stop,Engine.Progress p)throws Exception{
        return review(s,api,manual,stop,p,null);
    }
    static Summary review(Store s,Api api,boolean manual,Engine.Stop stop,Engine.Progress p,BatchProgress batch)throws Exception{
        Summary total=new Summary();
        List<VerificationTicket> due=new ArrayList<>();
        for(VerificationTicket t:s.tickets()){
            if(due.size()>=MAX_PER_ROUND)break;
            if(VerifyRules.due(t.status,t.next,System.currentTimeMillis(),manual))due.add(t);
        }
        if(batch!=null)batch.plan(due.size());
        for(VerificationTicket t:due){
            if(stop.cancelled()||total.blocked)break;
            if(batch!=null)batch.activity(t.name);
            try{
                Summary result=check(s,api,t,stop,p);total.add(result);
                if(batch!=null&&result.checked>0)batch.item(VerifyRules.ERROR.equals(t.status)?BatchProgress.Result.ERROR:
                    VerifyRules.success(t.status)?BatchProgress.Result.CURRENT:BatchProgress.Result.WAITING);
            }catch(Exception e){if(batch!=null)batch.item(BatchProgress.Result.ERROR);throw e;}
        }
        return total;
    }
}

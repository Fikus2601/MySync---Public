package cz.mysync.app;
import android.content.Context;
import org.json.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Engine {
    static final AtomicBoolean BUSY=new AtomicBoolean(false);
    interface Stop{boolean cancelled();}
    interface Progress{void update(String msg);}
    static volatile String runningMessage="Čekám";
    static void report(Progress p,String msg){runningMessage=msg;p.update(msg);}
    static String missing(Store s,String service) {return s.prefs.getString(service,"").isEmpty()?"Chybí klíč":null;}
    static boolean check(Context context,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        Store s=new Store(context);
        try{
            report(p,"Ověřuji Garmin Connect…");
            LocalDate today=LocalDate.now();
            String missingG=missing(s,"garmin"),missingI=missing(s,"intervals");
            if(missingG!=null)s.service("garmin",missingG);
            if(missingI!=null)s.service("intervals",missingI);
            Api api=new Api(s);
            if(missingG==null){
                try{api.garminPage(today.minusDays(1),today,0,1);s.service("garmin","Online");}
                catch(Exception e){s.service("garmin",Api.status(e));s.prefs.edit().putString("garmin_error",Api.message(e)).apply();}
            }
            report(p,"Ověřuji Intervals.icu…");
            if(missingI==null){
                try{api.intervalsList(today,today);s.service("intervals","Online");}
                catch(Exception e){s.service("intervals",Api.status(e));s.prefs.edit().putString("intervals_error",Api.message(e)).apply();}
            }
            return "Online".equals(s.service("garmin"))&&"Online".equals(s.service("intervals"));
        }catch(Exception e){report(p,Api.message(e));return false;}
        finally{BUSY.set(false);}
    }
    static void notifyVerification(Context context,Store s,Verifier.Summary summary){
        if(summary.errors>0&&s.notifyError())SyncJob.notify(context,"Chyba zpracování","Nově nepotvrzené aktivity: "+summary.errors+". Podrobnosti jsou v historii.");
        else if(summary.verified>0&&s.notifySuccess())SyncJob.notify(context,"Synchronizováno a zpracováno","Ověřené aktivity: "+summary.verified);
    }
    static boolean verifyPending(Context context,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        Store s=new Store(context);
        try{
            if(s.prefs.getString("intervals","").isEmpty())throw new Api.Problem("Nejprve ulož API klíč Intervals.",0);
            Verifier.Summary summary=Verifier.review(s,new Api(s),true,()->false,p);
            String last=s.prefs.getString("last_status","");
            if(last.equals("Chyby zpracování v historii")||last.equals("FIT přeneseny, čekám na zpracování")){
                String status=s.verificationCount(VerifyRules.ERROR)>0?"Chyby zpracování v historii":
                    s.verificationCount(VerifyRules.WAITING)>0?"FIT přeneseny, čekám na zpracování":
                    s.prefs.getInt("pending",0)>0?"Čekám na přenos aktivit":"Synchronizace dokončena";
                s.prefs.edit().putString("last_status",status).apply();
            }
            notifyVerification(context,s,summary);return !summary.blocked;
        }catch(Exception e){report(p,Api.message(e));return false;}
        finally{BUSY.set(false);}
    }
    static boolean refreshAudit(Context context,LocalDate from,LocalDate to,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        Store s=new Store(context);
        try{
            if(!s.hasKeys())throw new Api.Problem("Nejprve ulož oba API klíče.",0);
            Api api=new Api(s);
            report(p,"Načítám aktivity z Garmin Connect…");
            JSONArray g,i;
            try{g=api.garminActivities(from,to,AuditRules.ALL_SPORTS);s.service("garmin","Online");}
            catch(Exception e){s.service("garmin",Api.status(e));s.prefs.edit().putString("garmin_error",Api.message(e)).apply();throw e;}
            report(p,"Porovnávám aktivity v Intervals…");
            try{i=api.intervalsList(from,to);s.service("intervals","Online");}
            catch(Exception e){s.service("intervals",Api.status(e));s.prefs.edit().putString("intervals_error",Api.message(e)).apply();throw e;}
            AuditCache.capture(s,g,i,from,to,System.currentTimeMillis());
            return true;
        }catch(Exception e){AuditCache.failed(s,Api.message(e));report(p,Api.message(e));return false;}
        finally{BUSY.set(false);}
    }
    private static VerificationTicket replaceValidated(Store s,Api api,String id,String gid,String name,String date,SyncRules.Sport group,Stop stop)throws Exception{
        JSONObject a=api.activity(id);
        if(!id.equals(a.optString("id"))||!gid.equals(a.optString("external_id"))||!"GARMIN_CONNECT".equals(a.optString("source"))||SyncRules.intervalsSport(a.optString("type"))!=group)
            throw new Api.Problem("Aktivita se již neshoduje. Nic se nezměnilo.",0);
        Fit f=api.fit(gid);
        String mismatch=SyncRules.mismatch(f,group,a.optString("start_date"),a.optDouble("distance"),a.optDouble("elapsed_time"),a.optDouble("moving_time"));
        if(mismatch!=null)throw new Api.Problem(mismatch+" Nic se nezměnilo.",0);
        if(stop.cancelled())return null;
        long baseline=VerifyRules.timestamp(a.optString("analyzed")),started=System.currentTimeMillis();
        JSONObject result=api.replace(id,f,a.optBoolean("icu_intervals_edited"));
        if(result!=null&&!id.equals(result.optString("id")))throw new Api.Problem("Server nepotvrdil správné ID. Zkontroluj aktivitu.",0);
        VerificationTicket accepted=new VerificationTicket(id,gid,name,date,f.group,baseline,started,result==null);
        s.saveVerification(accepted);
        return accepted;
    }
    // A user-chosen single activity must not sync or reprocess any other activity.
    static boolean syncOne(Context context,AuditRules.Row row,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        Store s=new Store(context);VerificationTicket accepted=null;
        String id=row.id,gid=row.source.gid,name=row.source.name,date=row.source.date;
        try{
            if(!s.hasKeys()||!row.canSync(s.sportsMask()))throw new Api.Problem("Aktivita nemá jednoznačnou shodu nebo sport není povolen.",0);
            Api api=new Api(s);LocalDate day=LocalDate.parse(AuditCache.datePart(date)),from=day.minusDays(1),to=day.plusDays(1);
            if(to.isAfter(LocalDate.now()))to=LocalDate.now();
            report(p,"Ověřuji vybranou aktivitu…");
            JSONArray g=api.garminActivities(from,to,AuditRules.ALL_SPORTS);s.service("garmin","Online");
            JSONArray i=api.intervalsList(from,to);s.service("intervals","Online");
            AuditCache.capture(s,g,i,from,to,System.currentTimeMillis());
            AuditRules.Row fresh=AuditRules.singleTarget(row,AuditRules.reconcile(AuditCache.garminSources(g),AuditCache.intervalsSources(i),System.currentTimeMillis()),s.sportsMask());
            if(fresh==null)
                throw new Api.Problem("Aktivita již nemá stejnou jednoznačnou shodu. Nic se nezměnilo.",0);
            report(p,"Přenáším "+name+"…");
            accepted=replaceValidated(s,api,id,gid,name,date,row.source.sport,()->false);
            if(accepted!=null)notifyVerification(context,s,Verifier.check(s,api,accepted,()->false,p));
            return accepted!=null&&!VerifyRules.ERROR.equals(accepted.status);
        }catch(Exception e){
            if(accepted==null)s.log(id,gid,name,date,"Chyba",Api.message(e));
            report(p,Api.message(e));return false;
        }finally{BUSY.set(false);}
    }
    static boolean sync(Context context,LocalDate from,LocalDate to,boolean force,Stop stop,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        Store s=new Store(context);boolean success=false;int uploaded=0,unchanged=0,errors=0,waiting=0;
        Verifier.Summary verification=new Verifier.Summary();
        try{
            final int sports=s.sportsMask();
            if(sports==0){s.result("Žádné sporty vybrány",0);report(p,"Žádné sporty vybrány");return true;}
            if(!s.hasKeys())throw new Api.Problem("Nejprve ulož oba API klíče.",0);
            Api api=new Api(s);
            verification.add(Verifier.review(s,api,false,stop,p));
            if(stop.cancelled())return false;
            report(p,"Kontroluji Garmin Connect…");
            JSONArray rawG=null,rawI=null,g=new JSONArray(),i=new JSONArray();
            // The home audit covers seven days even when automatic transfer is configured for three.
            // Transfer stays constrained to the original range and enabled sports.
            LocalDate today=LocalDate.now(),auditFrom=to.equals(today)&&from.isAfter(today.minusDays(6))?today.minusDays(6):from;
            try{rawG=api.garminActivities(auditFrom,to,AuditRules.ALL_SPORTS);s.service("garmin","Online");}
            catch(Exception e){s.service("garmin",Api.status(e));s.prefs.edit().putString("garmin_error",Api.message(e)).apply();}
            if(stop.cancelled())return false;
            report(p,"Kontroluji Intervals.icu…");
            try{rawI=api.intervalsList(auditFrom,to);s.service("intervals","Online");}
            catch(Exception e){s.service("intervals",Api.status(e));s.prefs.edit().putString("intervals_error",Api.message(e)).apply();}
            if(rawG==null||rawI==null){
                AuditCache.failed(s,"Přehled nebyl aktualizován – obě služby musí být dostupné.");
                throw new Api.Problem("Obě služby musí být dostupné. Zkusit znovu později.",0);
            }
            try{AuditCache.capture(s,rawG,rawI,auditFrom,to,System.currentTimeMillis());}
            catch(Exception e){AuditCache.failed(s,Api.message(e));}
            for(int j=0;j<rawG.length();j++){
                JSONObject a=rawG.getJSONObject(j);
                if(SyncRules.enabled(sports,Api.garminSport(a))&&SyncRules.inRange(AuditCache.nonempty(a.optString("startTimeLocal"),a.optString("startTimeGMT")),from,to))g.put(a);
            }
            for(int j=0;j<rawI.length();j++){
                JSONObject a=rawI.getJSONObject(j);
                if(auditFrom.equals(from)||SyncRules.inRange(AuditCache.nonempty(a.optString("start_date_local"),a.optString("start_date")),from,to))i.put(a);
            }
            Map<String,List<String>> matches=new HashMap<>();
            Map<String,SyncRules.Sport> selected=new HashMap<>();
            for(int j=0;j<i.length();j++){
                JSONObject a=i.optJSONObject(j);if(a==null)continue;
                if(!"GARMIN_CONNECT".equals(a.optString("source")))continue;
                String gid=a.optString("external_id"),id=a.optString("id");
                if(!SyncRules.validGarminId(gid)||!SyncRules.validId(id))continue;
                matches.computeIfAbsent(gid,k->new ArrayList<>()).add(id);
                SyncRules.Sport group=SyncRules.intervalsSport(a.optString("type"));
                if(SyncRules.enabled(sports,group))selected.put(gid,group);
            }
            // The official imported activities are also a reliable source of IDs if the Garmin list
            // omits an activity or uses a new activity type. A full activity read and FIT match still gate every write.
            Set<String> listed=new HashSet<>();
            // Do not synthesize a Garmin candidate for a known but disabled/manual activity.
            for(int j=0;j<rawG.length();j++){JSONObject a=rawG.optJSONObject(j);if(a!=null)listed.add(a.optString("activityId"));}
            for(int j=0;j<i.length();j++){
                JSONObject a=i.optJSONObject(j);if(a==null)continue;String gid=a.optString("external_id");
                if(selected.containsKey(gid)&&listed.add(gid)){
                    g.put(new JSONObject().put("activityId",gid).put("activityName",a.optString("name",selected.get(gid).label))
                        .put("startTimeLocal",a.optString("start_date_local")));
                }
            }
            Set<String> seen=new HashSet<>();int pending=0;
            for(int j=0;j<g.length();j++){
                JSONObject a=g.optJSONObject(j);if(a==null||a.optBoolean("manualActivity")||a.optBoolean("isManualActivity"))continue;
                String gid=a.optString("activityId");
                if(!SyncRules.validGarminId(gid)||!seen.add(gid))continue;
                List<String> matching=matches.get(gid);
                if(matching==null||matching.size()!=1||!SyncRules.canSkip(s.done(matching.get(0),gid),force))pending++;
            }
            s.prefs.edit().putInt("pending",pending).apply();
            seen.clear();
            for(int j=0;j<g.length();j++){
                if(stop.cancelled()){s.result("Přerušeno",Math.max(0,pending-uploaded-unchanged));return false;}
                JSONObject ga=g.optJSONObject(j);
                if(ga==null||ga.optBoolean("manualActivity")||ga.optBoolean("isManualActivity"))continue;
                String gid=ga.optString("activityId");
                if(!SyncRules.validGarminId(gid)||!seen.add(gid))continue;
                String name=ga.optString("activityName","Aktivita"),date=ga.optString("startTimeLocal","");
                List<String> candidates=matches.get(gid);
                if(candidates==null){waiting++;continue;}
                if(candidates.size()!=1){errors++;s.log("",gid,name,date,"Chyba","Více aktivit se stejným Garmin ID. Nic se nezměnilo.");continue;}
                String id=candidates.get(0);
                SyncRules.Sport group=selected.get(gid),garminGroup=Api.garminSport(ga);
                if(!SyncRules.enabled(sports,group)||(garminGroup!=null&&garminGroup!=group)){
                    errors++;s.log(id,gid,name,date,"Chyba","Typ sportu v Garmin a Intervals nesouhlasí nebo není vybrán. Nic se nezměnilo.");continue;
                }
                if(SyncRules.canSkip(s.done(id,gid),force))continue;
                report(p,"Zpracovávám "+name+"…");
                VerificationTicket ticket=null;
                try{
                    ticket=replaceValidated(s,api,id,gid,name,date,group,stop);
                    if(ticket==null){s.result("Přerušeno",Math.max(0,pending-uploaded-unchanged));return false;}
                    if(ticket.unchanged)unchanged++;else uploaded++;
                }catch(Exception e){
                    errors++;s.log(id,gid,name,date,"Chyba",Api.message(e));
                    if(Verifier.halt(e))break;
                }
                if(ticket!=null&&!stop.cancelled()){
                    try{verification.add(Verifier.check(s,api,ticket,stop,p));}
                    catch(Exception e){
                        // Upload already succeeded. Never label this as a failed FIT transfer.
                        report(p,"Kontrola zpracování odložena: "+Api.message(e));
                        if(Verifier.halt(e)){errors++;break;}
                    }
                }
            }
            int left=Math.max(0,pending-uploaded-unchanged);
            if(errors>0)s.result("Dokončeno s chybami",left);
            else if(s.verificationCount(VerifyRules.ERROR)>0)s.result("Chyby zpracování v historii",left);
            else if(waiting>0)s.result("Čekám na import do Intervals",left);
            else if(s.verificationCount(VerifyRules.WAITING)>0)s.result("FIT přeneseny, čekám na zpracování",left);
            else s.result("Synchronizace dokončena",left);
            success=errors==0;
            if(errors>0&&s.notifyError())SyncJob.notify(context,"Synchronizace má chyby","Některé přenosy nebo kontroly nebyly dokončeny. Podrobnosti jsou v historii.");
            else notifyVerification(context,s,verification);
            return success;
        }catch(Exception e){
            s.log("","","Synchronizace",from+" – "+to,"Chyba",Api.message(e));s.result("Synchronizace selhala",s.prefs.getInt("pending",0));
            if(s.notifyError())SyncJob.notify(context,"Synchronizace selhala",Api.message(e));
            return false;
        }finally{BUSY.set(false);}
    }
}

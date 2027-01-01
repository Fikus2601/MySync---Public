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
    static volatile BatchProgress batch;
    static void report(Progress p,String msg){
        runningMessage=msg;BatchProgress b=batch;if(b!=null&&!b.snapshot().finished)b.phase(msg);p.update(msg);
    }
    private static BatchProgress begin(String name,boolean readOnly){
        BatchProgress b=new BatchProgress(name,readOnly);batch=b;runningMessage="Načítám seznam aktivit…";return b;
    }
    static String missing(Store s,String service) {return s.prefs.getString(service,"").isEmpty()?"Chybí klíč":null;}
    static boolean check(Context context,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        batch=null;Store s=new Store(context);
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
        BatchProgress b=begin("Kontrola zpracování",false);
        Store s=new Store(context);boolean ok=false;
        try{
            if(s.prefs.getString("intervals","").isEmpty())throw new Api.Problem("Nejprve ulož API klíč Intervals.",0);
            Verifier.Summary summary=Verifier.review(s,new Api(s),true,b::cancelled,p,b);
            String last=s.prefs.getString("last_status","");
            if(last.equals("Chyby zpracování v historii")||last.equals("FIT přeneseny, čekám na zpracování")){
                String status=s.verificationCount(VerifyRules.ERROR)>0?"Chyby zpracování v historii":
                    s.verificationCount(VerifyRules.WAITING)>0?"FIT přeneseny, čekám na zpracování":
                    s.prefs.getInt("pending",0)>0?"Čekám na přenos aktivit":"Synchronizace dokončena";
                s.prefs.edit().putString("last_status",status).apply();
            }
            notifyVerification(context,s,summary);ok=!summary.blocked&&!b.cancelled();return ok;
        }catch(Exception e){report(p,Api.message(e));return false;}
        finally{b.finish(!ok);BUSY.set(false);}
    }
    static boolean refreshAudit(Context context,LocalDate from,LocalDate to,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        batch=null;Store s=new Store(context);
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
        if(stop.cancelled())return null;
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
        batch=null;Store s=new Store(context);VerificationTicket accepted=null;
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
    private static boolean sameTarget(AuditRules.Row row,JSONObject a){
        return row.id.equals(a.optString("id"))&&row.source.gid.equals(a.optString("external_id"))&&
            "GARMIN_CONNECT".equals(a.optString("source"))&&SyncRules.intervalsSport(a.optString("type"))==row.source.sport;
    }
    /** Compare original files only. No replacement or analysis request is made. */
    static boolean verifyOriginals(Context context,LocalDate from,LocalDate to,int mask,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        BatchProgress b=begin("Hromadné ověření FIT",true);b.from=from;b.to=to;
        Store s=new Store(context);boolean ok=false;
        try{
            if(!s.hasKeys()||mask==0)throw new Api.Problem("Nejprve nastav oba API klíče a vyber sport.",0);
            Api api=new Api(s);
            report(p,"Načítám aktivity z Garmin Connect…");
            JSONArray g=api.garminActivities(from,to,AuditRules.ALL_SPORTS);s.service("garmin","Online");
            if(b.cancelled())return false;
            report(p,"Načítám aktivity z Intervals.icu…");
            JSONArray i=api.intervalsList(from,to);s.service("intervals","Online");
            if(b.cancelled())return false;
            AuditCache.capture(s,g,i,from,to,System.currentTimeMillis());
            List<AuditCache.Item> work=new ArrayList<>();
            for(AuditCache.Item item:AuditCache.read(s,from,to,mask).items)
                if(item.state==AuditRules.Status.UNVERIFIED&&item.row.canSync(mask))work.add(item);
            b.plan(work.size());report(p,work.isEmpty()?"Žádné neověřené aktivity v tomto výběru.":"Porovnávám originální FIT soubory…");
            for(AuditCache.Item item:work){
                if(b.cancelled())return false;
                AuditRules.Row row=item.row;String id=row.id,gid=row.source.gid;
                b.activity(row.source.name);
                try{
                    report(p,"Ověřuji shodu aktivit…");
                    JSONObject a=api.activity(id);
                    if(!sameTarget(row,a)||Verifier.hasText(a,"icu_sync_error"))throw new Api.Problem("Aktivita již neodpovídá nebo Intervals hlásí chybu.",0);
                    if(b.cancelled())return false;
                    report(p,"Stahuji originální FIT z Garmin Connect…");
                    Fit fit=api.fit(gid);
                    if(b.cancelled())return false;
                    if(fit.group!=row.source.sport)throw new Api.Problem("Typ sportu v originálním FIT neodpovídá.",0);
                    report(p,"Stahuji uložený originál z Intervals.icu…");
                    boolean same=FitIdentity.same(fit,api.intervalsOriginal(id));
                    if(b.cancelled())return false;
                    if(!same){
                        s.log(id,gid,row.source.name,row.source.date,"FIT se liší","Originální soubor Garmin není byte po bytu shodný s uloženým originálem v Intervals. Nic se nezměnilo.");
                        b.item(BatchProgress.Result.DIFFERENT);continue;
                    }
                    report(p,"Ověřuji stav analýzy v Intervals…");
                    JSONObject after=api.activity(id);
                    if(b.cancelled())return false;
                    if(!sameTarget(row,after)||Verifier.hasText(after,"icu_sync_error")||
                       !a.optString("icu_sync_date").equals(after.optString("icu_sync_date"))||
                       !a.optString("analyzed").equals(after.optString("analyzed")))
                        throw new Api.Problem("Aktivita se během kontroly změnila. Ověř ji znovu.",0);
                    long analyzed=VerifyRules.timestamp(after.optString("analyzed")),now=System.currentTimeMillis();
                    VerificationTicket t=new VerificationTicket(id,gid,row.source.name,row.source.date,row.source.sport,analyzed,now,true);
                    if(analyzed>0){t.status=VerifyRules.CURRENT;t.reason="Originální FIT soubory jsou shodné, analýza v Intervals potvrzena. Bez změny aktivity.";}
                    else{t.reason="Originální FIT soubory jsou shodné, čeká se na potvrzení analýzy.";t.next=VerifyRules.nextCheck(now,0);}
                    s.saveVerification(t);
                    b.item(analyzed>0?BatchProgress.Result.CURRENT:BatchProgress.Result.WAITING);
                }catch(Exception e){
                    if(b.cancelled())return false;
                    s.log(id,gid,row.source.name,row.source.date,"FIT nelze ověřit",Api.message(e)+" Nic se nezměnilo.");
                    b.item(BatchProgress.Result.ERROR);
                    if(Verifier.halt(e)||e instanceof java.net.SocketTimeoutException||e instanceof java.net.UnknownHostException){report(p,Api.message(e));return false;}
                }
            }
            ok=true;return true;
        }catch(Exception e){report(p,Api.message(e));return false;}
        finally{b.finish(!ok);BUSY.set(false);}
    }
    static boolean sync(Context context,LocalDate from,LocalDate to,boolean force,Stop stop,Progress p){
        if(!BUSY.compareAndSet(false,true)){p.update("Probíhá jiná operace.");return false;}
        BatchProgress b=begin("Synchronizace aktivit",false);b.from=from;b.to=to;
        Stop originalStop=stop;stop=()->originalStop.cancelled()||b.cancelled();
        Store s=new Store(context);boolean success=false;int uploaded=0,unchanged=0,errors=0,waiting=0;
        Verifier.Summary verification=new Verifier.Summary();
        try{
            final int sports=s.sportsMask();
            if(sports==0){s.result("Žádné sporty vybrány",0);report(p,"Žádné sporty vybrány");b.plan(0);success=true;return true;}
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
            Set<String> seen=new HashSet<>();List<JSONObject> work=new ArrayList<>();
            for(int j=0;j<g.length();j++){
                JSONObject a=g.optJSONObject(j);if(a==null||a.optBoolean("manualActivity")||a.optBoolean("isManualActivity"))continue;
                String gid=a.optString("activityId");
                if(!SyncRules.validGarminId(gid)||!seen.add(gid))continue;
                List<String> matching=matches.get(gid);
                if(matching==null||matching.size()!=1||!SyncRules.canSkip(s.done(matching.get(0),gid),force))work.add(a);
            }
            int pending=work.size();b.plan(pending);
            s.prefs.edit().putInt("pending",pending).apply();
            report(p,pending==0?"Žádné nové aktivity k přenosu.":"Zpracovávám aktivity…");
            for(JSONObject ga:work){
                if(stop.cancelled()){s.result("Přerušeno",Math.max(0,pending-uploaded-unchanged));return false;}
                String gid=ga.optString("activityId"),name=ga.optString("activityName","Aktivita"),date=ga.optString("startTimeLocal","");
                b.activity(name);
                List<String> candidates=matches.get(gid);
                if(candidates==null){waiting++;b.item(BatchProgress.Result.WAITING);continue;}
                if(candidates.size()!=1){errors++;s.log("",gid,name,date,"Chyba","Více aktivit se stejným Garmin ID. Nic se nezměnilo.");b.item(BatchProgress.Result.ERROR);continue;}
                String id=candidates.get(0);
                SyncRules.Sport group=selected.get(gid),garminGroup=Api.garminSport(ga);
                if(!SyncRules.enabled(sports,group)||(garminGroup!=null&&garminGroup!=group)){
                    errors++;s.log(id,gid,name,date,"Chyba","Typ sportu v Garmin a Intervals nesouhlasí nebo není vybrán. Nic se nezměnilo.");b.item(BatchProgress.Result.ERROR);continue;
                }
                report(p,"Stahuji a přenáším originální FIT…");
                VerificationTicket ticket=null;
                try{
                    ticket=replaceValidated(s,api,id,gid,name,date,group,stop);
                    if(ticket==null){s.result("Přerušeno",Math.max(0,pending-uploaded-unchanged));return false;}
                    if(ticket.unchanged)unchanged++;else uploaded++;
                }catch(Exception e){
                    errors++;s.log(id,gid,name,date,"Chyba",Api.message(e));b.item(BatchProgress.Result.ERROR);
                    if(Verifier.halt(e)){report(p,Api.message(e));break;}
                    continue;
                }
                boolean halt=false;
                if(!stop.cancelled()){
                    try{verification.add(Verifier.check(s,api,ticket,stop,p));}
                    catch(Exception e){
                        report(p,"Kontrola zpracování odložena: "+Api.message(e));
                        halt=Verifier.halt(e);if(halt)errors++;
                    }
                }
                if(VerifyRules.ERROR.equals(ticket.status))b.item(BatchProgress.Result.ERROR);
                else if(!VerifyRules.success(ticket.status))b.item(BatchProgress.Result.WAITING);
                else b.item(ticket.unchanged?BatchProgress.Result.CURRENT:BatchProgress.Result.TRANSFERRED);
                if(halt)break;
            }
            if(stop.cancelled()){s.result("Přerušeno",Math.max(0,pending-uploaded-unchanged));return false;}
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
        }finally{if(stop.cancelled()){b.cancel();s.result("Přerušeno",s.prefs.getInt("pending",0));}b.finish(!success);BUSY.set(false);}
    }
}

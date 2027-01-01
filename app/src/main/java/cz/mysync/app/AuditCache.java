package cz.mysync.app;

import android.content.SharedPreferences;
import org.json.*;
import java.time.*;
import java.util.*;

final class AuditCache {
    static final String PREFIX="audit.day.",PROOF="audit.proof.";
    static final String REV="audit_revision";
    static final int MAX_DAYS=740;
    static final int SCHEMA=2; // Walking was not collected by older daily snapshots.
    static String proofKey(String id,String gid){return PROOF+id+"."+gid;}
    static String pair(String id,String gid){return id+"."+gid;}
    static String datePart(String date){return date.length()>=10?date.substring(0,10):"";}
    static String nonempty(String s,String fallback){return s.isEmpty()||"null".equals(s)?fallback:s;}
    static boolean manual(JSONObject a){return a.optBoolean("manualActivity")||a.optBoolean("isManualActivity");}
    static AuditRules.Source fromGarmin(JSONObject a){
        return new AuditRules.Source(a.optString("activityId"),"",nonempty(a.optString("activityName"),"Aktivita"),
            nonempty(a.optString("startTimeLocal"),a.optString("startTimeGMT")),Api.garminSport(a),
            a.optDouble("distance",Double.NaN),a.optDouble("duration",Double.NaN),0,false,manual(a));
    }
    static AuditRules.Source fromIntervals(JSONObject a){
        return new AuditRules.Source(a.optString("external_id"),a.optString("id"),nonempty(a.optString("name"),"Aktivita"),
            nonempty(a.optString("start_date_local"),a.optString("start_date")),SyncRules.intervalsSport(a.optString("type")),
            a.optDouble("distance",Double.NaN),a.optDouble("moving_time",a.optDouble("elapsed_time",Double.NaN)),
            VerifyRules.timestamp(a.optString("analyzed")),Verifier.hasText(a,"icu_sync_error"),false);
    }
    static List<AuditRules.Source> garminSources(JSONArray g){
        List<AuditRules.Source> list=new ArrayList<>();
        for(int j=0;j<g.length();j++){JSONObject a=g.optJSONObject(j);if(a!=null)list.add(fromGarmin(a));}
        return list;
    }
    static List<AuditRules.Source> intervalsSources(JSONArray i){
        List<AuditRules.Source> list=new ArrayList<>();
        for(int j=0;j<i.length();j++){JSONObject a=i.optJSONObject(j);if(a!=null&&"GARMIN_CONNECT".equals(a.optString("source")))list.add(fromIntervals(a));}
        return list;
    }
    static JSONObject encode(AuditRules.Row r)throws JSONException{
        AuditRules.Source s=r.source;
        JSONObject j=new JSONObject().put("gid",s.gid).put("name",s.name).put("date",s.date)
            .put("sport",s.sport.name()).put("garmin",r.garmin).put("matches",r.matches).put("id",r.id)
            .put("sportMatch",r.sportMatch).put("analyzed",r.analyzed).put("serverError",r.serverError).put("at",r.at);
        if(Double.isFinite(s.meters))j.put("meters",s.meters);
        if(Double.isFinite(s.seconds))j.put("seconds",s.seconds);
        return j;
    }
    static AuditRules.Row decode(JSONObject j)throws JSONException{
        SyncRules.Sport sport=SyncRules.Sport.valueOf(j.getString("sport"));
        AuditRules.Source s=new AuditRules.Source(j.getString("gid"),j.optString("id"),j.getString("name"),j.getString("date"),sport,
            j.optDouble("meters",Double.NaN),j.optDouble("seconds",Double.NaN),j.optLong("analyzed"),j.optBoolean("serverError"),false);
        return new AuditRules.Row(s,j.getBoolean("garmin"),j.getInt("matches"),j.optString("id"),j.optBoolean("sportMatch"),
            j.optLong("analyzed"),j.optBoolean("serverError"),j.optLong("at"));
    }
    // Store daily snapshots only after both authenticated list calls succeeded.
    // Reuse sync responses; no extra per-activity API calls for completeness.
    static void capture(Store s,JSONArray g,JSONArray i,LocalDate from,LocalDate to,long at)throws Exception{
        List<AuditRules.Row> rows=AuditRules.reconcile(garminSources(g),intervalsSources(i),at);
        Map<String,JSONArray> dayRows=new HashMap<>();
        for(LocalDate day=from;!day.isAfter(to);day=day.plusDays(1))dayRows.put(day.toString(),new JSONArray());
        for(AuditRules.Row row:rows){JSONArray a=dayRows.get(datePart(row.source.date));if(a!=null)a.put(encode(row));}
        SharedPreferences.Editor edit=s.prefs.edit();
        for(Map.Entry<String,JSONArray> day:dayRows.entrySet())
            edit.putString(PREFIX+day.getKey(),new JSONObject().put("schema",SCHEMA).put("at",at).put("rows",day.getValue()).toString());
        // Retain at most the 740 most recently loaded day snapshots, not the latest dates only.
        List<String> old=new ArrayList<>();Map<String,?> prefs=s.prefs.getAll();
        for(String key:prefs.keySet())if(key.startsWith(PREFIX)&&!dayRows.containsKey(key.substring(PREFIX.length())))old.add(key);
        old.sort(Comparator.comparingLong(key->dayTime(prefs.get(key))));
        for(int j=0;j<old.size()+dayRows.size()-MAX_DAYS;j++)edit.remove(old.get(j));
        edit.putLong(REV,System.currentTimeMillis()).remove("audit_error");
        if(!edit.commit())throw new java.io.IOException("Přehled se nepodařilo uložit.");
    }
    static long dayTime(Object value){try{return new JSONObject((String)value).optLong("at");}catch(Exception e){return 0;}}
    static void failed(Store s,String reason){s.prefs.edit().putString("audit_error",reason).putLong(REV,System.currentTimeMillis()).apply();}
    static final class Item {
        final AuditRules.Row row;final AuditRules.Status state;
        final long proof;final boolean transferred;final String reason;
        Item(AuditRules.Row row,AuditRules.Status state,long proof,boolean transferred,String reason){
            this.row=row;this.state=state;this.proof=proof;this.transferred=transferred;this.reason=reason;
        }
    }
    static final class View {
        final List<Item> items=new ArrayList<>();
        final AuditRules.Counts counts=new AuditRules.Counts();
        final EnumMap<SyncRules.Sport,AuditRules.Counts> sports=new EnumMap<>(SyncRules.Sport.class);
        int requested,loaded;long oldest=Long.MAX_VALUE,latest;
        boolean complete(){return requested>0&&loaded==requested;}
    }
    static View read(Store s,LocalDate from,LocalDate to,int mask){
        View view=new View();
        Map<String,?> prefs=s.prefs.getAll();
        long since=s.prefs.getLong("audit_evidence_since",0);
        Map<String,VerificationTicket> tickets=new HashMap<>();
        for(VerificationTicket t:s.tickets())if(t.started>=since)tickets.put(pair(t.id,t.gid),t);
        Map<String,JSONObject> last=new HashMap<>();
        JSONArray history=s.history();
        for(int j=0;j<history.length();j++){
            JSONObject a=history.optJSONObject(j);if(a==null||a.optLong("at")<since)continue;
            String id=a.optString("id"),gid=a.optString("gid");
            if(SyncRules.validId(id)&&SyncRules.validGarminId(gid))last.putIfAbsent(pair(id,gid),a);
        }
        Map<String,AuditRules.Row> unique=new HashMap<>();
        for(LocalDate day=from;!day.isAfter(to);day=day.plusDays(1)){
            view.requested++;
            Object data=prefs.get(PREFIX+day);
            if(!(data instanceof String))continue;
            try{
                JSONObject entry=new JSONObject((String)data);if(entry.optInt("schema")!=SCHEMA)continue;long at=entry.getLong("at");JSONArray rows=entry.getJSONArray("rows");
                List<AuditRules.Row> decoded=new ArrayList<>();
                for(int j=0;j<rows.length();j++)decoded.add(decode(rows.getJSONObject(j)));
                view.loaded++;view.latest=Math.max(view.latest,at);view.oldest=Math.min(view.oldest,at);
                for(AuditRules.Row row:decoded){
                    AuditRules.Row old=unique.get(row.source.gid);
                    // A more recently loaded snapshot wins across adjacent dates; prefer positive Garmin evidence on ties.
                    if(old==null||row.at>old.at||row.at==old.at&&row.garmin&&!old.garmin)unique.put(row.source.gid,row);
                }
            }catch(Exception ignored){/* do not count malformed snapshots as loaded */}
        }
        List<AuditRules.Row> sorted=new ArrayList<>(unique.values());
        sorted.sort(Comparator.comparing((AuditRules.Row r)->r.source.date).reversed().thenComparing(r->r.source.gid));
        for(AuditRules.Row row:sorted){
            if(!SyncRules.enabled(mask,row.source.sport))continue;
            String key=pair(row.id,row.source.gid);
            VerificationTicket t=tickets.get(key);JSONObject h=last.get(key);
            Object p=prefs.get(proofKey(row.id,row.source.gid));long proof=p instanceof Long?(Long)p:0;
            boolean transferred=proof>0||t!=null||since==0&&Boolean.TRUE.equals(prefs.get("done."+key));
            boolean transferError=h!=null&&"Chyba".equals(h.optString("status"))&&h.optLong("at")>=proof;
            AuditRules.Status state=AuditRules.status(row,proof,t==null?"":t.status,transferError);
            String reason;
            switch(state){
                case VERIFIED:reason="MySync má potvrzení originálního FIT a jeho analýzy.";break;
                case WAITING:reason=t.reason;break;
                case MISSING:reason="Garmin aktivita zatím nemá odpovídající import v Intervals. MySync ji nevytváří.";break;
                case ONLY_INTERVALS:reason="Aktivita je v Intervals, ale není v načteném seznamu Garmin. Nezapočítává se do procenta.";break;
                case ERROR:
                    if(row.matches>1)reason="Více aktivit Intervals se stejným Garmin ID. Nic se nepřepisuje.";
                    else if(!row.sportMatch)reason="Typ sportu v obou službách nesouhlasí.";
                    else if(t!=null&&VerifyRules.ERROR.equals(t.status))reason=t.reason;
                    else if(transferError)reason=h.optString("detail","Poslední přenos selhal.");
                    else reason="Intervals hlásí chybu synchronizace.";
                    break;
                default:
                    if(h!=null&&("FIT se liší".equals(h.optString("status"))||"FIT nelze ověřit".equals(h.optString("status")))){reason=h.optString("detail");break;}
                    reason=transferred?"Přenos evidován, ale originální FIT a aktuální analýza nejsou potvrzeny.":"Intervals aktivita existuje, ale MySync zatím nemá potvrzení přenosu originálního FIT.";break;
            }
            Item item=new Item(row,state,proof,transferred,reason);view.items.add(item);view.counts.add(row,state);
            view.sports.computeIfAbsent(row.source.sport,k->new AuditRules.Counts()).add(row,state);
        }
        return view;
    }
}

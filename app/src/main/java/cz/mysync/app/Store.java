package cz.mysync.app;
import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import org.json.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Store {
    private static final String ALIAS="mysync.credentials.v1";
    final SharedPreferences prefs;
    private final Context context;
    private static final Object MIGRATION_LOCK=new Object();
    private static final Object HISTORY_LOCK=new Object();
    Store(Context context){
        this.context=context.getApplicationContext();
        prefs=this.context.getSharedPreferences("mysync",Context.MODE_PRIVATE);
        migrateHistory();
        migrateAuditProof();
    }
    private void migrateHistory(){
        synchronized(MIGRATION_LOCK){
            if(prefs.getBoolean("history_generic_v1",false))return;
            try{
                SharedPreferences.Editor edit=prefs.edit();
                Map<String,VerificationTicket> migrated=new HashMap<>();
                for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
                    if(!entry.getKey().startsWith("verify.")||!(entry.getValue() instanceof String))continue;
                    JSONObject json=new JSONObject((String)entry.getValue());
                    if(json.optInt("schema")==1)continue;
                    VerificationTicket t=new VerificationTicket(json);
                    migrated.put(t.key(),t);
                    edit.putString(t.key(),t.json().toString());
                }
                JSONArray rows=new JSONArray(prefs.getString("history","[]"));
                for(int i=0;i<rows.length();i++){
                    JSONObject row=rows.optJSONObject(i);if(row==null)continue;
                    String status=row.optString("status"),detail=row.optString("detail"),key=row.optString("verifyId");
                    VerificationTicket ticket=migrated.get(key);
                    if(ticket!=null)row.put("status",ticket.status).put("detail",ticket.historyDetail());
                    else row.put("status",VerifyRules.legacyStatus(status,detail))
                        .put("detail",VerifyRules.legacyDetail(status,detail,!key.isEmpty()));
                }
                if(!migrated.isEmpty()&&"Chyby zpracování v historii".equals(prefs.getString("last_status","")))
                    edit.putString("last_status","FIT přeneseny, čekám na zpracování");
                edit.putString("history",rows.toString()).remove("verify_metrics").putBoolean("history_generic_v1",true).commit();
            }catch(JSONException ignored){/* Preserve existing history if migration cannot be completed. */}
        }
    }
    private void migrateAuditProof(){
        synchronized(MIGRATION_LOCK){
            if(prefs.getBoolean("audit_migrated_v1",false))return;
            SharedPreferences.Editor edit=prefs.edit();Map<String,Long> confirmed=new HashMap<>();
            JSONArray rows=history();
            for(int j=0;j<rows.length();j++){
                JSONObject row=rows.optJSONObject(j);if(row==null)continue;
                String id=row.optString("id"),gid=row.optString("gid"),status=row.optString("status");
                // 1.2+ confirmed receipts have verifyId; previous "Hotovo" alone was transfer-only.
                if(!SyncRules.validId(id)||!SyncRules.validGarminId(gid)||
                    !("verify."+id+"."+gid).equals(row.optString("verifyId"))||
                    !VerifyRules.success(status)||row.optLong("at")<=0)continue;
                String key=AuditCache.proofKey(id,gid);
                confirmed.put(key,Math.max(confirmed.getOrDefault(key,0L),row.optLong("at")));
            }
            for(Map.Entry<String,Long> e:confirmed.entrySet())edit.putLong(e.getKey(),e.getValue());
            edit.putBoolean("audit_migrated_v1",true).commit();
        }
    }
    private void resetAccount(SharedPreferences.Editor edit){
        // Fail closed on new data fields: only the explicit settings allowlist survives.
        for(String name:prefs.getAll().keySet())if(!PrivacyRules.retainOnAccountChange(name))edit.remove(name);
        edit.putBoolean("history_generic_v1",true).putBoolean("audit_migrated_v1",true)
            .putLong("audit_evidence_since",System.currentTimeMillis()).putLong(AuditCache.REV,System.currentTimeMillis());
    }
    private void removeSharedFiles()throws java.io.IOException{
        if(!FitShareProvider.purge(context,true))throw new java.io.IOException("Dočasné FIT soubory nelze odstranit.");
        android.app.NotificationManager nm=context.getSystemService(android.app.NotificationManager.class);
        if(nm!=null)nm.cancelAll();
    }
    private static void removeEncryptionKey()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))ks.deleteEntry(ALIAS);
    }
    private static javax.crypto.SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            return kg.generateKey();
        }
        return (javax.crypto.SecretKey)ks.getKey(ALIAS,null);
    }
    private static String encrypt(String value)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(value.getBytes(UTF_8)),Base64.NO_WRAP);
    }
    private static String decrypt(String data)throws Exception{
        if(data.isEmpty())return "";
        String[] parts=data.split(":",2);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.DEFAULT)));
        return new String(c.doFinal(Base64.decode(parts[1],Base64.DEFAULT)),UTF_8);
    }
    String secret(String field)throws Exception{return decrypt(prefs.getString(field,""));}
    boolean hasKeys(){return !prefs.getString("garmin","").isEmpty()&&!prefs.getString("intervals","").isEmpty();}
    synchronized boolean saveKeys(String garmin,String intervals)throws Exception{
        SharedPreferences.Editor e=prefs.edit();
        boolean changed;
        try{changed=(!garmin.isEmpty()&&!garmin.equals(secret("garmin")))||(!intervals.isEmpty()&&!intervals.equals(secret("intervals")));}
        catch(Exception ignored){changed=true;}
        // Encrypt and validate before deleting previously saved account data.
        if(!garmin.isEmpty())e.putString("garmin",encrypt(garmin));
        if(!intervals.isEmpty())e.putString("intervals",encrypt(intervals));
        if(changed){
            removeSharedFiles();resetAccount(e);
            e.remove("token").remove("token_expiry");
        }
        if(!e.commit())throw new java.io.IOException("Klíče se nepodařilo uložit.");
        return changed;
    }
    synchronized void clearKeys()throws Exception{
        removeSharedFiles();
        SharedPreferences.Editor e=prefs.edit();
        resetAccount(e);
        e.remove("garmin").remove("intervals").remove("token").remove("token_expiry").putBoolean("automatic",false);
        if(!e.commit())throw new java.io.IOException("Lokální data nelze odstranit.");
        removeEncryptionKey();
    }
    synchronized void clearAll()throws Exception{
        removeSharedFiles();
        if(!prefs.edit().clear().putBoolean("automatic",false).commit())throw new java.io.IOException("Lokální data nelze odstranit.");
        removeEncryptionKey();
    }
    void token(String token,long expiry)throws Exception{prefs.edit().putString("token",encrypt(token)).putLong("token_expiry",expiry).apply();}
    void clearToken(){prefs.edit().remove("token").remove("token_expiry").apply();}
    boolean sportEnabled(SyncRules.Sport sport){return prefs.getBoolean(sport.key,SyncRules.enabled(SyncRules.DEFAULT_SPORTS,sport));}
    int sportsMask(){int mask=0;for(SyncRules.Sport sport:SyncRules.Sport.values())if(sportEnabled(sport))mask|=sport.bit;return mask;}
    boolean automatic(){return prefs.getBoolean("automatic",true);}
    int interval(){return prefs.getInt("interval",30);}
    int days(){return prefs.getInt("days",7);}
    boolean wifi(){return prefs.getBoolean("wifi",false);}
    String theme(){return prefs.getString("theme","system");}
    String color(){return prefs.getString("color","blue");}
    LinkRules.IntervalsTarget intervalsTarget(){
        return LinkRules.IntervalsTarget.fromKey(prefs.getString("intervals_link_target",null));
    }
    void intervalsTarget(LinkRules.IntervalsTarget target){
        prefs.edit().putString("intervals_link_target",target.key).apply();
    }
    boolean notifySuccess(){return prefs.getBoolean("notify_success",false);}
    boolean notifyError(){return prefs.getBoolean("notify_error",true);}
    void service(String name,String status){prefs.edit().putString(name+"_status",status).remove(name+"_error").putLong("verified_at",System.currentTimeMillis()).apply();}
    String service(String name){return prefs.getString(name+"_status","Neověřeno");}
    JSONArray history(){try{return new JSONArray(prefs.getString("history","[]"));}catch(Exception e){return new JSONArray();}}
    JSONArray visibleHistory(){
        JSONArray visible=new JSONArray(),all=history();
        for(int i=0;i<all.length();i++){JSONObject row=all.optJSONObject(i);if(row!=null&&!row.optBoolean("hidden"))visible.put(row);}
        return visible;
    }
    ActivityFilters filters(){
        return new ActivityFilters(prefs.getInt("activity_days",7),prefs.getInt("activity_sport",0),prefs.getInt("activity_state",0),
            prefs.getString("activity_from",""),prefs.getString("activity_to",""),java.time.LocalDate.now());
    }
    void saveFilters(ActivityFilters f){
        prefs.edit().putInt("activity_days",f.days).putInt("activity_sport",f.sport).putInt("activity_state",f.state)
            .putString("activity_from",f.from==null?"":f.from.toString()).putString("activity_to",f.to==null?"":f.to.toString()).apply();
    }
    // Hide only the selected history event. The raw receipt is still used by AuditCache.
    String hideHistory(JSONObject selected){
        synchronized(HISTORY_LOCK){
            JSONArray all=history();
            try{
                for(int i=0;i<all.length();i++){
                    JSONObject row=all.optJSONObject(i);
                    if(row==null||row.optBoolean("hidden")||!row.toString().equals(selected.toString()))continue;
                    String key=UUID.randomUUID().toString();
                    row.put("hidden",true).put("hideId",key);
                    return prefs.edit().putString("history",all.toString()).commit()?key:null;
                }
            }catch(JSONException ignored){}
            return null;
        }
    }
    boolean undoHistory(String key){
        synchronized(HISTORY_LOCK){
            JSONArray all=history();
            for(int i=0;i<all.length();i++){
                JSONObject row=all.optJSONObject(i);
                if(row!=null&&row.optBoolean("hidden")&&key.equals(row.optString("hideId"))){
                    row.remove("hidden");row.remove("hideId");
                    return prefs.edit().putString("history",all.toString()).commit();
                }
            }
            return false;
        }
    }
    void log(String id,String gid,String name,String date,String status,String detail){
        synchronized(HISTORY_LOCK){try {
            JSONArray old=history(),next=new JSONArray();
            JSONObject row=new JSONObject().put("id",id).put("gid",gid).put("name",name).put("date",date)
                .put("status",status).put("detail",detail).put("at",System.currentTimeMillis());
            next.put(row);
            for(int i=0;i<Math.min(499,old.length());i++)next.put(old.get(i));
            SharedPreferences.Editor edit=prefs.edit().putString("history",next.toString());
            if(status.equals("Hotovo")||status.equals("Již aktuální"))edit.putBoolean("done."+id+"."+gid,true);
            edit.commit();
        }catch(JSONException ignored){} }
    }
    List<VerificationTicket> tickets(){
        List<VerificationTicket> list=new ArrayList<>();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            if(!entry.getKey().startsWith("verify.")||!(entry.getValue() instanceof String))continue;
            try{list.add(new VerificationTicket(new JSONObject((String)entry.getValue())));}catch(JSONException ignored){}
        }
        list.sort(Comparator.comparingLong((VerificationTicket t)->t.next).thenComparingLong(t->t.started));
        return list;
    }
    int verificationCount(String status){
        int n=0;for(VerificationTicket ticket:tickets())if(status.equals(ticket.status))n++;return n;
    }
    void saveVerification(VerificationTicket ticket)throws Exception{
        synchronized(HISTORY_LOCK){JSONArray old=history(),next=new JSONArray();
        JSONObject row=new JSONObject().put("id",ticket.id).put("gid",ticket.gid)
            .put("name",ticket.name).put("date",ticket.date).put("status",ticket.status)
            .put("detail",ticket.historyDetail()).put("at",System.currentTimeMillis()).put("verifyId",ticket.key());
        next.put(row);
        for(int i=0;i<old.length()&&next.length()<500;i++){
            JSONObject previous=old.optJSONObject(i);
            if(previous!=null&&!ticket.key().equals(previous.optString("verifyId")))next.put(previous);
        }
        SharedPreferences.Editor edit=prefs.edit().putString("history",next.toString())
            .putBoolean("done."+ticket.id+"."+ticket.gid,true);
        if(VerifyRules.success(ticket.status))edit.remove(ticket.key()).putLong(AuditCache.proofKey(ticket.id,ticket.gid),System.currentTimeMillis());
        else edit.putString(ticket.key(),ticket.json().toString());
        if(!edit.commit())throw new java.io.IOException("Stav ověření nelze uložit.");}
    }
    boolean done(String id,String gid){return prefs.getBoolean("done."+id+"."+gid,false);}
    int total(){
        int n=0;for(String k:prefs.getAll().keySet())if(k.startsWith("done.")&&prefs.getBoolean(k,false))n++;
        return n;
    }
    void result(String status,int pending){prefs.edit().putString("last_status",status).putInt("pending",pending).putLong("last_sync",System.currentTimeMillis()).apply();}
}

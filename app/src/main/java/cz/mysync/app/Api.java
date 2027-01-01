package cz.mysync.app;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.time.*;
import java.util.*;
import org.json.*;
import android.util.Base64;
import static java.nio.charset.StandardCharsets.UTF_8;
final class Api {
    static final String G="https://personal.connectapi.garmin.com",I="https://intervals.icu/api/v1";
    static final class Problem extends Exception{
        final int code;Problem(String msg,int code){super(msg);this.code=code;}
    }
    final Store store;final String garminKey,intervalsAuth;
    Api(Store s)throws Exception{
        store=s;garminKey=s.secret("garmin");
        String i=s.secret("intervals");
        intervalsAuth="Basic "+Base64.encodeToString(("API_KEY:"+i).getBytes(UTF_8),Base64.NO_WRAP);
    }
    static byte[] http(String url,String auth,byte[] body,String type,String stage)throws Exception{
        if(!NetworkRules.allowed(url))throw new Problem("Nepovolená cílová adresa API.",0);
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        try{
            c.setConnectTimeout(15000);c.setReadTimeout(95000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setRequestProperty("Authorization",auth);
            if(body!=null){
                c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type",type);
                c.setFixedLengthStreamingMode(body.length);try(OutputStream out=c.getOutputStream()){out.write(body);}
            }
            int code=c.getResponseCode();
            if(code<200||code>=300)throw new Problem(stage+" • HTTP "+code,code);
            try(InputStream in=c.getInputStream()){return Fit.read(in);}
        }finally{c.disconnect();}
    }
    static String message(Exception e){
        if(e instanceof Problem)return e.getMessage();
        if(e instanceof java.net.SocketTimeoutException)return "Vypršel časový limit připojení.";
        if(e instanceof java.net.UnknownHostException)return "Službu nelze vyhledat (DNS).";
        return "Operace selhala ("+e.getClass().getSimpleName()+").";
    }
    static String status(Exception e){
        if(e instanceof Problem){int c=((Problem)e).code;if(c==401||c==403)return "Neplatný klíč";if(c==429)return "Omezení API";}
        return "Nedostupné";
    }
    String token()throws Exception{
        long now=System.currentTimeMillis();
        if(store.prefs.getLong("token_expiry",0)>now+60000){
            String cache=store.secret("token");
            if(!cache.isEmpty())return cache;
        }
        String v=new String(http(G+"/personalapitoken-service/personal-api/personal-api-key/token","ApiKey "+garminKey,new byte[0],"application/json","Garmin – ověření"),UTF_8).trim();
        if(v.startsWith("{")){JSONObject t=new JSONObject(v);v=t.optString("access_token",t.optString("accessToken",t.optString("token")));}
        if(v.startsWith("\""))v=new JSONTokener(v).nextValue().toString();
        if(v.isEmpty()||v.matches("(?s).*\\s.*"))throw new Problem("Garmin nevrátil platný token.",0);
        long expiry=now+15*60*1000;
        try{
            String[] parts=v.split("\\.");
            JSONObject jwt=new JSONObject(new String(Base64.decode(parts[1],Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING),UTF_8));
            long exp=jwt.optLong("exp",0)*1000;
            if(exp>now)expiry=Math.min(exp,now+24L*60*60*1000);
        }catch(Exception ignored){}
        store.token(v,expiry);return v;
    }
    byte[] garminGet(String path)throws Exception{
        try{return http(G+path,"Bearer "+token(),null,null,"Garmin");}
        catch(Problem e){if(e.code!=401)throw e;store.clearToken();return http(G+path,"Bearer "+token(),null,null,"Garmin");}
    }
    static JSONArray array(byte[] data)throws JSONException{return new JSONArray(new String(data,UTF_8));}
    static JSONObject object(byte[] data)throws JSONException{return new JSONObject(new String(data,UTF_8));}
    JSONArray garminPage(LocalDate from,LocalDate to,int offset,int limit)throws Exception{
        return array(garminGet("/activitylist-service/activities/search/activities?start="+offset+"&limit="+limit+"&startDate="+from+"&endDate="+to));
    }
    static SyncRules.Sport garminSport(JSONObject a){
        JSONObject ty=a.optJSONObject("activityType");
        String type=ty==null?a.optString("activityTypeKey"):ty.optString("typeKey");
        return SyncRules.garminSport(type);
    }
    JSONArray garminActivities(LocalDate from,LocalDate to,int sports)throws Exception{
        JSONArray all=new JSONArray();Set<String> pages=new HashSet<>();
        for(int p=0;p<20;p++){
            JSONArray page=garminPage(from,to,p*99,99);
            if(page.length()>0&&!pages.add(page.toString()))throw new Problem("Garmin opakuje stejnou stránku aktivit.",0);
            for(int i=0;i<page.length();i++){
                JSONObject a=page.getJSONObject(i);
                String date=a.optString("startTimeLocal",a.optString("startTimeGMT",""));
                if(SyncRules.inRange(date,from,to)&&SyncRules.enabled(sports,garminSport(a)))all.put(a);
            }
            if(page.length()<99)return all;
        }
        throw new Problem("Příliš mnoho aktivit. Zvol kratší období.",0);
    }
    JSONArray intervalsList(LocalDate from,LocalDate to)throws Exception{
        return array(http(I+"/athlete/0/activities?oldest="+from+"&newest="+to+"&fields=id,type,name,source,external_id,start_date,start_date_local,distance,elapsed_time,moving_time,icu_intervals_edited,analyzed,icu_sync_error",
            intervalsAuth,null,null,"Intervals"));
    }
    JSONObject activity(String id)throws Exception{
        if(!SyncRules.validId(id))throw new Problem("Neplatné ID Intervals.",0);
        return object(http(I+"/activity/"+id,intervalsAuth,null,null,"Intervals – aktivita"));
    }
    byte[] originalFit(String gid)throws Exception{
        if(!SyncRules.validGarminId(gid))throw new Problem("Neplatné ID Garmin.",0);
        return garminGet("/download-service/files/activity/"+gid);
    }
    Fit fit(String gid)throws Exception{
        byte[] data=originalFit(gid);
        try{return new Fit(data);}
        catch(IOException|RuntimeException e){throw new Problem("FIT je poškozený nebo má nepodporovaný formát.",0);}
    }
    byte[] intervalsOriginal(String id)throws Exception{
        if(!SyncRules.validId(id))throw new Problem("Neplatné ID Intervals.",0);
        return http(I+"/activity/"+id+"/file",intervalsAuth,null,null,"Intervals – originální soubor");
    }
    JSONObject replace(String id,Fit f,boolean keep)throws Exception{
        if(!SyncRules.validId(id))throw new Problem("Neplatné ID Intervals.",0);
        String boundary=UUID.randomUUID().toString();ByteArrayOutputStream o=new ByteArrayOutputStream();
        o.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"original.fit\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(UTF_8));
        o.write(f.bytes);o.write(("\r\n--"+boundary+"--\r\n").getBytes(UTF_8));
        byte[] response=http(I+"/activity/"+id+"/file?keep_intervals="+keep+"&keep_custom_fields=true",intervalsAuth,o.toByteArray(),"multipart/form-data; boundary="+boundary,"Intervals – přenos");
        if(response.length==0)return null;
        JSONObject value=object(response);
        if(value.has("activity")){
            if(value.isNull("activity"))return null; // shodný soubor
            JSONObject activity=value.optJSONObject("activity");
            if(activity!=null)return activity;
        }
        throw new Problem("Server nevrátil potvrzení výměny FIT.",0);
    }
}

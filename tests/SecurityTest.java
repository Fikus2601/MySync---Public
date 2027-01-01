package cz.mysync.app;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class SecurityTest{
 static int n;
 static void expect(boolean v,String name){if(!v)throw new AssertionError(name);n++;System.out.println("PASS security · "+name);}
 public static void main(String[] args)throws Exception{
  String[] allowed={"https://personal.connectapi.garmin.com/personalapitoken-service/personal-api/personal-api-key/token","https://personal.connectapi.garmin.com/activitylist-service/activities/search/activities?start=0","https://personal.connectapi.garmin.com/download-service/files/activity/123","https://intervals.icu/api/v1/activity/i123/file?keep_intervals=true","https://intervals.icu:443/api/v1/athlete/0/activities"};
  for(String u:allowed)expect(NetworkRules.allowed(u),"povolený oficiální endpoint");
  String[] bad={"http://intervals.icu/api/v1/activity/i123","https://intervals.icu.example.org/api/v1/activity/i123","https://intervals.icu@evil.example/api/v1/activity/i123","https://evil.example@intervals.icu/api/v1/activity/i123","https://intervals.icu:444/api/v1/activity/i123","https://intervals.icu/api/v1/../private","https://intervals.icu/api/v1/%2e%2e/private","https://intervals.icu/activities/i123","https://personal.connectapi.garmin.com/unknown","https://intervals.icu/api/v1/activity/i123#x","file:///tmp/x","https://intervals.icu./api/v1/activity/i123"};
  for(String u:bad)expect(!NetworkRules.allowed(u),"nepovolený endpoint odmítnut");
  for(String p:new String[]{"garmin","intervals","theme","color","automatic","days","sport_run","intervals_link_target"})expect(PrivacyRules.retainOnAccountChange(p),"uživatelská volba zachována");
  for(String p:new String[]{"history","token","token_expiry","done.i1.2","verify.i1.2","audit.cache","audit.proof","verified_at","last_sync","pending","future_personal_data"})expect(!PrivacyRules.retainOnAccountChange(p),"data účtu odstraněna");
  AtomicBoolean cancel=new AtomicBoolean(false);
  ByteArrayOutputStream data=new ByteArrayOutputStream();
  ExportLimits bounded=new ExportLimits(data,4,cancel::get);
  bounded.write(new byte[]{1,2,3,4});expect(data.size()==4,"limit lze přesně dosáhnout");
  boolean limit=false;try{bounded.write(5);}catch(ExportLimits.Limit e){limit=true;}
  expect(limit&&data.size()==4,"limit zastaví další zápis");
  cancel.set(true);boolean aborted=false;try{bounded.flush();}catch(ExportLimits.Cancelled e){aborted=true;}
  expect(aborted,"zrušení exportu");
  System.out.println(n+" security checks passed");
 }
}

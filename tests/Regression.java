package cz.mysync.app;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.zip.*;

public final class Regression {
 static int n=0;
 static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
 static void value(ByteArrayOutputStream o,long v,int n){for(int i=0;i<n;i++)o.write((int)(v>>(i*8))&255);}
 static void def(ByteArrayOutputStream o,int local,int msg,int[][] fields){
  o.write(64|local);o.write(0);o.write(0);value(o,msg,2);o.write(fields.length);
  for(int[] f:fields){o.write(f[0]);o.write(f[1]);o.write(f[2]);}
 }
 static byte[] make(int sport,boolean ssl)throws Exception{return make(sport,0,600000,ssl);}
 static byte[] make(int sport,int subSport,long distance,boolean ssl)throws Exception{return makeMetrics(sport,subSport,distance,ssl,false,false);}
 static byte[] makeMetrics(int sport,int subSport,long distance,boolean ssl,boolean extra,boolean invalid)throws Exception{
  ByteArrayOutputStream d=new ByteArrayOutputStream();
  def(d,0,18,new int[][]{{2,4,0x86},{5,1,0},{6,1,0},{7,4,0x86},{8,4,0x86},{9,4,0x86},{24,1,2},{137,1,2},{222,2,0x84},{223,2,0x84}});
  d.write(0);value(d,1105876800L,4);value(d,sport,1);value(d,subSport,1);value(d,1800000,4);value(d,1795000,4);value(d,distance,4);value(d,extra&&!invalid?33:255,1);value(d,extra&&!invalid?0:255,1);value(d,ssl?1100:65535,2);value(d,ssl?320:65535,2);
  if(ssl||extra){
   def(d,1,20,new int[][]{{253,4,0x86},{146,2,0x84},{147,2,0x84},{138,1,2}});
   for(int i=0;i<3;i++){d.write(1);value(d,1105876800L+i,4);value(d,!ssl||i==1?65535:1100,2);value(d,!ssl||i==1?65535:320,2);value(d,extra&&!invalid?90:255,1);}
  }
  if(extra){def(d,2,140,new int[][]{{7,4,0x85}});d.write(2);value(d,invalid?0x7fffffff:1050000,4);}
  ByteArrayOutputStream o=new ByteArrayOutputStream();o.write(12);o.write(0x20);value(o,2200,2);value(o,d.size(),4);o.write(new byte[]{46,70,73,84});o.write(d.toByteArray());
  int c=0;for(byte b:o.toByteArray()){c^=b&255;for(int j=0;j<8;j++)c=(c&1)==0?c>>>1:(c>>>1)^0xa001;}
  value(o,c,2);return o.toByteArray();
 }
 static byte[] zip(byte[] raw)throws Exception{
  ByteArrayOutputStream o=new ByteArrayOutputStream();
  try(ZipOutputStream z=new ZipOutputStream(o)){z.putNextEntry(new ZipEntry("original.fit"));z.write(raw);z.closeEntry();}
  return o.toByteArray();
 }
 static void bad(byte[] bytes,String name)throws Exception{boolean rejected=false;try{new Fit(bytes);}catch(IOException|RuntimeException e){rejected=true;}expect(rejected,name);}
 public static void main(String[] args)throws Exception{
  byte[] raw=make(1,true);Fit f=new Fit(raw);
  expect(java.util.Arrays.equals(f.bytes,raw),"originální FIT bez změny");
  expect(java.util.Arrays.equals(new Fit(zip(raw)).bytes,raw),"Garmin ZIP rozbalen beze změny");
  byte[] noMetrics=make(1,false);
  expect(java.util.Arrays.equals(new Fit(noMetrics).bytes,noMetrics),"běh bez HRM 600");
  expect(new Fit(make(2,false)).group==SyncRules.Sport.CYCLE,"cyklistika přijata");
  expect(new Fit(make(21,28,600000,false)).group==SyncRules.Sport.CYCLE,"elektrokolo přijato");
  expect(new Fit(make(4,6,0,false)).group==SyncRules.Sport.CYCLE,"FIT indoor cycling");
  expect(new Fit(make(5,17,250000,false)).group==SyncRules.Sport.SWIM,"bazén");
  expect(new Fit(make(5,18,150000,false)).group==SyncRules.Sport.SWIM,"otevřená voda");
  expect(new Fit(make(10,20,0xffffffffL,false)).group==SyncRules.Sport.STRENGTH,"silový trénink bez vzdálenosti");
  bad(make(10,26,0,false),"cardio odmítnuto");
  bad(make(22,false),"motocykl odmítnut");
  bad(make(18,false),"multisport odmítnut");
  byte[] corrupt=raw.clone();corrupt[20]^=1;bad(corrupt,"změněné CRC");
  bad(java.util.Arrays.copyOf(raw,raw.length-2),"neúplný FIT");
  String time="2025-01-15T12:00:00Z";
  SyncRules.Sport run=SyncRules.Sport.RUN,cycle=SyncRules.Sport.CYCLE,swim=SyncRules.Sport.SWIM,strength=SyncRules.Sport.STRENGTH;
  expect(SyncRules.match(f,run,time,6000.0,1800,1795),"čas, doba a vzdálenost shodné");
  expect(SyncRules.match(f,run,"2025-01-15T12:00:00",6000.0,1800,1795),"čas Intervals bez Z");
  expect(!SyncRules.match(f,run,"2025-01-15T12:01:00Z",6000.0,1800,1795),"cizí čas odmítnut");
  expect(!SyncRules.match(f,run,time,6400,1800,1795),"cizí vzdálenost odmítnuta");
  expect(!SyncRules.match(f,run,time,Double.NaN,1800,1795),"chybějící vzdálenost běhu odmítnuta");
  expect(!SyncRules.match(f,cycle,time,6000.0,1800,1795),"cizí sport odmítnut");
  expect(!SyncRules.match(f,run,time,6000.0,1900,1795),"nesouhlasná doba bez fallbacku");
  expect(SyncRules.match(f,run,time,6000.0,Double.NaN,1795),"timer fallback při chybějící elapsed");
  expect(!SyncRules.match(f,run,time,6000.0,Double.NaN,Double.NaN),"chybějící doba odmítnuta");
  Fit indoor=new Fit(make(2,6,0,false)),weights=new Fit(make(10,20,0xffffffffL,false)),pool=new Fit(make(5,17,250000,false));
  expect(SyncRules.match(indoor,cycle,time,0,1800,1795),"indoor jízda s nulovou vzdáleností");
  expect(SyncRules.match(indoor,cycle,time,15000,1800,1795),"indoor jízda s vypočtenou vzdáleností");
  expect(SyncRules.match(weights,strength,time,Double.NaN,1800,1795),"silový trénink bez vzdálenosti");
  expect(!SyncRules.match(weights,strength,time,Double.NaN,2000,1795),"silový trénink se špatnou dobou odmítnut");
  expect(SyncRules.match(pool,swim,time,2500,1800,1795),"plavání se shodnou vzdáleností");
  expect(!SyncRules.match(pool,swim,time,2200,1800,1795),"plavání s odlišnou vzdáleností odmítnuto");
  // Session elapsed and time stream differ by 9s; match only with corroborated pool timeline.
  pool.firstRecord=pool.start+2;pool.lastRecord=pool.firstRecord+1791;
  String first=Instant.ofEpochSecond(pool.firstRecord).toString();
  expect(SyncRules.match(pool,swim,first,2500,1791,1500),"bazén: délka časového záznamu místo delší session");
  expect(!SyncRules.match(pool,swim,first,2425,1791,1500),"bazén: nesprávná vzdálenost i při shodě záznamu");
  expect(!SyncRules.match(pool,swim,first,2500,1750,1500),"bazén: nesprávná délka záznamu");
  expect(!SyncRules.match(pool,swim,"2025-01-15T12:01:00Z",2500,1791,1500),"bazén: cizí start");
  Fit open=new Fit(make(5,18,250000,false));open.firstRecord=pool.firstRecord;open.lastRecord=pool.lastRecord;
  expect(!SyncRules.match(open,swim,first,2500,1791,1500),"otevřená voda: zachováno původní přísné pravidlo");
  expect(SyncRules.mismatch(pool,swim,first,2425,1791,1500).startsWith("Vzdálenost"),"diagnostika vzdálenosti");
  expect(SyncRules.mismatch(pool,swim,first,2500,1750,1500).startsWith("Doba trvání"),"diagnostika délky");
  expect(SyncRules.mismatch(pool,run,first,2500,1791,1500).startsWith("Typ sportu"),"diagnostika sportu");
  expect(SyncRules.garminSport("trail_running")==run&&SyncRules.garminSport("treadmill_running")==run&&SyncRules.intervalsSport("VirtualRun")==run,"běžecké typy");
  for(String ty:new String[]{"cycling","road_biking","mountain_biking","indoor_cycling","gravel_cycling","e_bike_mountain","virtual_ride","hand_cycling"})expect(SyncRules.garminSport(ty)==cycle,"Garmin "+ty);
  for(String ty:new String[]{"Ride","VirtualRide","MountainBikeRide","GravelRide","EBikeRide","EMountainBikeRide","Handcycle","Velomobile"})expect(SyncRules.intervalsSport(ty)==cycle,"Intervals "+ty);
  expect(SyncRules.garminSport("lap_swimming")==swim&&SyncRules.garminSport("open_water_swimming")==swim&&SyncRules.intervalsSport("Swim")==swim&&SyncRules.intervalsSport("OpenWaterSwim")==swim,"typy plavání");
  expect(SyncRules.garminSport("strength_training")==strength&&SyncRules.intervalsSport("WeightTraining")==strength,"typy silového tréninku");
  expect(SyncRules.garminSport("motorcycling")==null&&SyncRules.garminSport("hiking")==null&&SyncRules.intervalsSport("Hike")==null&&SyncRules.intervalsSport("Workout")==null,"jiné sporty ignorovány");
  SyncRules.Sport walk=SyncRules.Sport.WALK;
  expect(SyncRules.garminSport("walking")==walk&&SyncRules.garminSport("indoor_walking")==walk&&SyncRules.intervalsSport("Walk")==walk,"typy chůze");
  Fit walking=new Fit(make(11,0,600000,false));
  expect(walking.group==walk&&SyncRules.match(walking,walk,time,6000,1800,1795),"FIT chůze a bezpečná shoda");
  expect(!SyncRules.match(walking,run,time,6000,1800,1795)&&!SyncRules.match(walking,walk,time,4000,1800,1795),"chůze: ochrana před přepisem jiného sportu a vzdálenosti");
  expect(!SyncRules.enabled(SyncRules.DEFAULT_SPORTS,walk)&&SyncRules.enabled(AuditRules.ALL_SPORTS,walk),"chůze výchozí vypnutá, dostupná pro čtení");
  int defaults=SyncRules.DEFAULT_SPORTS;
  expect(SyncRules.enabled(defaults,run)&&!SyncRules.enabled(defaults,cycle)&&!SyncRules.enabled(defaults,swim)&&!SyncRules.enabled(defaults,strength),"výchozí pouze běh");
  expect(SyncRules.enabled(14,cycle)&&SyncRules.enabled(14,swim)&&SyncRules.enabled(14,strength)&&!SyncRules.enabled(14,run),"nezávislé volby sportů");
  expect(!SyncRules.enabled(0,run)&&!SyncRules.enabled(0,cycle)&&!SyncRules.enabled(0,swim)&&!SyncRules.enabled(0,strength),"všechny sporty vypnuté");
  expect(!SyncRules.enabled(15,null),"neznámý sport nikdy nezvolen");
  expect(SyncRules.validId("i100000001")&&!SyncRules.validId("../file"),"ID Intervals validace");
  expect(SyncRules.validGarminId("10000000001")&&!SyncRules.validGarminId("abc/0"),"ID Garmin validace");
  expect(SyncRules.canSkip(true,false)&&!SyncRules.canSkip(true,true)&&!SyncRules.canSkip(false,false),"deduplikace a ruční opakování");
  expect(SyncRules.inRange("2025-01-15T13:00:00",LocalDate.of(2025,1,12),LocalDate.of(2025,1,18)),"období včetně místního data");
  expect(!SyncRules.inRange("2025-01-11T13:00:00",LocalDate.of(2025,1,12),LocalDate.of(2025,1,18)),"mimo období");
  for(int sp:new int[]{1,2,5,10}){
    for(boolean invalid:new boolean[]{false,true}){
      byte[] original=makeMetrics(sp,sp==10?20:0,600000,true,true,invalid);
      Fit parsed=new Fit(original);
      expect(java.util.Arrays.equals(original,parsed.bytes),"neporušené metriky FIT sport "+sp+" sentinel "+invalid);
    }
  }
  expect(LinkRules.home(true).equals("https://connect.garmin.com/modern/"),"Garmin domovská stránka");
  expect(LinkRules.home(false).equals("https://intervals.icu/"),"Intervals domovská stránka");
  expect(LinkRules.activity(true,"10000000001").equals("https://connect.garmin.com/modern/activity/10000000001"),"Garmin detail");
  expect(LinkRules.activity(false,"i100000002").equals("https://intervals.icu/activities/i100000002"),"Intervals detail");
  expect(LinkRules.activity(false,"../settings")==null&&LinkRules.activity(true,"123?key=abc")==null&&LinkRules.activity(true,null)==null,"neplatná ID nejsou odkazy");
  expect(LinkRules.subintervalsActivity("i100000002").equals("subintervals://activity/i100000002"),"nativní detail Subintervals podle APK 1.22.0");
  expect(LinkRules.subintervalsActivity("i1").equals("subintervals://activity/i1"),"nativní detail s krátkým ID");
  expect(LinkRules.subintervalsActivity(null)==null&&LinkRules.subintervalsActivity("")==null,"chybějící ID nepřechází do aplikace");
  expect(LinkRules.subintervalsActivity("i1?redirect=abc")==null&&LinkRules.subintervalsActivity("../settings")==null,"neplatná ID nejsou nativní odkazy");
  expect(LinkRules.GARMIN.equals("com.garmin.android.apps.connectmobile"),"Garmin Connect zachován");
  expect(LinkRules.IntervalsTarget.fromKey(null)==LinkRules.IntervalsTarget.SUBINTERVALS_APP&&LinkRules.IntervalsTarget.fromKey("")==LinkRules.IntervalsTarget.SUBINTERVALS_APP&&LinkRules.IntervalsTarget.fromKey("unknown")==LinkRules.IntervalsTarget.SUBINTERVALS_APP,"výchozí volba Subintervals a odolnost proti neznámé hodnotě");
  for(LinkRules.IntervalsTarget t:LinkRules.IntervalsTarget.values())
    expect(LinkRules.IntervalsTarget.fromKey(t.key)==t,"uložená volba "+t.label);
  for(LinkRules.IntervalsTarget t:LinkRules.IntervalsTarget.values()){
    for(boolean detail:new boolean[]{false,true}){
      for(boolean appAvailable:new boolean[]{false,true}){
        java.util.List<String> calls=new java.util.ArrayList<>();
        LinkRules.Opener route=new LinkRules.Opener(){
          public boolean app(String pkg,String url){calls.add("app:"+pkg+":"+url);return appAvailable;}
          public boolean web(String url){calls.add("web:"+url);return true;}
        };
        String id=detail?"i100000002":null;
        String web=detail?"https://intervals.icu/activities/i100000002":"https://intervals.icu/";
        boolean ok=LinkRules.openIntervals(t,detail,id,route);
        java.util.List<String> expected=new java.util.ArrayList<>();
        switch(t){
          case SUBINTERVALS_APP:
            expected.add("app:"+LinkRules.SUBINTERVALS+":"+(detail?"subintervals://activity/i100000002":null));
            if(!appAvailable)expected.add("web:"+web);
            break;
          case INTERVALS_APP:
            if(!detail)expected.add("app:"+LinkRules.INTERVALS+":null");
            if(detail||!appAvailable)expected.add("web:"+web);
            break;
          case WEB:
            expected.add("web:"+web);
            break;
        }
        expect(ok&&calls.equals(expected),"volba "+t.key+", "+(detail?"detail":"domů")+", aplikace "+(appAvailable?"dostupná":"nedostupná")+" → správný cíl bez jiné sportovní aplikace");
      }
    }
  }
  LinkRules.Opener noTarget=new LinkRules.Opener(){
    public boolean app(String pkg,String url){return false;}
    public boolean web(String url){return false;}
  };
  for(LinkRules.IntervalsTarget t:LinkRules.IntervalsTarget.values())
    for(boolean detail:new boolean[]{false,true})
      expect(!LinkRules.openIntervals(t,detail,detail?"i1":null,noTarget),"nedostupný cíl i web: "+t.key+", "+(detail?"detail":"domů"));
  LinkRules.Opener officialDetail=new LinkRules.Opener(){
    public boolean app(String pkg,String url){throw new AssertionError("detail nesmí otevřít úvodní stránku aplikace Intervals.icu");}
    public boolean web(String url){return url.equals("https://intervals.icu/activities/i1");}
  };
  expect(LinkRules.openIntervals(LinkRules.IntervalsTarget.INTERVALS_APP,true,"i1",officialDetail),"oficiální Intervals detail vždy přímo v prohlížeči");
  expect(LinkRules.openIntervals(null,true,"i1",new LinkRules.Opener(){
    public boolean app(String pkg,String url){return pkg.equals(LinkRules.SUBINTERVALS)&&"subintervals://activity/i1".equals(url);}
    public boolean web(String url){throw new AssertionError("výchozí volba nemá přejít na web při funkčním nativním odkazu");}
  }),"null volba zachová Subintervals jako výchozí");
  LinkRules.Opener never=new LinkRules.Opener(){
    public boolean app(String pkg,String url){throw new AssertionError("neplatné ID");}
    public boolean web(String url){throw new AssertionError("neplatné ID");}
  };
  for(LinkRules.IntervalsTarget t:LinkRules.IntervalsTarget.values())
    expect(!LinkRules.openIntervals(t,true,null,never)&&!LinkRules.openIntervals(t,true,"../settings",never),"neplatné ID nic neotevře: "+t.key);
  expect(LinkRules.browserCandidate("com.android.chrome",true,false)&&LinkRules.browserCandidate("org.mozilla.firefox",false,true),"obecný prohlížeč nebo kategorie APP_BROWSER");
  expect(!LinkRules.browserCandidate(LinkRules.SUBINTERVALS,true,true)&&!LinkRules.browserCandidate(LinkRules.INTERVALS,true,true)&&!LinkRules.browserCandidate(LinkRules.GARMIN,true,true),"sportovní aplikace nejsou kandidátem webu");
  expect(!LinkRules.browserCandidate("android",true,true)&&!LinkRules.browserCandidate("com.example.deep_link_only",false,false)&&!LinkRules.browserCandidate(null,true,true),"dialog a specializované handlery nejsou prohlížeče");
  expect(VerifyRules.legacyStatus(VerifyRules.LEGACY_VERIFIED,"FIT přenesen · data").equals(VerifyRules.VERIFIED),"migrace úspěchu");
  expect(VerifyRules.legacyStatus(VerifyRules.LEGACY_VERIFIED,"FIT již aktuální · data").equals(VerifyRules.CURRENT),"migrace shodného FIT");
  expect(VerifyRules.legacyDetail(VerifyRules.LEGACY_VERIFIED,"FIT přenesen · data",true).equals(VerifyRules.DONE_MSG),"migrace odstraní staré hodnoty");
  expect(VerifyRules.legacyDetail(VerifyRules.VERIFIED,"data",false).contains("dřívější verze"),"starší přenos se nevydává za ověřený");
  expect(VerifyRules.legacyDetail(VerifyRules.ERROR,"některé metriky chybí",true).equals("Dřívější kontrola zpracování nebyla potvrzena."),"odstranění staré diagnostiky metrik");
  expect(VerifyRules.legacyDetail("Chyba","Typ sportu nesouhlasí",false).equals("Typ sportu nesouhlasí"),"zachována chyba přenosu");
  long before=VerifyRules.timestamp("2025-01-15T14:00:00.000+00:00"),now=VerifyRules.timestamp("2025-01-18T12:00:00.000Z");
  expect(before>0&&now>before&&VerifyRules.timestamp("2025-01-18T12:00:00.000")==now,"formáty analyzed");
  expect(VerifyRules.timestamp("null")==0&&VerifyRules.timestamp("bad")==0,"chybějící a neplatný analyzed");
  expect(!VerifyRules.analyzed(before,before,now,false),"stará analýza po výměně není potvrzení");
  expect(!VerifyRules.analyzed(before,0,now,false),"null analyzed není potvrzení");
  expect(VerifyRules.analyzed(before,now,now,false),"nová analýza potvrzena");
  expect(VerifyRules.analyzed(before,before,now,true),"shodný FIT nepotřebuje novou analýzu");
  expect(!VerifyRules.analyzed(0,before,now,false)&&VerifyRules.analyzed(0,now,now,false),"bez baseline vyžadována aktuální analýza");
  expect(VerifyRules.state(true,false,false,now,now).equals(VerifyRules.VERIFIED),"potvrzená nová analýza");
  expect(VerifyRules.state(true,true,false,now,now).equals(VerifyRules.CURRENT),"potvrzená analýza shodného souboru");
  expect(VerifyRules.state(false,false,false,now,now).equals(VerifyRules.WAITING),"přenos bez nové analýzy čeká");
  expect(VerifyRules.state(false,true,false,now,now).equals(VerifyRules.WAITING),"shodný FIT bez analýzy čeká");
  expect(VerifyRules.state(false,false,false,now,now+VerifyRules.DEADLINE).equals(VerifyRules.ERROR),"po limitu chyba ověření");
  expect(VerifyRules.state(true,false,true,now,now).equals(VerifyRules.ERROR),"explicitní serverová chyba");
  expect(VerifyRules.state(true,false,false,now,now+VerifyRules.DEADLINE).equals(VerifyRules.VERIFIED),"po offline lze dodatečně potvrdit");
  expect(VerifyRules.success(VerifyRules.CURRENT)&&VerifyRules.success(VerifyRules.VERIFIED)&&!VerifyRules.success(VerifyRules.WAITING),"oba koncové úspěšné stavy");
  expect(!VerifyRules.due(VerifyRules.WAITING,now+1000,now,false)&&VerifyRules.due(VerifyRules.WAITING,now,now,false),"kontrola respektuje backoff");
  expect(!VerifyRules.due(VerifyRules.ERROR,0,now,false)&&VerifyRules.due(VerifyRules.ERROR,now+1000,now,true),"chyby se ověřují ručně");
  expect(!VerifyRules.due(VerifyRules.VERIFIED,0,now,true)&&!VerifyRules.due(VerifyRules.CURRENT,0,now,true),"ověřené aktivity se znovu nekontrolují");
  expect(VerifyRules.nextCheck(now,1)==now+60000&&VerifyRules.nextCheck(now,50)==now+3600000,"omezený odstup kontrol");
  // Independent completeness reconciliation of the two server lists.
  long checked=now;
  AuditRules.Source ga=new AuditRules.Source("101","","Běh","2025-01-18T10:25",run,8000,2400,0,false,false);
  AuditRules.Source gb=new AuditRules.Source("102","","Kolo","2025-01-18T09:00",cycle,15000,2700,0,false,false);
  AuditRules.Source gc=new AuditRules.Source("103","","Ruční","2025-01-18T08:00",run,1000,600,0,false,true);
  AuditRules.Source ia=new AuditRules.Source("101","i11","Běh","2025-01-18T10:25",run,8000,2400,now,false,false);
  AuditRules.Source io=new AuditRules.Source("104","i14","Pouze Intervals","2025-01-18T07:00",swim,2500,3350,now,false,false);
  java.util.List<AuditRules.Source> garmin=new java.util.ArrayList<>(java.util.Arrays.asList(ga,gb,gc,ga));
  java.util.List<AuditRules.Source> intervals=new java.util.ArrayList<>(java.util.Arrays.asList(ia,ia,io));
  java.util.List<AuditRules.Row> audit=AuditRules.reconcile(garmin,intervals,checked);
  expect(audit.size()==3,"unikátní Garmin aktivity; ruční záznam vyřazen; Intervals samostatně");
  AuditRules.Row ar=audit.get(0),br=audit.get(1),or=audit.get(2);
  expect(ar.source.gid.equals("101")&&ar.id.equals("i11")&&ar.matches==1&&ar.garmin&&ar.sportMatch,"párování přes Garmin ID; opakovaný stejný výsledek není duplicita");
  expect(br.matches==0&&br.garmin&&AuditRules.status(br,0,"",false)==AuditRules.Status.MISSING,"chybějící import");
  expect(!or.garmin&&AuditRules.status(or,now,"",false)==AuditRules.Status.ONLY_INTERVALS,"pouze Intervals není ověřený Garmin");
  expect(AuditRules.status(ar,0,"",false)==AuditRules.Status.UNVERIFIED,"samotná analýza serveru není potvrzení originálu");
  expect(AuditRules.status(ar,now-1,"",false)==AuditRules.Status.VERIFIED,"historický potvrzený přenos a analýza");
  expect(AuditRules.status(ar,now,VerifyRules.WAITING,false)==AuditRules.Status.WAITING,"čekající tiket má přednost před starším potvrzením");
  expect(AuditRules.status(ar,now,VerifyRules.ERROR,false)==AuditRules.Status.ERROR,"chybový tiket");
  expect(AuditRules.status(ar,now,"",true)==AuditRules.Status.ERROR,"poslední přenos selhal");
  expect(ar.canSync(1)&&!ar.canSync(2)&&!br.canSync(15)&&!or.canSync(15),"ruční přenos jen jednoznačná shoda a povolený sport");
  AuditRules.Row legacy=new AuditRules.Row(ga,true,1,"i11",true,0,false,now);
  expect(AuditRules.status(legacy,now-1,"",false)==AuditRules.Status.UNVERIFIED,"starší potvrzení bez aktuální analýzy není automaticky hotovo");
  expect(AuditRules.status(legacy,now+1,"",false)==AuditRules.Status.VERIFIED,"nově potvrzená analýza po načtení seznamu");
  AuditRules.Row serverError=new AuditRules.Row(ga,true,1,"i11",true,now,true,now);
  expect(AuditRules.status(serverError,now-1,"",false)==AuditRules.Status.ERROR,"serverová chyba není zelený stav");
  expect(AuditRules.status(serverError,now+1,"",false)==AuditRules.Status.VERIFIED,"nové potvrzení přebíjí starý stav serveru");
  intervals.add(new AuditRules.Source("101","i12","Duplicitní","2025-01-18T10:25",run,8000,2400,now,false,false));
  AuditRules.Row duplicate=AuditRules.reconcile(garmin,intervals,checked).get(0);
  expect(duplicate.matches==2&&duplicate.id.isEmpty()&&!duplicate.canSync(15)&&AuditRules.status(duplicate,now,"",false)==AuditRules.Status.ERROR,"dvě různá Intervals ID – blok přenosu");
  intervals.clear();intervals.add(new AuditRules.Source("101","i11","Nesouhlas","2025-01-18T10:25",cycle,8000,2400,now,false,false));
  AuditRules.Row mismatch=AuditRules.reconcile(garmin,intervals,checked).get(0);
  expect(!mismatch.sportMatch&&!mismatch.canSync(15)&&AuditRules.status(mismatch,now,"",false)==AuditRules.Status.ERROR,"nesouhlas sportu");
  expect(AuditRules.singleTarget(ar,audit,1)==ar,"ruční výběr najde pouze přesnou dvojici ID a sport");
  expect(AuditRules.singleTarget(ar,java.util.Arrays.asList(br,or),15)==null,"ruční výběr nesmí sáhnout na jinou aktivitu");
  expect(AuditRules.singleTarget(ar,java.util.Arrays.asList(duplicate),15)==null,"ruční výběr odmítne novou duplicitu");
  expect(AuditRules.singleTarget(ar,java.util.Arrays.asList(mismatch),15)==null,"ruční výběr odmítne nově rozdílný sport");
  expect(AuditRules.singleTarget(ar,audit,2)==null,"ruční výběr odmítne vypnutý sport");
  AuditRules.Counts counts=new AuditRules.Counts();
  expect(counts.percent()==-1,"prázdný přehled není 100 procent");
  counts.add(ar,AuditRules.Status.VERIFIED);counts.add(br,AuditRules.Status.MISSING);counts.add(or,AuditRules.Status.ONLY_INTERVALS);
  expect(counts.garmin==2&&counts.intervals==1&&counts.verified==1&&counts.missing==1&&counts.onlyIntervals==1&&counts.percent()==50,"denominátor pouze Garmin aktivity");
  counts.add(legacy,AuditRules.Status.UNVERIFIED);counts.add(ar,AuditRules.Status.WAITING);counts.add(duplicate,AuditRules.Status.ERROR);
  expect(counts.garmin==5&&counts.verified==1&&counts.intervals==4&&counts.unverified==1&&counts.waiting==1&&counts.error==1&&counts.percent()==20,"stavy se navzájem vylučují");
  expect(SyncRules.enabled(AuditRules.ALL_SPORTS,run)&&SyncRules.enabled(AuditRules.ALL_SPORTS,cycle)&&SyncRules.enabled(AuditRules.ALL_SPORTS,swim)&&SyncRules.enabled(AuditRules.ALL_SPORTS,strength),"read-only kontrola všech podporovaných sportů");
  // Optional local files: generic preservation checks; never print private IDs or metrics.
  for(String arg:args){
    byte[] original=Files.readAllBytes(Paths.get(arg));
    Fit actual=new Fit(original);
    if(arg.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")){
      try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(original))){
        zip.getNextEntry();expect(java.util.Arrays.equals(actual.bytes,Fit.read(zip)),"lokální ZIP rozbalen byte-for-byte");
      }
    }else expect(java.util.Arrays.equals(actual.bytes,original),"lokální FIT beze změny");
  }
  System.out.println(n+" checks passed");
 }
}

package cz.mysync.app;
import java.io.*;
import java.nio.file.*;
public final class CadenceLockTest {
    static int n;
    static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS cadence · "+name);}
    static CadenceLock.Result result(CadenceLock x){return x.result(SyncRules.Sport.WALK,true,true);}
    static byte[] walking(boolean split,boolean doubled)throws Exception{
        ByteArrayOutputStream d=new ByteArrayOutputStream();
        FitExplorerTest.d(d,0,20,new int[][]{{253,4,0x86},{3,1,2},{4,1,2},{53,1,2}});
        for(int i=0;i<181;i++){
            int cad=55+(i/15)%10;
            d.write(0);Regression.value(d,1000+i+(split&&i>=90?30:0),4);
            Regression.value(d,doubled?2*cad+1:cad+1,1);Regression.value(d,cad,1);Regression.value(d,64,1);
        }
        FitExplorerTest.d(d,1,18,new int[][]{{5,1,0},{6,1,0}});
        d.write(1);d.write(11);d.write(0);
        return FitExplorerTest.wrap(d,true);
    }
    static byte[] walkingContext()throws Exception{
        ByteArrayOutputStream d=new ByteArrayOutputStream();
        FitExplorerTest.d(d,0,20,new int[][]{{253,4,0x86},{3,1,2},{4,1,2},{73,4,0x86},{78,4,0x86}});
        for(int i=0;i<241;i++){
            d.write(0);Regression.value(d,1000+i,4);Regression.value(d,i<40||i>=200?75:54,1);
            Regression.value(d,54,1);Regression.value(d,1400,4);Regression.value(d,4000-(i/4),4);
        }
        FitExplorerTest.d(d,1,18,new int[][]{{5,1,0},{6,1,0}});
        d.write(1);d.write(11);d.write(0);
        return FitExplorerTest.wrap(d,true);
    }
    public static void main(String[] args)throws Exception{
        CadenceLock x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<181;i++){double cad=55+(i/10)%10;x.sample(i,cad*2+1,cad);}
        CadenceLock.Result r=result(x);
        expect(r.adequate&&!r.high()&&r.segments.isEmpty()&&r.unconfirmed==1,"walking full cadence agreement alone (even high correlation) not a warning");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<181;i++)x.sample(i,110,110);
        r=result(x);expect(r.segments.isEmpty()&&!r.high()&&r.unconfirmed==1,"constant equality not a warning without context");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<181;i++)x.sample(i,90+(i%9),55+(i%3));
        r=result(x);expect(r.adequate&&r.segments.isEmpty(),"unrelated walking heart rate");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<100;i++)x.sample(i,100,i<30?100:75);
        expect(result(x).segments.isEmpty(),"short accidental equality ignored");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<120;i++)x.sample(i+(i>=60?100:0),120,60);
        expect(result(x).segments.isEmpty(),"long missing interval cannot masquerade as continuous lock");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<181;i++)x.sample(i,255,60);
        expect(!result(x).adequate,"invalid heart-rate sentinel rejected");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<181;i++)x.sample(i,120,0);
        expect(!result(x).adequate,"zero cadence rejected");
        x=new CadenceLock(SyncRules.Sport.CYCLE);for(int i=0;i<181;i++){double cad=75+(i/15)%12;x.sample(i,cad,cad);}
        r=x.result(SyncRules.Sport.CYCLE,true,true);
        expect(!r.high()&&r.factor==1&&!r.segments.isEmpty(),"cycling dynamic agreement alone is only moderate");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<181;i++)x.sample(i,120,60);
        expect(!x.result(SyncRules.Sport.WALK,false,true).supported,"multisport not analyzed as walking");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<181;i++)x.sample(i,120,60);
        expect(!x.result(SyncRules.Sport.WALK,true,false).adequate,"corrupt file no reliable conclusion");
        x=new CadenceLock(SyncRules.Sport.WALK);for(int i=0;i<5000;i++)x.sample(i,100,60);
        expect(result(x).points.size()<=CadenceLock.MAX_POINTS,"chart memory bounded");
        FitProfile profile=FitProfile.read(Files.newInputStream(Paths.get("app/src/main/res/raw/fit_fields.tsv")));
        FitExplorer.Report fit=FitExplorer.read(walking(false,true),profile);
        expect(fit.cadenceLock.supported&&!fit.cadenceLock.high()&&fit.cadenceLock.factor==2&&fit.cadenceLock.unconfirmed==1,"FIT integration: session sport after records, full cadence is not enough");
        fit=FitExplorer.read(walking(true,true),profile);
        expect(fit.cadenceLock.adequate&&fit.cadenceLock.unconfirmed==2&&fit.cadenceLock.segments.isEmpty(),"FIT integration: gap separates two shorter episodes");
        expect(fit.get(20,3).valid==181&&fit.get(20,4).valid==181,"raw metrics preserved");

        // Synthetic walking scenario: plausible uphill HR vs sudden half-cadence plateau, then recovery.
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<601;i++){
            double cad=54+i%3*0.25;
            double hr=i<200?108+(i%3)*0.25:i<260?74:i<440?cad+0.5:74;
            x.sample(i,hr,cad,1.4,i<200?300+i*.1:320-(i-200)*.07);
        }
        r=result(x);
        expect(r.segments.size()==1&&r.factor==1&&r.high(),"walking half cadence + both abrupt transitions, no full-cadence warning");
        expect(r.segments.get(0).start==260&&r.segments.get(0).end==439,"precise half cadence episode");
        expect(r.segments.get(0).entry&&r.segments.get(0).exit&&r.segments.get(0).stableSpeed&&r.segments.get(0).terrainChecked,"stable speed and terrain independently checked");
        // Low real HR cannot be inferred false solely because it matches a stable cadence.
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<300;i++)x.sample(i,54,54,1.3,300-i*.04);
        expect(result(x).segments.isEmpty(),"steady low walking HR with no transition stays unconfirmed");
        // HR changes with speed or incline: do not claim independent cadence-lock evidence.
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<240;i++)x.sample(i,i<50?75:54,54,i<50?1.9:1.0,300-i*.04);
        expect(result(x).segments.isEmpty(),"speed change explains HR change");
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<240;i++)x.sample(i,i<50?75:54,54,1.4,i<50?300+i*.14:307-(i-50)*.14);
        expect(result(x).segments.isEmpty(),"grade change explains HR change");
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<240;i++)x.sample(i,i<50?75:54,54);
        r=result(x);expect(r.segments.size()==1&&!r.high()&&!r.segments.get(0).stableSpeed,"missing speed and grade reduce confidence");
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<240;i++)x.sample(i+(i>=50?100:0),i<50?75:54,54,1.4,300);
        expect(result(x).segments.isEmpty(),"transition cannot cross recording gap");
        x=new CadenceLock(SyncRules.Sport.WALK);
        for(int i=0;i<420;i++){
            double hr=i<40?74:i<140?54:i<160?60:i<280?54:60;
            x.sample(i,hr,54,1.4,300);
        }
        r=result(x);expect(r.segments.size()==2&&r.segments.stream().anyMatch(a->a.repeated),"repeated half-cadence episode within same movement context");
        x=new CadenceLock(SyncRules.Sport.RUN);
        for(int i=0;i<240;i++){
            double cad=80+(i/15)%8;
            x.sample(i,i<40?130:cad*2,cad,3,300);
        }
        r=x.result(SyncRules.Sport.RUN,true,true);
        expect(r.factor==2&&!r.segments.isEmpty(),"running full cadence still checked");
        fit=FitExplorer.read(walkingContext(),profile);
        expect(fit.cadenceLock.high()&&fit.cadenceLock.factor==1&&fit.cadenceLock.segments.get(0).terrainChecked,"FIT enhanced speed and altitude supply contextual evidence");
        System.out.println("Cadence checks passed: "+n);
    }
}

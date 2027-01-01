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
    public static void main(String[] args)throws Exception{
        CadenceLock x=new CadenceLock();
        for(int i=0;i<181;i++){double cad=55+(i/10)%10;x.sample(i,cad*2+1,cad);}
        CadenceLock.Result r=result(x);
        expect(r.adequate&&r.high()&&r.factor==2&&r.suspectSeconds>=175,"walking doubled cadence lock");
        expect(r.segments.get(0).start==0&&r.segments.get(0).end==180,"correct time segment");
        x=new CadenceLock();for(int i=0;i<181;i++)x.sample(i,110,110);
        r=result(x);expect(!r.segments.isEmpty()&&!r.high(),"constant equality not high-confidence");
        x=new CadenceLock();for(int i=0;i<181;i++)x.sample(i,90+(i%9),55+(i%3));
        r=result(x);expect(r.adequate&&r.segments.isEmpty(),"unrelated walking heart rate");
        x=new CadenceLock();for(int i=0;i<100;i++)x.sample(i,100,i<30?100:75);
        expect(result(x).segments.isEmpty(),"short accidental equality ignored");
        x=new CadenceLock();for(int i=0;i<120;i++)x.sample(i+(i>=60?100:0),120,60);
        expect(result(x).segments.isEmpty(),"long missing interval cannot masquerade as continuous lock");
        x=new CadenceLock();for(int i=0;i<181;i++)x.sample(i,255,60);
        expect(!result(x).adequate,"invalid heart-rate sentinel rejected");
        x=new CadenceLock();for(int i=0;i<181;i++)x.sample(i,120,0);
        expect(!result(x).adequate,"zero cadence rejected");
        x=new CadenceLock();for(int i=0;i<181;i++){double cad=75+(i/15)%12;x.sample(i,cad,cad);}
        r=x.result(SyncRules.Sport.CYCLE,true,true);
        expect(r.high()&&r.factor==1,"cycling direct cadence lock");
        x=new CadenceLock();for(int i=0;i<181;i++)x.sample(i,120,60);
        expect(!x.result(SyncRules.Sport.WALK,false,true).supported,"multisport not analyzed as walking");
        x=new CadenceLock();for(int i=0;i<181;i++)x.sample(i,120,60);
        expect(!x.result(SyncRules.Sport.WALK,true,false).adequate,"corrupt file no reliable conclusion");
        x=new CadenceLock();for(int i=0;i<5000;i++)x.sample(i,100,60);
        expect(result(x).points.size()<=CadenceLock.MAX_POINTS,"chart memory bounded");
        FitProfile profile=FitProfile.read(Files.newInputStream(Paths.get("app/src/main/res/raw/fit_fields.tsv")));
        FitExplorer.Report fit=FitExplorer.read(walking(false,true),profile);
        expect(fit.cadenceLock.supported&&fit.cadenceLock.high()&&fit.cadenceLock.factor==2,"FIT integration: session sport after records, fractional cadence");
        fit=FitExplorer.read(walking(true,true),profile);
        expect(fit.cadenceLock.adequate&&fit.cadenceLock.segments.size()==2&&!fit.cadenceLock.high(),"FIT integration: gap separates two shorter episodes");
        expect(fit.get(20,3).valid==181&&fit.get(20,4).valid==181,"raw metrics preserved");
        System.out.println("Cadence checks passed: "+n);
    }
}

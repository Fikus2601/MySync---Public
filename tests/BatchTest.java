package cz.mysync.app;
import java.io.*;
import java.util.zip.GZIPOutputStream;
public final class BatchTest {
    static int n;
    static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
    static byte[] gzip(byte[] bytes)throws IOException{
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        try(GZIPOutputStream z=new GZIPOutputStream(o)){z.write(bytes);}
        return o.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        byte[] raw=Regression.make(1,true),other=Regression.make(1,false);
        Fit garmin=new Fit(Regression.zip(raw));
        expect(FitIdentity.same(garmin,raw),"FIT identity raw original");
        expect(FitIdentity.same(garmin,gzip(raw)),"FIT identity compressed Intervals original");
        expect(!FitIdentity.same(garmin,gzip(other)),"FIT identity different metrics");
        expect(!FitIdentity.same(garmin,"<tcx/>".getBytes()),"FIT identity other file format");
        boolean invalid=false;try{FitIdentity.same(garmin,new byte[]{31,(byte)139,1});}catch(IOException e){invalid=true;}
        expect(invalid,"damaged gzip rejected");
        invalid=false;try{FitIdentity.same(garmin,gzip(new byte[0]));}catch(IOException e){invalid=true;}
        expect(invalid,"empty gzip rejected");
        invalid=false;try{FitIdentity.same(garmin,new byte[0]);}catch(IOException e){invalid=true;}
        expect(invalid,"empty response cannot verify");
        BatchProgress b=new BatchProgress("test",true);
        expect(b.snapshot().percent()==-1&&b.snapshot().eta==-1,"indeterminate preparation");
        b.plan(5);b.activity("activity");b.phase("phase");
        expect(b.snapshot().percent()==0&&b.snapshot().total==5,"planned total");
        b.item(BatchProgress.Result.CURRENT);b.item(BatchProgress.Result.DIFFERENT);
        expect(b.snapshot().percent()==40&&b.snapshot().current==1&&b.snapshot().different==1&&b.snapshot().eta>=0,"progress counts and estimate");
        b.item(BatchProgress.Result.WAITING);b.item(BatchProgress.Result.ERROR);b.cancel();
        expect(b.cancelled()&&b.snapshot().percent()==80,"safe cancel leaves unfinished work");
        b.finish(false);
        expect(b.snapshot().terminal().equals("Přerušeno")&&b.snapshot().eta==-1,"cancelled summary");
        b.item(BatchProgress.Result.CURRENT);
        expect(b.snapshot().completed==4,"finished counters immutable");
        BatchProgress empty=new BatchProgress("test",false);empty.plan(0);empty.finish(false);
        expect(empty.snapshot().percent()==100&&empty.snapshot().completed==0,"empty operation");
        BatchProgress failed=new BatchProgress("test",false);failed.finish(true);
        expect(failed.snapshot().terminal().equals("Dokončeno s chybami")&&failed.snapshot().percent()==-1,"preparation failure");
        BatchProgress all=new BatchProgress("test",false);all.plan(1);all.item(BatchProgress.Result.TRANSFERRED);all.item(BatchProgress.Result.ERROR);all.finish(false);
        expect(all.snapshot().transferred==1&&all.snapshot().errors==0&&all.snapshot().percent()==100,"progress cannot exceed total");
        System.out.println("Batch tests passed: "+n);
    }
}

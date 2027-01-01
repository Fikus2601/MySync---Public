package cz.mysync.app;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public final class FitExplorerTest {
    static int n;
    static FitProfile profile;
    static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS FIT · "+name);}
    static byte[] wrap(ByteArrayOutputStream d,boolean header)throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        o.write(header?14:12);o.write(0x20);Regression.value(o,21225,2);Regression.value(o,d.size(),4);o.write(new byte[]{46,70,73,84});
        if(header)Regression.value(o,FitExplorer.crc(o.toByteArray(),0,12),2);
        o.write(d.toByteArray());byte[] b=o.toByteArray();Regression.value(o,FitExplorer.crc(b,0,b.length),2);return o.toByteArray();
    }
    static void d(ByteArrayOutputStream b,int local,int msg,int[][] fields){Regression.def(b,local,msg,fields);}
    static void v(ByteArrayOutputStream b,long val,int bytes){Regression.value(b,val,bytes);}
    static FitExplorer.Report read(byte[] b)throws Exception{return FitExplorer.read(b,profile);}
    static void rejected(byte[] b,String label)throws Exception{boolean ok=false;try{read(b);}catch(IOException e){ok=true;}expect(ok,label);}
    static byte[] synthetic()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        d(b,0,20,new int[][]{{253,4,0x86},{108,2,0x84},{3,1,2},{146,2,0x84},{147,2,0x84},{200,1,0x2},{201,4,0x84},{202,2,0x0b},{203,8,0x8f}});
        b.write(0);v(b,100,4);v(b,3123,2);v(b,150,1);v(b,1100,2);v(b,320,2);v(b,0,1);v(b,0,2);v(b,65535,2);v(b,0,2);v(b,-2,8);
        b.write(0x80|5);v(b,65535,2);v(b,150,1);v(b,65535,2);v(b,65535,2);v(b,255,1);v(b,65535,2);v(b,65535,2);v(b,1,2);v(b,-1,8);
        d(b,1,20,new int[][]{{253,4,0x86},{3,1,2}});
        for(int i=0;i<20;i++){b.write(1);v(b,102+i,4);v(b,150,1);}
        d(b,2,18,new int[][]{{24,1,2},{137,1,2}});
        b.write(2);v(b,33,1);v(b,0,1);
        // Unknown type; all raw bytes preserved, no phantom invalid value.
        d(b,3,2000,new int[][]{{11,3,0x9f}});
        b.write(3);b.write(new byte[]{1,2,3});
        // Big endian signed value.
        b.write(64|4);b.write(0);b.write(1);b.write(0x07);b.write(0xd1);b.write(1);b.write(3);b.write(2);b.write(0x83);
        b.write(4);b.write(0xff);b.write(0xf6);
        // Developer field before description: type is resolved on second pass.
        b.write(0x60|5);b.write(0);b.write(0);v(b,20,2);b.write(1);b.write(253);b.write(4);b.write(0x86);
        b.write(1);b.write(7);b.write(2);b.write(0);
        b.write(5);v(b,123,4);v(b,1234,2);
        d(b,6,206,new int[][]{{0,1,2},{1,1,2},{2,1,2},{3,8,7},{6,1,2},{7,1,1},{8,4,7}});
        b.write(6);v(b,0,1);v(b,7,1);v(b,4,1);b.write(new byte[]{'m','e','t','r','i','c',0,0});v(b,10,1);v(b,1,1);b.write(new byte[]{'W',0,0,0});
        d(b,7,207,new int[][]{{3,1,2},{1,16,13}});b.write(7);v(b,0,1);for(int i=0;i<16;i++)b.write(i);
        return wrap(b,true);
    }
    public static void main(String[] args)throws Exception{
        profile=FitProfile.read(Files.newInputStream(Paths.get("app/src/main/res/raw/fit_fields.tsv")));
        byte[] raw=synthetic();FitExplorer.Report r=read(raw);
        expect(r.crc&&r.headerCrc&&r.headerCrcPresent,"CRC souboru i hlavičky");
        expect(Arrays.equals(r.bytes,raw)&&Arrays.equals(read(Regression.zip(raw)).bytes,raw),"originál zachován po ZIP rozbalení");
        expect(r.count(20)==23,"počet record včetně komprimovaného času");
        expect(r.get(20,108).valid==1&&r.get(20,108).present==2&&Math.abs(r.get(20,108).mean-31.23)<0.00001,"respirace scale / 100, sentinel a absent");
        expect(r.get(20,146).valid==1&&r.get(20,146).mean==11.0,"SSL převod");
        expect(r.get(20,147).valid==1&&r.get(20,147).mean==3.2,"SSL poměr");
        expect(r.get(20,200).valid==1&&r.get(20,200).mean==0,"běžná nula je platná");
        expect(r.get(20,201).valid==1&&!r.get(20,201).numeric(),"pole s částečně platným polem hodnot");
        expect(r.get(20,202).valid==1&&r.get(20,202).mean==1,"uint16z nula je neplatná");
        expect(r.get(20,203).rawExample.equals("18446744073709551614"),"uint64 bez ztráty raw přesnosti");
        expect(r.get(18,137).valid==1&&r.get(18,137).mean==0,"anaerobní efekt nula");
        expect(r.get(20,3).quality(r.count(20)).equals("Podezřelá"),"konstantní tep označen heuristicky");
        expect(r.get(20,108).quality(r.count(20)).equals("Neúplná"),"chybějící hodnoty rozlišené");
        expect(r.get(2000,11).undecoded==1&&r.get(2000,11).rawExample.equals("0x010203"),"neznámý typ zachován v hex");
        expect(r.get(2001,3).mean==-10,"big endian signed");
        FitExplorer.Key dev=new FitExplorer.Key(20,7,0);FitExplorer.Stats s=r.fields.get(dev);
        expect(s.valid==1&&Math.abs(s.mean-122.4)<0.00001&&s.name.equals("metric"),"developer popis, jednotka a scale/offset");
        expect(r.identity(dev)!=null,"vývojářská identita z application_id");
        List<FitExplorer.Point> points=FitExplorer.series(r,new FitExplorer.Key(20,108));
        expect(points.size()==23&&points.get(0).time==100&&points.get(1).time==101&&Double.isNaN(points.get(1).value),"komprimovaný čas a mezery grafu");
        ByteArrayOutputStream csv=new ByteArrayOutputStream();FitExplorer.values(r,new FitExplorer.Key(20,108),csv);
        String out=csv.toString("UTF-8");
        expect(out.contains("\"invalid\"")&&out.contains("\"absent\"")&&out.contains("\"valid\"")&&out.contains("\"3123\"")&&out.contains("\"31.23\""),"CSV hodnot obsahuje raw, validity a nezaznamenané řádky");
        csv.reset();FitExplorer.summary(r,csv);expect(csv.toString("UTF-8").contains("enhanced_respiration_rate"),"CSV přehled metrik");
        csv.reset();FitExplorer.values(r,null,csv);expect(csv.toString("UTF-8").contains("0x010203"),"CSV všech hodnot zahrnuje neznámý formát");
        byte[] damaged=raw.clone();damaged[damaged.length-1]^=1;expect(!read(damaged).crc,"špatné CRC se přizná bez přepisování souboru");
        rejected(Arrays.copyOf(raw,raw.length-1),"neúplný FIT odmítnut");
        rejected(new byte[8],"neplatná hlavička odmítnuta");
        ByteArrayOutputStream bad=new ByteArrayOutputStream();bad.write(0);rejected(wrap(bad,false),"neexistující definice odmítnuta");
        ByteArrayOutputStream packed=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(packed)){for(int i=0;i<2;i++){z.putNextEntry(new ZipEntry(i+".fit"));z.write(raw);z.closeEntry();}}
        rejected(packed.toByteArray(),"ZIP s více FIT odmítnut");
        expect(FitExplorer.safeText("=1+1").equals("'=1+1"),"CSV ochrana vzorců");
        FitExplorer.Report stripped=read(Regression.make(1,false));
        List<FitExplorer.Comparison> diff=FitExplorer.compare(r,stripped);
        expect(diff.stream().anyMatch(x->x.first!=null&&x.first.key.equals(new FitExplorer.Key(20,108))&&x.state.equals("Jen první")),"porovnání platné metriky proti chybějícímu poli");
        expect(FitExplorer.compare(r,r).stream().anyMatch(x->x.first!=null&&x.first.key.equals(dev)&&x.state.equals("V obou")),"porovnání developer podle aplikace");
        // User-supplied local samples are optional and are not tied to any account.
        for(String arg:args){
            FitExplorer.Report local=read(Files.readAllBytes(Paths.get(arg)));
            expect(local.bytes.length>0&&local.totalMessages>0,"lokální FIT lze prozkoumat");
        }
        System.out.println(n+" FIT explorer checks passed");
    }
}

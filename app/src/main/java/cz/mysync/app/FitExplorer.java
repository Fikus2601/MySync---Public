package cz.mysync.app;

import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.zip.*;

/** Read-only FIT wire decoder, independent of the sync matching/validation parser. */
final class FitExplorer {
    static final int LIMIT=24000000;
    static final long MAX_MESSAGES=2_000_000L,MAX_VALUES=8_000_000L;
    static final long EPOCH=631065600L;
    static final String[] TYPES={"enum","sint8","uint8","sint16","uint16","sint32","uint32","string","float32","float64","uint8z","uint16z","uint32z","byte","sint64","uint64","uint64z"};
    static final int[] SIZES={1,1,1,2,2,4,4,1,4,8,1,2,4,1,8,8,8};
    static final class Key implements Comparable<Key>{
        final int message,field,developer;
        Key(int m,int f,int d){message=m;field=f;developer=d;}
        Key(int m,int f){this(m,f,-1);}
        public boolean equals(Object o){if(!(o instanceof Key))return false;Key k=(Key)o;return message==k.message&&field==k.field&&developer==k.developer;}
        public int hashCode(){return (message*257+field)*257+developer;}
        public int compareTo(Key k){int c=Integer.compare(message,k.message);if(c==0)c=Integer.compare(developer,k.developer);return c==0?Integer.compare(field,k.field):c;}
        public String toString(){return message+"/"+field+(developer>=0?" / dev "+developer:"");}
    }
    static final class Value{
        final String raw,display;final boolean valid,decoded,scalar;final double number;final int type,size;
        Value(String raw,String display,boolean valid,boolean decoded,boolean scalar,double number,int type,int size){
            this.raw=raw;this.display=display;this.valid=valid;this.decoded=decoded;this.scalar=scalar;this.number=number;this.type=type;this.size=size;
        }
    }
    static final class Stats{
        final Key key;final FitProfile.Info info;final String name;
        final Set<String> wireTypes=new LinkedHashSet<>();
        long present,valid,undecoded,numeric;double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY,mean;
        String rawExample="",example="";boolean allScalar=true;
        Stats(Key key,FitProfile.Info info){this.key=key;this.info=info;name=info==null?"field_"+key.field:info.name;}
        void accept(Value v){
            present++;wireTypes.add(typeName(v.type)+" · "+v.size+" B");
            if(rawExample.isEmpty())rawExample=v.raw;
            if(!v.decoded){undecoded++;return;}
            if(!v.valid)return;
            valid++;
            if(example.isEmpty()){example=shorten(v.display,500);rawExample=shorten(v.raw,500);}
            if(!v.scalar)allScalar=false;
            if(v.scalar&&Double.isFinite(v.number)){
                numeric++;min=Math.min(min,v.number);max=Math.max(max,v.number);mean+=(v.number-mean)/numeric;
            }
        }
        boolean numeric(){return numeric>0&&allScalar&&numeric==valid;}
        String unit(){return info==null?"":info.unit;}
        String label(){return FitProfile.label(name);}
        String quality(long count){
            if(undecoded>0)return "Neznámý formát";
            if(valid==0)return "Bez dat";
            if(numeric()&&valid>=20&&min==max&&FitProfile.variable(key.message,key.field)&&key.developer<0)return "Podezřelá";
            if(valid<count)return "Neúplná";
            return "Dostupná";
        }
    }
    static final class Device {
        final boolean recorder;final Map<Integer,String> fields=new TreeMap<>();final Set<String> indexes=new LinkedHashSet<>();long samples;
        Device(boolean recorder){this.recorder=recorder;}
        String get(int f){return fields.getOrDefault(f,"");}
        String name(FitProfile p){
            String name=get(recorder?8:27);if(!name.isEmpty())return name;
            String manufacturer=get(recorder?1:2),product=get(recorder?2:4);
            String brand=p.enumName("manufacturer",manufacturer), model=manufacturer.equals("1")?p.enumName("garmin_product",product):product;
            String modelName=model.replace('_',' ').replace("single byte product id","").trim();
            if(modelName.equals("hrm 600"))modelName="HRM 600";
            if(modelName.startsWith("fenix9 pro"))modelName=modelName.replace("fenix9 pro","Fénix 9 Pro");
            if(brand.equals("garmin"))brand="Garmin";
            if(!brand.isEmpty()&&!modelName.isEmpty())return brand+" · "+modelName+(model.equals(product)?" (ID produktu)":"");
            return !brand.isEmpty()?brand:!modelName.isEmpty()?modelName:"Neidentifikované zařízení";
        }
    }
    static final class Report {
        final byte[] bytes;final FitProfile profile;final boolean crc,headerCrc;final boolean headerCrcPresent;
        final int protocol,profileVersion;final int dataStart,dataEnd;
        final Map<Integer,Long> messages=new TreeMap<>();
        final TreeMap<Key,Stats> fields=new TreeMap<>();
        final Map<Integer,FitProfile.Info> developerFields=new HashMap<>();
        final Map<Integer,Integer> developerTypes=new HashMap<>();
        final Map<Integer,String> developerApps=new HashMap<>();
        final ArrayList<Device> devices=new ArrayList<>();
        long totalMessages;
        CadenceLock.Result cadenceLock;
        Report(byte[] bytes,FitProfile profile,int h,int end,boolean crc,boolean headerCrc,boolean headerCrcPresent){
            this.bytes=bytes;this.profile=profile;this.dataStart=h;this.dataEnd=end;this.crc=crc;this.headerCrc=headerCrc;this.headerCrcPresent=headerCrcPresent;
            protocol=bytes[1]&255;profileVersion=(int)readBits(bytes,2,2,false);
        }
        long count(int m){return messages.getOrDefault(m,0L);}
        int withData(){int n=0;for(Stats s:fields.values())if(s.valid>0)n++;return n;}
        Stats get(int m,int f){return fields.get(new Key(m,f));}
        FitProfile.Info info(Key k){return k.developer>=0?developerFields.get(k.developer*256+k.field):profile.info(k.message,k.field);}
        int devType(Key k){return developerTypes.getOrDefault(k.developer*256+k.field,-1);}
        String identity(Key key){
            if(key.developer<0)return key.toString();
            String app=developerApps.get(key.developer);
            FitProfile.Info i=info(key);
            // Developer indices are local; without an application identity never claim equivalent data.
            return app==null||i==null?null:key.message+"/dev/"+app+"/"+key.field+"/"+i.name+"/"+i.unit+"/"+i.scale+"/"+i.offset+"/"+devType(key);
        }
    }
    static final class DefField{final int field,size,type,dev;DefField(int f,int s,int t,int d){field=f;size=s;type=t;dev=d;}}
    static final class Definition{final int msg;final boolean big;final List<DefField> fields;Definition(int m,boolean b,List<DefField> f){msg=m;big=b;fields=f;}}
    interface Visitor{void message(int m,long time,Map<Key,Value> values)throws IOException;}
    static byte[] unpack(byte[] raw)throws IOException{
        if(raw==null||raw.length>LIMIT)throw new IOException("Soubor přesahuje 24 MB.");
        if(raw.length>=2&&raw[0]==80&&raw[1]==75){
            byte[] fit=null;int entries=0;
            try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(raw))){
                ZipEntry e;while((e=zip.getNextEntry())!=null){
                    if(++entries>128)throw new IOException("Příliš mnoho položek v ZIP.");
                    if(e.isDirectory()){require(zip.read()==-1,"ZIP obsahuje neplatný adresář.");continue;}
                    // Bound every entry, including unrelated entries, without extracting anything to disk.
                    if(!e.getName().toLowerCase(Locale.ROOT).endsWith(".fit"))throw new IOException("ZIP musí obsahovat pouze jeden FIT soubor.");
                    if(fit!=null)throw new IOException("ZIP obsahuje více FIT souborů.");
                    fit=Fit.read(zip);
                }
            }
            if(fit==null)throw new IOException("ZIP neobsahuje FIT soubor.");
            return fit;
        }
        return raw;
    }
    static int crc(byte[] b,int offset,int len){
        int c=0;for(int i=offset;i<offset+len;i++){c^=b[i]&255;for(int j=0;j<8;j++)c=(c&1)==0?c>>>1:(c>>>1)^0xa001;}return c;
    }
    static void require(boolean ok,String message)throws IOException{if(!ok)throw new IOException(message);}
    static Report read(byte[] raw,FitProfile profile)throws IOException{
        byte[] b=unpack(raw);
        require(b.length>=14&&b[8]=='.'&&b[9]=='F'&&b[10]=='I'&&b[11]=='T',"Soubor nemá platnou hlavičku FIT.");
        int h=b[0]&255;require(h>=12&&h<=b.length-2&&h!=13,"Nepodporovaná hlavička FIT.");
        long end=h+readBits(b,4,4,false);
        require(end==b.length-2,"Velikost FIT nesouhlasí s hlavičkou (nebo soubor obsahuje více částí).");
        boolean headerPresent=h>=14&&readBits(b,h-2,2,false)!=0;
        Report r=new Report(b,profile,h,(int)end,crc(b,0,b.length)==0,!headerPresent||crc(b,0,h)==0,headerPresent);
        // First pass: descriptions may appear after the first developer value.
        final SyncRules.Sport[] sport={null};
        scan(r,true,(m,t,v)->{if(m==206)description(r,v);else if(m==207)developerId(r,v);else if(m==18)sport[0]=SyncRules.fitSport(integer(raw(v,18,5),-1),integer(raw(v,18,6),-1));});
        CadenceLock cadence=new CadenceLock(sport[0]);
        scan(r,false,(m,t,v)->{
            if(m==18)sport[0]=SyncRules.fitSport(integer(raw(v,18,5),-1),integer(raw(v,18,6),-1));
            if(m==20){
                double hr=number(v,20,3),cad=number(v,20,52);
                if(!Double.isFinite(cad)){
                    cad=number(v,20,4);double frac=number(v,20,53);
                    if(Double.isFinite(cad)&&Double.isFinite(frac))cad+=frac;
                }
                double speed=number(v,20,73),alt=number(v,20,78);
                if(!Double.isFinite(speed))speed=number(v,20,6);
                if(!Double.isFinite(alt))alt=number(v,20,2);
                cadence.sample(t,hr,cad,speed,alt);
            }
            r.totalMessages++;r.messages.put(m,r.count(m)+1);
            for(Map.Entry<Key,Value> e:v.entrySet()){
                Key k=e.getKey();Stats s=r.fields.get(k);
                if(s==null){require(r.fields.size()<20000,"Soubor obsahuje příliš mnoho různých polí.");s=new Stats(k,r.info(k));r.fields.put(k,s);}
                s.accept(e.getValue());
            }
            if(m==0||m==23)device(r,m,v);
        });
        r.cadenceLock=cadence.result(sport[0],r.count(18)==1,r.crc&&r.headerCrc);
        return r;
    }
    static double number(Map<Key,Value> values,int m,int f){Value v=values.get(new Key(m,f));return v!=null&&v.valid&&v.scalar?v.number:Double.NaN;}
    static String raw(Map<Key,Value> v,int m,int f){Value x=v.get(new Key(m,f));return x!=null&&x.valid?x.raw:"";}
    static String display(Map<Key,Value> v,int m,int f){Value x=v.get(new Key(m,f));return x!=null&&x.valid?x.display:"";}
    static int integer(String s,int fallback){try{return Integer.parseInt(s);}catch(Exception e){return fallback;}}
    static void description(Report r,Map<Key,Value> v){
        int d=integer(raw(v,206,0),-1),f=integer(raw(v,206,1),-1),t=integer(raw(v,206,2),-1);
        if(d<0||d>255||f<0||f>255)return;
        String n=display(v,206,3),u=display(v,206,8);
        if(n.isEmpty())n="developer_"+f;
        int key=d*256+f;
        r.developerFields.put(key,new FitProfile.Info(n,u,integer(raw(v,206,6),1),integer(raw(v,206,7),0),"developer"));
        if(t>=0)r.developerTypes.put(key,t);
    }
    static void developerId(Report r,Map<Key,Value> v){
        int d=integer(raw(v,207,3),-1);String id=raw(v,207,1);
        if(d>=0&&d<=255&&!id.isEmpty())r.developerApps.put(d,id);
    }
    static void device(Report r,int m,Map<Key,Value> values){
        boolean rec=m==0;
        String idx=rec?"soubor":raw(values,m,0),manufacturer=raw(values,m,rec?1:2),product=raw(values,m,rec?2:4),serial=raw(values,m,3);
        Device found=null;
        for(Device d:r.devices){
            if(d.recorder!=rec)continue;
            String oldSerial=d.get(3),oldProduct=d.get(rec?2:4),oldManufacturer=d.get(rec?1:2);
            boolean compatible=(serial.isEmpty()||oldSerial.isEmpty()||serial.equals(oldSerial))&&(product.isEmpty()||oldProduct.isEmpty()||product.equals(oldProduct))&&(manufacturer.isEmpty()||oldManufacturer.isEmpty()||manufacturer.equals(oldManufacturer));
            if(compatible&&((!serial.isEmpty()&&serial.equals(oldSerial)&&!product.isEmpty()&&product.equals(oldProduct)&&!manufacturer.isEmpty()&&manufacturer.equals(oldManufacturer))||(!idx.isEmpty()&&d.indexes.contains(idx)))){found=d;break;}
        }
        if(found==null){if(r.devices.size()>=256)return;found=new Device(rec);r.devices.add(found);}
        if(!idx.isEmpty()&&found.indexes.size()<256)found.indexes.add(idx);found.samples++;
        for(Map.Entry<Key,Value> e:values.entrySet()){
            int f=e.getKey().field;Value v=e.getValue();
            if(e.getKey().developer<0&&v.valid&&f!=253&&f!=254)found.fields.put(f,(f==5&&!rec||f==10&&!rec)?shorten(v.display,200):shorten(v.raw,200));
        }
    }
    static void scan(Report r,boolean descriptionsOnly,Visitor visitor)throws IOException{
        byte[] b=r.bytes;Definition[] defs=new Definition[16];int p=r.dataStart;long lastTimestamp=-1,messages=0,values=0;
        while(p<r.dataEnd){
            int h=b[p++]&255;boolean compressed=(h&128)!=0;int local=compressed?(h>>5)&3:h&15;
            if(!compressed&&(h&64)!=0){
                require(p+5<=r.dataEnd,"Neúplná definice FIT.");
                p++;int arch=b[p++]&255;require(arch<=1,"Neplatné pořadí bajtů FIT.");
                boolean big=arch==1;int msg=(int)readBits(b,p,2,big);p+=2;int n=b[p++]&255;
                require(p+3*n<=r.dataEnd,"Neúplný seznam polí FIT.");List<DefField> fields=new ArrayList<>();
                HashSet<String> seen=new HashSet<>();
                for(int j=0;j<n;j++){
                    int f=b[p++]&255,s=b[p++]&255,t=b[p++]&255;
                    require(s>0&&seen.add("f"+f),"Neplatná nebo opakovaná definice pole.");
                    fields.add(new DefField(f,s,t,-1));
                }
                if((h&32)!=0){
                    require(p<r.dataEnd,"Chybí definice vývojářských polí.");n=b[p++]&255;
                    require(p+3*n<=r.dataEnd,"Neúplná vývojářská pole.");
                    for(int j=0;j<n;j++){
                        int f=b[p++]&255,s=b[p++]&255,d=b[p++]&255;
                        require(s>0&&seen.add("d"+d+"/"+f),"Neplatná definice vývojářského pole.");
                        fields.add(new DefField(f,s,-1,d));
                    }
                }
                defs[local]=new Definition(msg,big,fields);
            }else{
                Definition d=defs[local];require(d!=null,"Záznam odkazuje na neznámou lokální definici.");
                require(++messages<=MAX_MESSAGES&&(values+=d.fields.size())<=MAX_VALUES,"FIT překračuje bezpečný limit počtu záznamů nebo hodnot.");
                boolean decode=!descriptionsOnly||d.msg==206||d.msg==207||d.msg==18;
                Map<Key,Value> v=decode?new LinkedHashMap<>():null;
                long timestamp=-1;
                if(compressed){
                    require(lastTimestamp>=0,"Komprimovaný čas nemá předchozí časový údaj.");
                    timestamp=(lastTimestamp&~31L)|(h&31);if(timestamp<lastTimestamp)timestamp+=32;
                    lastTimestamp=timestamp;
                }
                boolean timeField=false;
                for(DefField f:d.fields){
                    Key k=new Key(d.msg,f.field,f.dev);
                    if(f.dev<0&&f.field==253&&compressed){
                        require(!timeField&&f.size==4,"Neplatná definice komprimovaného času.");
                        timeField=true;
                        if(decode)v.put(k,new Value(Long.toString(timestamp),Instant.ofEpochSecond(timestamp+EPOCH).toString(),true,true,true,Double.NaN,f.type,4));
                        continue;
                    }
                    require(p+f.size<=r.dataEnd,"Neúplný datový záznam FIT.");
                    if(f.dev<0&&f.field==253&&f.size==4){
                        long t=readBits(b,p,4,d.big);if(t!=0xffffffffL){timestamp=t;lastTimestamp=t;}
                    }
                    if(decode)v.put(k,decode(b,p,f.size,f.dev<0?f.type:r.devType(k),d.big,r.info(k)));
                    p+=f.size;
                }
                if(compressed&&!timeField&&decode)v.put(new Key(d.msg,253),new Value(Long.toString(timestamp),Instant.ofEpochSecond(timestamp+EPOCH).toString(),true,true,true,Double.NaN,134,4));
                if(decode)visitor.message(d.msg,timestamp,v);
            }
        }
        require(p==r.dataEnd,"Data FIT nekončí na hranici záznamu.");
    }
    static long readBits(byte[] b,int p,int size,boolean big){
        long x=0;for(int i=0;i<size;i++)x=(x<<8)|(b[p+(big?i:size-i-1)]&255L);return x;
    }
    static String typeName(int type){int t=type&31;return type>=0&&t<TYPES.length?TYPES[t]:"neznámý "+type;}
    static String hex(byte[] b,int p,int n){char[] h="0123456789ABCDEF".toCharArray(),out=new char[n*2];for(int i=0;i<n;i++){int v=b[p+i]&255;out[2*i]=h[v>>>4];out[2*i+1]=h[v&15];}return "0x"+new String(out);}
    static Value decode(byte[] b,int p,int size,int type,boolean big,FitProfile.Info info){
        int t=type&31;
        if(type<0||t>=TYPES.length||size%SIZES[t]!=0)return new Value(hex(b,p,size),"",false,false,false,Double.NaN,type,size);
        if(t==7){
            int n=0;while(n<size&&b[p+n]!=0)n++;
            String x=new String(b,p,n,StandardCharsets.UTF_8);
            return new Value(x,x,n>0,true,false,Double.NaN,type,size);
        }
        int width=SIZES[t],count=size/width;
        StringBuilder raw=new StringBuilder(),vis=new StringBuilder();boolean valid=false;double single=Double.NaN;
        for(int i=0;i<count;i++){
            long bits=readBits(b,p+i*width,width,big);
            boolean ok=true;String repr;double number;
            switch(t){
            case 1:case 3:case 5:case 14:
                long signed=width==8?bits:((bits<<(64-8*width))>>(64-8*width));
                ok=signed!=(width==8?Long.MAX_VALUE:(1L<<(width*8-1))-1);repr=Long.toString(signed);number=signed;break;
            case 8:
                float fl=Float.intBitsToFloat((int)bits);ok=bits!=0xffffffffL&&Float.isFinite(fl);repr=ok?Float.toString(fl):hex(b,p+i*width,width);number=fl;break;
            case 9:
                double dl=Double.longBitsToDouble(bits);ok=bits!=-1L&&Double.isFinite(dl);repr=ok?Double.toString(dl):hex(b,p+i*width,width);number=dl;break;
            default:
                ok=t==10||t==11||t==12||t==16?bits!=0:bits!=(width==8?-1L:(1L<<(width*8))-1);
                repr=width==8?Long.toUnsignedString(bits):Long.toString(bits);number=width==8?new BigInteger(repr).doubleValue():bits;
            }
            if(i>0){raw.append(" | ");vis.append(" | ");}
            raw.append(repr);
            if(!ok){vis.append("—");continue;}
            valid=true;
            double scaled=info==null?number:number/info.scale-info.offset;
            boolean quantitative=(info==null?t!=0&&t!=13:info.numeric())&&Double.isFinite(scaled)&&t!=13;
            if(quantitative){vis.append(info==null?repr:format(scaled));if(count==1)single=scaled;}
            else if(info!=null&&info.kind.equals("id")&&info.name.equals("timestamp")&&number>=0&&number<0xffffffffL)vis.append(Instant.ofEpochSecond((long)number+EPOCH).toString());
            else vis.append(repr);
        }
        return new Value(raw.toString(),vis.toString(),valid,true,count==1,single,type,size);
    }
    static String format(double x){if(!Double.isFinite(x))return "—";return java.math.BigDecimal.valueOf(x).setScale(5,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
    static String shorten(String s,int limit){return s.length()>limit?s.substring(0,limit)+"…":s;}
    static class Point{final long index,time;final double value;Point(long i,long t,double v){index=i;time=t;value=v;}}
    static List<Point> series(Report r,Key k)throws IOException{
        final ArrayList<Point> out=new ArrayList<>();final long[] idx={0};long step=Math.max(1,(r.count(k.message)+599)/600);
        final boolean[] gap={false};
        scan(r,false,(m,t,v)->{
            if(m!=k.message)return;long i=idx[0]++;Value x=v.get(k);
            double y=x==null?Double.NaN:x.number;
            if(!Double.isFinite(y))gap[0]=true;
            if(i%step==0||i==r.count(m)-1){out.add(new Point(i,t,gap[0]?Double.NaN:y));gap[0]=false;}
        });
        return out;
    }
    static final class Sample{
        final long index,time;final Value value;
        Sample(long index,long time,Value value){this.index=index;this.time=time;this.value=value;}
    }
    static List<Sample> preview(Report r,Key key,long offset,int limit)throws IOException{
        ArrayList<Sample> out=new ArrayList<>();final long[] idx={0};
        scan(r,false,(m,t,v)->{if(m==key.message){long index=idx[0]++;if(index>=offset&&out.size()<limit)out.add(new Sample(index,t,v.get(key)));}});
        return out;
    }
    static final class Comparison{
        final Stats first,second;final String state;
        Comparison(Stats a,Stats b){
            first=a;second=b;
            if(a==null||a.valid==0&&a.undecoded==0){state=b!=null&&b.valid>0?"Jen druhý":b!=null&&b.undecoded>0?"Neznámý formát":"Bez dat";}
            else if(b==null||b.valid==0&&b.undecoded==0)state=a.valid>0?"Jen první":"Neznámý formát";
            else if(a.undecoded>0||b.undecoded>0)state="Neznámý formát";
            else state="V obou";
        }
    }
    static List<Comparison> compare(Report a,Report b){
        Map<String,Stats> second=new LinkedHashMap<>();
        for(Stats s:b.fields.values()){String id=b.identity(s.key);second.put(id==null?"unmatched-b-"+s.key:id,s);}
        List<Comparison> all=new ArrayList<>();
        for(Stats s:a.fields.values()){
            String id=a.identity(s.key);all.add(new Comparison(s,id==null?null:second.remove(id)));
        }
        for(Stats s:second.values())all.add(new Comparison(null,s));
        return all;
    }
    static String csv(String s,boolean textual){
        if(textual&&!s.isEmpty()&&"=+-@\t\r\n".indexOf(s.charAt(0))>=0)s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    static void line(Writer w,String... cols)throws IOException{
        for(int i=0;i<cols.length;i++){if(i>0)w.write(';');w.write(csv(cols[i],false));}w.write("\r\n");
    }
    static String safeText(String s){
        String trimmed=s.trim();
        if(trimmed.matches("-?[0-9]+(\\.[0-9]+)?([Ee][+-]?[0-9]+)?"))return s;
        return !trimmed.isEmpty()&&"=+-@".indexOf(trimmed.charAt(0))>=0||!s.isEmpty()&&"\t\r\n".indexOf(s.charAt(0))>=0?"'"+s:s;
    }
    static void summary(Report r,OutputStream output)throws IOException{
        Writer w=new BufferedWriter(new OutputStreamWriter(output,StandardCharsets.UTF_8));w.write('\ufeff');
        line(w,"message","field","developer","name","unit","messages","present","valid","invalid","absent","undecoded","min","max","avg","status","sample_raw");
        for(Stats s:r.fields.values()){
            if(output instanceof ExportLimits)((ExportLimits)output).check();
            long count=r.count(s.key.message);
            line(w,Integer.toString(s.key.message),Integer.toString(s.key.field),Integer.toString(s.key.developer),safeText(s.name),safeText(s.unit()),Long.toString(count),Long.toString(s.present),Long.toString(s.valid),Long.toString(s.present-s.valid-s.undecoded),Long.toString(count-s.present),Long.toString(s.undecoded),s.numeric()?format(s.min):"",s.numeric()?format(s.max):"",s.numeric()?format(s.mean):"",s.quality(count),safeText(s.rawExample));
        }
        w.flush();
    }
    static void values(Report r,Key key,OutputStream output)throws IOException{
        Writer w=new BufferedWriter(new OutputStreamWriter(output,StandardCharsets.UTF_8));w.write('\ufeff');
        line(w,"message","field","developer","index","timestamp_utc","status","type","raw","value","unit");
        final long[] index={0};
        scan(r,false,(m,t,v)->{
            if(output instanceof ExportLimits)((ExportLimits)output).check();
            if(key!=null&&key.message!=m)return;
            long idx=++index[0];
            if(key!=null){
                Value x=v.get(key);valueLine(w,r,key,idx,t,x);
            }else for(Map.Entry<Key,Value> e:v.entrySet())valueLine(w,r,e.getKey(),idx,t,e.getValue());
        });
        w.flush();
    }
    static void valueLine(Writer w,Report r,Key key,long index,long t,Value x)throws IOException{
        FitProfile.Info i=r.info(key);
        line(w,Integer.toString(key.message),Integer.toString(key.field),Integer.toString(key.developer),Long.toString(index),t<0?"":Instant.ofEpochSecond(t+EPOCH).toString(),x==null?"absent":!x.decoded?"unknown":x.valid?"valid":"invalid",x==null?"":typeName(x.type),x==null?"":safeText(x.raw),x==null?"":safeText(x.display),i==null?"":safeText(i.unit));
    }
}

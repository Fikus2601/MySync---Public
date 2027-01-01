package cz.mysync.app;
import java.io.*;
import java.util.zip.*;
import java.util.Locale;
public class Fit {
 public static byte[] read(InputStream in)throws IOException{
  ByteArrayOutputStream o=new ByteArrayOutputStream();
  byte[] buf=new byte[16384];int n;
  while((n=in.read(buf))!=-1){if(o.size()+n>24000000)throw new IOException("Soubor přesahuje 24 MB.");o.write(buf,0,n);}
  return o.toByteArray();
 }
 byte[] bytes;
 long start=-1,distance=-1,elapsedMs=-1,timerMs=-1;
 long firstRecord=-1,lastRecord=-1;
 int sport=-1,subSport=-1;
 SyncRules.Sport group;
 static void check(boolean ok)throws IOException{if(!ok)throw new IOException("FIT je poškozený nebo má nepodporovaný formát.");}
 int b(int i){return bytes[i]&255;}
 long num(int i,int n,boolean big){
  long x=0;for(int j=0;j<n;j++)x=x*256+b(i+(big?j:n-j-1));return x;
 }
 Fit(byte[] raw)throws IOException{
  if(raw.length>2 && raw[0]==80 && raw[1]==75){
   try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(raw))){
    ZipEntry e;while((e=zip.getNextEntry())!=null){
     if(!e.getName().toLowerCase(Locale.ROOT).endsWith(".fit"))throw new IOException("Očekáván ZIP pouze s FIT.");
     check(bytes==null);bytes=read(zip);
    }
   }
  }else bytes=raw;
  check(bytes!=null&&bytes.length>16&&num(8,4,true)==0x2e464954);
  int p=b(0),end=bytes.length-2,crc=0; check((p==12||p==14)&&p<end);
  check(p+num(4,4,false)==end);
  for(byte v:bytes){crc^=v&255;for(int j=0;j<8;j++)crc=(crc&1)==0?crc>>>1:(crc>>>1)^0xa001;}
  check(crc==0);
  int[] msg=new int[16],size=new int[16],def=new int[16];boolean[] big=new boolean[16];int sessions=0;
  while(p<end){
   int h=b(p++),k=h&15;check(h<128);
   if((h&64)!=0){
    big[k]=b(p+1)==1;msg[k]=(int)num(p+2,2,big[k]);p+=4;def[k]=p;
    int n=b(p++);size[k]=0;
    for(int j=0;j<n;j++,p+=3)size[k]+=b(p+1);
    if((h&32)!=0){n=b(p++);for(int j=0;j<n;j++,p+=3)size[k]+=b(p+1);}
   }else{
    int q=def[k],at=p;check(q>0&&p+size[k]<=end);p+=size[k];
    if(msg[k]!=18&&msg[k]!=20)continue;
    int n=b(q++);
    if(msg[k]==18)sessions++;
    for(int j=0;j<n;j++,q+=3){
     int f=b(q),l=b(q+1);long v=l<=4?num(at,l,big[k]):0;at+=l;
     if(msg[k]==18){
      if(f==2&&l==4&&v!=0xffffffffL&&v>0)start=v+631065600L;
      if(f==5&&l==1)sport=(int)v;
      if(f==6&&l==1)subSport=(int)v;
      if(f==7&&l==4&&v!=0xffffffffL)elapsedMs=v;
      if(f==8&&l==4&&v!=0xffffffffL)timerMs=v;
      if(f==9&&l==4&&v!=0xffffffffL)distance=v;
     }else if(msg[k]==20){
      if(f==253&&l==4&&v>0&&v<0xffffffffL){
       long ts=v+631065600L;
       if(firstRecord<0||ts<firstRecord)firstRecord=ts;
       if(lastRecord<0||ts>lastRecord)lastRecord=ts;
      }
     }
    }
   }
  }
  group=SyncRules.fitSport(sport,subSport);
  check(p==end&&sessions==1&&group!=null&&start>0&&(elapsedMs>0||timerMs>0));
 }
}

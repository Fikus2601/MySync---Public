package cz.mysync.app;
import java.io.*;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Compare the stored ORIGINAL, never the reconstructed Intervals FIT export. */
final class FitIdentity {
    static boolean same(Fit garmin,byte[] intervals)throws IOException{
        if(intervals==null||intervals.length==0)throw new IOException("Chybí originální soubor.");
        byte[] raw=intervals;
        // Intervals GET /activity/{id}/file returns gzip; Android may already decompress HTTP encoding.
        if(raw.length>=2&&(raw[0]&255)==0x1f&&(raw[1]&255)==0x8b){
            try(GZIPInputStream in=new GZIPInputStream(new ByteArrayInputStream(raw))){raw=Fit.read(in);}
        }
        if(raw.length==0)throw new IOException("Chybí originální soubor.");
        return Arrays.equals(garmin.bytes,raw);
    }
}

package cz.mysync.app;
import java.io.*;
import java.util.function.BooleanSupplier;

/** A hard byte ceiling and cooperative cancellation for both FIT and CSV exports. */
final class ExportLimits extends OutputStream {
    static final long CSV_BYTES=64L*1024*1024;
    static final long FIT_BYTES=24000000L;
    static final class Limit extends IOException {Limit(){super("Export dosáhl limitu velikosti.");}}
    static final class Cancelled extends IOException {Cancelled(){super("Export zrušen.");}}
    private final OutputStream target;
    private final long limit;
    private final BooleanSupplier cancelled;
    private long written;
    ExportLimits(OutputStream target,long limit,BooleanSupplier cancelled){
        this.target=target;this.limit=limit;this.cancelled=cancelled;
    }
    void check()throws IOException{if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new Cancelled();}
    private void reserve(int n)throws IOException{check();if(n<0||n>limit-written)throw new Limit();}
    @Override public void write(int b)throws IOException{reserve(1);target.write(b);written++;}
    @Override public void write(byte[] b,int off,int len)throws IOException{reserve(len);target.write(b,off,len);written+=len;}
    @Override public void flush()throws IOException{check();target.flush();}
    // The owner closes the underlying stream (including after cancellation).
    @Override public void close()throws IOException{target.close();}
}

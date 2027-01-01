package cz.mysync.app;

/** One in-memory operation, shared by foreground and background sync. No activity data persisted here. */
final class BatchProgress {
    enum Result { TRANSFERRED, CURRENT, WAITING, DIFFERENT, ERROR }
    final String title;
    final boolean readOnly;
    volatile java.time.LocalDate from,to;
    private final long started=System.nanoTime();
    private long plannedAt,endedAt;
    private int total=-1,completed,transferred,current,waiting,different,errors;
    private String activity="",phase="Načítám seznam aktivit…";
    private boolean cancel,finished,failed;
    BatchProgress(String title,boolean readOnly){this.title=title;this.readOnly=readOnly;}
    synchronized void plan(int count){total=Math.max(0,count);plannedAt=System.nanoTime();}
    synchronized void activity(String name){activity=name;}
    synchronized void phase(String message){phase=message;}
    synchronized void item(Result result){
        if(finished||total<0||completed>=total)return;
        completed++;
        switch(result){
            case TRANSFERRED:transferred++;break;
            case CURRENT:current++;break;
            case WAITING:waiting++;break;
            case DIFFERENT:different++;break;
            case ERROR:errors++;break;
        }
    }
    synchronized void cancel(){if(!finished)cancel=true;}
    synchronized boolean cancelled(){return cancel;}
    synchronized void finish(boolean failed){this.failed=failed;finished=true;endedAt=System.nanoTime();}
    synchronized Snapshot snapshot(){
        long now=finished?endedAt:System.nanoTime();
        long elapsed=Math.max(0,(now-started)/1000000000L);
        long eta=total>=0&&completed>=2&&!finished?Math.max(0,Math.round((now-plannedAt)/1e9*(total-completed)/completed)):-1;
        return new Snapshot(total,completed,transferred,current,waiting,different,errors,activity,phase,cancel,finished,failed,elapsed,eta);
    }
    static final class Snapshot {
        final int total,completed,transferred,current,waiting,different,errors;
        final String activity,phase;
        final boolean cancel,finished,failed;
        final long elapsed,eta;
        Snapshot(int total,int completed,int transferred,int current,int waiting,int different,int errors,String activity,String phase,boolean cancel,boolean finished,boolean failed,long elapsed,long eta){
            this.total=total;this.completed=completed;this.transferred=transferred;this.current=current;this.waiting=waiting;this.different=different;this.errors=errors;
            this.activity=activity;this.phase=phase;this.cancel=cancel;this.finished=finished;this.failed=failed;this.elapsed=elapsed;this.eta=eta;
        }
        int percent(){return total<0?-1:total==0?100:Math.min(100,(int)(100L*completed/total));}
        String terminal(){return cancel?"Přerušeno":failed||errors>0?"Dokončeno s chybami":"Dokončeno";}
    }
}

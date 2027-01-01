package cz.mysync.app;

import java.util.*;

/** Heuristic over paired timestamped record fields. Does not alter FIT or identify the emitting sensor. */
final class CadenceLock {
    static final int MAX_GAP=10, MAX_MISS=8, MIN_SPAN=60, MIN_PAIRS=15;
    static final double TOLERANCE=4;
    static final int MAX_POINTS=700,MAX_SEGMENTS=12;
    static final class Point{
        final long index,time,chain;final double hr,cad;
        Point(long index,long time,long chain,double hr,double cad){this.index=index;this.time=time;this.chain=chain;this.hr=hr;this.cad=cad;}
    }
    static final class Segment{
        final long start,end;final int factor,n;final double agreement,correlation,range;final boolean high;
        final double jump;
        Segment(long start,long end,int factor,int n,double agreement,double correlation,double range,double jump){
            this.start=start;this.end=end;this.factor=factor;this.n=n;this.agreement=agreement;this.correlation=correlation;this.range=range;this.jump=jump;
            high=end-start>=120&&agreement>=0.85&&range>=8&&correlation>=0.8;
        }
        long duration(){return end-start;}
    }
    static final class Result{
        final boolean supported,adequate;final long paired,records,seconds,first,last,suspectSeconds;
        final List<Segment> segments;final List<Point> points;final int factor;
        Result(boolean supported,boolean adequate,long paired,long records,long seconds,long first,long last,long suspectSeconds,List<Segment> segments,List<Point> points,int factor){
            this.supported=supported;this.adequate=adequate;this.paired=paired;this.records=records;this.seconds=seconds;this.first=first;this.last=last;
            this.suspectSeconds=suspectSeconds;this.segments=Collections.unmodifiableList(segments);this.points=Collections.unmodifiableList(points);this.factor=factor;
        }
        boolean high(){for(Segment s:segments)if(s.high)return true;return false;}
    }
    private final ArrayList<Point> points=new ArrayList<>();
    private final ArrayList<Segment> segments=new ArrayList<>();
    private long index,paired,seconds,first=-1,last=-1,previous=-1,suspectSeconds,stride=1,chain;
    private double lastHR=Double.NaN;
    private final Tracker direct=new Tracker(1),doubled=new Tracker(2);
    private void save(Segment s){
        suspectSeconds+=s.duration();
        segments.add(s);
        segments.sort(Comparator.comparing((Segment v)->!v.high).thenComparing(Comparator.comparingLong(Segment::duration).reversed()));
        if(segments.size()>MAX_SEGMENTS)segments.remove(segments.size()-1);
    }
    private final class Tracker{
        final int factor;long start=-1,lastClose=-1,lastSeen=-1;int n,close;
        double sx,sy,sxx,syy,sxy,min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY,jump=Double.NaN;
        long totalClose;
        Tracker(int factor){this.factor=factor;}
        void reset(){
            start=lastClose=lastSeen=-1;n=close=0;sx=sy=sxx=syy=sxy=0;min=Double.POSITIVE_INFINITY;max=Double.NEGATIVE_INFINITY;jump=Double.NaN;
        }
        void finish(){
            if(start>=0&&lastClose-start>=MIN_SPAN&&n>=MIN_PAIRS&&close>=0.8*n){
                double den=Math.sqrt(Math.max(0,n*sxx-sx*sx)*Math.max(0,n*syy-sy*sy));
                double corr=den>0?(n*sxy-sx*sy)/den:0;
                save(new Segment(start,lastClose,factor,n,(double)close/n,corr,max-min,jump));
            }
            reset();
        }
        void sample(long t,double hr,double cad,double previousHr){
            double x=cad*factor;boolean match=Math.abs(hr-x)<=TOLERANCE&&x>=40&&x<=235;
            if(match)totalClose++;
            if(start>=0&&(t-lastSeen>MAX_GAP||t-lastClose>MAX_MISS+MAX_GAP||!match&&t-lastClose>MAX_MISS))finish();
            if(start<0){
                if(!match)return;
                start=t;lastClose=t;jump=Double.isFinite(previousHr)?Math.abs(hr-previousHr):Double.NaN;
            }
            lastSeen=t;n++;if(match){close++;lastClose=t;}
            sx+=x;sy+=hr;sxx+=x*x;syy+=hr*hr;sxy+=x*hr;min=Math.min(min,x);max=Math.max(max,x);
        }
    }
    void sample(long t,double hr,double cad){
        long i=index++;
        boolean valid=t>=0&&Double.isFinite(hr)&&hr>=40&&hr<=235&&Double.isFinite(cad)&&cad>=30&&cad<=235;
        if(t>=0){if(first<0)first=t;last=Math.max(last,t);}
        if(!valid||previous>=0&&(t<=previous||t-previous>MAX_GAP)){
            direct.finish();doubled.finish();previous=-1;lastHR=Double.NaN;chain++;
        }
        // Keep bounded evenly thinned graph points, with invalid records marking gaps.
        if(t>=0&&i%stride==0){
            if(points.size()>=MAX_POINTS){stride*=2;points.removeIf(p->p.index%stride!=0);}
            if(i%stride==0)points.add(new Point(i,t,chain,valid?hr:Double.NaN,valid?cad:Double.NaN));
        }
        if(!valid)return;
        paired++;if(previous>=0)seconds+=t-previous;
        direct.sample(t,hr,cad,lastHR);doubled.sample(t,hr,cad,lastHR);
        previous=t;lastHR=hr;
    }
    Result result(SyncRules.Sport sport,boolean singleSession,boolean validCrc){
        direct.finish();doubled.finish();
        boolean supported=singleSession&&(sport==SyncRules.Sport.WALK||sport==SyncRules.Sport.RUN||sport==SyncRules.Sport.CYCLE);
        boolean adequate=supported&&validCrc&&paired>=MIN_PAIRS&&seconds>=MIN_SPAN;
        int factor=segments.isEmpty()?(doubled.totalClose>direct.totalClose?2:1):segments.get(0).factor;
        return new Result(supported,adequate,paired,index,seconds,first,last,adequate?Math.min(suspectSeconds,seconds):0,
            adequate?new ArrayList<>(segments):Collections.emptyList(),adequate?new ArrayList<>(points):Collections.emptyList(),factor);
    }
}

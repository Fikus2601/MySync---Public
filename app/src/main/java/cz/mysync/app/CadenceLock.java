package cz.mysync.app;

import java.util.*;

/** Contextual heuristic over timestamped FIT records; never changes the recording or diagnoses a sensor. */
final class CadenceLock {
    static final int MAX_GAP=10, MAX_MISS=8, MIN_SPAN=60, MIN_PAIRS=15, CONTEXT=30;
    static final double TOLERANCE=4;
    static final int MAX_POINTS=700,MAX_SEGMENTS=12;
    static final class Point{
        final long index,time,chain;final double hr,cad;
        Point(long index,long time,long chain,double hr,double cad){this.index=index;this.time=time;this.chain=chain;this.hr=hr;this.cad=cad;}
    }
    static final class Segment{
        final long start,end; final int factor,n; final double agreement,correlation,range,jump;
        final boolean high,entry,exit,stableSpeed,terrainChecked,dynamic,repeated;
        Segment(long start,long end,int factor,int n,double agreement,double correlation,double range,
                double jump,boolean entry,boolean exit,boolean stableSpeed,boolean terrainChecked,boolean dynamic,boolean repeated,boolean high){
            this.start=start;this.end=end;this.factor=factor;this.n=n;this.agreement=agreement;this.correlation=correlation;this.range=range;
            this.jump=jump;this.entry=entry;this.exit=exit;this.stableSpeed=stableSpeed;this.terrainChecked=terrainChecked;this.dynamic=dynamic;this.repeated=repeated;this.high=high;
        }
        long duration(){return end-start;}
    }
    static final class Result{
        final boolean supported,adequate;final long paired,records,seconds,first,last,suspectSeconds,unconfirmed;
        final List<Segment> segments;final List<Point> points;final int factor;
        Result(boolean supported,boolean adequate,long paired,long records,long seconds,long first,long last,long suspectSeconds,long unconfirmed,List<Segment> segments,List<Point> points,int factor){
            this.supported=supported;this.adequate=adequate;this.paired=paired;this.records=records;this.seconds=seconds;this.first=first;this.last=last;
            this.suspectSeconds=suspectSeconds;this.unconfirmed=unconfirmed;this.segments=Collections.unmodifiableList(segments);this.points=Collections.unmodifiableList(points);this.factor=factor;
        }
        boolean high(){for(Segment s:segments)if(s.high)return true;return false;}
    }
    private static final class Sample{
        final long t;final double hr,cad,speed,alt;
        Sample(long t,double hr,double cad,double speed,double alt){this.t=t;this.hr=hr;this.cad=cad;this.speed=speed;this.alt=alt;}
    }
    /** Small time-local context; grade is an approximate net slope, not a sensor diagnosis. */
    private static final class Window{
        int n,ns,na;long first=-1,last=-1,firstAltT,lastAltT;double hr,cad,speed,firstAlt,lastAlt;
        void add(Sample s){
            if(first<0)first=s.t;last=s.t;n++;hr+=s.hr;cad+=s.cad;
            if(Double.isFinite(s.speed)){ns++;speed+=s.speed;}
            if(Double.isFinite(s.alt)){if(na++==0){firstAlt=s.alt;firstAltT=s.t;}lastAlt=s.alt;lastAltT=s.t;}
        }
        boolean valid(){return n>=5&&last-first>=12;}
        double hr(){return hr/n;}double cad(){return cad/n;}double speed(){return ns>=5?speed/ns:Double.NaN;}
        double grade(){double v=speed();return na>=5&&lastAltT-firstAltT>=12&&v>=0.5?100*(lastAlt-firstAlt)/(v*(lastAltT-firstAltT)):Double.NaN;}
    }
    private static final class Transition{
        final boolean evidence,speed,terrain;final double delta;
        Transition(Window outside,Window inside,int factor){
            double a=outside.speed(),b=inside.speed(),g1=outside.grade(),g2=inside.grade();
            speed=Double.isFinite(a)&&Double.isFinite(b)&&a>=0.5&&b>=0.5&&Math.abs(a-b)<=Math.max(0.35,0.12*Math.max(a,b));
            terrain=Double.isFinite(g1)&&Double.isFinite(g2);
            delta=outside.valid()&&inside.valid()?Math.abs(outside.hr()-inside.hr()):Double.NaN;
            // Do not count stationary/resting HR or changes explained by a clear change in effort.
            evidence=outside.valid()&&inside.valid()&&delta>=10&&Math.abs(outside.hr()-factor*outside.cad())>=8
                &&Math.abs(outside.cad()-inside.cad())<=5
                &&(!Double.isFinite(a)||!Double.isFinite(b)||speed)
                &&(!terrain||Math.abs(g1-g2)<=5);
        }
    }
    private final ArrayList<Point> points=new ArrayList<>();
    private final ArrayList<Segment> segments=new ArrayList<>();
    private final ArrayDeque<Sample> recent=new ArrayDeque<>();
    private final ArrayList<Candidate> pending=new ArrayList<>();
    private long index,paired,seconds,first=-1,last=-1,previous=-1,suspectSeconds,stride=1,chain,unconfirmed;
    private SyncRules.Sport sport;
    private long previousContextEnd=-1,previousContextChain=-1;
    private Window previousContextWindow;
    private final Tracker direct=new Tracker(1),doubled=new Tracker(2);
    CadenceLock(SyncRules.Sport sport){this.sport=sport;}
    private Window between(long from,long to){
        Window w=new Window();for(Sample p:recent)if(p.t>=from&&p.t<=to)w.add(p);return w;
    }
    private final class Candidate{
        final long start,end;final int factor,n;final double agreement,correlation,range;final Window[] before,after={new Window(),new Window(),new Window()};final Window opening,closing;final long candidateChain;
        Candidate(Tracker t,double correlation){
            start=t.start;end=t.lastClose;factor=t.factor;n=t.n;agreement=(double)t.close/t.n;this.correlation=correlation;range=t.max-t.min;
            before=t.before;opening=t.opening;closing=between(end-CONTEXT,end);candidateChain=chain;
            for(Sample p:recent)addAfter(p);
        }
        int contextLength(){return sport==SyncRules.Sport.WALK&&factor==1?3*CONTEXT:CONTEXT;}
        void addAfter(Sample p){if(p.t>end&&p.t<=end+contextLength())after[(int)((p.t-end-1)/CONTEXT)].add(p);}
        Transition best(Window[] windows,Window inside){
            Transition best=new Transition(windows[0],inside,factor);
            for(int i=1;i<contextLength()/CONTEXT;i++){
                Transition next=new Transition(windows[i],inside,factor);
                if(next.evidence&&(!best.evidence||next.speed&&!best.speed||next.speed==best.speed&&next.delta>best.delta))best=next;
            }
            return best;
        }
        void finish(){
            Transition in=best(before,opening),out=best(after,closing);
            boolean context=in.evidence||out.evidence;
            boolean speed=(in.evidence&&in.speed)||(out.evidence&&out.speed);
            boolean terrain=(in.evidence&&in.speed&&in.terrain)||(out.evidence&&out.speed&&out.terrain);
            boolean dynamic=end-start>=120&&agreement>=0.85&&range>=8&&correlation>=0.8;
            // Walking HR routinely approaches the actual steps/min. Even good correlation is
            // not enough for this sport; require independent transition evidence for either factor.
            // Running/cycling dynamic agreement alone is noteworthy but never high confidence.
            boolean repeated=false;
            if(sport==SyncRules.Sport.WALK&&factor==1&&agreement>=0.85&&previousContextWindow!=null
                &&previousContextChain==candidateChain&&start>previousContextEnd&&start-previousContextEnd<=60){
                double a=previousContextWindow.speed(),b=opening.speed(),g1=previousContextWindow.grade(),g2=opening.grade();
                repeated=Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=0.35
                    &&Math.abs(previousContextWindow.cad()-opening.cad())<=5
                    &&(!Double.isFinite(g1)||!Double.isFinite(g2)||Math.abs(g1-g2)<=5);
            }
            if(!context&&!repeated&&(sport==SyncRules.Sport.WALK||!dynamic)){unconfirmed++;return;}
            if(context&&speed&&sport==SyncRules.Sport.WALK&&factor==1){previousContextEnd=end;previousContextChain=candidateChain;previousContextWindow=closing;}
            boolean high=context&&speed&&((in.evidence&&out.evidence)||dynamic)&&agreement>=0.85;
            double jump=in.evidence?in.delta:out.evidence?out.delta:Double.NaN;
            Segment s=new Segment(start,end,factor,n,agreement,correlation,range,jump,in.evidence,out.evidence,speed,terrain,dynamic,repeated,high);
            suspectSeconds+=s.duration();
            segments.add(s);
            segments.sort(Comparator.comparing((Segment v)->!v.high).thenComparing(Comparator.comparingLong(Segment::duration).reversed()));
            if(segments.size()>MAX_SEGMENTS)segments.remove(segments.size()-1);
        }
    }
    private void flushPending(Sample next){
        Iterator<Candidate> it=pending.iterator();
        while(it.hasNext()){
            Candidate c=it.next();
            if(next==null||next.t>c.end+c.contextLength()){c.finish();it.remove();}
            else c.addAfter(next);
        }
    }
    private final class Tracker{
        final int factor;long start=-1,lastClose=-1,lastSeen=-1;int n,close,tail;
        double sx,sy,sxx,syy,sxy,min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        double tx,ty,txx,tyy,txy;
        Window[] before;Window opening;
        Tracker(int factor){this.factor=factor;}
        void reset(){
            start=lastClose=lastSeen=-1;n=close=tail=0;sx=sy=sxx=syy=sxy=tx=ty=txx=tyy=txy=0;min=Double.POSITIVE_INFINITY;max=Double.NEGATIVE_INFINITY;before=null;opening=null;
        }
        void finish(){
            // Trim unmatched tail so it cannot dilute an otherwise valid interval.
            n-=tail;sx-=tx;sy-=ty;sxx-=txx;syy-=tyy;sxy-=txy;
            if(start>=0&&lastClose-start>=MIN_SPAN&&n>=MIN_PAIRS&&close>=0.8*n){
                double den=Math.sqrt(Math.max(0,n*sxx-sx*sx)*Math.max(0,n*syy-sy*sy));
                double corr=den>0?(n*sxy-sx*sy)/den:0;
                pending.add(new Candidate(this,corr));
            }
            reset();
        }
        void sample(Sample p){
            long t=p.t;double hr=p.hr,x=p.cad*factor;boolean match=Math.abs(hr-x)<=TOLERANCE&&x>=40&&x<=235;
            if(start>=0&&(t-lastSeen>MAX_GAP||t-lastClose>MAX_MISS+MAX_GAP||!match&&t-lastClose>MAX_MISS)){int old=pending.size();finish();if(pending.size()>old)pending.get(old).addAfter(p);}
            if(start<0){
                if(!match)return;
                start=t;lastClose=t;before=new Window[3];for(int j=0;j<3;j++)before[j]=between(t-(j+1)*CONTEXT,t-j*CONTEXT-1);opening=new Window();
            }
            if(t<=start+CONTEXT)opening.add(p);
            lastSeen=t;n++;
            sx+=x;sy+=hr;sxx+=x*x;syy+=hr*hr;sxy+=x*hr;
            if(match){close++;lastClose=t;tail=0;tx=ty=txx=tyy=txy=0;min=Math.min(min,x);max=Math.max(max,x);}
            else{tail++;tx+=x;ty+=hr;txx+=x*x;tyy+=hr*hr;txy+=x*hr;}
        }
    }
    void sample(long t,double hr,double cad){sample(t,hr,cad,Double.NaN,Double.NaN);}
    void sample(long t,double hr,double cad,double speed,double altitude){
        long i=index++;
        boolean valid=t>=0&&Double.isFinite(hr)&&hr>=40&&hr<=235&&Double.isFinite(cad)&&cad>=30&&cad<=235
            &&(!Double.isFinite(speed)||speed>=0.5);
        if(t>=0){if(first<0)first=t;last=Math.max(last,t);}
        if(!valid||previous>=0&&(t<=previous||t-previous>MAX_GAP)){
            direct.finish();doubled.finish();flushPending(null);recent.clear();previous=-1;chain++;
        }
        if(t>=0&&i%stride==0){
            if(points.size()>=MAX_POINTS){stride*=2;points.removeIf(p->p.index%stride!=0);}
            if(i%stride==0)points.add(new Point(i,t,chain,valid?hr:Double.NaN,valid?cad:Double.NaN));
        }
        if(!valid)return;
        paired++;if(previous>=0)seconds+=t-previous;
        Sample p=new Sample(t,hr,cad,speed,altitude);
        flushPending(p);
        direct.sample(p);doubled.sample(p);
        recent.addLast(p);while(!recent.isEmpty()&&(recent.peekFirst().t<t-3*CONTEXT||recent.size()>256))recent.removeFirst();
        previous=t;
    }
    Result result(SyncRules.Sport sport,boolean singleSession,boolean validCrc){
        this.sport=sport;direct.finish();doubled.finish();flushPending(null);
        boolean supported=singleSession&&(sport==SyncRules.Sport.WALK||sport==SyncRules.Sport.RUN||sport==SyncRules.Sport.CYCLE);
        boolean adequate=supported&&validCrc&&paired>=MIN_PAIRS&&seconds>=MIN_SPAN;
        int factor=segments.isEmpty()?(sport==SyncRules.Sport.CYCLE?1:2):segments.get(0).factor;
        return new Result(supported,adequate,paired,index,seconds,first,last,adequate?Math.min(suspectSeconds,seconds):0,adequate?unconfirmed:0,
            adequate?new ArrayList<>(segments):Collections.emptyList(),adequate?new ArrayList<>(points):Collections.emptyList(),factor);
    }
}

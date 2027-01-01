package cz.mysync.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.*;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private Store store;
    private LinearLayout root,body;
    private ScrollView scroll;
    private String screen="home";
    private int auditDays=7,auditSport=0,auditFilter=0,auditLimit=40;
    private LocalDate auditFrom,auditTo;
    private String detailGid="";
    private static final int FIT_OPEN=150,FIT_COMPARE=151,FIT_SAVE=152,FIT_CSV=153,FIT_RAW=154;
    private FitProfile fitProfile;
    private FitExplorer.Report fitReport,fitOther,exportReport;
    private FitExplorer.Key selectedFitField,exportField;
    private List<FitExplorer.Point> fitPoints;
    private List<FitExplorer.Sample> fitSamples;
    private int fitSampleOffset=0;
    private boolean fitSampleBusy=false;
    private List<FitExplorer.Comparison> fitComparison=Collections.emptyList();
    private String fitName="",fitOtherName="",fitOrigin="",fitBack="activities",fitSearch="",fitCategory="Všechny";
    private int fitTab=0,fitLimit=35,compareLimit=35;
    private boolean fitBusy=false,compareDiff=true,fitGraphBusy=false;
    private long fitOperation=0;

    private static final Locale CS=Locale.forLanguageTag("cs-CZ");

    private int bg,surface,ink,muted,accent,soft,border,success,warning,danger,accentText;
    private boolean dark;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private String lastSnapshot="";
    private String undoHistoryKey;
    private long undoHistoryUntil;
    private boolean renderedBusy;
    private BatchProgress shownBatch,dismissedBatch;
    private TextView progressHeading,progressCount,progressActivity,progressPhase,progressResults,progressTime,progressAction;
    private ProgressBar progressBar;

    private static final String[] KEYS={"blue","green","purple","orange","red"};
    private static final String[] NAMES={"Modrá","Zelená","Fialová","Oranžová","Červená"};
    private static final int[] LIGHT_ACC={0xff195cf2,0xff168c64,0xff8746dc,0xffdf731d,0xffdb425b};
    private static final int[] LIGHT_BG={0xffedf4ff,0xffeafbf2,0xfff4edff,0xfffff4e8,0xfffff0f2};
    private static final int[] LIGHT_SOFT={0xffdceaff,0xffd0f4e1,0xffe9d8ff,0xffffdfbe,0xffffd7df};
    private static final int[] DARK_ACC={0xff92b7ff,0xff73e4b7,0xffc7a6ff,0xffffbc83,0xffff91a8};
    private static final int[] DARK_BG={0xff111c30,0xff0f251f,0xff231b33,0xff2e2119,0xff2d1b25};
    private static final int[] DARK_SOFT={0xff243b63,0xff244c3c,0xff43315e,0xff583a24,0xff58303d};
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);store=new Store(this);restoreActivityFilters();
        if(b!=null){
            screen=b.getString("screen","home");if(screen.equals("fitExplorer"))screen="activities";
            detailGid=b.getString("detailGid","");
            undoHistoryKey=b.getString("undoHistoryKey");undoHistoryUntil=b.getLong("undoHistoryUntil",0);
            if(undoHistoryKey!=null&&HistoryRules.canUndo(SystemClock.elapsedRealtime(),undoHistoryUntil))scheduleUndoExpiry();else undoHistoryKey=null;
        }
        render(false);
        purgeFitShare();
        SyncJob.schedule(this,false);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("screen",screen);b.putString("detailGid",detailGid);
        b.putString("undoHistoryKey",undoHistoryKey);b.putLong("undoHistoryUntil",undoHistoryUntil);
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);render(true);}
    @Override protected void onResume(){super.onResume();if(store!=null){render(true);if(screen.equals("home")||screen.equals("activities"))maybeRefreshAudit();}timer.removeCallbacks(poll);timer.postDelayed(poll,700);}
    @Override protected void onPause(){super.onPause();timer.removeCallbacks(poll);}
    private final Runnable poll=new Runnable(){public void run(){
        if(!isFinishing()&&!isDestroyed()&&store!=null&&!screen.equals("settings")&&!screen.equals("fitExplorer")){
            boolean busy=Engine.BUSY.get();
            if(busy!=renderedBusy||shownBatch!=Engine.batch)render(true);
            else if(busy)updateProgress();
            else if(!snapshot().equals(lastSnapshot))render(true);
        }
        timer.postDelayed(this,850);
    }};
    // While an operation runs, never rebuild the view for changing activity names, counters or history.
    private String snapshot(){return Engine.BUSY.get()+"|"+
        store.prefs.getLong("last_sync",0)+"|"+store.prefs.getString("last_status","")+"|"+store.prefs.getLong("verified_at",0)+"|"+store.prefs.getInt("pending",0)+"|"+store.total()+"|"+store.prefs.getString("history","").hashCode()+"|"+store.prefs.getLong(AuditCache.REV,0)+"|"+store.sportsMask();}
    private void palette(){
        String mode=store.theme();dark=mode.equals("dark")||(mode.equals("system")&&((getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES));
        int p=Arrays.asList(KEYS).indexOf(store.color());if(p<0)p=0;
        bg=dark?DARK_BG[p]:LIGHT_BG[p];accent=dark?DARK_ACC[p]:LIGHT_ACC[p];soft=dark?DARK_SOFT[p]:LIGHT_SOFT[p];
        surface=dark?0xff1e2634:0xffffffff;ink=dark?0xfff1f4ff:0xff122143;muted=dark?0xffb7c3d6:0xff536887;border=dark?0xff394457:0xffdae4f2;
        accentText=dark?0xff142035:Color.WHITE;success=dark?0xff79e6ac:0xff08764a;warning=dark?0xffffca83:0xff9a4f0e;danger=dark?0xffffa2af:0xffb42641;
    }
    private GradientDrawable shape(int color,int r){return shape(color,r,0);}
    private GradientDrawable shape(int color,int r,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(r));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(color);t.setFontFeatureSettings("kern");
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void add(LinearLayout to,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);to.addView(v,lp);}
    private void space(LinearLayout to,int h){View v=new View(this);to.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void divide(LinearLayout to){View v=new View(this);v.setBackgroundColor(border);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(12);lp.bottomMargin=dp(12);to.addView(v,lp);}
    private void weight(LinearLayout to,View v){to.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private LinearLayout card(LinearLayout to,int gap){LinearLayout l=vertical();l.setBackground(shape(surface,18));l.setPadding(dp(16),dp(15),dp(16),dp(15));add(to,l,gap);return l;}
    private void title(LinearLayout l,String s){add(l,text(s,17,ink,true),0);}
    private void caption(LinearLayout l,String s,int gap){add(l,text(s,13,muted,false),gap);}
    private TextView button(String title,boolean strong,Runnable action){
        TextView b=text(title,15,strong?accentText:accent,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setPadding(dp(12),dp(9),dp(12),dp(9));
        b.setBackground(shape(strong?accent:soft,12));b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->action.run());return b;
    }
    private void buttonTo(LinearLayout l,String title,boolean strong,int gap,Runnable action){add(l,button(title,strong,action),gap);}
    private TextView badge(String t,int c){
        TextView v=text(t,12,c,true);v.setPadding(dp(8),dp(5),dp(8),dp(5));v.setBackground(shape(dark?0xff293443:0xfff1f5fa,999));return v;
    }
    private int statusColor(String status){
        if(status.equals("Online")||VerifyRules.success(status)||status.equals(VerifyRules.LEGACY_VERIFIED))return success;
        if(status.equals("FIT nelze ověřit")||status.equals("Nedostupné")||status.equals("Chyba")||status.equals(VerifyRules.ERROR))return danger;
        if(status.equals("FIT se liší")||status.equals("Neplatný klíč")||status.equals("Chybí klíč")||status.equals("Omezení API")||status.equals(VerifyRules.WAITING))return warning;
        return muted;
    }
    private void render(boolean keepScroll){
        if(isDestroyed())return;int y=(keepScroll&&scroll!=null)?scroll.getScrollY():0;palette();lastSnapshot=snapshot();renderedBusy=Engine.BUSY.get();shownBatch=Engine.batch;
        root=vertical();root.setBackgroundColor(bg);
        root.setOnApplyWindowInsetsListener((v,in)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(a.left,a.top,a.right,a.bottom);}
            else v.setPadding(0,in.getSystemWindowInsetTop(),0,in.getSystemWindowInsetBottom());
            return in;
        });
        getWindow().getDecorView().setSystemUiVisibility(dark?0:(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        if(Build.VERSION.SDK_INT>=30&&getWindow().getInsetsController()!=null){
            int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(dark?0:mask,mask);
        }
        LinearLayout head=horizontal();head.setPadding(dp(20),dp(10),dp(20),dp(10));
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.icon);logo.setBackground(shape(accent,12));logo.setClipToOutline(true);
        head.addView(logo,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout brand=vertical();brand.setPadding(dp(10),0,0,0);weight(head,brand);add(brand,text("MySync",25,ink,true),0);caption(brand,"Verze 1.6.1",0);
        TextView gear=button("⚙",false,()->open("settings"));gear.setTextSize(22);head.addView(gear,new LinearLayout.LayoutParams(dp(48),dp(44)));
        add(root,head,0);
        progressHeading=progressCount=progressActivity=progressPhase=progressResults=progressTime=progressAction=null;progressBar=null;
        if(!screen.equals("settings")&&!screen.equals("fitExplorer"))buildProgress(root);
        scroll=new ScrollView(this);scroll.setFillViewport(false);body=vertical();body.setPadding(dp(16),dp(3),dp(16),dp(18));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(screen.equals("settings"))settings();else if(screen.equals("history"))history();else if(screen.equals("activities"))activities();else if(screen.equals("auditDetail"))auditDetail();else if(screen.equals("fitExplorer"))fitExplorer();else home();
        LinearLayout nav=horizontal();nav.setPadding(dp(10),dp(6),dp(10),dp(6));nav.setBackgroundColor(surface);
        String[] screens={"home","activities","history","settings"},names={"Přehled","Aktivity","Historie","Nastavení"};
        for(int i=0;i<screens.length;i++){
            final String key=screens[i];boolean chosen=key.equals(screen)||key.equals("activities")&&(screen.equals("auditDetail")||screen.equals("fitExplorer"));
            TextView t=text(names[i],13,chosen?accent:muted,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(46));
            if(chosen)t.setBackground(shape(soft,12));t.setOnClickListener(v->open(key));weight(nav,t);
        }
        buildUndoBar(root);add(root,nav,0);setContentView(root);root.requestApplyInsets();if(y>0)scroll.post(()->scroll.scrollTo(0,y));
    }
    private String duration(long sec){
        if(sec<0)return "—";return sec>=3600?String.format(CS,"%d:%02d:%02d",sec/3600,sec/60%60,sec%60):String.format(CS,"%d:%02d",sec/60,sec%60);
    }
    private void setText(TextView view,String value){if(view!=null&&!value.contentEquals(view.getText()))view.setText(value);}
    private void buildProgress(LinearLayout parent){
        BatchProgress b=shownBatch;BatchProgress.Snapshot q=b==null?null:b.snapshot();
        if(q!=null&&q.finished&&(b==dismissedBatch||renderedBusy))q=null;
        if(q==null&&!renderedBusy)return;
        LinearLayout c=vertical();c.setBackground(shape(surface,16));c.setPadding(dp(14),dp(10),dp(14),dp(8));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(dp(16),dp(0),dp(16),dp(8));parent.addView(c,cp);
        LinearLayout top=horizontal();progressHeading=text("",16,ink,true);weight(top,progressHeading);
        progressCount=text("",15,accent,true);top.addView(progressCount);add(c,top,0);
        progressBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);progressBar.setProgressTintList(ColorStateList.valueOf(accent));progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(soft));
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(accent));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(9));bp.topMargin=dp(7);c.addView(progressBar,bp);
        progressActivity=text("",14,ink,true);progressActivity.setSingleLine(true);progressActivity.setEllipsize(android.text.TextUtils.TruncateAt.END);add(c,progressActivity,5);
        progressPhase=text("",13,muted,false);progressPhase.setSingleLine(true);progressPhase.setEllipsize(android.text.TextUtils.TruncateAt.END);add(c,progressPhase,2);
        progressResults=text("",13,ink,false);add(c,progressResults,5);
        progressTime=text("",12,muted,false);add(c,progressTime,4);
        if(q!=null){
            LinearLayout actions=horizontal();
            final boolean finished=q.finished;
            progressAction=button(finished?"Zavřít souhrn":"Zastavit",false,()->{
                if(finished){dismissedBatch=b;render(true);}
                else if(Engine.batch==b){b.cancel();updateProgress();}
            });
            progressAction.setMinHeight(dp(38));progressAction.setTextSize(13);weight(actions,progressAction);
            if(finished&&b.readOnly&&q.different>0&&b.from!=null&&b.to!=null){
                TextView sync=button("Synchronizovat období…",true,()->periodDialog(b.from,b.to));sync.setTextSize(12);sync.setMinHeight(dp(38));
                LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-2,1);sp.leftMargin=dp(6);actions.addView(sync,sp);
            }
            add(c,actions,5);
        }
        updateProgress();
    }
    private void updateProgress(){
        if(progressHeading==null)return;
        BatchProgress b=shownBatch;BatchProgress.Snapshot q=b==null?null:b.snapshot();
        if(q==null||q.finished&&renderedBusy){
            setText(progressHeading,"Probíhá operace");setText(progressPhase,Engine.runningMessage);
            if(!progressBar.isIndeterminate())progressBar.setIndeterminate(true);
            progressCount.setVisibility(View.GONE);progressActivity.setVisibility(View.GONE);
            progressResults.setVisibility(View.GONE);progressTime.setVisibility(View.GONE);return;
        }
        int percent=q.percent();boolean unknown=percent<0&&!q.finished;
        if(progressBar.isIndeterminate()!=unknown)progressBar.setIndeterminate(unknown);
        if(!unknown)progressBar.setProgress(Math.max(0,percent));
        setText(progressHeading,q.finished?q.terminal():b.title);
        setText(progressCount,q.total<0?"":Math.max(0,percent)+" % · "+q.completed+"/"+q.total);
        setText(progressActivity,q.finished?b.title:q.activity.isEmpty()?"Příprava":q.activity);
        setText(progressPhase,q.finished?(q.failed&&!q.cancel&&(q.total<0||q.completed<q.total)?q.phase:q.cancel?"Již potvrzené aktivity zůstávají uloženy.":q.total==0?"Žádné aktivity ke zpracování.":"Výsledky zůstanou v historii."):
            q.cancel?"Zastavuji po dokončení aktuálního požadavku…":q.phase);
        setText(progressResults,(b.readOnly?"Shodné "+q.current+" · Odlišné "+q.different:"Přeneseno a ověřeno "+q.transferred+" · Již aktuální "+q.current)
            +"  ·  Čeká "+q.waiting+"  ·  Chyby "+q.errors);
        setText(progressTime,"Uplynulo "+duration(q.elapsed)+(q.finished?"":q.eta<0?"  ·  Odhad: počítám…":"  ·  Zbývá cca "+duration(q.eta)));
        if(progressAction!=null&&!q.finished){
            setText(progressAction,q.cancel?"Zastavuji…":"Zastavit");progressAction.setEnabled(!q.cancel);
        }
    }
    private void open(String s){if(screen.equals("fitExplorer")&&!s.equals("fitExplorer"))clearFit();screen=s;render(false);if(s.equals("activities")||s.equals("home"))maybeRefreshAudit();}
    private String time(long millis){
        if(millis<=0)return "Zatím neproběhlo";
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d. M. yyyy, HH:mm",Locale.forLanguageTag("cs-CZ")));
    }
    private void serviceRow(LinearLayout parent,int drawable,String label,String key,String sub){
        LinearLayout row=horizontal();ImageView logo=new ImageView(this);logo.setImageResource(drawable);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout shortcut=new FrameLayout(this);shortcut.setBackground(shape(soft,12));
        FrameLayout.LayoutParams iconParams=new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.CENTER);
        shortcut.addView(logo,iconParams);
        TextView arrow=text("↗",13,accent,true);arrow.setGravity(Gravity.CENTER);arrow.setBackground(shape(surface,6));
        FrameLayout.LayoutParams arrowParams=new FrameLayout.LayoutParams(dp(17),dp(17),Gravity.TOP|Gravity.RIGHT);
        shortcut.addView(arrow,arrowParams);
        shortcut.setContentDescription("Otevřít "+label);shortcut.setFocusable(true);shortcut.setClickable(true);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        shortcut.setOnClickListener(v->{if(!ServiceLinks.home(this,key.equals("garmin"),store.intervalsTarget()))toast("Odkaz se nepodařilo otevřít.");});
        row.addView(shortcut,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout names=vertical();names.setPadding(dp(12),0,dp(6),0);weight(row,names);
        add(names,text(label,15,ink,true),0);
        String status=store.service(key);if(status.equals("Neověřeno")&&store.prefs.getString(key,"").isEmpty())status="Chybí klíč";
        String detail=status.equals("Online")?"API klíč platný":store.prefs.getString(key+"_error","");
        caption(names,detail.isEmpty()?sub:detail,3);
        row.addView(badge(status,statusColor(status)),new LinearLayout.LayoutParams(-2,-2));add(parent,row,0);
    }
    private void home(){
        LinearLayout connect=card(body,4);title(connect,"Stav připojení");space(connect,14);
        serviceRow(connect,R.drawable.garmin,"Garmin Connect","garmin","Zdroj aktivit");
        divide(connect);serviceRow(connect,R.drawable.intervals,"Intervals.icu","intervals","Cíl synchronizace");
        buttonTo(connect,Engine.BUSY.get()?"Probíhá operace…":"Ověřit připojení",false,15,this::check);
        caption(connect,"Poslední kontrola · "+time(store.prefs.getLong("verified_at",0)),9);
        homeAudit();
        LinearLayout status=card(body,12);String s=Engine.BUSY.get()?"Probíhá operace…":store.prefs.getString("last_status","Připraveno k synchronizaci");
        add(status,text(s,18,ink,true),0);caption(status,"Poslední synchronizace · "+time(store.prefs.getLong("last_sync",0)),6);
        caption(status,store.sportsMask()==0?"Žádné sporty vybrány":store.hasKeys()&&store.automatic()?"Automaticky každých "+store.interval()+" min (podle Androidu)":(store.hasKeys()?"Automatická synchronizace vypnutá":"Nejprve připoj obě služby"),5);
        StringBuilder sports=new StringBuilder();
        for(SyncRules.Sport sport:SyncRules.Sport.values())if(store.sportEnabled(sport)){if(sports.length()>0)sports.append(" · ");sports.append(sport.label);}
        if(sports.length()>0)caption(status,sports.toString(),6);
        divide(status);LinearLayout counts=horizontal();LinearLayout one=vertical(),two=vertical();weight(counts,one);weight(counts,two);
        caption(one,"FIT přeneseno",0);add(one,text(String.valueOf(store.total()),29,accent,true),2);
        caption(two,"Čeká na přenos",0);add(two,text(String.valueOf(store.sportsMask()==0?0:store.prefs.getInt("pending",0)),29,ink,true),2);add(status,counts,0);
        divide(status);
        int pendingVerification=store.verificationCount(VerifyRules.WAITING),failedVerification=store.verificationCount(VerifyRules.ERROR);
        add(status,text("Čeká na zpracování: "+pendingVerification,14,pendingVerification>0?warning:muted,false),0);
        add(status,text("Chyby zpracování: "+failedVerification,14,failedVerification>0?danger:muted,false),5);
        if(pendingVerification+failedVerification>0)buttonTo(status,"Ověřit zpracování",false,9,this::verifyProcessing);
        buttonTo(body,Engine.BUSY.get()?"Synchronizace probíhá…":"Synchronizovat nyní",true,13,()->{LocalDate t=LocalDate.now();sync(t.minusDays(store.days()-1),t,false);});
        buttonTo(body,"Synchronizovat období",false,7,this::periodDialog);
        LinearLayout row=horizontal();weight(row,text("Poslední synchronizace",17,ink,true));row.addView(button("Historie",false,()->open("history")),new LinearLayout.LayoutParams(-2,-2));add(body,row,17);
        JSONArray hist=store.visibleHistory();
        if(hist.length()==0){LinearLayout empty=card(body,4);caption(empty,"Zatím zde nejsou žádné přenosy.",0);}
        for(int i=0;i<Math.min(3,hist.length());i++){JSONObject a=hist.optJSONObject(i);if(a!=null)event(a,body);}
        TextView foot=text("Přenos originálních FIT souborů",12,muted,false);foot.setGravity(Gravity.CENTER);add(body,foot,19);
    }
    private void restoreActivityFilters(){
        ActivityFilters f=store.filters();auditDays=f.days;auditSport=f.sport;auditFilter=f.state;auditFrom=f.from;auditTo=f.to;
    }
    private void rememberActivityFilters(){
        ActivityFilters f=new ActivityFilters(auditDays,auditSport,auditFilter,auditFrom==null?"":auditFrom.toString(),auditTo==null?"":auditTo.toString(),LocalDate.now());
        store.saveFilters(f);
    }
    private LocalDate rangeTo(){return auditDays==0&&auditTo!=null?auditTo:LocalDate.now();}
    private LocalDate rangeFrom(){return auditDays==0&&auditFrom!=null?auditFrom:rangeTo().minusDays(Math.max(1,auditDays)-1);}
    private int auditMask(){return ActivityFilters.sportMask(auditSport,store.sportsMask());}
    /** Shared stats selection for both screens. List's status filter never changes counts. */
    private AuditCache.View selectedAudit(){return AuditCache.read(store,rangeFrom(),rangeTo(),auditMask());}
    private String periodLabel(){
        return auditDays==0?shortDate(rangeFrom())+" – "+shortDate(rangeTo()):auditDays==1?"Dnes":"Posledních "+auditDays+" dní";
    }
    private String shortDate(LocalDate date){return date.format(DateTimeFormatter.ofPattern("d. M. yyyy",CS));}
    private String sportLabel(){
        if(auditSport==0)return "Povolené sporty";
        if(auditSport==AuditRules.ALL_SPORTS)return "Všechny podporované sporty";
        for(SyncRules.Sport sport:SyncRules.Sport.values())if(auditSport==sport.bit)return sport.label;
        return "Povolené sporty";
    }
    private String dateLabel(String date){
        if(date.length()>=10)try{
            String day=shortDate(LocalDate.parse(date.substring(0,10)));
            return date.length()>=16?day+" · "+date.substring(11,16):day;
        }catch(Exception ignored){}
        return date;
    }
    private int auditColor(AuditRules.Status state){
        switch(state){
            case VERIFIED:return success;
            case WAITING:case UNVERIFIED:return warning;
            case MISSING:case ERROR:return danger;
            default:return muted;
        }
    }
    private String sportGlyph(SyncRules.Sport sport){
        switch(sport){case RUN:return "🏃";case CYCLE:return "🚴";case SWIM:return "🏊";case WALK:return "🚶";default:return "🏋";}
    }
    private int sportColor(SyncRules.Sport sport){
        switch(sport){case RUN:return dark?0xff92b7ff:0xff5598ec;case CYCLE:return dark?0xff73e4b7:0xff29b781;
            case SWIM:return dark?0xffc7a6ff:0xff9d78e4;case WALK:return dark?0xfff0d978:0xffb39426;default:return dark?0xffffbc83:0xffeda75f;}
    }
    private void cacheCaption(LinearLayout parent,AuditCache.View data){
        if(data.loaded==0)caption(parent,"Přehled zatím nebyl načten.",8);
        else{
            if(!data.complete())add(parent,text("Načteno "+data.loaded+" z "+data.requested+" dní · neúplný přehled",13,warning,true),8);
            caption(parent,"Aktualizováno · "+time(data.latest)+(data.oldest!=data.latest?" · nejstarší data "+time(data.oldest):""),7);
            if(!dataConnection())caption(parent,"Offline · uložená data",4);
        }
        String error=store.prefs.getString("audit_error","");
        if(!error.isEmpty())add(parent,text("Poslední načtení selhalo: "+error,12,warning,false),5);
    }
    private boolean dataConnection(){
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        return cm!=null&&cm.getActiveNetwork()!=null;
    }
    private void countLine(LinearLayout parent,String name,int n,int color){
        LinearLayout line=horizontal();TextView symbol=text("●",13,color,true);line.addView(symbol);TextView label=text(name,12,ink,false);
        label.setPadding(dp(6),0,dp(3),0);weight(line,label);line.addView(text(String.valueOf(n),14,ink,true));add(parent,line,5);
    }
    private final class CompletenessRing extends View {
        private final AuditCache.View data;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        CompletenessRing(AuditCache.View data){super(MainActivity.this);this.data=data;
            setContentDescription(data.complete()&&data.counts.percent()>=0?"Kompletnost "+data.counts.percent()+" procent":"Kompletnost zatím nelze určit");}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float cx=getWidth()/2f,cy=getHeight()/2f;
            float radius=Math.min(cx,cy)-dp(8),stroke=dp(8);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(stroke);paint.setColor(border);
            canvas.drawCircle(cx,cy,radius,paint);
            if(data.complete()&&data.counts.garmin>0&&data.counts.verified>0){
                paint.setColor(success);canvas.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,-90,360f*data.counts.verified/data.counts.garmin,false,paint);
            }
            paint.setStyle(Paint.Style.FILL);paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(24));paint.setColor(ink);
            canvas.drawText(data.complete()&&data.counts.percent()>=0?data.counts.percent()+" %":"—",cx,cy-dp(2),paint);
            paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(dp(11));paint.setColor(muted);
            canvas.drawText(data.counts.verified+" ze "+data.counts.garmin,cx,cy+dp(17),paint);
        }
    }
    private void homeAudit(){
        AuditCache.View data=selectedAudit();
        LinearLayout c=card(body,12);LinearLayout header=horizontal();weight(header,text("Kompletnost aktivit",17,ink,true));
        TextView refresh=button("↻",false,this::refreshAudit);refresh.setTextSize(20);refresh.setContentDescription("Obnovit kompletnost aktivit");
        header.addView(refresh,new LinearLayout.LayoutParams(dp(42),dp(40)));add(c,header,0);
        caption(c,periodLabel()+" · "+sportLabel(),5);
        if(auditMask()==0)caption(c,"Žádné sporty ve výběru.",8);
        else if(data.loaded>0){
            LinearLayout r=horizontal();r.addView(new CompletenessRing(data),new LinearLayout.LayoutParams(dp(108),dp(108)));
            LinearLayout counts=vertical();counts.setPadding(dp(10),0,0,0);weight(r,counts);
            countLine(counts,"Zpracováno",data.counts.verified,success);
            countLine(counts,"Čeká na zpracování",data.counts.waiting,warning);
            countLine(counts,"Chybí v Intervals",data.counts.missing,danger);
            if(data.counts.unverified>0)countLine(counts,"FIT neověřen",data.counts.unverified,warning);
            if(data.counts.error>0)countLine(counts,"Chyby",data.counts.error,danger);
            add(c,r,8);
            if(data.complete()&&data.counts.garmin==0)caption(c,"Žádné zaznamenané aktivity ve vybraných sportech.",4);
            if(data.counts.onlyIntervals>0)caption(c,"Pouze v načteném seznamu Intervals: "+data.counts.onlyIntervals,4);
        }
        cacheCaption(c,data);
        buttonTo(c,"Zobrazit aktivity  ›",false,10,()->{auditLimit=40;open("activities");});
    }
    private void maybeRefreshAudit(){
        if(auditMask()!=0&&store.hasKeys()&&!Engine.BUSY.get()&&dataConnection()&&(!store.wifi()||wifiConnected())){
            AuditCache.View v=selectedAudit();
            if(!v.complete())refreshAudit(true);
        }
    }
    private void refreshAudit(){refreshAudit(false);}
    private void refreshAudit(boolean silent){
        if(!idle())return;
        if(!store.hasKeys()){open("settings");toast("Nejprve ulož oba API klíče.");return;}
        if(store.wifi()&&!wifiConnected()){toast("Je zapnutá synchronizace pouze přes Wi-Fi.");return;}
        if(!dataConnection()){toast("Bez internetu zůstává poslední načtený přehled.");return;}
        LocalDate from=rangeFrom(),to=rangeTo();
        new Thread(()->{
            boolean ok=Engine.refreshAudit(this,from,to,msg->{});
            runOnUiThread(()->{if(!isDestroyed()){render(true);if(!silent||!ok)toast(ok?"Aktivity načteny.":"Načtení se nezdařilo. Uložený přehled zůstává.");}});
        },"mysync-audit").start();
        timer.postDelayed(()->{if(!isDestroyed())render(true);},100);
    }
    private void auditPeriodDialog(){
        String[] labels={"Dnes","Posledních 7 dní","Posledních 30 dní","Posledních 90 dní","Vlastní rozsah"};
        int[] days={1,7,30,90,0};int chosen=1;for(int j=0;j<days.length;j++)if(days[j]==auditDays)chosen=j;
        new AlertDialog.Builder(this,dialogTheme()).setTitle("Období aktivit").setSingleChoiceItems(labels,chosen,(d,w)->{
            d.dismiss();if(days[w]==0)customAuditPeriod();else{auditDays=days[w];auditFrom=null;auditTo=null;rememberActivityFilters();auditLimit=40;render(false);maybeRefreshAudit();}
        }).setNegativeButton("Zrušit",null).show();
    }
    private void customAuditPeriod(){
        LocalDate today=LocalDate.now();LocalDate[] dates={rangeFrom(),rangeTo()};
        LinearLayout panel=vertical();panel.setPadding(dp(20),dp(8),dp(20),dp(8));
        TextView a=button("Od: "+dates[0],false,()->{}),b=button("Do: "+dates[1],false,()->{});
        a.setOnClickListener(v->pickDate(dates,0,a,today));b.setOnClickListener(v->pickDate(dates,1,b,today));add(panel,a,4);add(panel,b,7);
        AlertDialog d=new AlertDialog.Builder(this,dialogTheme()).setTitle("Vlastní rozsah").setView(panel).setNegativeButton("Zrušit",null).setPositiveButton("Zobrazit",null).create();
        d.setOnShowListener(v->d.getButton(-1).setOnClickListener(w->{
            if(dates[1].isBefore(dates[0])||dates[1].isAfter(today)||java.time.temporal.ChronoUnit.DAYS.between(dates[0],dates[1])>365){toast("Zvol platné období nejvýše jednoho roku.");return;}
            auditDays=0;auditFrom=dates[0];auditTo=dates[1];rememberActivityFilters();auditLimit=40;d.dismiss();render(false);maybeRefreshAudit();
        }));d.show();
    }
    private void sportDialog(){
        String[] labels={"Povolené sporty","Všechny podporované sporty","Běh","Cyklistika","Plavání","Silové cvičení","Chůze"};
        int[] masks={0,AuditRules.ALL_SPORTS,1,2,4,8,16};int selected=0;for(int j=0;j<masks.length;j++)if(masks[j]==auditSport)selected=j;
        new AlertDialog.Builder(this,dialogTheme()).setTitle("Zobrazit sporty").setSingleChoiceItems(labels,selected,(d,w)->{
            auditSport=masks[w];rememberActivityFilters();auditLimit=40;d.dismiss();render(false);
        }).setNegativeButton("Zrušit",null).show();
    }
    private void metric(LinearLayout parent,String label,String val,int color){
        LinearLayout box=vertical();box.setGravity(Gravity.CENTER);TextView name=text(label,12,muted,false);name.setGravity(Gravity.CENTER);add(box,name,0);
        TextView value=text(val,24,color,true);value.setGravity(Gravity.CENTER);add(box,value,2);weight(parent,box);
    }
    private String dashIfNoData(AuditCache.View view,int n){return view.loaded==0?"—":String.valueOf(n);}
    private void sportBar(LinearLayout parent,SyncRules.Sport sport,AuditRules.Counts count){
        LinearLayout r=horizontal();r.addView(text(sportGlyph(sport),19,ink,false));
        TextView label=text(sport.label,14,ink,false);label.setPadding(dp(7),0,0,0);weight(r,label);
        r.addView(text(count.verified+"/"+count.garmin,14,ink,true));add(parent,r,9);
        LinearLayout bar=horizontal();bar.setBackground(shape(border,12));bar.setClipToOutline(true);
        if(count.garmin>0&&count.verified>0){
            View fill=new View(this);fill.setBackgroundColor(sportColor(sport));bar.addView(fill,new LinearLayout.LayoutParams(0,dp(7),count.verified));
            if(count.garmin>count.verified){View empty=new View(this);bar.addView(empty,new LinearLayout.LayoutParams(0,dp(7),count.garmin-count.verified));}
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(7));lp.topMargin=dp(4);parent.addView(bar,lp);
    }
    private boolean filterMatches(AuditCache.Item item){return auditFilter==0||auditFilter==1&&item.state==AuditRules.Status.VERIFIED||auditFilter==2&&item.state!=AuditRules.Status.VERIFIED;}
    private void filterButton(LinearLayout parent,String label,int value){
        TextView b=button(label,auditFilter==value,()->{auditFilter=value;rememberActivityFilters();auditLimit=40;render(true);});
        b.setTextSize(12);b.setPadding(dp(4),dp(6),dp(4),dp(6));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        if(parent.getChildCount()>0)lp.leftMargin=dp(5);parent.addView(b,lp);
    }
    private String measurements(AuditRules.Source s){
        List<String> bits=new ArrayList<>();
        if(Double.isFinite(s.meters)&&s.meters>0&&s.sport!=SyncRules.Sport.STRENGTH)
            bits.add(s.sport==SyncRules.Sport.SWIM?String.format(CS,"%.0f m",s.meters):String.format(CS,"%.2f km",s.meters/1000));
        if(Double.isFinite(s.seconds)&&s.seconds>=0){
            long total=Math.round(s.seconds);bits.add(total>=3600?String.format(CS,"%d:%02d:%02d",total/3600,total/60%60,total%60):String.format(CS,"%d:%02d",total/60,total%60));
        }
        return String.join(" · ",bits);
    }
    private void activities(){
        add(body,text("Aktivity",25,ink,true),4);
        buttonTo(body,"📂  Otevřít vlastní FIT soubor",false,8,()->pickFit(false));
        LinearLayout controls=horizontal();weight(controls,button(periodLabel()+"  ▾",false,this::auditPeriodDialog));
        TextView refresh=button("↻",false,this::refreshAudit);refresh.setTextSize(23);refresh.setContentDescription("Obnovit přehled aktivit");
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(dp(48),-2);rp.leftMargin=dp(8);controls.addView(refresh,rp);add(body,controls,8);
        buttonTo(body,sportLabel()+"  ▾",false,6,this::sportDialog);
        AuditCache.View data=selectedAudit();AuditRules.Counts counts=data.counts;
        LinearLayout stats=card(body,10),metrics=horizontal();
        metric(metrics,"Garmin",dashIfNoData(data,counts.garmin),ink);metric(metrics,"Intervals",dashIfNoData(data,counts.intervals),ink);
        metric(metrics,"FIT ověřen",dashIfNoData(data,counts.verified),success);add(stats,metrics,0);
        divide(stats);title(stats,"Kompletnost podle sportu");
        if(auditMask()==0)caption(stats,"Nejsou povoleny žádné sporty. Změň filtr nebo nastavení.",8);
        else if(data.loaded>0)for(SyncRules.Sport sport:SyncRules.Sport.values())if(SyncRules.enabled(auditMask(),sport))
            sportBar(stats,sport,data.sports.getOrDefault(sport,new AuditRules.Counts()));
        cacheCaption(stats,data);
        caption(stats,"Počítá pouze zaznamenané aktivity Garmin v podporovaných sportech. Jiné zdroje a ruční záznamy se nezapočítávají.",5);
        if(counts.onlyIntervals>0)caption(stats,"Pouze v Intervals: "+counts.onlyIntervals+" · mimo procento kompletnosti.",5);
        if(store.hasKeys()&&auditMask()!=0&&(!data.complete()||counts.unverified>0)){
            buttonTo(stats,"Ověřit všechny neověřené",true,10,this::confirmVerifyOriginals);
            caption(stats,"Porovnání originálních FIT souborů bez změny aktivit.",4);
        }
        if(data.loaded==0){buttonTo(stats,"Načíst aktivity",false,10,this::refreshAudit);return;}
        add(body,text("Seznam aktivit",17,ink,true),14);
        LinearLayout filters=horizontal();filterButton(filters,"Všechny · "+data.items.size(),0);filterButton(filters,"Hotovo · "+counts.verified,1);
        filterButton(filters,"Nevyřešené · "+(data.items.size()-counts.verified),2);add(body,filters,6);
        int total=0,displayed=0;
        for(AuditCache.Item item:data.items){
            if(!filterMatches(item))continue;total++;if(displayed>=auditLimit)continue;displayed++;
            AuditRules.Source source=item.row.source;LinearLayout c=card(body,7),r=horizontal();
            TextView glyph=text(sportGlyph(source.sport),23,ink,false);glyph.setGravity(Gravity.CENTER);glyph.setBackground(shape(soft,11));
            r.addView(glyph,new LinearLayout.LayoutParams(dp(42),dp(42)));
            LinearLayout info=vertical();info.setPadding(dp(10),0,dp(4),0);weight(r,info);add(info,text(source.name,15,ink,true),0);
            String summary=measurements(source);caption(info,dateLabel(source.date)+(summary.isEmpty()?"":" · "+summary),3);
            r.addView(text("›",24,muted,true));add(c,r,0);
            TextView status=badge(item.state.label,auditColor(item.state));LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=dp(7);c.addView(status,sp);
            c.setClickable(true);c.setFocusable(true);c.setOnClickListener(v->{detailGid=source.gid;screen="auditDetail";render(false);});
        }
        if(total==0){LinearLayout c=card(body,8);caption(c,"V tomto výběru nejsou žádné aktivity.",0);}
        if(total>displayed)buttonTo(body,"Načíst dalších "+Math.min(40,total-displayed),false,8,()->{auditLimit+=40;render(true);});
    }
    private void step(LinearLayout c,String label,String description,int state){
        LinearLayout r=horizontal();TextView icon=text(state==1?"✓":state==2?"!":"○",20,state==1?success:state==2?danger:warning,true);
        icon.setGravity(Gravity.CENTER);icon.setBackground(shape(soft,99));r.addView(icon,new LinearLayout.LayoutParams(dp(34),dp(34)));
        LinearLayout t=vertical();t.setPadding(dp(10),0,0,0);weight(r,t);add(t,text(label,14,ink,true),0);if(!description.isEmpty())caption(t,description,3);add(c,r,10);
    }
    private void auditDetail(){
        LinearLayout header=horizontal();TextView back=button("‹",false,()->open("activities"));back.setTextSize(24);back.setContentDescription("Zpět na aktivity");
        header.addView(back,new LinearLayout.LayoutParams(dp(48),-2));TextView head=text("Detail aktivity",22,ink,true);head.setPadding(dp(10),0,0,0);weight(header,head);add(body,header,4);
        AuditCache.Item item=null;AuditCache.View data=selectedAudit();
        for(AuditCache.Item candidate:data.items)if(detailGid.equals(candidate.row.source.gid)){item=candidate;break;}
        if(item==null){LinearLayout empty=card(body,8);caption(empty,"Aktivita už není v aktuálním přehledu.",0);return;}
        final AuditCache.Item current=item;AuditRules.Row row=current.row;AuditRules.Source source=row.source;
        LinearLayout c=card(body,10);title(c,source.name);caption(c,dateLabel(source.date)+" · "+source.sport.label,5);
        String summary=measurements(source);if(!summary.isEmpty())add(c,text(summary,20,accent,true),9);
        TextView badge=badge(current.state.label,auditColor(current.state));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.topMargin=dp(8);c.addView(badge,bp);
        caption(c,current.reason,7);divide(c);title(c,"Stav synchronizace");
        step(c,"Garmin Connect",row.garmin?"Aktivita nalezena v načteném seznamu.":"V načteném seznamu Garmin nenalezena.",row.garmin?1:0);
        step(c,"Import do Intervals",row.matches==0?"Čeká na import.":row.matches>1?"Nalezeno více odpovídajících aktivit.":row.sportMatch?"Odpovídající Garmin ID nalezeno.":"Typ sportu nesouhlasí.",row.matches==1&&row.sportMatch?1:row.matches>0?2:0);
        step(c,"Originální FIT",current.transferred?"Originální FIT potvrzen nebo přenos evidován v MySync.":"Originální FIT zatím není potvrzen.",current.transferred?1:0);
        step(c,"Zpracování",current.state==AuditRules.Status.VERIFIED?"Poslední potvrzení · "+time(current.proof):current.state==AuditRules.Status.WAITING?"Čeká na potvrzení analýzy.":"Zpracování originálu nepotvrzeno.",current.state==AuditRules.Status.VERIFIED?1:current.state==AuditRules.Status.ERROR?2:0);
        caption(c,"Načteno · "+time(row.at),9);
        divide(c);LinearLayout links=horizontal();
        if(LinkRules.activity(true,source.gid)!=null)weight(links,activityLink(true,source.gid));
        if(LinkRules.activity(false,row.id)!=null){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(8);links.addView(activityLink(false,row.id),lp);}
        if(links.getChildCount()>0)add(c,links,0);
        if(row.canSync(store.sportsMask()))buttonTo(c,current.transferred?"Znovu synchronizovat":"Synchronizovat aktivitu",true,9,()->confirmOne(row));
        else if(!store.sportEnabled(source.sport))caption(c,"Pro přenos nejprve povol tento sport v nastavení.",8);
        else caption(c,"Přenos je možný až po nalezení jednoznačné shody obou služeb.",8);
        buttonTo(c,"Obnovit přehled",false,8,this::refreshAudit);
        LinearLayout fit=card(body,12);title(fit,"FIT soubor");
        caption(fit,"Originální záznam z Garmin Connect. Čtení dat bez zásahu do aktivity.",6);
        if(SyncRules.validGarminId(source.gid)){
            buttonTo(fit,"Prozkoumat FIT soubor  ›",true,10,()->garminExplore(source.gid,source.name,0));
            LinearLayout actions=horizontal();weight(actions,button("Uložit FIT",false,()->garminExplore(source.gid,source.name,1)));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(8);
            actions.addView(button("Sdílet FIT",false,()->garminExplore(source.gid,source.name,2)),lp);add(fit,actions,7);
        }else caption(fit,"Originální Garmin ID není k dispozici.",7);
    }
    // FIT explorer is a sub-screen of Activities, never a new main navigation tab.
    private void clearFit(){
        fitOperation++;fitBusy=false;fitGraphBusy=false;fitReport=null;fitOther=null;selectedFitField=null;fitPoints=null;
        fitComparison=Collections.emptyList();fitOrigin="";fitSearch="";fitCategory="Všechny";
        fitName="";fitOtherName="";fitSamples=null;fitSampleBusy=false;exportReport=null;exportField=null;
    }
    private void fitBack(){
        if(selectedFitField!=null){selectedFitField=null;fitPoints=null;fitGraphBusy=false;render(false);return;}
        String back=fitBack;open(back);
    }
    private FitProfile getFitProfile()throws IOException{
        if(fitProfile==null)fitProfile=FitProfile.read(getResources().openRawResource(R.raw.fit_fields));
        return fitProfile;
    }
    private String fileName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return FitExplorer.shorten(c.getString(0),100);
        }catch(Exception ignored){}
        return "Vlastní FIT";
    }
    private void pickFit(boolean compare){
        if(fitBusy){toast("FIT se právě načítá.");return;}
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        try{startActivityForResult(intent,compare?FIT_COMPARE:FIT_OPEN);}catch(Exception e){toast("Výběr souboru není dostupný.");}
    }
    private void setFit(FitExplorer.Report report,String name,String origin,String back){
        fitReport=report;fitName=name;fitOrigin=origin;fitBack=back;fitOther=null;fitOtherName="";
        fitComparison=Collections.emptyList();fitTab=0;fitLimit=35;compareLimit=35;fitSearch="";fitCategory="Všechny";selectedFitField=null;fitPoints=null;
        screen="fitExplorer";render(false);
    }
    private void garminExplore(String gid,String name,int action){
        if(fitBusy){toast("FIT se právě načítá.");return;}
        if(!SyncRules.validGarminId(gid)){toast("Chybí platné Garmin ID.");return;}
        if(store.prefs.getString("garmin","").isEmpty()){toast("Nejprve ulož Garmin API klíč.");return;}
        if(!dataConnection()){toast("Pro stažení originálu je potřeba internet.");return;}
        if(store.wifi()&&!wifiConnected()){toast("Je zapnutý přenos pouze přes Wi-Fi.");return;}
        if(!Engine.BUSY.compareAndSet(false,true)){toast("Probíhá jiná operace. Zkus to za chvíli.");return;}
        final long operation=++fitOperation;fitBusy=true;Engine.runningMessage="Stahuji originální FIT…";
        String back="auditDetail";screen="fitExplorer";fitBack=back;fitReport=null;selectedFitField=null;render(false);
        new Thread(()->{
            FitExplorer.Report r=null;String error="";
            try{r=FitExplorer.read(new Api(store).originalFit(gid),getFitProfile());}
            catch(Exception e){error=e instanceof IOException&&!(e instanceof java.net.SocketTimeoutException)&&!(e instanceof java.net.UnknownHostException)?e.getMessage():Api.message(e);}
            finally{Engine.BUSY.set(false);}
            final FitExplorer.Report result=r;final String issue=error;
            runOnUiThread(()->{
                if(isDestroyed()||operation!=fitOperation)return;fitBusy=false;
                if(result==null){open(back);fitError(issue);return;}
                setFit(result,name,"Garmin · "+gid,back);
                if(action==1)exportFit(FIT_SAVE,null);else if(action==2)shareFit();
            });
        },"mysync-fit-download").start();
    }
    private void openLocalFit(Uri uri,boolean comparison){
        if(comparison&&fitReport==null)return;
        final FitExplorer.Report primary=fitReport;
        final long operation=++fitOperation;fitBusy=true;
        if(!comparison){fitBack="activities";screen="fitExplorer";fitReport=null;selectedFitField=null;}
        render(false);
        new Thread(()->{
            FitExplorer.Report result=null;List<FitExplorer.Comparison> pairs=null;String error="";
            final String name=fileName(uri);
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Soubor nelze otevřít.");
                result=FitExplorer.read(Fit.read(in),getFitProfile());
                if(comparison)pairs=FitExplorer.compare(primary,result);
            }catch(Exception e){error=e instanceof IOException?e.getMessage():"Soubor se nepodařilo načíst.";}
            final FitExplorer.Report r=result;final List<FitExplorer.Comparison> c=pairs;final String issue=error;
            runOnUiThread(()->{
                if(isDestroyed()||operation!=fitOperation)return;fitBusy=false;
                if(r==null||comparison&&c==null){if(!comparison)open("activities");else render(true);fitError(issue);return;}
                if(comparison){fitOther=r;fitOtherName=name;fitComparison=c;fitTab=3;compareLimit=35;render(false);}
                else setFit(r,name,"Místní soubor","activities");
            });
        },"mysync-fit-local").start();
    }
    private void fitError(String error){new AlertDialog.Builder(this,dialogTheme()).setTitle("FIT soubor nelze načíst").setMessage(error==null||error.isEmpty()?"Neznámá chyba. Zkus jiný FIT soubor.":error).setPositiveButton("OK",null).show();}
    private String exportBase(){
        String s=fitOrigin.startsWith("Garmin · ")?fitOrigin.substring(9):fitName.replaceFirst("(?i)\\.(fit|zip)$","");
        s=s.replaceAll("[^A-Za-z0-9._-]","_").replaceAll("^\\.+","");if(s.isEmpty())s="aktivita";
        return s.substring(0,Math.min(70,s.length()));
    }
    private void exportFit(int type,FitExplorer.Key key){
        if(fitReport==null||!idle())return;exportReport=fitReport;exportField=key;
        String suffix=type==FIT_SAVE?".fit":type==FIT_CSV?"-prehled.csv":key==null?"-vsechna-pole.csv":"-"+key.message+"-"+key.field+"-hodnoty.csv";
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(type==FIT_SAVE?"application/octet-stream":"text/csv");i.putExtra(Intent.EXTRA_TITLE,exportBase()+suffix);
        try{startActivityForResult(i,type);}catch(Exception e){exportReport=null;exportField=null;toast("Uložení souboru není dostupné.");}
    }
    private void writeExport(Uri uri,int type){
        final FitExplorer.Report report=exportReport;final FitExplorer.Key key=exportField;exportReport=null;exportField=null;
        if(report==null){toast("Otevři FIT znovu a opakuj uložení.");return;}
        if(!Engine.BUSY.compareAndSet(false,true)){toast("Počkej na dokončení jiné operace a ulož soubor znovu.");return;}
        final AtomicBoolean cancelled=new AtomicBoolean(false);
        Engine.runningMessage="Ukládám soubor…";
        AlertDialog progress=new AlertDialog.Builder(this,dialogTheme()).setTitle("Export souboru")
            .setMessage(type==FIT_SAVE?"Ukládám originální FIT…":"Ukládám CSV (nejvýše 64 MiB)…")
            .setNegativeButton("Přerušit",(d,w)->cancelled.set(true)).setCancelable(false).create();
        progress.show();
        new Thread(()->{
            String msg="Soubor uložen.";
            // Bound every write, including a provider that would otherwise consume the entire device.
            try(OutputStream target=getContentResolver().openOutputStream(uri,"wt")){
                if(target==null)throw new IOException("Nelze zapisovat.");
                ExportLimits out=new ExportLimits(target,type==FIT_SAVE?ExportLimits.FIT_BYTES:ExportLimits.CSV_BYTES,cancelled::get);
                if(type==FIT_SAVE)out.write(report.bytes);else if(type==FIT_CSV)FitExplorer.summary(report,out);else FitExplorer.values(report,key,out);
                out.flush();
            }catch(ExportLimits.Limit e){msg="Dosažen limit 64 MiB. Export je neúplný; zkus export jediného pole.";}
            catch(ExportLimits.Cancelled e){msg="Export přerušen. Cílový soubor může být neúplný.";}
            catch(Exception e){msg="Uložení se nezdařilo. Cílový soubor může být neúplný.";}
            final String result=msg;Engine.BUSY.set(false);
            runOnUiThread(()->{if(!isDestroyed()){progress.dismiss();toast(result);}});
        },"mysync-fit-export").start();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request<FIT_OPEN||request>FIT_RAW)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){if(request>=FIT_SAVE){exportReport=null;exportField=null;}return;}
        if(request==FIT_OPEN||request==FIT_COMPARE)openLocalFit(data.getData(),request==FIT_COMPARE);
        else writeExport(data.getData(),request);
    }
    private void purgeFitShare(){FitShareProvider.purge(this,false);}
    private void shareFit(){
        if(fitReport==null)return;
        if(!Engine.BUSY.compareAndSet(false,true)){toast("Počkej na dokončení jiné operace.");return;}
        FitExplorer.Report r=fitReport;String base=exportBase();
        Engine.runningMessage="Připravuji sdílení FIT…";
        new Thread(()->{
            File target=null;
            try{
                purgeFitShare();File dir=new File(getCacheDir(),"fit-share");if(!dir.exists()&&!dir.mkdirs())throw new IOException();
                // Limit the cumulative cache, not only individual files.
                long used=0;File[] copies=dir.listFiles();if(copies==null)throw new IOException();
                for(File file:copies)if(file.isFile())used+=file.length();
                if(used+r.bytes.length>64L*1024*1024)throw new IOException("Dočasné úložiště sdílení je plné.");
                target=new File(dir,base+"-"+UUID.randomUUID()+".fit");
                try(OutputStream out=new FileOutputStream(target)){out.write(r.bytes);}
                Uri uri=Uri.parse("content://"+FitShareProvider.AUTHORITY+"/share/"+Uri.encode(target.getName()));
                runOnUiThread(()->{
                    try{
                        if(isDestroyed())return;Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/octet-stream");
                        i.putExtra(Intent.EXTRA_STREAM,uri);i.setClipData(ClipData.newRawUri("FIT",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(i,"Sdílet originální FIT"));
                    }catch(Exception e){toast("Sdílení není dostupné.");}
                    finally{Engine.BUSY.set(false);}
                });
            }catch(Exception e){
                if(target!=null)target.delete();
                Engine.BUSY.set(false);runOnUiThread(()->{if(!isDestroyed())toast("FIT se nepodařilo připravit ke sdílení. Dočasné úložiště lze vyčistit v nastavení.");});
            }
        },"mysync-fit-share").start();
    }
    private String num(long value){return String.format(CS,"%,d",value);}
    private String fitNumber(double n){return FitExplorer.format(n).replace('.',',');}
    private String fitCount(FitExplorer.Stats s,FitExplorer.Report r){
        return s==null?"—":num(s.valid)+" / "+num(r.count(s.key.message));
    }
    private int qualityColor(String s){return s.equals("Dostupná")?success:s.equals("Podezřelá")||s.equals("Neúplná")||s.equals("Neznámý formát")?warning:muted;}
    private void fitKV(LinearLayout c,String label,String value){
        LinearLayout r=horizontal();TextView l=text(label,13,muted,false);weight(r,l);
        TextView v=text(value,14,ink,true);v.setGravity(Gravity.END);v.setMaxWidth(dp(210));
        r.addView(v,new LinearLayout.LayoutParams(-2,-2));add(c,r,7);
    }
    private void fitExplorer(){
        LinearLayout h=horizontal();TextView b=button("‹",false,this::fitBack);b.setTextSize(24);b.setContentDescription("Zpět");h.addView(b,new LinearLayout.LayoutParams(dp(48),-2));
        LinearLayout labels=vertical();labels.setPadding(dp(10),0,0,0);weight(h,labels);add(labels,text(selectedFitField!=null?"Detail metriky":"Průzkumník FIT",22,ink,true),0);
        if(fitReport!=null)caption(labels,fitName,2);add(body,h,4);
        if(fitReport==null){LinearLayout c=card(body,10);title(c,fitBusy?"Načítám FIT soubor…":"Soubor není otevřen");caption(c,fitBusy?"Čtu data a kontroluji strukturu souboru. Aktivita zůstává beze změny.":"Otevři soubor z telefonu nebo z detailu aktivity.",8);return;}
        if(selectedFitField!=null){fitFieldDetail();return;}
        if(fitBusy)caption(body,"Načítám druhý FIT…",7);
        LinearLayout tabs=horizontal();String[] titles={"Přehled","Metriky","Snímače","Porovnání"};
        for(int i=0;i<titles.length;i++){
            int tab=i;TextView v=button(titles[i],fitTab==i,()->{fitTab=tab;selectedFitField=null;render(false);});
            v.setTextSize(12);v.setPadding(dp(4),dp(6),dp(4),dp(6));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(4);tabs.addView(v,lp);
        }
        add(body,tabs,10);
        if(fitTab==1)fitMetrics();else if(fitTab==2)fitDevices();else if(fitTab==3)fitCompare();else fitOverview();
    }
    private void fitOverview(){
        FitExplorer.Report r=fitReport;LinearLayout c=card(body,10);title(c,"Obsah souboru");caption(c,fitOrigin+" · pouze pro čtení",5);
        LinearLayout counts=horizontal();metric(counts,"Záznamy",num(r.count(20)),accent);metric(counts,"Typy zpráv",num(r.messages.size()),ink);metric(counts,"Pole s daty",num(r.withData()),success);add(c,counts,12);
        divide(c);fitKV(c,"Velikost",num(r.bytes.length)+" B");
        fitKV(c,"FIT protokol",(r.protocol>>4)+"."+(r.protocol&15));
        fitKV(c,"Verze profilu",r.profileVersion/100+"."+String.format(Locale.ROOT,"%02d",r.profileVersion%100));
        fitKV(c,"Celkem zpráv",num(r.totalMessages));fitKV(c,"Různých polí",num(r.fields.size()));
        add(c,text(r.crc&&r.headerCrc?"✓  Kontrolní součet FIT v pořádku":"!  Kontrolní součet nesouhlasí",14,r.crc&&r.headerCrc?success:danger,true),10);
        caption(c,r.headerCrcPresent?"CRC hlavičky: "+(r.headerCrc?"v pořádku":"nesouhlasí"):"CRC hlavičky není uvedeno.",3);
        if(!r.crc||!r.headerCrc)caption(c,"Strukturu lze přečíst, ale obsah nemusí být spolehlivý. Export zachová i případnou chybu.",6);
        caption(c,"Počet polí znamená kombinace typu zprávy, čísla pole a vývojářského indexu, nikoli počet různých sportovních ukazatelů.",9);
        LinearLayout quality=card(body,10);title(quality,"Kontrola kvality dat");
        caption(quality,"Pokrytí vybraných záznamových polí. Chybějící údaje nemusí být pro daný sport ani zařízení očekávané.",6);
        qualityRow(quality,"Dechová frekvence",r.get(20,108));
        if((r.get(20,108)==null||r.get(20,108).valid==0)&&r.get(20,99)!=null)
            qualityRow(quality,"Dechová frekvence · pole 99 (legacy)",r.get(20,99));
        qualityRow(quality,"Ztráta rychlosti kroku",r.get(20,146));qualityRow(quality,"Poměr ztráty rychlosti",r.get(20,147));
        qualityRow(quality,"Tepová frekvence",r.get(20,3));qualityRow(quality,"Výkon",r.get(20,7));qualityRow(quality,"Kadence",r.get(20,4));
        qualityRow(quality,"Doba kontaktu se zemí",r.get(20,41));qualityRow(quality,"Délka kroku",r.get(20,85));
        qualityRow(quality,"Aerobní tréninkový efekt",r.get(18,24));qualityRow(quality,"Anaerobní tréninkový efekt",r.get(18,137));
        caption(quality,"Podezřelá = alespoň 20 shodných platných hodnot u vybraného průběhového pole. Nejde o diagnózu poruchy snímače.",10);
        cadenceQuality(r);
        LinearLayout info=card(body,10);title(info,"Typy zpráv");
        int shown=0;for(Map.Entry<Integer,Long> e:r.messages.entrySet()){if(shown++>=80){caption(info,"Další typy zpráv jsou dostupné v metrikách a exportu.",7);break;}fitKV(info,r.profile.message(e.getKey())+" ("+e.getKey()+")",num(e.getValue()));}
        LinearLayout exports=card(body,10);title(exports,"Soubor a export");
        buttonTo(exports,"Uložit originální FIT",true,9,()->exportFit(FIT_SAVE,null));buttonTo(exports,"Sdílet FIT",false,7,this::shareFit);
        buttonTo(exports,"CSV · přehled všech polí",false,7,()->exportFit(FIT_CSV,null));
        buttonTo(exports,"CSV · všechny zaznamenané hodnoty",false,7,()->exportFit(FIT_RAW,null));
        caption(exports,"Export může obsahovat polohu, zdravotní údaje i identifikátory zařízení. CSV export lze přerušit a je omezen na 64 MiB.",8);
    }
    private void cadenceQuality(FitExplorer.Report r){
        CadenceLock.Result result=r.cadenceLock;
        if(result==null)return;
        LinearLayout c=card(body,10);title(c,"Tep a kadence · cadence lock");
        if(!result.supported){
            caption(c,"Kontrola je určená pro jednu relaci chůze, běhu nebo cyklistiky.",7);return;
        }
        if(!result.adequate){
            add(c,badge("Nedostatek spolehlivých dat",warning),8);
            caption(c,"Pro vyhodnocení je nutný platný FIT a nejméně minuta spárovaných měření tepu a kadence (alespoň 15 vzorků).",6);
            fitKV(c,"Platné páry",num(result.paired)+" / "+num(result.records));return;
        }
        String status=result.segments.isEmpty()?(result.unconfirmed>0?"Shoda bez dalších známek chyby":"Bez zjištěného podezření"):result.high()?"Vysoké podezření":"Podezření";
        add(c,badge(status,result.segments.isEmpty()?(result.unconfirmed>0?muted:success):warning),8);
        fitKV(c,"Platné páry",num(result.paired)+" / "+num(result.records));
        fitKV(c,"Spárovaný čas",duration(result.seconds));
        if(!result.segments.isEmpty()){
            fitKV(c,"Podezřelý čas",duration(result.suspectSeconds));
            caption(c,"Posuzuje se shoda tepu s kadencí i změna tepu při podobném pohybu před úsekem nebo po něm. Jde o heuristiku, nikoli důkaz vadného snímače.",7);
            for(int j=0;j<Math.min(5,result.segments.size());j++){
                CadenceLock.Segment s=result.segments.get(j);
                divide(c);
                add(c,text(duration(s.start-result.first)+" – "+duration(s.end-result.first)+" · "+duration(s.duration()),14,ink,true),0);
                caption(c,(s.high?"Vysoké podezření":"Možná shoda")+" · kadence ×"+s.factor+" · shoda "+Math.round(s.agreement*100)+" % vzorků",4);
                if(s.entry||s.exit)caption(c,"Rozdíl tepu v okolí cca "+Math.round(s.jump)+" bpm "+(s.entry&&s.exit?"na obou hranách":s.entry?"před úsekem":"po úseku")+" při podobné kadenci"+(s.stableSpeed?", rychlosti":"")+(s.terrainChecked?" a sklonu.":".") ,3);
                if(s.dynamic)caption(c,"Tep sleduje i změny kadence.",3);
                if(s.repeated)caption(c,"Opakovaná shoda při podobném pohybu navazuje na předchozí podezřelý úsek.",3);
            }
        }else caption(c,result.unconfirmed>0?"Nalezená shoda sama o sobě nestačí k závěru. Chybí další známky chyby při podobném pohybu.":"Nenalezen dlouhodobý podezřelý úsek. Kratší nebo jiný typ chyby měření nelze vyloučit.",7);
        if(result.unconfirmed>0)fitKV(c,"Samotná shoda bez dalších známek",num(result.unconfirmed)+" úseků");
        divide(c);LinearLayout legend=horizontal();
        weight(legend,text("● Tep (bpm)",13,danger,true));
        weight(legend,text("● Kadence ×"+result.factor,13,accent,true));add(c,legend,0);
        CadenceGraph graph=new CadenceGraph(result);
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,dp(180));gp.topMargin=dp(8);c.addView(graph,gp);
        caption(c,"Čas od prvního časovaného záznamu. Kadence je škálovaná jen pro graf podle nejsilnějšího úseku; originál se nemění. Oranžově jsou podezřelé úseky.",7);
        if(!r.devices.isEmpty()){
            ArrayList<String> names=new ArrayList<>();
            for(FitExplorer.Device d:r.devices)if(!d.recorder&&names.size()<3)names.add(d.name(r.profile));
            if(!names.isEmpty())caption(c,"Zaznamenaná zařízení: "+String.join(" · ",names)+". FIT nemusí jednoznačně označovat zdroj každé hodnoty.",8);
            buttonTo(c,"Přehled snímačů",false,8,()->{fitTab=2;render(false);});
        }
    }
    private final class CadenceGraph extends View{
        final CadenceLock.Result r;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        CadenceGraph(CadenceLock.Result r){super(MainActivity.this);this.r=r;setContentDescription("Graf tepu a kadence v čase, s vyznačením podezřelých úseků");}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float left=dp(36),right=getWidth()-dp(8),top=dp(8),bottom=getHeight()-dp(22);
            if(right<=left||bottom<=top||r.last<=r.first)return;
            double lo=40,hi=240;
            for(CadenceLock.Point q:r.points)if(Double.isFinite(q.hr)&&Double.isFinite(q.cad)){
                lo=Math.min(lo,Math.min(q.hr,q.cad*r.factor));hi=Math.max(hi,Math.max(q.hr,q.cad*r.factor));
            }
            final double min=lo,max=hi;
            p.setStyle(Paint.Style.FILL);p.setColor(dark?0x55ffb74d:0x55f5a623);
            for(CadenceLock.Segment s:r.segments){
                float x1=left+(right-left)*(float)(s.start-r.first)/(r.last-r.first),x2=left+(right-left)*(float)(s.end-r.first)/(r.last-r.first);
                c.drawRect(x1,top,x2,bottom,p);
            }
            p.setTextSize(dp(10));p.setTypeface(Typeface.DEFAULT);p.setTextAlign(Paint.Align.RIGHT);
            for(int i=0;i<=4;i++){
                float y=bottom-(bottom-top)*i/4;double v=min+(max-min)*i/4;p.setColor(border);p.setStrokeWidth(dp(1));c.drawLine(left,y,right,y,p);
                p.setColor(muted);c.drawText(Long.toString(Math.round(v)),left-dp(4),y+dp(3),p);
            }
            c.save();c.clipRect(left,top,right,bottom);
            CadenceLock.Point prev=null;
            for(CadenceLock.Point q:r.points){
                if(prev!=null&&q.chain==prev.chain&&q.time>prev.time&&Double.isFinite(q.hr)&&Double.isFinite(prev.hr)&&Double.isFinite(q.cad)&&Double.isFinite(prev.cad)){
                    float x1=left+(right-left)*(float)(prev.time-r.first)/(r.last-r.first),x2=left+(right-left)*(float)(q.time-r.first)/(r.last-r.first);
                    p.setStrokeWidth(dp(2));p.setColor(danger);
                    c.drawLine(x1,bottom-(float)((prev.hr-min)/(max-min))*(bottom-top),x2,bottom-(float)((q.hr-min)/(max-min))*(bottom-top),p);
                    p.setColor(accent);c.drawLine(x1,bottom-(float)((prev.cad*r.factor-min)/(max-min))*(bottom-top),x2,bottom-(float)((q.cad*r.factor-min)/(max-min))*(bottom-top),p);
                }prev=q;
            }
            c.restore();p.setColor(muted);p.setTextAlign(Paint.Align.LEFT);c.drawText("0:00",left,getHeight()-dp(4),p);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText(duration(r.last-r.first),right,getHeight()-dp(4),p);
        }
    }
    private void qualityRow(LinearLayout c,String label,FitExplorer.Stats s){
        LinearLayout r=horizontal();LinearLayout l=vertical();weight(r,l);add(l,text(label,14,ink,true),0);
        if(s!=null)caption(l,fitCount(s,fitReport)+" platných"+(s.numeric()?" · průměr "+fitNumber(s.mean)+" "+s.unit():""),2);
        else caption(l,"Pole se v souboru nevyskytuje",2);
        String q=s==null?"Nezaznamenaná":s.quality(fitReport.count(s.key.message));r.addView(badge(q,qualityColor(q)));add(c,r,11);
        if(s!=null){r.setFocusable(true);r.setOnClickListener(v->openFitField(s));}
    }
    private void searchFit(){
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Název, message nebo field");search.setText(fitSearch);
        new AlertDialog.Builder(this,dialogTheme()).setTitle("Vyhledat pole").setView(search).setNegativeButton("Zrušit",null).setPositiveButton("Hledat",(d,w)->{fitSearch=search.getText().toString().trim();fitLimit=35;render(false);}).show();
    }
    private void filterFit(){
        String[] filters={"Všechny","Základní","Dynamika","Fyziologie","GPS / terén","Zařízení / technické","Ostatní","Neznámé","Neúplné / podezřelé"};
        new AlertDialog.Builder(this,dialogTheme()).setTitle("Kategorie polí").setSingleChoiceItems(filters,Arrays.asList(filters).indexOf(fitCategory),(d,w)->{fitCategory=filters[w];fitLimit=35;d.dismiss();render(false);}).setNegativeButton("Zrušit",null).show();
    }
    private int fitRank(FitExplorer.Stats s){return s.key.message==20&&s.info!=null?0:s.key.message==18&&s.info!=null?1:s.info!=null?2:3;}
    private void fitMetrics(){
        LinearLayout options=horizontal();weight(options,button(fitSearch.isEmpty()?"⌕ Hledat":FitExplorer.shorten(fitSearch,18),false,this::searchFit));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(7);options.addView(button(fitCategory+" ▾",false,this::filterFit),lp);add(body,options,9);
        if(!fitSearch.isEmpty())buttonTo(body,"Zrušit hledání",false,5,()->{fitSearch="";fitLimit=35;render(false);});
        FitExplorer.Report r=fitReport;List<FitExplorer.Stats> fields=new ArrayList<>(r.fields.values());fields.sort(Comparator.comparingInt(this::fitRank).thenComparing(s->s.key));
        String q=fitSearch.toLowerCase(CS);int total=0;
        for(FitExplorer.Stats s:fields){
            String cat=FitProfile.category(s.key.message,s.info),quality=s.quality(r.count(s.key.message));
            if(!fitCategory.equals("Všechny")&&!(fitCategory.equals("Neúplné / podezřelé")?!quality.equals("Dostupná"):fitCategory.equals(cat)))continue;
            String name=s.label()+" "+s.name+" "+r.profile.message(s.key.message)+" "+s.key+" "+(s.info==null?"neznámé":"");
            if(!name.toLowerCase(CS).contains(q))continue;if(++total>fitLimit)continue;
            LinearLayout c=card(body,7);LinearLayout row=horizontal();LinearLayout left=vertical();weight(row,left);
            add(left,text(s.label(),15,ink,true),0);caption(left,r.profile.message(s.key.message)+" · "+s.key+(s.unit().isEmpty()?"":" · "+s.unit()),3);
            row.addView(text("›",24,muted,true));add(c,row,0);
            LinearLayout bottom=horizontal();weight(bottom,text(fitCount(s,r)+(s.numeric()?" · Ø "+fitNumber(s.mean):""),13,muted,false));bottom.addView(badge(quality,qualityColor(quality)));add(c,bottom,8);
            c.setFocusable(true);c.setOnClickListener(v->openFitField(s));
        }
        if(total==0)caption(body,"Žádná pole neodpovídají výběru.",14);
        if(total>fitLimit)buttonTo(body,"Dalších "+Math.min(35,total-fitLimit)+" z "+total+" polí",false,9,()->{fitLimit+=35;render(true);});
        caption(body,"Zobrazeno "+Math.min(total,fitLimit)+" / "+total+" polí. Neznámá pole jsou čtena dle datového typu bez odhadování jednotek.",12);
    }
    private void openFitField(FitExplorer.Stats s){
        selectedFitField=s.key;fitTab=1;fitPoints=null;fitSamples=null;fitSampleOffset=0;fitSampleBusy=true;fitGraphBusy=s.numeric()&&s.key.message==20&&s.valid>=2;
        final FitExplorer.Report report=fitReport;final FitExplorer.Key key=s.key;render(false);
        loadFitSamples(0);
        if(!fitGraphBusy)return;
        new Thread(()->{
            List<FitExplorer.Point> points=Collections.emptyList();try{points=FitExplorer.series(report,key);}catch(Exception ignored){}
            final List<FitExplorer.Point> p=points;
            runOnUiThread(()->{if(!isDestroyed()&&report==fitReport&&key.equals(selectedFitField)){fitPoints=p;fitGraphBusy=false;render(true);}});
        },"mysync-fit-graph").start();
    }
    private void loadFitSamples(int offset){
        final FitExplorer.Report report=fitReport;final FitExplorer.Key key=selectedFitField;
        if(report==null||key==null)return;fitSampleBusy=true;fitSampleOffset=offset;fitSamples=null;
        new Thread(()->{
            List<FitExplorer.Sample> values=Collections.emptyList();
            try{values=FitExplorer.preview(report,key,offset,20);}catch(Exception ignored){}
            final List<FitExplorer.Sample> rows=values;
            runOnUiThread(()->{
                if(!isDestroyed()&&report==fitReport&&key.equals(selectedFitField)&&fitSampleOffset==offset){fitSamples=rows;fitSampleBusy=false;render(true);}
            });
        },"mysync-fit-values").start();
    }
    private void fitFieldDetail(){
        FitExplorer.Stats s=fitReport.fields.get(selectedFitField);if(s==null)return;long count=fitReport.count(s.key.message);
        LinearLayout c=card(body,10);title(c,s.label());caption(c,s.name+" · "+fitReport.profile.message(s.key.message),5);
        String q=s.quality(count);add(c,badge(q,qualityColor(q)),8);fitKV(c,"Platné hodnoty",fitCount(s,fitReport));fitKV(c,"Neplatné hodnoty",num(s.present-s.valid-s.undecoded));fitKV(c,"Pole chybí",num(count-s.present));
        if(s.undecoded>0)fitKV(c,"Nerozpoznaný formát",num(s.undecoded));
        if(s.numeric()){
            divide(c);LinearLayout values=horizontal();metric(values,"Minimum",fitNumber(s.min),ink);metric(values,"Průměr",fitNumber(s.mean),accent);metric(values,"Maximum",fitNumber(s.max),ink);add(c,values,0);
            if(!s.unit().isEmpty())caption(c,"Jednotka: "+s.unit(),6);
            else if(s.info==null)caption(c,"Statistiky neškálovaných čísel – význam ani jednotka nejsou známé.",6);
            if(s.info!=null&&s.info.kind.equals("observed"))caption(c,"Mapování ověřené na Garmin FIT vzorcích, nikoli garantované pro každý model nebo firmware.",6);
        }
        if(fitGraphBusy)caption(c,"Načítám průběh hodnot…",8);
        else if(fitPoints!=null&&!fitPoints.isEmpty()){
            FitGraph graph=new FitGraph(fitPoints,s.min,s.max);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(170));lp.topMargin=dp(14);c.addView(graph,lp);
            caption(c,"Zjednodušený náhled podle pořadí record; mezery = chybějící / neplatné hodnoty. CSV obsahuje všechny hodnoty včetně času.",6);
        }
        LinearLayout tech=card(body,10);title(tech,"Technické informace");fitKV(tech,"Typ zprávy",fitReport.profile.message(s.key.message)+" ("+s.key.message+")");
        fitKV(tech,"Field ID",Integer.toString(s.key.field));if(s.key.developer>=0)fitKV(tech,"Developer index",Integer.toString(s.key.developer));
        fitKV(tech,"Datový typ",String.join(", ",s.wireTypes));if(s.info!=null){fitKV(tech,"Měřítko",FitExplorer.format(s.info.scale));fitKV(tech,"Offset",FitExplorer.format(s.info.offset));fitKV(tech,"Jednotka",s.unit().isEmpty()?"Neuvedena":s.unit());}
        else caption(tech,"Neznámé nebo nepopsané pole. Zobrazují se skutečné hodnoty dle formátu ve FIT, případně hexadecimální bajty.",6);
        if(!s.example.isEmpty()){caption(tech,"Příklad hodnoty",10);TextView v=text(s.example,14,ink,false);v.setTextIsSelectable(true);add(tech,v,3);}
        if(!s.rawExample.isEmpty()){caption(tech,"Příklad původních dat (raw)",10);TextView v=text(s.rawExample,13,ink,false);v.setTextIsSelectable(true);add(tech,v,3);}
        buttonTo(tech,"Kopírovat popis pro Intervals",false,12,()->{
            String value=fitReport.profile.message(s.key.message)+"; message="+s.key.message+"; field="+s.key.field+"; developer="+s.key.developer+"; name="+s.name+"; type="+String.join(", ",s.wireTypes)+(s.info==null?"":"; scale="+s.info.scale+"; offset="+s.info.offset+"; unit="+s.unit());
            android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("FIT pole",value));toast("Popis zkopírován.");
        });
        buttonTo(tech,"CSV · všechny hodnoty tohoto pole",true,7,()->exportFit(FIT_RAW,s.key));
        LinearLayout raw=card(body,10);title(raw,"Jednotlivé hodnoty");
        if(fitSampleBusy)caption(raw,"Načítám hodnoty…",7);
        else if(fitSamples==null||fitSamples.isEmpty())caption(raw,"Další hodnoty nejsou k dispozici.",7);
        else{
            caption(raw,"Záznam "+num(fitSampleOffset+1)+"–"+num(fitSampleOffset+fitSamples.size())+" z "+num(count),5);
            for(FitExplorer.Sample sample:fitSamples){
                FitExplorer.Value v=sample.value;
                String value=v==null?"Pole chybí":!v.decoded?"Neznámý formát":!v.valid?"Neplatná hodnota":FitExplorer.shorten(v.display,150);
                String at="#"+num(sample.index+1);
                if(sample.time>=0)at+=" · "+Instant.ofEpochSecond(sample.time+FitExplorer.EPOCH).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm:ss",CS));
                fitKV(raw,at,value);
                if(v!=null&&!v.raw.equals(v.display))caption(raw,"raw: "+FitExplorer.shorten(v.raw,150),2);
            }
            LinearLayout paging=horizontal();
            if(fitSampleOffset>0)weight(paging,button("Předchozí",false,()->{loadFitSamples(Math.max(0,fitSampleOffset-20));render(true);}));
            if((long)fitSampleOffset+fitSamples.size()<count)weight(paging,button("Další",false,()->{loadFitSamples(fitSampleOffset+20);render(true);}));
            if(paging.getChildCount()>0)add(raw,paging,9);
        }
    }
    private final class FitGraph extends View{
        final List<FitExplorer.Point> points;final double min,max;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        FitGraph(List<FitExplorer.Point> points,double min,double max){super(MainActivity.this);this.points=points;this.min=min;this.max=max;setContentDescription("Graf průběhu metriky");}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float left=dp(42),top=dp(13),right=getWidth()-dp(8),bottom=getHeight()-dp(23);if(right<=left)return;
            p.setTextSize(dp(10));p.setColor(muted);p.setTextAlign(Paint.Align.RIGHT);p.setStrokeWidth(dp(1));
            for(int i=0;i<3;i++){float y=top+(bottom-top)*i/2;p.setColor(border);c.drawLine(left,y,right,y,p);p.setColor(muted);c.drawText(FitExplorer.shorten(fitNumber(max-(max-min)*i/2),8),left-dp(4),y+dp(3),p);}
            long maxIndex=Math.max(1,points.get(points.size()-1).index);double span=max-min==0?1:max-min;float previousX=0,previousY=0;boolean active=false;
            p.setColor(accent);p.setStrokeWidth(dp(2));
            for(FitExplorer.Point point:points){
                if(!Double.isFinite(point.value)){active=false;continue;}
                float x=left+(right-left)*point.index/maxIndex,y=top+(float)((bottom-top)*(max-point.value)/span);
                if(active)c.drawLine(previousX,previousY,x,y,p);else c.drawCircle(x,y,dp(2),p);previousX=x;previousY=y;active=true;
            }
            p.setTextAlign(Paint.Align.LEFT);p.setColor(muted);c.drawText("1",left,bottom+dp(16),p);p.setTextAlign(Paint.Align.RIGHT);c.drawText(num(maxIndex+1),right,bottom+dp(16),p);
        }
    }
    private void fitDevices(){
        LinearLayout intro=card(body,10);title(intro,"Zařízení a snímače");caption(intro,"Identifikátory v záznamech file_id a device_info. Záznam zařízení není důkazem, že poskytovalo konkrétní metriku po celou dobu.",7);
        if(fitReport.devices.isEmpty())caption(intro,"Soubor neobsahuje údaje o zařízeních.",8);
        for(FitExplorer.Device d:fitReport.devices){
            LinearLayout c=card(body,8);title(c,d.name(fitReport.profile));caption(c,d.recorder?"Zapisující zařízení (file_id)":"Evidence snímače (device_info)",4);
            if(!d.recorder){fitKV(c,"Index zařízení",d.indexes.isEmpty()?"Neuveden":String.join(", ",d.indexes));fitKV(c,"Počet zpráv",num(d.samples));
                deviceKV(c,"Zdroj",fitReport.profile.enumName("source_type",d.get(25)));deviceKV(c,"Software",d.get(5));deviceKV(c,"Hardware",d.get(6));
                deviceKV(c,"Baterie",d.get(32).isEmpty()?"":d.get(32)+" %");deviceKV(c,"Stav baterie",fitReport.profile.enumName("battery_status",d.get(11)));
                deviceKV(c,"Napětí",d.get(10).isEmpty()?"":d.get(10)+" V");deviceKV(c,"Typ",d.get(25).equals("1")?fitReport.profile.enumName("antplus_device_type",d.get(1)):d.get(1));deviceKV(c,"Popis",d.get(19));}
            deviceKV(c,"Výrobce ID",d.get(d.recorder?1:2));deviceKV(c,"Produkt ID",d.get(d.recorder?2:4));
            String serial=d.get(3);if(!serial.isEmpty())deviceKV(c,"Sériové číslo","••••"+serial.substring(Math.max(0,serial.length()-4)));
        }
        caption(body,"Opakované zprávy jsou seskupené podle ID/indexu; jeden snímač může mít více indexů. Maximálně 256 záznamů zařízení.",12);
    }
    private void deviceKV(LinearLayout c,String name,String value){if(!value.isEmpty())fitKV(c,name,value);}
    private void fitCompare(){
        LinearLayout c=card(body,10);title(c,"Porovnat dva FIT soubory");
        caption(c,"První · "+fitName,8);caption(c,fitOther==null?"Vyber druhý FIT nebo ZIP, např. stažený z Intervals.":"Druhý · "+fitOtherName,6);
        buttonTo(c,fitBusy?"Načítám…":fitOther==null?"Vybrat druhý FIT":"Změnit druhý FIT",true,9,()->pickFit(true));
        if(fitOther==null)return;
        int a=0,b=0,both=0,unknown=0;for(FitExplorer.Comparison x:fitComparison){if(x.state.equals("Jen první"))a++;else if(x.state.equals("Jen druhý"))b++;else if(x.state.equals("V obou"))both++;else if(x.state.equals("Neznámý formát"))unknown++;}
        LinearLayout count=horizontal();metric(count,"Jen první",num(a),accent);metric(count,"V obou",num(both),success);metric(count,"Jen druhý",num(b),warning);add(c,count,12);
        fitKV(c,"Record",num(fitReport.count(20))+" / "+num(fitOther.count(20)));fitKV(c,"Pole s daty",num(fitReport.withData())+" / "+num(fitOther.withData()));
        fitKV(c,"CRC",((fitReport.crc&&fitReport.headerCrc)?"OK":"chyba")+" / "+((fitOther.crc&&fitOther.headerCrc)?"OK":"chyba"));
        if(unknown>0)caption(c,"Neznámý datový formát: "+unknown+" dvojic/polí.",6);
        caption(c,"Porovnává dostupnost polí, ne shodu jednotlivých hodnot nebo časů. Vývojářská pole se párují jen při shodě identity aplikace a popisu.",8);
        buttonTo(c,compareDiff?"Zobrazit i společná pole":"Zobrazit rozdíly v dostupnosti",false,8,()->{compareDiff=!compareDiff;compareLimit=35;render(false);});
        int shown=0;for(FitExplorer.Comparison x:fitComparison){
            boolean coverage=x.first!=null&&x.second!=null&&x.first.valid>0&&x.second.valid>0&&
                Math.abs(x.first.valid/(double)fitReport.count(x.first.key.message)-x.second.valid/(double)fitOther.count(x.second.key.message))>0.00001;
            if(compareDiff&&((x.state.equals("V obou")&&!coverage)||x.state.equals("Bez dat")))continue;
            if(++shown>compareLimit)continue;
            FitExplorer.Stats s=x.first==null?x.second:x.first;LinearLayout row=card(body,7);title(row,s.label());caption(row,s.key+" · "+(coverage?"Rozdílné pokrytí":x.state),3);
            fitKV(row,"První soubor",fitCount(x.first,fitReport));fitKV(row,"Druhý soubor",fitCount(x.second,fitOther));
        }
        if(shown==0)caption(body,"V dostupnosti polí nebyly nalezeny rozdíly.",12);
        if(shown>compareLimit)buttonTo(body,"Dalších "+Math.min(35,shown-compareLimit)+" z "+shown,false,10,()->{compareLimit+=35;render(true);});
    }
    private void confirmOne(AuditRules.Row row){
        if(!idle())return;
        if(!store.hasKeys()){toast("Nejprve ulož oba API klíče.");return;}
        if(store.wifi()&&!wifiConnected()){toast("Je zapnutá synchronizace pouze přes Wi-Fi.");return;}
        new AlertDialog.Builder(this,dialogTheme()).setTitle("Synchronizovat jednu aktivitu?")
            .setMessage(row.source.name+"\nMySync ověří shodu a přenese pouze originální FIT této aktivity. Ostatní aktivity se nezmění.")
            .setNegativeButton("Zrušit",null).setPositiveButton("Synchronizovat",(d,w)->{
                if(!idle())return;
                new Thread(()->{boolean ok=Engine.syncOne(this,row,msg->{});runOnUiThread(()->{
                    if(!isDestroyed()){render(true);toast(ok?"Přenos dokončen. Stav je v detailu.":"Kontrola nebo přenos se nezdařil. Zkontroluj detail.");}
                });},"mysync-single").start();
                timer.postDelayed(()->{if(!isDestroyed())render(true);},100);
            }).show();
    }
    private LinearLayout activityLink(boolean garmin,String id){
        LinearLayout link=horizontal();link.setGravity(Gravity.CENTER);
        link.setMinimumHeight(dp(48));link.setPadding(dp(8),dp(8),dp(8),dp(8));
        link.setBackground(shape(soft,12));link.setClickable(true);link.setFocusable(true);
        ImageView logo=new ImageView(this);
        logo.setImageResource(garmin?R.drawable.garmin:R.drawable.intervals);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setBackground(shape(Color.WHITE,5));logo.setClipToOutline(true);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        link.addView(logo,new LinearLayout.LayoutParams(dp(23),dp(23)));
        TextView label=text(garmin?"Garmin ↗":"Intervals ↗",14,accent,true);
        label.setGravity(Gravity.CENTER);label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=dp(6);link.addView(label,lp);
        link.setContentDescription(garmin?"Otevřít aktivitu v Garmin Connect":"Otevřít aktivitu v Intervals");
        link.setOnClickListener(v->{if(!ServiceLinks.activity(this,garmin,id,store.intervalsTarget()))toast("Odkaz se nepodařilo otevřít.");});
        return link;
    }
    private void event(JSONObject a,LinearLayout parent){
        HistoryCard historyCard=new HistoryCard(a);add(parent,historyCard,8);LinearLayout box=historyCard.content;
        LinearLayout r=horizontal();LinearLayout left=vertical();weight(r,left);
        add(left,text(a.optString("name","Aktivita"),15,ink,true),0);
        String date=a.optString("date");if(date.length()>16)date=date.substring(0,16).replace('T',' ');caption(left,date,3);
        String st=a.optString("status");add(box,r,0);
        TextView state=badge(st,statusColor(st));LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-2,-2);sl.topMargin=dp(8);box.addView(state,sl);
        caption(box,a.optString("detail"),7);caption(box,"Poslední stav · "+time(a.optLong("at")),3);
        String id=a.optString("id"),gid=a.optString("gid");
        LinearLayout links=horizontal();
        if(LinkRules.activity(true,gid)!=null){
            weight(links,activityLink(true,gid));
        }
        if(LinkRules.activity(false,id)!=null){
            LinearLayout link=activityLink(false,id);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(links.getChildCount()>0)lp.leftMargin=dp(8);
            links.addView(link,lp);
        }
        if(links.getChildCount()>0)add(box,links,8);
    }
    private void removeHistory(JSONObject row){
        if(!idle())return;
        String key=store.hideHistory(row);
        if(key==null){toast("Záznam již není v historii.");render(true);return;}
        undoHistoryKey=key;undoHistoryUntil=SystemClock.elapsedRealtime()+HistoryRules.UNDO_MS;
        scheduleUndoExpiry();render(true);
    }
    private final Runnable expireUndo=()->{
        if(undoHistoryKey!=null&&!HistoryRules.canUndo(SystemClock.elapsedRealtime(),undoHistoryUntil)){
            undoHistoryKey=null;if(!isDestroyed())removeUndoBar();
        }
    };
    private View undoBar;
    private void scheduleUndoExpiry(){
        timer.removeCallbacks(expireUndo);
        timer.postDelayed(expireUndo,Math.max(0,undoHistoryUntil-SystemClock.elapsedRealtime()));
    }
    private void removeUndoBar(){
        if(undoBar!=null&&undoBar.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)undoBar.getParent()).removeView(undoBar);
        undoBar=null;
    }
    private void buildUndoBar(LinearLayout parent){
        undoBar=null;
        if(undoHistoryKey==null||!HistoryRules.canUndo(SystemClock.elapsedRealtime(),undoHistoryUntil))return;
        LinearLayout bar=horizontal();bar.setPadding(dp(16),dp(6),dp(16),dp(6));bar.setBackground(shape(surface,12));
        weight(bar,text("Záznam smazán",14,ink,true));
        TextView undo=button("Vrátit zpět",true,()->{
            String key=undoHistoryKey;
            if(key==null||!HistoryRules.canUndo(SystemClock.elapsedRealtime(),undoHistoryUntil)){undoHistoryKey=null;removeUndoBar();return;}
            undoHistoryKey=null;timer.removeCallbacks(expireUndo);
            if(!store.undoHistory(key))toast("Záznam již nelze vrátit.");
            render(true);
        });undo.setMinHeight(dp(40));bar.addView(undo,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(12),0,dp(12),dp(4));parent.addView(bar,lp);undoBar=bar;
    }
    /** Draw the revealed action behind the foreground. All geometry is in the stationary wrapper. */
    private final class DeleteAction extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float reveal;
        DeleteAction(){super(MainActivity.this);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void reveal(float width){reveal=width;invalidate();}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);if(reveal<=0)return;
            float left=getWidth()-reveal,cx=left+reveal/2f,cy=getHeight()/2f;
            c.save();c.clipRect(left,0,getWidth(),getHeight());
            c.drawColor(0xffc93649);
            if(reveal>=dp(28)){
                boolean label=reveal>=dp(60);
                float y=label?cy-dp(11):cy;
                p.setStyle(Paint.Style.STROKE);p.setColor(Color.WHITE);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
                // White bin, lid and handle, independently of the phone's emoji font.
                c.drawRoundRect(cx-dp(8),y-dp(6),cx+dp(8),y+dp(11),dp(2),dp(2),p);
                c.drawLine(cx-dp(11),y-dp(7),cx+dp(11),y-dp(7),p);
                c.drawRoundRect(cx-dp(4),y-dp(11),cx+dp(4),y-dp(7),dp(1),dp(1),p);
                c.drawLine(cx-dp(3),y-dp(2),cx-dp(3),y+dp(7),p);
                c.drawLine(cx+dp(3),y-dp(2),cx+dp(3),y+dp(7),p);
                if(label){p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(14));c.drawText("Smazat",cx,cy+dp(23),p);}
            }
            c.restore();
        }
    }
    private final class HistoryCard extends FrameLayout {
        final JSONObject row;final float slop=ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        final LinearLayout content;final DeleteAction action;
        float downX,downY;boolean swipe;boolean longUsed;
        HistoryCard(JSONObject row){
            super(MainActivity.this);this.row=row;setClickable(true);setLongClickable(true);
            setBackground(shape(surface,18));setClipToOutline(true);setClipChildren(true);
            action=new DeleteAction();addView(action,new FrameLayout.LayoutParams(-1,-1));
            content=vertical();content.setBackground(shape(surface,18));content.setPadding(dp(16),dp(15),dp(16),dp(15));
            addView(content,new FrameLayout.LayoutParams(-1,-2));
            setOnLongClickListener(v->{longUsed=true;removeHistory(row);return true;});
        }
        void showReveal(float dx){
            float width=HistoryRules.revealWidth(dx,getWidth());
            content.setTranslationX(-width);action.reveal(width);
        }
        void beginSwipe(float dx){
            swipe=true;cancelLongPress();setPressed(false);getParent().requestDisallowInterceptTouchEvent(true);
            showReveal(dx);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:downX=e.getRawX();downY=e.getRawY();swipe=false;longUsed=false;showReveal(0);break;
                case MotionEvent.ACTION_MOVE:
                    if(!longUsed&&HistoryRules.horizontal(e.getRawX()-downX,e.getRawY()-downY,slop)){
                        beginSwipe(e.getRawX()-downX);return true;
                    }break;
            }
            return super.onInterceptTouchEvent(e);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&!longUsed){
                if(swipe){showReveal(dx);return true;}
                if(HistoryRules.horizontal(dx,dy,slop)){beginSwipe(dx);return true;}
            }
            if(swipe){
                if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
                    showReveal(0);swipe=false;setPressed(false);
                    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
                    if(e.getActionMasked()==MotionEvent.ACTION_UP&&HistoryRules.deleteSwipe(dx,dy,getWidth(),slop))removeHistory(row);
                }
                return true;
            }
            return super.onTouchEvent(e);
        }
    }
    private void history(){
        add(body,text("Historie přenosů",25,ink,true),4);caption(body,"Posledních až 500 výsledků. Přejeď doleva nebo záznam podrž pro smazání.",6);
        if(!store.tickets().isEmpty())buttonTo(body,"Ověřit zpracování",false,10,this::verifyProcessing);
        JSONArray h=store.visibleHistory();
        if(h.length()==0){LinearLayout c=card(body,10);caption(c,"Zatím tu nejsou žádné záznamy.",0);}
        for(int j=0;j<h.length();j++){JSONObject row=h.optJSONObject(j);if(row!=null)event(row,body);}
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_SHORT).show();}
    private boolean idle(){if(Engine.BUSY.get()){toast("Počkej na dokončení probíhající operace.");return false;}return true;}
    private void check(){
        if(!idle())return;if(!store.hasKeys()){open("settings");toast("Nejprve ulož oba API klíče.");return;}
        new Thread(()->{Engine.check(this,msg->{});runOnUiThread(()->{if(!isDestroyed()){render(true);toast("Kontrola připojení dokončena.");}});},"mysync-check").start();
        timer.postDelayed(()->{if(!isDestroyed())render(true);},100);
    }
    private void confirmVerifyOriginals(){
        if(!idle())return;
        if(!store.hasKeys()){open("settings");toast("Nejprve ulož oba API klíče.");return;}
        if(store.wifi()&&!wifiConnected()){toast("Je zapnutá synchronizace pouze přes Wi-Fi.");return;}
        if(!dataConnection()){toast("Pro ověření je potřeba internet.");return;}
        LocalDate from=rangeFrom(),to=rangeTo();int mask=auditMask();
        if(mask==0){toast("Vyber alespoň jeden sport.");return;}
        new AlertDialog.Builder(this,dialogTheme()).setTitle("Ověřit všechny neověřené FIT?")
            .setMessage(periodLabel()+" · "+sportLabel()+"\nMySync načte aktuální seznam a porovná originální soubory Garmin a Intervals. Již ověřené aktivity přeskočí. Nic se do služeb nenahrává ani nepřepisuje.")
            .setNegativeButton("Zrušit",null).setPositiveButton("Ověřit",(d,w)->{
                if(!idle())return;
                new Thread(()->{Engine.verifyOriginals(this,from,to,mask,msg->{});runOnUiThread(()->{if(!isDestroyed())render(true);});},"mysync-originals").start();
                timer.postDelayed(()->{if(!isDestroyed()&&Engine.batch!=shownBatch)render(true);},100);
            }).show();
    }
    private void verifyProcessing(){
        if(!idle())return;
        if(store.prefs.getString("intervals","").isEmpty()){open("settings");toast("Nejprve ulož API klíč Intervals.");return;}
        if(store.wifi()&&!wifiConnected()){toast("Je zapnutá synchronizace pouze přes Wi-Fi.");return;}
        new Thread(()->{boolean ok=Engine.verifyPending(this,msg->{});runOnUiThread(()->{
            if(!isDestroyed()){render(true);if(Engine.batch==null||!Engine.batch.snapshot().cancel)toast(ok?"Kontrola zpracování dokončena.":"Kontrola se nezdařila. Podrobnosti jsou v historii.");}
        });},"mysync-verify").start();
        timer.postDelayed(()->{if(!isDestroyed())render(true);},100);
    }
    private boolean wifiConnected(){
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
        return cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }
    private void sync(LocalDate from,LocalDate to,boolean force){
        if(!idle())return;if(!store.hasKeys()){open("settings");toast("Nejprve ulož oba API klíče.");return;}
        if(store.sportsMask()==0){open("settings");toast("Zapni alespoň jeden sport.");return;}
        if(store.wifi()&&!wifiConnected()){toast("Je zapnutá synchronizace pouze přes Wi-Fi.");return;}
        new Thread(()->{Engine.sync(this,from,to,force,()->false,msg->{});runOnUiThread(()->{if(!isDestroyed())render(true);});},"mysync-manual").start();
        timer.postDelayed(()->{if(!isDestroyed())render(true);},100);
    }
    private void periodDialog(){LocalDate today=LocalDate.now();periodDialog(today.minusDays(store.days()-1),today);}
    private void periodDialog(LocalDate from,LocalDate to){
        if(!idle())return;
        LinearLayout panel=vertical();panel.setPadding(dp(22),dp(10),dp(22),dp(8));LocalDate today=LocalDate.now();LocalDate[] range={from,to};
        caption(panel,"Přenese originální FIT u odpovídajících aktivit povolených sportů v tomto období. Již evidované přenosy přeskočí, pokud nezvolíš opakovaný přenos.",0);
        TextView a=button("Od: "+range[0],false,()->{}),b=button("Do: "+range[1],false,()->{});
        a.setOnClickListener(v->pickDate(range,0,a,today));b.setOnClickListener(v->pickDate(range,1,b,today));add(panel,a,4);add(panel,b,7);
        CheckBox force=new CheckBox(this);force.setText("Znovu přenést i již synchronizované aktivity");force.setTextColor(ink);add(panel,force,9);
        AlertDialog d=new AlertDialog.Builder(this,dialogTheme()).setTitle("Synchronizovat období").setView(panel).setNegativeButton("Zrušit",null).setPositiveButton("Synchronizovat",null).create();
        d.setOnShowListener(v->d.getButton(-1).setOnClickListener(w->{
            if(range[1].isBefore(range[0])||range[1].isAfter(today)){toast("Zkontroluj datum od a do.");return;}
            if(java.time.temporal.ChronoUnit.DAYS.between(range[0],range[1])>365){toast("Zvol období maximálně jednoho roku.");return;}
            d.dismiss();sync(range[0],range[1],force.isChecked());
        }));d.show();
    }
    private void pickDate(LocalDate[] range,int idx,TextView button,LocalDate today){
        LocalDate d=range[idx];DatePickerDialog picker=new DatePickerDialog(this,dialogTheme(),(v,y,m,day)->{range[idx]=LocalDate.of(y,m+1,day);button.setText((idx==0?"Od: ":"Do: ")+range[idx]);},d.getYear(),d.getMonthValue()-1,d.getDayOfMonth());
        picker.getDatePicker().setMaxDate(System.currentTimeMillis());picker.show();
    }
    private int dialogTheme(){return dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert;}
    private void switchRow(LinearLayout l,String label,String hint,boolean state,java.util.function.Consumer<Boolean> action){
        LinearLayout r=horizontal();LinearLayout labels=vertical();weight(r,labels);add(labels,text(label,15,ink,true),0);caption(labels,hint,3);
        Switch sw=new Switch(this);sw.setChecked(state);sw.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));
        sw.setOnCheckedChangeListener((v,c)->action.accept(c));r.addView(sw);add(l,r,10);
    }
    private void prefSwitch(LinearLayout l,String label,String hint,String key,boolean state,boolean scheduling){
        switchRow(l,label,hint,state,on->{
            store.prefs.edit().putBoolean(key,on).apply();
            if(scheduling&&!SyncJob.schedule(this,true))toast("Plánování se nepodařilo. Zkontroluj nastavení Androidu.");
            if(on&&(key.startsWith("notify")||key.equals("automatic")))requestNotification();
        });
    }
    private void numeric(LinearLayout l,String title,String key,int curr,int[] vals,String suffix,boolean schedule){
        LinearLayout r=horizontal();weight(r,text(title,15,ink,true));
        TextView b=button(curr+" "+suffix,false,()->{
            String[] labels=new String[vals.length];int chosen=0;for(int i=0;i<vals.length;i++){labels[i]=vals[i]+" "+suffix;if(vals[i]==curr)chosen=i;}
            new AlertDialog.Builder(this,dialogTheme()).setTitle(title).setSingleChoiceItems(labels,chosen,(d,w)->{
                store.prefs.edit().putInt(key,vals[w]).apply();if(schedule&&!SyncJob.schedule(this,true))toast("Plánování se nezdařilo.");
                d.dismiss();render(true);
            }).setNegativeButton("Zrušit",null).show();
        });r.addView(b,new LinearLayout.LayoutParams(-2,-2));add(l,r,7);
    }
    private void settings(){
        add(body,text("Nastavení",25,ink,true),4);
        LinearLayout access=card(body,10);title(access,"API klíče");
        caption(access,"Garmin "+(store.prefs.getString("garmin","").isEmpty()?"· Chybí":"· Uloženo šifrovaně")+"\nIntervals "+(store.prefs.getString("intervals","").isEmpty()?"· Chybí":"· Uloženo šifrovaně"),8);
        buttonTo(access,"Zadat nebo změnit API klíče",true,11,this::keyDialog);
        if(!store.prefs.getString("garmin","").isEmpty()||!store.prefs.getString("intervals","").isEmpty())
            buttonTo(access,"Odstranit klíče a data účtu",false,7,()->confirmErase(false));
        caption(access,"Při změně klíče se z bezpečnostních důvodů odstraní lokální historie a data původního účtu.",8);
        LinearLayout privacy=card(body,12);title(privacy,"Soukromí a lokální data");
        caption(privacy,"Klíče jsou šifrované. Historie a přehled aktivit jsou v privátním úložišti aplikace. Exportované soubory v jiných aplikacích nejsou pod kontrolou MySync.",8);
        buttonTo(privacy,"Vyčistit dočasné FIT soubory",false,8,()->{
            if(!Engine.BUSY.compareAndSet(false,true)){toast("Počkej na dokončení jiné operace.");return;}
            try{toast(FitShareProvider.purge(this,true)?"Dočasné FIT soubory odstraněny.":"Některé soubory nelze odstranit.");}
            finally{Engine.BUSY.set(false);}
        });
        buttonTo(privacy,"Smazat všechna lokální data",false,8,()->confirmErase(true));
        LinearLayout automation=card(body,12);title(automation,"Synchronizace");
        prefSwitch(automation,"Automatická synchronizace","Pracuje na pozadí. Android může spuštění odložit.","automatic",store.automatic(),true);
        numeric(automation,"Interval kontroly","interval",store.interval(),new int[]{15,30,60,120},"min",true);
        numeric(automation,"Kontrola historie","days",store.days(),new int[]{3,7,14,30},"dní",false);
        prefSwitch(automation,"Pouze Wi-Fi","Omezí přenosy na Wi-Fi.","wifi",store.wifi(),true);
        caption(automation,"MySync doplňuje původní FIT do existujících aktivit v Intervals.",10);
        LinearLayout sports=card(body,12);title(sports,"Synchronizované sporty");
        for(SyncRules.Sport sport:SyncRules.Sport.values()){
            switchRow(sports,sport.label,sport.hint,store.sportEnabled(sport),on->{
                store.prefs.edit().putBoolean(sport.key,on).apply();
                if(!SyncJob.schedule(this,false))toast("Plánování se nepodařilo.");
            });
        }
        caption(sports,"Platí pro ruční i automatickou synchronizaci od další kontroly. Vypnutí sportu nemění dříve přenesené aktivity.",10);
        LinearLayout checks=card(body,12);title(checks,"Kontrola zpracování");
        caption(checks,"Po přenosu se ověří dokončení analýzy v Intervals bez ohledu na vlastní metriky. Čekající aktivity se kontrolují při další synchronizaci.",7);
        LinearLayout notice=card(body,12);title(notice,"Oznámení");
        prefSwitch(notice,"Při chybě","Upozorní na problém s přenosem.","notify_error",store.notifyError(),false);
        prefSwitch(notice,"Při úspěchu","Upozorní po potvrzení zpracování aktivit.","notify_success",store.notifySuccess(),false);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            buttonTo(notice,"Povolit oznámení",false,8,this::requestNotification);
        LinearLayout links=card(body,12);title(links,"Otevírání odkazů");
        caption(links,"Preferovaná aplikace pro Intervals",8);
        RadioGroup choices=new RadioGroup(this);choices.setOrientation(RadioGroup.VERTICAL);
        final LinkRules.IntervalsTarget[] targets=LinkRules.IntervalsTarget.values();
        for(LinkRules.IntervalsTarget target:targets){
            RadioButton radio=new RadioButton(this);radio.setId(View.generateViewId());
            radio.setTag(target);radio.setText(target.label);radio.setTextColor(ink);radio.setTextSize(15);
            radio.setMinHeight(dp(48));radio.setPadding(dp(6),0,dp(6),0);
            radio.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));
            choices.addView(radio,new RadioGroup.LayoutParams(-1,-2));
            if(target==store.intervalsTarget())choices.check(radio.getId());
        }
        choices.setOnCheckedChangeListener((group,id)->{
            View selected=group.findViewById(id);
            if(selected!=null&&selected.getTag() instanceof LinkRules.IntervalsTarget)store.intervalsTarget((LinkRules.IntervalsTarget)selected.getTag());
        });
        add(links,choices,4);
        caption(links,"Subintervals otevírá detail v aplikaci. Intervals.icu otevírá aplikaci z loga, konkrétní aktivitu na webu. Pokud vybraná aplikace není dostupná, použije se web.",7);
        LinearLayout look=card(body,12);title(look,"Vzhled aplikace");caption(look,"Režim",8);
        String[] modes={"system","light","dark"},labels={"Podle systému","Světlý","Tmavý"};
        for(int i=0;i<modes.length;i++){final String mode=modes[i];String label=labels[i];boolean chosen=mode.equals(store.theme());buttonTo(look,(chosen?"✓  ":"")+label,chosen,6,()->{store.prefs.edit().putString("theme",mode).apply();render(true);});}
        caption(look,"Barva motivu",14);
        for(int j=0;j<KEYS.length;j++){
            final String key=KEYS[j];LinearLayout r=horizontal();r.setPadding(dp(12),dp(10),dp(12),dp(10));boolean chosen=key.equals(store.color());
            r.setBackground(shape(chosen?soft:surface,12,chosen?accent:border));View swatch=new View(this);swatch.setBackground(shape(LIGHT_ACC[j],99));r.addView(swatch,new LinearLayout.LayoutParams(dp(25),dp(25)));
            TextView t=text(NAMES[j],15,ink,true);t.setPadding(dp(10),0,0,0);weight(r,t);if(chosen)r.addView(text("✓",18,accent,true));r.setOnClickListener(v->{store.prefs.edit().putString("color",key).apply();render(true);});add(look,r,6);
        }
        LinearLayout about=card(body,12);title(about,"O aplikaci");caption(about,"MySync 1.6.1 · 1. 1. 2027\nData se přenášejí přímo mezi Garmin Connect a Intervals.icu. Klíče zůstávají v telefonu.",7);
    }
    private void confirmErase(boolean all){
        if(!idle())return;
        new AlertDialog.Builder(this,dialogTheme()).setTitle(all?"Smazat všechna lokální data?":"Odstranit klíče a data účtu?")
            .setMessage("Odstraní API klíče, historii, čekající ověření, přehled a dočasné FIT soubory. "+(all?"Obnoví výchozí nastavení. ":"Vzhled a volby uživatele zůstanou. ")+"Automatická synchronizace se vypne. Aktivity v Garminu a Intervals ani dříve exportované soubory se nezmění.")
            .setNegativeButton("Zrušit",null).setPositiveButton("Smazat",(d,w)->{
                if(!Engine.BUSY.compareAndSet(false,true)){toast("Počkej na dokončení jiné operace.");return;}
                try{
                    if(all)store.clearAll();else store.clearKeys();
                    clearFit();detailGid="";undoHistoryKey=null;restoreActivityFilters();
                    SyncJob.schedule(this,true);toast("Lokální data odstraněna.");render(false);
                }catch(Exception e){SyncJob.schedule(this,true);toast("Úplné smazání se nepodařilo. Zkontroluj nastavení Androidu.");render(true);}
                finally{Engine.BUSY.set(false);}
            }).show();
    }
    private EditText secretInput(LinearLayout panel,String label,boolean saved){
        add(panel,text(label,14,ink,true),10);EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setTextColor(ink);e.setHintTextColor(muted);e.setHint(saved?"Uloženo · ponech prázdné pro zachování":"Vlož API klíč");add(panel,e,2);return e;
    }
    private void keyDialog(){
        if(!idle())return;LinearLayout panel=vertical();panel.setPadding(dp(23),dp(8),dp(23),dp(8));
        EditText g=secretInput(panel,"Garmin Personal API",!store.prefs.getString("garmin","").isEmpty()),i=secretInput(panel,"Intervals.icu API",!store.prefs.getString("intervals","").isEmpty());
        caption(panel,"Klíče budou zašifrovány pomocí Android Keystore. Změna kteréhokoli klíče odstraní místní data předchozího účtu. Stejné klíče data zachovají.",8);
        AlertDialog d=new AlertDialog.Builder(this,dialogTheme()).setTitle("Připojit služby").setView(panel).setNegativeButton("Zrušit",null).setPositiveButton("Uložit",null).create();
        d.setOnShowListener(v->{d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.getButton(-1).setOnClickListener(w->{
            if(!idle())return;
            String gg=g.getText().toString().trim(),ii=i.getText().toString().trim();
            if(gg.matches("(?s).*\\s.*")||ii.matches("(?s).*\\s.*")){toast("Klíč nesmí obsahovat mezery.");return;}
            if((gg.isEmpty()&&store.prefs.getString("garmin","").isEmpty())||(ii.isEmpty()&&store.prefs.getString("intervals","").isEmpty())){toast("Doplň oba klíče.");return;}
            if(!Engine.BUSY.compareAndSet(false,true)){toast("Počkej na dokončení jiné operace.");return;}
            try{
                if(store.saveKeys(gg,ii)){clearFit();detailGid="";}store.prefs.edit().putString("garmin_status","Neověřeno").putString("intervals_status","Neověřeno").remove("garmin_error").remove("intervals_error").remove("verified_at").apply();
                g.setText("");i.setText("");d.dismiss();boolean scheduled=SyncJob.schedule(this,true);render(true);
                if(!scheduled)toast("Klíče uloženy, ale plánování se nezdařilo.");else toast("Klíče bezpečně uloženy.");
                if(store.notifyError()||store.notifySuccess())requestNotification();
            }catch(Exception e){toast("Klíče se nepodařilo uložit.");}
            finally{Engine.BUSY.set(false);}
        });});d.show();
    }
    private void requestNotification(){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},121);}
    @Override public void onBackPressed(){if(screen.equals("fitExplorer")){fitBack();return;}if(screen.equals("auditDetail"))open("activities");else if(!screen.equals("home"))open("home");else super.onBackPressed();}
}

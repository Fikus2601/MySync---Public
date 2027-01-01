package cz.mysync.app;

final class LinkRules {
    static final String GARMIN="com.garmin.android.apps.connectmobile";
    static final String SUBINTERVALS="com.ianstack.subintervals";
    static final String INTERVALS="icu.intervals.app";

    enum IntervalsTarget {
        SUBINTERVALS_APP("subintervals","Subintervals",SUBINTERVALS),
        INTERVALS_APP("intervals","Intervals.icu",INTERVALS),
        WEB("web","Webový prohlížeč",null);

        final String key,label,packageName;
        IntervalsTarget(String key,String label,String packageName){
            this.key=key;this.label=label;this.packageName=packageName;
        }
        static IntervalsTarget fromKey(String key){
            for(IntervalsTarget target:values())if(target.key.equals(key))return target;
            return SUBINTERVALS_APP;
        }
    }

    interface Opener {
        // A null link means the selected application's launcher, not a detail.
        boolean app(String packageName,String link);
        boolean web(String link);
    }

    static boolean openIntervals(IntervalsTarget target,boolean detail,String id,Opener opener){
        String web=detail?activity(false,id):home(false);
        if(web==null)return false;
        if(target==null)target=IntervalsTarget.SUBINTERVALS_APP;
        // The official Intervals.icu 1.2 app accepts intents but does not open the requested
        // activity in the tested routes. Use its launcher for the logo only; for details
        // go directly to the real browser, without trying an app that opens its home page.
        boolean tryApp=target==IntervalsTarget.SUBINTERVALS_APP||
            (target==IntervalsTarget.INTERVALS_APP&&!detail);
        if(tryApp){
            String nativeLink=detail?subintervalsActivity(id):null;
            if(opener.app(target.packageName,nativeLink))return true;
        }
        // Never try the other sporting app. Open the exact web URL.
        return opener.web(web);
    }

    static boolean isServicePackage(String pkg){
        return GARMIN.equals(pkg)||SUBINTERVALS.equals(pkg)||INTERVALS.equals(pkg);
    }

    static boolean browserCandidate(String pkg,boolean allWeb,boolean browserCategory){
        return pkg!=null&&!pkg.equals("android")&&!isServicePackage(pkg)&&(allWeb||browserCategory);
    }

    static String home(boolean garmin){
        return garmin?"https://connect.garmin.com/modern/":"https://intervals.icu/";
    }
    static String subintervalsActivity(String id){
        // Subintervals 1.22.0 declares this scheme and activity/[id] route.
        return id!=null&&SyncRules.validId(id)?"subintervals://activity/"+id:null;
    }
    static String activity(boolean garmin,String id){
        if(id==null)return null;
        if(garmin)return SyncRules.validGarminId(id)?home(true)+"activity/"+id:null;
        return SyncRules.validId(id)?home(false)+"activities/"+id:null;
    }
}

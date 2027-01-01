package cz.mysync.app;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.widget.Toast;
import java.util.*;

final class ServiceLinks {
    private static boolean start(Context context,Intent intent){
        if(intent==null)return false;
        try{
            context.startActivity(intent);
            return true;
        }catch(ActivityNotFoundException|SecurityException e){return false;}
    }
    private static Intent view(String url){
        return new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
    }
    static boolean home(Context context,boolean garmin,LinkRules.IntervalsTarget target){
        if(!garmin)return LinkRules.openIntervals(target,false,null,intervalsOpener(context));
        if(start(context,context.getPackageManager().getLaunchIntentForPackage(LinkRules.GARMIN)))return true;
        return garminBrowser(context,LinkRules.home(true));
    }
    static boolean activity(Context context,boolean garmin,String id,LinkRules.IntervalsTarget target){
        if(!garmin)return LinkRules.openIntervals(target,true,id,intervalsOpener(context));
        String url=LinkRules.activity(true,id);
        if(url==null)return false;
        Intent link=view(url).setPackage(LinkRules.GARMIN);
        if(link.resolveActivity(context.getPackageManager())!=null&&start(context,link))return true;
        return garminBrowser(context,url);
    }
    private static LinkRules.Opener intervalsOpener(Context context){
        return new LinkRules.Opener(){
            @Override public boolean app(String pkg,String url){
                PackageManager pm=context.getPackageManager();
                if(url==null)return start(context,pm.getLaunchIntentForPackage(pkg));
                Intent link=view(url).setPackage(pkg);
                return link.resolveActivity(pm)!=null&&start(context,link);
            }
            @Override public boolean web(String url){return strictBrowser(context,url);}
        };
    }

    /** Use a real general-purpose web handler; never send an unscoped Intervals link
        that Android could dispatch to the very sports app the user did not select. */
    private static boolean strictBrowser(Context context,String url){
        PackageManager pm=context.getPackageManager();
        // Generic intent for discovery only. No request or navigation to this site.
        Intent generic=view("https://example.com/");
        Set<String> browserCategory=new HashSet<>();
        Intent browserMain=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER);
        for(ResolveInfo info:pm.queryIntentActivities(browserMain,0))
            if(info.activityInfo!=null)browserCategory.add(info.activityInfo.packageName);
        Map<String,ResolveInfo> browsers=new LinkedHashMap<>();
        for(ResolveInfo info:pm.queryIntentActivities(generic,PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER)){
            if(info.activityInfo==null)continue;
            String pkg=info.activityInfo.packageName;
            if(LinkRules.browserCandidate(pkg,handlesGenericWeb(info.filter),browserCategory.contains(pkg))&&
                view(url).setPackage(pkg).resolveActivity(pm)!=null)
                browsers.putIfAbsent(pkg,info);
        }
        ResolveInfo preferred=pm.resolveActivity(generic,PackageManager.MATCH_DEFAULT_ONLY);
        if(preferred!=null&&preferred.activityInfo!=null){
            String pkg=preferred.activityInfo.packageName;
            if(browsers.remove(pkg)!=null&&start(context,view(url).setPackage(pkg)))return true;
        }
        if(browsers.isEmpty())return false;
        if(browsers.size()==1)return start(context,view(url).setPackage(browsers.keySet().iterator().next()));
        // Android has no default browser. Offer only explicitly identified browser packages.
        final List<String> packages=new ArrayList<>(browsers.keySet());
        packages.sort(Comparator.comparing(pkg->browsers.get(pkg).loadLabel(pm).toString(),String.CASE_INSENSITIVE_ORDER));
        String[] labels=new String[packages.size()];
        for(int i=0;i<packages.size();i++)labels[i]=browsers.get(packages.get(i)).loadLabel(pm).toString();
        new AlertDialog.Builder(context).setTitle("Otevřít ve webovém prohlížeči").setItems(labels,(dialog,index)->{
            if(!start(context,view(url).setPackage(packages.get(index))))
                Toast.makeText(context,"Prohlížeč se nepodařilo otevřít.",Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Zrušit",null).show();
        return true;
    }

    // Use public IntentFilter APIs (ResolveInfo's internal all-web flag is not an SDK API).
    private static boolean handlesGenericWeb(IntentFilter filter){
        return filter!=null&&filter.hasDataScheme("https")&&
            filter.countDataAuthorities()==0&&filter.countDataPaths()==0&&filter.countDataSchemeSpecificParts()==0;
    }

    // Keep Garmin's original fallback behavior unchanged.
    private static boolean garminBrowser(Context context,String url){
        ResolveInfo result=context.getPackageManager().resolveActivity(view("https://example.com/"),PackageManager.MATCH_DEFAULT_ONLY);
        if(result!=null&&result.activityInfo!=null&&!result.activityInfo.packageName.equals("android")){
            if(start(context,view(url).setPackage(result.activityInfo.packageName)))return true;
        }
        return start(context,view(url));
    }
}

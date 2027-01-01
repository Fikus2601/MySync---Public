package cz.mysync.app;
import java.net.URI;

/** Reject every destination other than the two first-party HTTPS API roots. */
final class NetworkRules {
    static boolean allowed(String url) {
        try {
            URI u=new URI(url);
            if(!"https".equals(u.getScheme())||u.getRawUserInfo()!=null||u.getFragment()!=null||
               (u.getPort()!=-1&&u.getPort()!=443)||u.getHost()==null)return false;
            String path=u.getRawPath();
            if(path==null||path.contains("%")||!u.normalize().getRawPath().equals(path))return false;
            return ("personal.connectapi.garmin.com".equals(u.getHost())&&
                    (path.startsWith("/personalapitoken-service/")||path.startsWith("/activitylist-service/")||path.startsWith("/download-service/")))
                || ("intervals.icu".equals(u.getHost())&&path.startsWith("/api/v1/"));
        }catch(Exception e){return false;}
    }
}

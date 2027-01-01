package cz.mysync.app;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SyncJob extends JobService {
    static final int ID=3100;
    private AtomicBoolean stop;
    static boolean schedule(Context c,boolean replace){
        Store s=new Store(c);JobScheduler js=c.getSystemService(JobScheduler.class);
        if(!s.automatic()||!s.hasKeys()||s.sportsMask()==0){js.cancel(ID);return true;}
        if(!replace&&js.getPendingJob(ID)!=null)return true;
        JobInfo info=new JobInfo.Builder(ID,new ComponentName(c,SyncJob.class))
          .setRequiredNetworkType(s.wifi()?JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY)
          .setPeriodic(Math.max(15,s.interval())*60000L)
          .setPersisted(true).build();
        return js.schedule(info)==JobScheduler.RESULT_SUCCESS;
    }
    @Override public boolean onStartJob(JobParameters params){
        Store s=new Store(this);
        if(!s.automatic()||!s.hasKeys()||s.sportsMask()==0)return false;
        if(s.wifi()){
            android.net.ConnectivityManager cm=getSystemService(android.net.ConnectivityManager.class);
            android.net.NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
            if(cap==null||!cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI))return false;
        }
        AtomicBoolean signal=new AtomicBoolean(false);stop=signal;
        new Thread(()->{
            LocalDate today=LocalDate.now();
            Engine.sync(this,today.minusDays(s.days()-1),today,false,signal::get,msg->{});
            if(!signal.get())jobFinished(params,false);
        },"mysync-periodic").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){if(stop!=null)stop.set(true);return true;}
    static void notify(Context c,String title,String message){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(!nm.areNotificationsEnabled())return;
        nm.createNotificationChannel(new NotificationChannel("sync","Synchronizace MySync",NotificationManager.IMPORTANCE_DEFAULT));
        Intent i=new Intent(c,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(c,"sync").setSmallIcon(android.R.drawable.stat_notify_sync)
          .setContentTitle(title).setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
          .setContentIntent(pi).setAutoCancel(true).build();
        nm.notify(100,n);
    }
}

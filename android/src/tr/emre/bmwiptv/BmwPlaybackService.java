package tr.emre.bmwiptv;

import android.app.*;
import android.content.Intent;
import android.os.IBinder;

/** Keeps projected media eligible for Android 15+ audio focus while the receiver is open. */
public final class BmwPlaybackService extends Service {
    static volatile boolean ready;
    private static final String CHANNEL="bmw-projected-playback";
    @Override public void onCreate(){
        super.onCreate();
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Multimedya ekranı",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle("BMW IPTV")
            .setContentText("Multimedya ekranında oynatılıyor").setContentIntent(open).setOngoing(true).build();
        if(android.os.Build.VERSION.SDK_INT>=29)startForeground(21,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(21,notification);
        ready=true;
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){return START_NOT_STICKY;}
    @Override public void onDestroy(){ready=false;super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}

package com.altronics.browser;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;

public final class AuthKeepAlive extends Service {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable expire=()->stopSelf();
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("auth","Sign-in",NotificationManager.IMPORTANCE_LOW));
        Intent back=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent target=PendingIntent.getActivity(this,0,back,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"auth")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Altronics Voice")
            .setContentText("Waiting for your browser sign-in. Tap to return.")
            .setContentIntent(target).setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=34)startForeground(310,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(310,n);
        handler.removeCallbacks(expire);
        handler.postDelayed(expire,10*60*1000L);
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onDestroy(){handler.removeCallbacks(expire);super.onDestroy();}
}

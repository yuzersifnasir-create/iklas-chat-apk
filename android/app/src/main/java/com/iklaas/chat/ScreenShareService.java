package com.iklaas.chat;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

/** Foreground service required by Android for screen capture (MediaProjection). */
public class ScreenShareService extends Service {
    public static Runnable onReady;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String ch = "iklaas_screen";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(ch, "Screen share", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(c);
        }
        Notification n = new NotificationCompat.Builder(this, ch)
                .setContentTitle("Iklaas Chat")
                .setContentText("Screen share ni deemaa jira")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .build();
        int type = Build.VERSION.SDK_INT >= 29 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION : 0;
        ServiceCompat.startForeground(this, 4711, n, type);
        Runnable r = onReady;
        onReady = null;
        if (r != null) r.run();
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}

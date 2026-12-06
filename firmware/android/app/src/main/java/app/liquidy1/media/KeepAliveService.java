package app.liquidy1.media;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import app.liquidy1.LiquidActivity;

/**
 * Mantiene el proceso en primer plano mientras suena música, para que el
 * sistema no lo cierre con la pantalla apagada. El Y1 no muestra
 * notificaciones; la del servicio solo existe porque Android la exige.
 *
 * Keeps the process in the foreground while music plays, so the system does not
 * kill it with the screen off. The Y1 shows no notifications; the service
 * notification only exists because Android requires it.
 */
public final class KeepAliveService extends Service {
    private static final int ID = 1;

    public static void update(Context c, boolean playing) {
        Intent i = new Intent(c, KeepAliveService.class);
        if (playing) {
            try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            } catch (RuntimeException ignored) {}
        } else {
            c.stopService(i);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("musica", "Música", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, "musica");
        } else {
            b = new Notification.Builder(this);
        }
        Intent open = new Intent(this, LiquidActivity.class);
        int piFlags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Liquid Y1")
                .setContentText("Reproduciendo")
                .setContentIntent(PendingIntent.getActivity(this, 0, open, piFlags))
                .setOngoing(true);
        startForeground(ID, b.getNotification());
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}

package app.liquidy1;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Vibrator;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Guardián (Liquid es el inicio, pero hay otra app delante: la radio, Fotos…):
 * cada 500 ms mira qué actividad está arriba y, si es el launcher de serie u
 * otro launcher, vuelve a Liquid. Pasa al pulsar ↩ en una pantalla de serie,
 * que comparte tarea con el launcher de serie. Si se eligió «Ir a serie»
 * (Inicio.KEY ≠ «liquid»), el guardián no hace nada.
 *
 * Mientras manda el launcher de serie (o Rockbox), escucha los botones del
 * Y1 y vuelve a Liquid si se mantiene ↩ 5 s. Una app de Android 4.2 no recibe
 * teclas de otra app, así que lee los eventos crudos con root
 * («su -c cat /dev/input/eventN»), como hace Solar. Leer no se los quita al
 * sistema: el otro launcher sigue funcionando igual.
 * Si no hay root, no hace nada (para volver hará falta el ordenador).
 *
 * Guardian (Liquid is the home app, but another app may be in front: the radio,
 * Photos…): every 500 ms it checks which activity is on top and, if it is the
 * stock launcher or another launcher, returns to Liquid. It triggers on ↩ in a
 * stock screen, which shares a task with the stock launcher. If «Go to stock»
 * was chosen (Inicio.KEY ≠ «liquid»), the guardian does nothing.
 *
 * While the stock launcher (or Rockbox) is in charge, it listens to the Y1
 * buttons and returns to Liquid if ↩ is held for 5 s. An Android 4.2 app does
 * not receive keys from another app, so it reads raw events with root
 * («su -c cat /dev/input/eventN»), as Solar does. Reading does not take them
 * from the system: the other launcher keeps working as usual.
 * Without root it does nothing (getting back then needs a computer).
 */
public final class Atajo extends Service {
    public static final long HOLD_MS = 5000;
    private static final int BACK = 158, EV_KEY = 1;

    private final Handler h = new Handler(Looper.getMainLooper());
    private static final long GUARD_MS = 500;
    private java.util.Set<String> launchers;

    /** Componentes de pantalla de inicio que no son Liquid (serie, Rockbox…). · Home-screen components that are not Liquid (stock, Rockbox…). */
    private java.util.Set<String> launchers() {
        if (launchers != null) return launchers;
        launchers = new java.util.HashSet<>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (android.content.pm.ResolveInfo ri : getPackageManager().queryIntentActivities(home, 0)) {
            if (!ri.activityInfo.packageName.equals(getPackageName())) {
                launchers.add(ri.activityInfo.packageName + "/" + ri.activityInfo.name);
            }
        }
        // El de serie pasa por SplashActivity y se queda en MainActivity. · The stock one goes through SplashActivity and stays on MainActivity.
        launchers.add("com.innioasis.y1/com.innioasis.y1.activity.MainActivity");
        return launchers;
    }

    @SuppressWarnings("deprecation")
    private final Runnable guard = new Runnable() {
        @Override public void run() {
            if (!running) return;
            h.postDelayed(this, GUARD_MS);
            if (!"liquid".equals(Prefs.str(Inicio.KEY, "liquid"))) return;   // eligió otro launcher · another launcher was chosen
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isScreenOn()) return;
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
                List<android.app.ActivityManager.RunningTaskInfo> top = am.getRunningTasks(1);
                if (top == null || top.isEmpty() || top.get(0).topActivity == null) return;
                android.content.ComponentName cn = top.get(0).topActivity;
                if (launchers().contains(cn.getPackageName() + "/" + cn.getClassName())) {
                    android.util.Log.i("Atajo", "guardián: " + cn.flattenToShortString() + " → Liquid");
                    back(false);
                }
            } catch (RuntimeException ignored) {}
        }
    };

    private void back(boolean buzz) {
        h.removeCallbacks(fire);
        h.removeCallbacks(guard);
        String from = Prefs.str(Inicio.KEY, "liquid");
        Prefs.put(Inicio.KEY, "liquid");
        // Volver de otro launcher (no de la radio o Fotos): su música se calla. · Back from another launcher (not from the radio or Photos): its music is stopped.
        if (!"liquid".equals(from)) app.liquidy1.media.Player.get(this).claimAudioFrom(from);
        if (buzz) {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null) v.vibrate(40);
        }
        startActivity(new Intent(Atajo.this, LiquidActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        stopSelf();
    }
    private final List<Process> readers = new ArrayList<>();
    private volatile boolean running;

    public static void start(Context c) {
        Intent i = new Intent(c, Atajo.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (RuntimeException ignored) {}
    }

    public static void stop(Context c) { c.stopService(new Intent(c, Atajo.class)); }

    private final Runnable fire = new Runnable() {
        @Override public void run() { back(true); }
    };

    /** START_STICKY puede rehacer el servicio en un proceso nuevo, sin LiquidActivity. · START_STICKY may recreate the service in a new process, without LiquidActivity. */
    @Override public void onCreate() {
        super.onCreate();
        Prefs.init(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("atajo", "Atajo", NotificationManager.IMPORTANCE_MIN));
            b = new Notification.Builder(this, "atajo");
        } else {
            b = new Notification.Builder(this);
        }
        b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Liquid Y1")
                .setContentText("Mantén ↩ 5 s para volver").setOngoing(true);
        startForeground(2, b.getNotification());
        if (!running) {
            running = true;
            List<String> devs = y1Devices();
            android.util.Log.i("Atajo", "escuchando " + devs);
            for (String dev : devs) listen(dev);
            h.postDelayed(guard, GUARD_MS);
        }
        return START_STICKY;
    }

    /** Los controles del propio Y1: dispositivos «mtk-*» con teclas. · The Y1's own controls: «mtk-*» devices with keys. */
    private static List<String> y1Devices() {
        List<String> out = new ArrayList<>();
        try {
            BufferedReader r = new BufferedReader(new FileReader("/proc/bus/input/devices"));
            String line, name = "";
            while ((line = r.readLine()) != null) {
                if (line.startsWith("N: Name=")) name = line.substring(8).replace("\"", "");
                if (line.startsWith("H: Handlers=") && name.startsWith("mtk-")) {
                    for (String hnd : line.substring(12).trim().split(" ")) if (hnd.startsWith("event")) out.add("/dev/input/" + hnd);
                }
            }
            r.close();
        } catch (IOException ignored) {}
        return out;
    }

    private void listen(final String dev) {
        new Thread(new Runnable() {
            @Override public void run() {
                Process p = null;
                try {
                    // exec: el lector es «cat» directamente, sin búfer de stdio. · exec: the reader is «cat» directly, with no stdio buffer.
                    p = Runtime.getRuntime().exec(new String[]{"su", "-c", "exec cat " + dev});
                    synchronized (readers) { readers.add(p); }
                    DataInputStream in = new DataInputStream(p.getInputStream());
                    byte[] ev = new byte[16];                 // struct input_event en 32 bits · struct input_event in 32 bits
                    while (running) {
                        in.readFully(ev);
                        int type = (ev[8] & 0xff) | (ev[9] & 0xff) << 8;
                        int code = (ev[10] & 0xff) | (ev[11] & 0xff) << 8;
                        int value = (ev[12] & 0xff) | (ev[13] & 0xff) << 8;
                        if (type == EV_KEY && code == BACK) {
                            if (value == 1) { h.removeCallbacks(fire); h.postDelayed(fire, HOLD_MS); }
                            else if (value == 0) h.removeCallbacks(fire);
                        }
                    }
                } catch (IOException e) {
                    // Sin root o el lector se cerró. · No root, or the reader closed.
                    String err = "";
                    try {
                        if (p != null) {
                            java.io.InputStream es = p.getErrorStream();
                            byte[] b = new byte[512];
                            int n = es.read(b);
                            if (n > 0) err = new String(b, 0, n);
                        }
                    } catch (IOException ignored) {}
                    android.util.Log.w("Atajo", dev + ": " + e + " " + err.trim());
                } finally {
                    if (p != null) p.destroy();
                }
            }
        }, "atajo " + dev).start();
    }

    @Override public void onDestroy() {
        running = false;
        h.removeCallbacks(fire);
        h.removeCallbacks(guard);
        synchronized (readers) { for (Process p : readers) p.destroy(); readers.clear(); }
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}

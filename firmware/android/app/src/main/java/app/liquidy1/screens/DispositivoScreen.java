package app.liquidy1.screens;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

import app.liquidy1.LiquidActivity;

/**
 * Estadísticas → Innioasis Y1: batería, CPU, RAM, almacenamiento y tiempo encendido,
 * leídos del sistema cada segundo mientras se ve la pantalla. Valores en español con
 * coma decimal; L los pasa a inglés.
 *
 * Android 4.2 no deja a las apps ver el consumo de batería por app, así que se
 * muestra lo que sí se sabe: nivel, estado, temperatura, voltaje y salud.
 *
 * Stats → Innioasis Y1: battery, CPU, RAM, storage and uptime, read from the system
 * every second while the screen is visible. Android 4.2 does not let apps see
 * per-app battery use, so it shows what is known: level, state, temperature,
 * voltage and health.
 */
public final class DispositivoScreen extends ListScreen {
    private String bat = "—", batTemp = "—", batVolt = "—", batHealth = "—";
    private String cpu = "—", cpuFreq = "—", cpuTemp = null, ram = "—", liquidRam = "—";
    private String interno = "—", tarjeta = null, encendido = "—";
    private long lastIdle = -1, lastTotal = -1;
    private boolean shown;

    public DispositivoScreen(final LiquidActivity app) {
        super(app, "Innioasis Y1", null);
        read();
        items.add(new Item("Batería").icon("battery").value(() -> bat));
        items.add(new Item("Temperatura de la batería").icon("temp").value(() -> batTemp));
        items.add(new Item("Voltaje").icon("battery").value(() -> batVolt));
        items.add(new Item("Salud de la batería").icon("heart").value(() -> batHealth));
        items.add(new Item("CPU").icon("chip").value(() -> cpu));
        items.add(new Item("Frecuencia de la CPU").icon("chip").value(() -> cpuFreq));
        if (cpuTemp != null) items.add(new Item("Temperatura de la CPU").icon("temp").value(() -> cpuTemp));
        items.add(new Item("Núcleos").icon("chip").value(() -> String.valueOf(Runtime.getRuntime().availableProcessors())));
        items.add(new Item("RAM en uso").icon("memory").value(() -> ram));
        items.add(new Item("RAM de Liquid").icon("memory").value(() -> liquidRam));
        items.add(new Item("Memoria interna libre").icon("sd").value(() -> interno));
        if (tarjeta != null) items.add(new Item("Tarjeta libre").icon("sd").value(() -> tarjeta));
        items.add(new Item("Encendido desde hace").icon("clock").value(() -> encendido));
        items.add(new Item("Android").icon("info").value(() -> android.os.Build.VERSION.RELEASE));
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!shown) return;
            read();
            invalidate();
            postDelayed(this, 1000);
        }
    };

    @Override public void onShown() { super.onShown(); shown = true; removeCallbacks(tick); post(tick); }

    @Override public void onHidden() { super.onHidden(); shown = false; removeCallbacks(tick); }

    // --- Lecturas · Readings ----------------------------------------------------------------
    private void read() {
        readBattery();
        readCpu();
        readMemory();
        readStorage();
        long s = SystemClock.elapsedRealtime() / 1000;
        long d = s / 86400, h = s / 3600 % 24, m = s / 60 % 60;
        encendido = d > 0 ? d + " d " + h + " h" : h > 0 ? h + " h " + m + " min" : m + " min";
    }

    private void readBattery() {
        Intent b = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));   // pegajoso: no registra nada · sticky: registers nothing
        if (b == null) return;
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        String st = status == BatteryManager.BATTERY_STATUS_CHARGING ? "cargando"
                : status == BatteryManager.BATTERY_STATUS_FULL ? "llena" : "con batería";
        bat = (scale > 0 ? level * 100 / scale : level) + " % · " + st;
        int t = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        if (t != Integer.MIN_VALUE) batTemp = dec(t / 10f) + " °C";
        int v = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        if (v > 0) batVolt = dec2(v > 100 ? v / 1000f : v) + " V";   // algunos dan mV, otros V · some report mV, others V
        switch (b.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            case BatteryManager.BATTERY_HEALTH_GOOD: batHealth = "Buena"; break;
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: batHealth = "Caliente"; break;
            case BatteryManager.BATTERY_HEALTH_DEAD: batHealth = "Agotada"; break;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: batHealth = "Sobrevoltaje"; break;
            case BatteryManager.BATTERY_HEALTH_COLD: batHealth = "Fría"; break;
            default: batHealth = "Desconocida";
        }
    }

    /** Uso de CPU entre dos lecturas de /proc/stat (la primera vez, aún sin dato). · CPU use between two /proc/stat readings. */
    private void readCpu() {
        String l = firstLine("/proc/stat");
        if (l != null && l.startsWith("cpu ")) {
            String[] f = l.trim().split("\\s+");
            long total = 0, idle = 0;
            for (int i = 1; i < f.length; i++) {
                long n = parse(f[i]);
                total += n;
                if (i == 4 || i == 5) idle += n;   // idle + iowait
            }
            if (lastTotal >= 0 && total > lastTotal) {
                long dt = total - lastTotal, di = idle - lastIdle;
                cpu = Math.max(0, Math.min(100, Math.round(100f * (dt - di) / dt))) + " %";
            } else if (lastTotal < 0) cpu = "Midiendo…";
            lastTotal = total;
            lastIdle = idle;
        }
        long khz = parse(firstLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq"));
        if (khz <= 0) cpuFreq = "En reposo";   // núcleo apagado por ahorro · core shut down to save power
        else cpuFreq = khz >= 1000000 ? dec2(khz / 1e6f) + " GHz" : khz / 1000 + " MHz";
        long t = parse(firstLine("/sys/class/thermal/thermal_zone0/temp"));
        if (t > 0) cpuTemp = dec(t > 1000 ? t / 1000f : t) + " °C";   // m°C o °C · m°C or °C
    }

    private void readMemory() {
        ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        long total = mi.totalMem;
        if (total > 0) ram = (total - mi.availMem) / 1048576 + " / " + total / 1048576 + " MB";
        android.os.Debug.MemoryInfo[] mine = am.getProcessMemoryInfo(new int[]{android.os.Process.myPid()});
        if (mine.length > 0) liquidRam = mine[0].getTotalPss() / 1024 + " MB";
    }

    private void readStorage() {
        interno = free(Environment.getDataDirectory());
        File sd = Environment.getExternalStorageDirectory();
        if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState()) && sd != null) tarjeta = free(sd);
    }

    // --- Utilidades · Helpers -------------------------------------------------------------
    private static String free(File f) {
        try {
            StatFs s = new StatFs(f.getPath());
            long bs = s.getBlockSize();
            return gb((long) s.getAvailableBlocks() * bs) + " / " + gb((long) s.getBlockCount() * bs) + " GB";
        } catch (RuntimeException e) {
            return "—";
        }
    }

    private static String gb(long bytes) { return dec(bytes / 1073741824f); }

    private static String dec(float v) { return String.format(Locale.ROOT, "%.1f", v).replace('.', ','); }

    private static String dec2(float v) { return String.format(Locale.ROOT, "%.2f", v).replace('.', ','); }

    private static long parse(String s) {
        if (s == null) return -1;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return -1; }
    }

    private static String firstLine(String path) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path), 512);
            return r.readLine();
        } catch (Exception e) {
            return null;
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) { }
        }
    }
}

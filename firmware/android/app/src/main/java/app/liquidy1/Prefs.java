package app.liquidy1;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes de Liquid Y1. Mismos nombres y valores que el simulador. · Liquid Y1 settings. Same names and values as the simulator. */
public final class Prefs {
    private static SharedPreferences sp;

    public static final String[] CLICK_TYPES = {"Clásico", "Suave", "Madera", "Ninguno"};
    public static final String[] CLICK_VOLUMES = {"Bajo", "Medio", "Alto"};
    public static final String[] WALLPAPERS = {"Nácar", "Ónix", "Prisma", "Órbita", "Grafito", "Marea", "Negro", "Eclipse", "Hola",
            "Trazo", "Índigo", "Cápsulas", "Cumbre", "Fuji", "Nevado"};

    private Prefs() {}

    public static void init(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("liquid", Context.MODE_PRIVATE);
    }

    public static SharedPreferences raw() { return sp; }

    public static String str(String key, String def) { return sp.getString(key, def); }
    public static boolean bool(String key, boolean def) { return sp.getBoolean(key, def); }
    public static int integer(String key, int def) { return sp.getInt(key, def); }
    public static void put(String key, String v) { sp.edit().putString(key, v).apply(); }
    public static void put(String key, boolean v) { sp.edit().putBoolean(key, v).apply(); }
    public static void put(String key, int v) { sp.edit().putInt(key, v).apply(); }

    /** Pasa al siguiente valor de la lista y lo devuelve. · Advances to the next value in the list and returns it. */
    public static String cycle(String key, String[] values, String def) {
        String cur = str(key, def);
        int i = 0;
        for (int k = 0; k < values.length; k++) if (values[k].equals(cur)) i = k;
        String next = values[(i + 1) % values.length];
        put(key, next);
        return next;
    }

    public static boolean toggle(String key, boolean def) {
        boolean v = !bool(key, def);
        put(key, v);
        return v;
    }

    // --- Claves / Keys --------------------------------------------------------------
    public static String clickType() { return str("clickType", "Clásico"); }
    public static String clickVolume() { return str("clickVolume", "Medio"); }
    public static boolean clickPitch() { return bool("clickPitch", true); }
    public static boolean edgeSound() { return bool("edgeSound", true); }
    public static boolean wheelAccel() { return bool("wheelAccel", true); }
    /** El sentido de la rueda depende del keylayout: se confirma en el Y1. · The wheel direction depends on the keylayout: confirmed on the Y1. */
    public static boolean wheelInvert() { return bool("wheelInvert", false); }
    public static boolean vibration() { return bool("vibration", true); }
    public static boolean reduced() { return bool("reduced", false); }
    public static boolean clock24() { return bool("clock24", true); }
    public static boolean batteryPct() { return bool("batteryPct", false); }
    public static String wallpaper() { return str("wallpaper", "Nácar"); }   // si falta, Look usa «Liquid claro» · if missing, Look uses «Liquid claro»
    public static boolean fadePause() { return bool("fadePause", true); }
    /** Bloqueo de teclas (gym): lo leen la Activity y MediaButtonReceiver. · Key lock (gym): read by the Activity and MediaButtonReceiver. */
    public static boolean locked() { return bool("locked", false); }
    public static boolean pauseOnUnplug() { return bool("pauseOnUnplug", true); }
}

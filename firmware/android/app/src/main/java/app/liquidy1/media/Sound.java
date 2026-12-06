package app.liquidy1.media;

import android.media.MediaPlayer;
import android.media.audiofx.Equalizer;

import java.util.HashMap;

import app.liquidy1.Prefs;

/**
 * Ecualizador de Liquid: los mismos preajustes que trae el firmware
 * (Normal, Clásica, Dance, Plana…), aplicados a la sesión de audio de cada
 * MediaPlayer de Liquid, no a todo el sistema: así no choca con el
 * ecualizador del reproductor de serie.
 */
public final class Sound {
    private Sound() {}

    private static final HashMap<String, String> ES = new HashMap<>();
    static {
        ES.put("Normal", "Normal"); ES.put("Classical", "Clásica"); ES.put("Dance", "Dance");
        ES.put("Flat", "Plana"); ES.put("Folk", "Folk"); ES.put("Heavy Metal", "Heavy metal");
        ES.put("Hip Hop", "Hip hop"); ES.put("Jazz", "Jazz"); ES.put("Pop", "Pop"); ES.put("Rock", "Rock");
    }

    private static String[] names;
    /** Nivel de cada banda (mB) en cada preajuste, frecuencias centrales (Hz) y rango: leídos una vez. */
    private static short[][] levels = new short[0][];
    private static int[] freqs = new int[0];
    private static short range = 1500;
    private static final HashMap<Integer, Equalizer> live = new HashMap<>();

    /** Preajuste guardado: −1 = apagado. */
    public static int preset() { return Prefs.integer("eq", -1); }

    public static String presetName() {
        int p = preset();
        String[] n = names();
        return p < 0 || p >= n.length ? "Apagado" : n[p];
    }

    /** Nombres de los preajustes del firmware (sin «Apagado»). */
    public static String[] presets() { return names(); }

    /** Curva del preajuste p (mB por banda); null si no se pudo leer. */
    public static short[] levels(int p) { names(); return p >= 0 && p < levels.length ? levels[p] : null; }

    /** Frecuencia central de cada banda, en Hz. */
    public static int[] freqs() { names(); return freqs; }

    /** Nivel máximo (mB) de las bandas, para escalar la curva. */
    public static short range() { names(); return range; }

    /** El mayor |nivel| de todos los preajustes (mB): la curva más fuerte llena el alto. */
    public static int peak() {
        names();
        int m = 300;
        for (short[] lv : levels) if (lv != null) for (short v : lv) m = Math.max(m, Math.abs(v));
        return m;
    }

    /** Fija el preajuste (−1 = apagado) y lo aplica ya a lo que suena. */
    public static void set(int p) {
        Prefs.put("eq", p);
        for (Equalizer e : live.values()) apply(e);
    }

    /** Pasa al siguiente (… → Rock → Apagado → Normal …) y lo aplica ya. */
    public static String next() {
        int n = names().length;
        int p = preset() + 1;
        if (p >= n) p = -1;
        Prefs.put("eq", p);
        for (Equalizer e : live.values()) apply(e);
        return presetName();
    }

    /** Engancha el ecualizador a un reproductor nuevo. */
    public static void attach(MediaPlayer mp) {
        if (mp == null) return;
        try {
            int session = mp.getAudioSessionId();
            Equalizer e = live.get(session);
            if (e == null) {
                e = new Equalizer(0, session);
                live.put(session, e);
            }
            apply(e);
        } catch (RuntimeException ignored) {
            // Sin efectos de audio (algunos emuladores).
        }
    }

    public static void detach(MediaPlayer mp) {
        if (mp == null) return;
        try {
            Equalizer e = live.remove(mp.getAudioSessionId());
            if (e != null) e.release();
        } catch (RuntimeException ignored) {}
    }

    private static void apply(Equalizer e) {
        try {
            int p = preset();
            if (p < 0 || p >= e.getNumberOfPresets()) {
                e.setEnabled(false);
            } else {
                e.usePreset((short) p);
                e.setEnabled(true);
            }
        } catch (RuntimeException ignored) {}
    }

    private static String[] names() {
        if (names != null) return names;
        Equalizer e = null;
        MediaPlayer tmp = null;
        try {
            tmp = new MediaPlayer();
            e = new Equalizer(0, tmp.getAudioSessionId());
            String[] out = new String[e.getNumberOfPresets()];
            short bands = e.getNumberOfBands();
            short[][] lv = new short[out.length][bands];
            for (short i = 0; i < out.length; i++) {
                String n = e.getPresetName(i).replace("\u0000", "").trim();   // algunos firmwares traen relleno
                out[i] = ES.containsKey(n) ? ES.get(n) : n;
                try {
                    e.usePreset(i);
                    for (short b = 0; b < bands; b++) lv[i][b] = e.getBandLevel(b);
                } catch (RuntimeException ignored) {}
            }
            int[] fq = new int[bands];
            for (short b = 0; b < bands; b++) fq[b] = e.getCenterFreq(b) / 1000;   // mHz → Hz
            short[] rg = e.getBandLevelRange();
            range = (short) Math.max(300, Math.max(Math.abs(rg[0]), Math.abs(rg[1])));
            levels = lv;
            freqs = fq;
            names = out;
            // Referencia para los perfiles «Y1 ·» del motor Liquid (audio/Perfiles.java).
            StringBuilder dump = new StringBuilder("bandas " + java.util.Arrays.toString(fq) + " rangos");
            for (short b = 0; b < bands; b++) dump.append(' ').append(java.util.Arrays.toString(e.getBandFreqRange(b)));
            dump.append(" rango ").append(java.util.Arrays.toString(rg));
            for (int i = 0; i < out.length; i++) dump.append(" | ").append(out[i]).append(' ').append(java.util.Arrays.toString(lv[i]));
            android.util.Log.i("ecualizador", dump.toString());
        } catch (RuntimeException ex) {
            names = new String[0];
        } finally {
            if (e != null) e.release();
            if (tmp != null) tmp.release();
        }
        return names;
    }
}

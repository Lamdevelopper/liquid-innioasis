package app.liquidy1.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.liquidy1.Prefs;

/**
 * Los ajustes de sonido del motor Liquid, los mismos de Rockbox: cada uno con su
 * clave, rango, paso, valor por defecto y una línea que dice qué hace. Se guardan
 * como enteros en Prefs (dB en décimas, Hz, %, ms) y la UI los lista tal cual.
 *
 * Liquid engine sound settings, the same as Rockbox: each with its key, range,
 * step, default value and a line saying what it does. Stored as integers in
 * Prefs (dB in tenths, Hz, %, ms); the UI lists them as-is.
 */
public final class Ajustes {
    private Ajustes() {}

    public enum Unit { DB10, HZ, PCT, MS, Q10, BAL, PLAIN }

    public static final class Param {
        public final String key, label, help;
        public final int min, max, step, def;
        public final Unit unit;
        /** Opciones con nombre (en lugar de número). · Named choices (instead of a number). */
        public final String[] choices;
        /** Paso en escala logarítmica (frecuencias): ±1/12 de octava por muesca. · Logarithmic step (frequencies): ±1/12 octave per notch. */
        public final boolean log;

        Param(String key, String label, Unit unit, int min, int max, int step, int def, boolean log, String help) {
            this.key = key; this.label = label; this.unit = unit; this.min = min; this.max = max;
            this.step = step; this.def = def; this.log = log; this.help = help; this.choices = null;
        }

        Param(String key, String label, String[] choices, int def, String help) {
            this.key = key; this.label = label; this.unit = Unit.PLAIN; this.min = 0; this.max = choices.length - 1;
            this.step = 1; this.def = def; this.log = false; this.help = help; this.choices = choices;
        }

        public int get() { return Math.max(min, Math.min(max, Prefs.integer(key, def))); }

        public void set(int v) {
            Prefs.put(key, Math.max(min, Math.min(max, v)));
            // Tocar un ajuste a mano deja el perfil en «Personalizado». · Touching a setting by hand switches the profile to «Personalizado».
            if (key.startsWith("dsp.")) Prefs.put(Perfiles.CLAVE, Perfiles.PERSONALIZADO);
            Motor.settingsChanged();
        }

        /** Un paso de la rueda; fine = paso fino (⏮ ⏭). · One wheel step; fine = fine step (⏮ ⏭). */
        public int stepped(int v, int dir, boolean fine) {
            if (choices != null) return Math.max(min, Math.min(max, v + dir));
            if (log) {
                double k = Math.pow(2, (fine ? 1 / 48.0 : 1 / 12.0) * dir);
                int n = (int) Math.round(v * k);
                if (n == v) n += dir;
                return Math.max(min, Math.min(max, roundHz(n)));
            }
            int s = fine ? Math.max(1, step / 5) : step;
            return Math.max(min, Math.min(max, v + dir * s));
        }

        public String format(int v) { return Ajustes.format(this, v); }

        public String value() { return format(get()); }
    }

    private static int roundHz(int f) {
        if (f >= 10000) return Math.round(f / 100f) * 100;
        if (f >= 1000) return Math.round(f / 10f) * 10;
        return f;
    }

    static String format(Param p, int v) {
        if (p.choices != null) return p.choices[Math.max(0, Math.min(p.choices.length - 1, v))];
        switch (p.unit) {
            case DB10: {
                String s = String.format(Locale.ROOT, "%.1f", Math.abs(v) / 10.0).replace('.', ',');
                if (s.endsWith(",0")) s = s.substring(0, s.length() - 2);
                return (v > 0 ? "+" : v < 0 ? "−" : "") + s + " dB";
            }
            case HZ: return v >= 1000 ? String.format(Locale.ROOT, "%.1f", v / 1000.0).replace('.', ',').replace(",0", "") + " kHz" : v + " Hz";
            case PCT: return v + " %";
            case MS: return v + " ms";
            case Q10: return String.format(Locale.ROOT, "%.1f", v / 10.0).replace('.', ',');
            case BAL: return v == 0 ? "Centro" : v < 0 ? "Izq. " + (-v) + " %" : "Der. " + v + " %";
            default: return String.valueOf(v);
        }
    }

    // --- Motor · Engine ------------------------------------------------------------------
    public static final Param MOTOR = new Param("motor", "Motor de audio",
            new String[]{"Liquid · alta fidelidad", "Android · anterior"}, 0,
            "Liquid procesa en 64 bits y no toca el audio si todo está en neutro. Android usa el reproductor del sistema.");

    // --- Generales · General ----------------------------------------------------------------
    public static final Param PRECUT = new Param("dsp.precut", "Precorte", Unit.DB10, -240, 0, 5, 0, false,
            "Baja la señal antes de todo: deja margen para no saturar al subir graves o bandas.");
    public static final Param AUTO_HEADROOM = new Param("dsp.autoHeadroom", "Margen automático",
            new String[]{"Sí", "No"}, 0, "Calcula el precorte justo para que el ecualizador y los graves nunca saturen.");
    public static final Param DITHER = new Param("dsp.dither", "Dither", new String[]{"TPDF", "TPDF con modelado", "No"}, 0,
            "Al volver a 16 bits, convierte el error de redondeo en un ruido inaudible en vez de distorsión.");

    // --- Tono · Tone -----------------------------------------------------------------------
    public static final Param BASS = new Param("dsp.bass", "Graves", Unit.DB10, -240, 240, 5, 0, false,
            "Sube o baja todo lo que está por debajo del corte de graves.");
    public static final Param TREBLE = new Param("dsp.treble", "Agudos", Unit.DB10, -240, 240, 5, 0, false,
            "Sube o baja todo lo que está por encima del corte de agudos.");
    public static final Param BASS_CUT = new Param("dsp.bassCut", "Corte de graves", Unit.HZ, 40, 500, 10, 200, true,
            "Frecuencia donde empiezan los graves.");
    public static final Param TREBLE_CUT = new Param("dsp.trebleCut", "Corte de agudos", Unit.HZ, 1000, 16000, 250, 3500, true,
            "Frecuencia donde empiezan los agudos.");

    // --- Estéreo · Stereo -------------------------------------------------------------------
    public static final Param BALANCE = new Param("dsp.balance", "Balance", Unit.BAL, -100, 100, 5, 0, false,
            "Reparte el volumen entre el auricular izquierdo y el derecho.");
    public static final Param CHANNELS = new Param("dsp.channels", "Canales",
            new String[]{"Estéreo", "Mono", "Personalizado", "Solo izquierdo", "Solo derecho", "Karaoke"}, 0,
            "Personalizado usa el ancho estéreo. Karaoke resta el centro, donde suele ir la voz.");
    public static final Param WIDTH = new Param("dsp.width", "Ancho estéreo", Unit.PCT, 0, 250, 5, 100, false,
            "Con canales «Personalizado»: 0 % es mono, 100 % el original, más de 100 % ensancha.");

    // --- Crossfeed · Crossfeed -----------------------------------------------------------------
    public static final Param XF = new Param("dsp.xf", "Crossfeed", new String[]{"No", "Meier", "Personalizado"}, 0,
            "Pasa un poco de cada canal al otro, como al oír altavoces: menos fatiga con discos de estéreo extremo.");
    public static final Param XF_DIRECT = new Param("dsp.xfDirect", "Ganancia directa", Unit.DB10, -60, 0, 1, -15, false,
            "Nivel de cada canal en su propio lado.");
    public static final Param XF_CROSS = new Param("dsp.xfCross", "Ganancia cruzada", Unit.DB10, -240, -30, 5, -75, false,
            "Nivel del canal que se cruza al otro lado.");
    public static final Param XF_HF_ATT = new Param("dsp.xfHfAtt", "Atenuación de agudos", Unit.DB10, -240, 0, 5, -60, false,
            "Cuánto se apagan los agudos de la señal cruzada (la cabeza tapa los agudos).");
    public static final Param XF_HF_CUT = new Param("dsp.xfHfCut", "Corte de agudos", Unit.HZ, 500, 2000, 50, 700, true,
            "Desde qué frecuencia se apagan los agudos cruzados.");

    // --- Ecualizador · Equalizer ---------------------------------------------------------------
    public static final Param EQ = new Param("dsp.eq", "Ecualizador", new String[]{"No", "Sí"}, 0,
            "Ecualizador paramétrico de 10 bandas: frecuencia, ganancia y Q en cada una.");
    public static final Param EQ_PRECUT = new Param("dsp.eqPrecut", "Precorte del ecualizador", Unit.DB10, -240, 0, 5, 0, false,
            "Baja la señal antes del ecualizador (con margen automático no hace falta).");
    public static final int BANDS = 10;
    private static final int[] EQ_F = {32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    public static final Param[] EQ_GAIN = new Param[BANDS], EQ_FREQ = new Param[BANDS], EQ_Q = new Param[BANDS];
    static {
        for (int b = 0; b < BANDS; b++) {
            String kind = b == 0 ? "estante de graves" : b == BANDS - 1 ? "estante de agudos" : "campana";
            EQ_GAIN[b] = new Param("dsp.eqG" + b, "Ganancia", Unit.DB10, -240, 240, 5, 0, false,
                    "Cuánto sube o baja esta banda (" + kind + ").");
            EQ_FREQ[b] = new Param("dsp.eqF" + b, "Frecuencia", Unit.HZ, 20, 20000, 1, EQ_F[b], true,
                    b == 0 ? "Por debajo de aquí actúa el estante." : b == BANDS - 1 ? "Por encima de aquí actúa el estante." : "Centro de la campana.");
            EQ_Q[b] = new Param("dsp.eqQ" + b, "Q", Unit.Q10, 3, 100, 1, 7, false,
                    "Ancho: Q bajo abarca mucho, Q alto es estrecho y preciso.");
        }
    }

    public static String bandName(int b) {
        return format(EQ_FREQ[b], EQ_FREQ[b].get());
    }

    // --- Compresor · Compressor ----------------------------------------------------------------
    public static final Param COMP = new Param("dsp.comp", "Umbral",
            new String[]{"No", "0 dB", "−3 dB", "−6 dB", "−9 dB", "−12 dB", "−15 dB", "−18 dB", "−21 dB", "−24 dB"}, 0,
            "Por encima de este nivel se reduce la ganancia: iguala lo fuerte y lo suave.");
    public static final Param COMP_MAKEUP = new Param("dsp.compMakeup", "Ganancia de compensación",
            new String[]{"No", "Automática"}, 1, "Recupera el volumen que quita el compresor.");
    public static final Param COMP_RATIO = new Param("dsp.compRatio", "Razón",
            new String[]{"2:1", "4:1", "6:1", "10:1", "Limitador"}, 1, "Cuánto se reduce lo que pasa del umbral.");
    public static final Param COMP_KNEE = new Param("dsp.compKnee", "Rodilla", new String[]{"Dura", "Suave"}, 1,
            "Suave empieza a comprimir poco a poco antes del umbral.");
    public static final Param COMP_ATTACK = new Param("dsp.compAttack", "Ataque", Unit.MS, 0, 30, 1, 5, false,
            "Lo que tarda en empezar a comprimir.");
    public static final Param COMP_RELEASE = new Param("dsp.compRelease", "Liberación", Unit.MS, 100, 1000, 50, 500, false,
            "Lo que tarda en soltar cuando la señal baja.");

    // --- Surround Haas · Haas surround ---------------------------------------------------------
    public static final Param HAAS = new Param("dsp.haas", "Retardo", Unit.MS, 0, 30, 1, 0, false,
            "0 = apagado. Un eco muy corto en un lado que abre la imagen estéreo (efecto Haas).");
    public static final Param HAAS_BAL = new Param("dsp.haasBal", "Balance del efecto", Unit.BAL, -100, 100, 5, 0, false,
            "Hacia qué lado va el eco.");
    public static final Param HAAS_F1 = new Param("dsp.haasF1", "Frecuencia baja", Unit.HZ, 20, 300, 10, 100, true,
            "Por debajo de aquí no se aplica (los graves quedan en el centro).");
    public static final Param HAAS_F2 = new Param("dsp.haasF2", "Frecuencia alta", Unit.HZ, 600, 8000, 100, 3500, true,
            "Por encima de aquí no se aplica.");
    public static final Param HAAS_SIDE = new Param("dsp.haasSide", "Solo laterales", new String[]{"No", "Sí"}, 0,
            "Aplica el efecto solo a lo que no está en el centro.");
    public static final Param HAAS_MIX = new Param("dsp.haasMix", "Mezcla", Unit.PCT, 0, 100, 5, 50, false,
            "Cuánto efecto se mezcla con la señal original.");

    // --- Graves perceptuales y fatiga · Perceptual bass and fatigue ----------------------------
    public static final Param PBE = new Param("dsp.pbe", "Graves perceptuales", Unit.PCT, 0, 100, 5, 0, false,
            "Añade armónicos de los graves: se oyen más en auriculares pequeños sin subir el nivel real.");
    public static final Param PBE_PRECUT = new Param("dsp.pbePrecut", "Precorte de graves perceptuales", Unit.DB10, -240, 0, 5, -25, false,
            "Margen para que los armónicos añadidos no saturen.");
    public static final Param AFR = new Param("dsp.afr", "Menos fatiga auditiva",
            new String[]{"No", "Débil", "Moderada", "Fuerte"}, 0,
            "Suaviza la zona de 3-4 kHz, donde el oído es más sensible: escuchas largas más cómodas.");

    // --- ReplayGain · ReplayGain ---------------------------------------------------------------
    public static final Param RG = new Param("dsp.rg", "ReplayGain", new String[]{"No", "Pista", "Álbum", "Pista en aleatorio"}, 0,
            "Iguala el volumen entre canciones con las etiquetas ReplayGain del archivo.");
    public static final Param RG_PREAMP = new Param("dsp.rgPreamp", "Preamplificación", Unit.DB10, -120, 120, 5, 0, false,
            "Ajuste sobre lo que dice ReplayGain.");
    public static final Param RG_NOCLIP = new Param("dsp.rgNoClip", "Evitar saturación", new String[]{"Sí", "No"}, 0,
            "Usa el pico del archivo para no saturar al subir.");

    /** Todos, para «Restablecer» y para el archivo de ajustes. · All of them, for «Reset» and for the settings file. */
    public static List<Param> all() {
        List<Param> out = new ArrayList<>();
        for (Param p : new Param[]{PRECUT, AUTO_HEADROOM, DITHER, BASS, TREBLE, BASS_CUT, TREBLE_CUT, BALANCE, CHANNELS, WIDTH,
                XF, XF_DIRECT, XF_CROSS, XF_HF_ATT, XF_HF_CUT, EQ, EQ_PRECUT, COMP, COMP_MAKEUP, COMP_RATIO, COMP_KNEE,
                COMP_ATTACK, COMP_RELEASE, HAAS, HAAS_BAL, HAAS_F1, HAAS_F2, HAAS_SIDE, HAAS_MIX, PBE, PBE_PRECUT, AFR,
                RG, RG_PREAMP, RG_NOCLIP}) out.add(p);
        for (int b = 0; b < BANDS; b++) { out.add(EQ_GAIN[b]); out.add(EQ_FREQ[b]); out.add(EQ_Q[b]); }
        return out;
    }

    public static void resetAll() {
        for (Param p : all()) Prefs.put(p.key, p.def);
        Prefs.put(Perfiles.CLAVE, "Neutro");
        Motor.settingsChanged();
    }

    public static boolean liquid() { return MOTOR.get() == 0; }
}

package app.liquidy1.audio;

import java.util.ArrayList;
import java.util.List;

import app.liquidy1.Prefs;
import app.liquidy1.audio.Ajustes.Param;

/**
 * Perfiles de sonido del motor Liquid: cada uno es un juego completo de ajustes
 * (ecualizador paramétrico, crossfeed, compresor, estéreo…), calibrado con una
 * referencia publicada. Las fuentes y las cuentas están en plans/019-perfiles-de-sonido.md.
 *
 * Elegir un perfil pone todos los ajustes en neutro y aplica los suyos. Si después
 * se toca cualquier ajuste a mano, el perfil pasa a «Personalizado».
 */
public final class Perfiles {
    private Perfiles() {}

    public static final class Perfil {
        public final String nombre, resumen;
        final Param[] params;
        final int[] valores;

        Perfil(String nombre, String resumen, Object... kv) {
            this.nombre = nombre;
            this.resumen = resumen;
            params = new Param[kv.length / 2];
            valores = new int[kv.length / 2];
            for (int i = 0; i < params.length; i++) {
                params[i] = (Param) kv[2 * i];
                valores[i] = (Integer) kv[2 * i + 1];
            }
        }

        int valor(Param p) {
            for (int i = 0; i < params.length; i++) if (params[i] == p) return valores[i];
            return p.def;
        }
    }

    /** Banda b del ecualizador: frecuencia (Hz), Q × 10 y ganancia en décimas de dB. */
    static Object[] banda(int b, int hz, int q10, int db10) {
        return new Object[]{Ajustes.EQ_FREQ[b], hz, Ajustes.EQ_Q[b], q10, Ajustes.EQ_GAIN[b], db10};
    }

    static Object[] une(Object[]... partes) {
        List<Object> out = new ArrayList<>();
        for (Object[] p : partes) for (Object o : p) out.add(o);
        return out.toArray();
    }

    static Object[] kv(Object... o) { return o; }

    /**
     * Preajuste de serie del Y1: el ecualizador LVM de Android (5 campanas de dos
     * octavas, Q ≈ 0,667, en 60/230/910/3600/14000 Hz), leído del sistema. Ganancias en mB.
     */
    private static Perfil y1(String nombre, int g0, int g1, int g2, int g3, int g4) {
        return new Perfil("Y1 · " + nombre, "El preajuste del Y1, en 64 bits y sin saturar", une(
                kv(Ajustes.EQ, 1),
                banda(1, 60, 7, g0 / 10), banda(2, 230, 7, g1 / 10), banda(3, 910, 7, g2 / 10),
                banda(4, 3600, 7, g3 / 10), banda(5, 14000, 7, g4 / 10)));
    }

    public static final List<Perfil> TODOS = new ArrayList<>();
    static {
        TODOS.add(new Perfil("Neutro", "Tal cual se grabó · bit a bit"));

        // Auto: en cada canción, el perfil de su género y de la pieza (ver paraPista).
        TODOS.add(new Perfil("Auto", "Cada canción con el perfil de su género"));

        // Calibrado con la biblioteca del Y1 (25-11-2026, 28 canciones medidas): el rock moderno
        // (The Score, Valley Of Wolves…, −8,3 LUFS, PLR 8,4) trae +5 dB de subgrave y ~2 dB menos de
        // cuerpo (160-250 Hz) y presencia (2-4 kHz) que el clásico (Queen, RHCP, GN'R…). Mínimos
        // cuadrados hacia el equilibrio del clásico, suavizado: −3 en 45 Hz, +2 en 200 Hz, +2,5 en
        // 2,5 kHz, +1 en 4 kHz. Sin compresor (ya vienen comprimidos) y un toque de crossfeed
        // (650 Hz, 13,5 dB) para las guitarras dobladas a los lados.
        TODOS.add(new Perfil("Rock", "Rock moderno con el equilibrio del clásico", une(
                kv(Ajustes.EQ, 1), banda(1, 45, 9, -30), banda(3, 200, 10, 20), banda(6, 2500, 10, 25), banda(7, 4000, 14, 10),
                kv(Ajustes.XF, 2, Ajustes.XF_DIRECT, -17, Ajustes.XF_CROSS, -152, Ajustes.XF_HF_ATT, -150, Ajustes.XF_HF_CUT, 650))));

        // Perfiles propios (PerfilesPersonales.java, fuera de git): si el archivo existe al
        // compilar, sus perfiles van aquí; si no, la lista sigue sin ellos.
        personal("agregar", new Class<?>[]{List.class}, TODOS);

        // Diferencia de preferencia de Harman sobre campo difuso: estante de graves a
        // 105 Hz (RTINGS +4,3 dB; Senselab/SoundGuys +6,4 dB → +5 dB) y −1,4 dB por
        // encima de 2,5 kHz.
        TODOS.add(new Perfil("Referencia Harman", "La curva preferida en auriculares", une(
                kv(Ajustes.EQ, 1), banda(0, 105, 7, 50), banda(9, 2500, 7, -14))));

        // Chu Moy (bs2b): 700 Hz, 6 dB de diferencia entre directo y cruzado; directo
        // −3,5 dB para que el centro conserve su nivel en graves.
        TODOS.add(new Perfil("Natural en auriculares", "Crossfeed Chu Moy: estéreo como en altavoces", kv(
                Ajustes.XF, 2, Ajustes.XF_DIRECT, -35, Ajustes.XF_CROSS, -95,
                Ajustes.XF_HF_ATT, -150, Ajustes.XF_HF_CUT, 700)));

        // Jan Meier (650 Hz, 9,5 dB), la reducción de 3-4 kHz débil y −1,5 dB arriba de 6 kHz.
        TODOS.add(new Perfil("Escucha larga", "Crossfeed Meier y agudos suaves: sin fatiga", une(
                kv(Ajustes.XF, 1, Ajustes.AFR, 1, Ajustes.EQ, 1), banda(9, 6000, 7, -15))));

        // Voz: fuera graves por debajo de 120 Hz, menos barro en 300 Hz, presencia en
        // 2,5 kHz (inteligibilidad), −2,5 dB de sibilancia en 7 kHz, mono y compresión 4:1.
        TODOS.add(new Perfil("Voz clara", "Podcasts y libros: voz al frente, nivel parejo", une(
                kv(Ajustes.EQ, 1), banda(0, 120, 7, -90), banda(2, 300, 10, -20), banda(6, 2500, 8, 30), banda(8, 7000, 20, -25),
                kv(Ajustes.CHANNELS, 1, Ajustes.COMP, 7, Ajustes.COMP_RATIO, 1, Ajustes.COMP_KNEE, 1,
                        Ajustes.COMP_ATTACK, 5, Ajustes.COMP_RELEASE, 200, Ajustes.COMP_MAKEUP, 1, Ajustes.RG, 1))));

        // ISO 226:2003, escuchar a 60 fonios frente a la referencia de 80: tres filtros
        // ajustados por mínimos cuadrados (error 0,18 dB RMS de 31,5 Hz a 12,5 kHz), y un
        // compresor 2:1 suave para que nada sobresalga de noche.
        TODOS.add(new Perfil("Noche", "Volumen bajo: graves y agudos según ISO 226", une(
                kv(Ajustes.EQ, 1), banda(0, 150, 4, 100), banda(6, 2500, 7, -10), banda(9, 12000, 7, 60),
                kv(Ajustes.COMP, 8, Ajustes.COMP_RATIO, 0, Ajustes.COMP_KNEE, 1, Ajustes.COMP_ATTACK, 10,
                        Ajustes.COMP_RELEASE, 400, Ajustes.COMP_MAKEUP, 1, Ajustes.RG, 1))));

        TODOS.add(new Perfil("Más graves", "Graves profundos sin embarrar los medios", une(
                kv(Ajustes.EQ, 1), banda(0, 60, 7, 60), banda(2, 250, 10, -15))));

        TODOS.add(new Perfil("Auriculares pequeños", "Armónicos de graves que sí se oyen en botones", une(
                kv(Ajustes.PBE, 40, Ajustes.PBE_PRECUT, -30, Ajustes.EQ, 1), banda(0, 100, 7, 30))));

        TODOS.add(new Perfil("Más detalle", "Más aire y definición, sin estridencia", une(
                kv(Ajustes.EQ, 1), banda(2, 300, 10, -15), banda(9, 10000, 7, 25))));

        TODOS.add(new Perfil("Escenario amplio", "Imagen más ancha, como en directo", kv(
                Ajustes.CHANNELS, 2, Ajustes.WIDTH, 130, Ajustes.HAAS, 12, Ajustes.HAAS_SIDE, 1,
                Ajustes.HAAS_MIX, 25, Ajustes.HAAS_F1, 200, Ajustes.HAAS_F2, 4000)));

        // Los de serie del Y1 (la «Plana» de serie es Neutro).
        TODOS.add(y1("Normal", 300, 0, 0, 0, 300));
        TODOS.add(y1("Clásica", 500, 300, -200, 400, 400));
        TODOS.add(y1("Dance", 600, 0, 200, 400, 100));
        TODOS.add(y1("Folk", 300, 0, 0, 200, -100));
        TODOS.add(y1("Heavy metal", 400, 100, 900, 300, 0));
        TODOS.add(y1("Hip hop", 500, 300, 0, 100, 300));
        TODOS.add(y1("Jazz", 400, 200, -200, 200, 500));
        TODOS.add(y1("Pop", -100, 200, 500, 100, -200));
        TODOS.add(y1("Rock", 500, 300, -100, 300, 500));
    }

    /**
     * El perfil se guarda por nombre («*» = Personalizado), no por posición: así añadir
     * perfiles a la lista no cambia el que tenías. ORDEN_VIEJO migra el índice que se
     * guardaba antes (25-11-2026).
     */
    static final String CLAVE = "perfil.nombre", PERSONALIZADO = "*";
    private static final String[] ORDEN_VIEJO = {"Neutro", "Referencia Harman", "Natural en auriculares", "Escucha larga",
            "Voz clara", "Noche", "Más graves", "Auriculares pequeños", "Más detalle", "Escenario amplio", "Y1 · Normal",
            "Y1 · Clásica", "Y1 · Dance", "Y1 · Folk", "Y1 · Heavy metal", "Y1 · Hip hop", "Y1 · Jazz", "Y1 · Pop", "Y1 · Rock"};

    static void guardar(android.content.SharedPreferences.Editor e, int i) {
        e.putString(CLAVE, i >= 0 && i < TODOS.size() ? TODOS.get(i).nombre : PERSONALIZADO);
    }

    /** Perfil elegido; −1 = Personalizado (se tocó algo a mano). */
    public static int actual() {
        String n = Prefs.str(CLAVE, null);
        if (n == null) {
            int viejo = Prefs.integer("dsp.perfil", 0);
            n = viejo < 0 ? PERSONALIZADO : viejo < ORDEN_VIEJO.length ? ORDEN_VIEJO[viejo] : "Neutro";
            Prefs.put(CLAVE, n);
        }
        for (int i = 0; i < TODOS.size(); i++) if (TODOS.get(i).nombre.equals(n)) return i;
        return -1;
    }

    public static String nombreActual() {
        int i = actual();
        if (i >= 0 && TODOS.get(i).nombre.equals(AUTO)) {
            int a = indice(Prefs.str("perfil.auto", "Neutro"));
            return a > 0 ? "Auto · " + TODOS.get(a).nombre : AUTO;
        }
        return i >= 0 && i < TODOS.size() ? TODOS.get(i).nombre : "Personalizado";
    }

    // --- Auto ---------------------------------------------------------------------------
    public static final String AUTO = "Auto";
    /** Lo que suena ahora (lo pone Player al cambiar de canción). */
    private static app.liquidy1.library.Library.Track pista;

    public static boolean esAuto(int i) { return i >= 0 && i < TODOS.size() && TODOS.get(i).nombre.equals(AUTO); }

    /** Llama a PerfilesPersonales.metodo si la clase existe; null si no. */
    private static Object personal(String metodo, Class<?>[] tipos, Object... args) {
        try {
            java.lang.reflect.Method m = Class.forName("app.liquidy1.audio.PerfilesPersonales").getDeclaredMethod(metodo, tipos);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (ClassNotFoundException e) {
            return null;
        } catch (Exception e) {
            android.util.Log.w("Perfiles", "PerfilesPersonales." + metodo + ": " + e);
            return null;
        }
    }

    static int indice(String nombre) {
        for (int i = 0; i < TODOS.size(); i++) if (TODOS.get(i).nombre.equals(nombre)) return i;
        return -1;
    }

    /** Player avisa de la canción nueva: con Auto elegido, se aplica su perfil. */
    public static void alSonar(app.liquidy1.library.Library.Track t) {
        pista = t;
        if (esAuto(actual()) && t != null) aplicarValores(paraPista(t), true);
    }

    /** Para la hoja: con Auto, el perfil que le toca a lo que suena. */
    public static int efectivo(int i) {
        return esAuto(i) ? (pista != null ? paraPista(pista) : 0) : i;
    }

    /** Por qué Auto eligió ese perfil, en pocas palabras. */
    public static String motivoAuto() {
        if (pista == null) return "Elige el perfil de cada canción por su género";
        int p = paraPista(pista);
        String g = pista.genre == null || pista.genre.isEmpty() ? "sin género" : pista.genre;
        return "Ahora: " + TODOS.get(p).nombre + " · " + g + (pista.year > 0 ? " · " + pista.year : "");
    }

    /**
     * El perfil de una canción. Primero la pieza (podcast, o un perfil propio), luego el
     * género, y el año: el rock, pop o jazz de antes de 1970 suele tener la batería
     * en un lado y la voz en el otro, así que va con crossfeed.
     */
    public static int paraPista(app.liquidy1.library.Library.Track t) {
        String g = t.genre == null ? "" : t.genre.toLowerCase(java.util.Locale.ROOT);
        String a = t.artist == null ? "" : t.artist.toLowerCase(java.util.Locale.ROOT);
        String p = t.path == null ? "" : t.path.toLowerCase(java.util.Locale.ROOT);
        if (app.liquidy1.media.Player.isSpoken(t) || has(g, "podcast", "audiobook", "audiolibro", "speech", "spoken", "talk"))
            return indice("Voz clara");
        Object propio = personal("paraPista", new Class<?>[]{String.class, String.class, String.class}, g, a, p);
        if (propio instanceof String && indice((String) propio) >= 0) return indice((String) propio);
        boolean viejo = t.year > 0 && t.year < 1970;
        if (has(g, "classical", "clásica", "clasica", "orchestra", "orquesta", "opera", "ópera", "symphon", "sinfon",
                "chamber", "sonata", "baroque", "barroco", "neoclassical", "piano"))
            return indice("Natural en auriculares");
        if (has(g, "rock", "metal", "punk", "grunge", "alternative", "alternativ", "indie", "britpop", "emo", "trailer", "epic"))
            return indice(viejo ? "Natural en auriculares" : "Rock");
        if (has(g, "hip-hop", "hip hop", "hiphop", "rap", "trap", "reggaeton", "reggaetón", "urban", "dancehall", "drill"))
            return indice("Más graves");
        if (has(g, "electro", "electrónica", "dance", "edm", "house", "techno", "trance", "disco",
                "synth", "drum", "dubstep", "club"))
            return indice("Referencia Harman");
        if (has(g, "jazz", "blues", "swing", "bossa", "bebop"))
            return indice("Natural en auriculares");
        if (has(g, "soundtrack", "score", "banda sonora", "cinematic", "film"))
            return indice("Escenario amplio");
        if (has(g, "ambient", "chill", "lo-fi", "lofi", "new age", "meditat", "relax", "sleep"))
            return indice("Escucha larga");
        if (viejo) return indice("Natural en auriculares");
        return indice("Referencia Harman");        // pop, latina, soul, R&B, folk, sin género…
    }

    private static boolean has(String g, String... words) {
        for (String w : words) if (g.contains(w)) return true;
        return false;
    }

    /** Pone todo en neutro, aplica el perfil i y lo aplica ya a lo que suena. */
    public static void aplicar(int i) {
        if (i < 0 || i >= TODOS.size()) return;
        if (esAuto(i)) {
            Prefs.put(CLAVE, AUTO);
            aplicarValores(pista != null ? paraPista(pista) : 0, true);
            return;
        }
        aplicarValores(i, false);
    }

    /** Escribe los valores del perfil i. Con auto, el perfil guardado sigue siendo «Auto». */
    private static void aplicarValores(int i, boolean auto) {
        if (i < 0 || i >= TODOS.size()) return;
        Perfil p = TODOS.get(i);
        // Una sola edición: girar la rueda por la lista no escribe 100 veces.
        android.content.SharedPreferences.Editor e = Prefs.raw().edit();
        for (Param q : Ajustes.all()) e.putInt(q.key, p.valor(q));
        if (auto) e.putString(CLAVE, AUTO).putString("perfil.auto", p.nombre);
        else guardar(e, i);
        e.apply();
        Motor.settingsChanged();
    }

    /** Lo que hay ahora, para poder volver con ↩. */
    public static int[] foto() {
        List<Param> all = Ajustes.all();
        int[] v = new int[all.size() + 1];
        for (int i = 0; i < all.size(); i++) v[i] = all.get(i).get();
        v[all.size()] = actual();
        return v;
    }

    public static void volver(int[] foto) {
        List<Param> all = Ajustes.all();
        android.content.SharedPreferences.Editor e = Prefs.raw().edit();
        for (int i = 0; i < all.size(); i++) e.putInt(all.get(i).key, foto[i]);
        guardar(e, foto[all.size()]);
        e.apply();
        Motor.settingsChanged();
    }

    /**
     * Respuesta en dB de los filtros del perfil (tono, ecualizador, menos fatiga) en
     * cada frecuencia de fr, a 44,1 kHz: para dibujar la curva en la hoja.
     */
    public static void curva(int i, double[] fr, double[] out) {
        java.util.Arrays.fill(out, 0);
        if (i < 0 || i >= TODOS.size()) return;
        Perfil p = TODOS.get(i);
        double fs = 44100;
        Biquad b = new Biquad();
        if (p.valor(Ajustes.BASS) != 0) { b.lowShelf(fs, p.valor(Ajustes.BASS_CUT), 0.707, p.valor(Ajustes.BASS) / 10.0); add(b, fs, fr, out); }
        if (p.valor(Ajustes.TREBLE) != 0) { b.highShelf(fs, p.valor(Ajustes.TREBLE_CUT), 0.707, p.valor(Ajustes.TREBLE) / 10.0); add(b, fs, fr, out); }
        if (p.valor(Ajustes.EQ) == 1) {
            for (int k = 0; k < Ajustes.BANDS; k++) {
                int g = p.valor(Ajustes.EQ_GAIN[k]);
                if (g == 0) continue;
                double f = p.valor(Ajustes.EQ_FREQ[k]), q = p.valor(Ajustes.EQ_Q[k]) / 10.0;
                if (k == 0) b.lowShelf(fs, f, q, g / 10.0);
                else if (k == Ajustes.BANDS - 1) b.highShelf(fs, f, q, g / 10.0);
                else b.peaking(fs, f, q, g / 10.0);
                add(b, fs, fr, out);
            }
        }
        int afr = p.valor(Ajustes.AFR);
        if (afr > 0) {
            b.peaking(fs, 3300, 1.4, -1.5 * afr); add(b, fs, fr, out);
            b.highShelf(fs, 8000, 0.707, -1.0 * afr); add(b, fs, fr, out);
        }
    }

    private static void add(Biquad b, double fs, double[] fr, double[] out) {
        for (int k = 0; k < fr.length; k++) out[k] += b.gainDb(fs, fr[k]);
    }

    /** Lo que hace además del ecualizador, en pocas palabras: «Crossfeed · Compresor». */
    public static String extras(int i) {
        if (i < 0 || i >= TODOS.size()) return "";
        Perfil p = TODOS.get(i);
        StringBuilder s = new StringBuilder();
        if (p.valor(Ajustes.XF) > 0) s.append(" · Crossfeed");
        if (p.valor(Ajustes.CHANNELS) == 1) s.append(" · Mono");
        if (p.valor(Ajustes.WIDTH) != 100 && p.valor(Ajustes.CHANNELS) == 2) s.append(" · Ancho");
        if (p.valor(Ajustes.HAAS) > 0) s.append(" · Surround");
        if (p.valor(Ajustes.COMP) > 0) s.append(" · Compresor");
        if (p.valor(Ajustes.PBE) > 0) s.append(" · Armónicos");
        if (p.valor(Ajustes.AFR) > 0) s.append(" · Menos fatiga");
        if (p.valor(Ajustes.RG) > 0) s.append(" · ReplayGain");
        return s.length() == 0 ? "" : s.substring(3);
    }
}

package app.liquidy1.audio;

import android.content.Context;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import app.liquidy1.Prefs;
import app.liquidy1.library.Library;

/**
 * Volumen parejo sin etiquetas: mide la sonoridad de cada canción en el propio Y1
 * (ITU-R BS.1770: ponderación K, bloques de 400 ms, compuertas −70 LUFS y −10 LU)
 * y su pico, como ReplayGain 2.0, con referencia −18 LUFS. Trabaja en segundo plano
 * con la prioridad más baja y guarda lo medido en files/volumen.tsv.
 *
 * En canciones de más de 90 s mide 8 tramos de 8 s repartidos (validado en el PC
 * contra la canción entera).
 *
 * Even volume without tags: measures each track's loudness on the Y1 itself
 * (ITU-R BS.1770: K-weighting, 400 ms blocks, −70 LUFS and −10 LU gates) and its
 * peak, like ReplayGain 2.0, with a −18 LUFS reference. It works in the background
 * at the lowest priority and saves measurements to files/volumen.tsv.
 *
 * For tracks over 90 s it measures 8 spread-out 8 s segments (validated on the PC
 * against the whole track).
 */
public final class Nivel {
    private Nivel() {}

    /** Referencia de ReplayGain 2.0. · ReplayGain 2.0 reference. */
    public static final double REF = -18.0;
    private static final int SEGMENTS = 8, SEG_MS = 8000;

    /** 0 No · 1 Pista · 2 Álbum · 3 Automático (álbum en orden, pista en aleatorio). · 0 Off · 1 Track · 2 Album · 3 Automatic (album in order, track when shuffled). */
    public static int modo() { return Prefs.integer("volumenParejo", 3); }

    private static final class M { long size, mtime; double lufs, peak; }

    private static final HashMap<String, M> medidas = new HashMap<>();
    private static File file;
    private static Thread worker;
    private static volatile List<Library.Track> pendientes = new ArrayList<>();
    public static volatile int hechas, total;

    public static synchronized void init(Context c) {
        if (file != null) return;
        file = new File(c.getFilesDir(), "volumen.tsv");
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            String l;
            while ((l = r.readLine()) != null) {
                String[] p = l.split("\t");
                if (p.length < 5) continue;
                M m = new M();
                m.size = Long.parseLong(p[1]); m.mtime = Long.parseLong(p[2]);
                m.lufs = Double.parseDouble(p[3]); m.peak = Double.parseDouble(p[4]);
                medidas.put(p[0], m);
            }
            r.close();
        } catch (Exception ignored) {}
    }

    private static synchronized M get(String path) {
        M m = medidas.get(path);
        if (m == null) return null;
        File f = new File(path);
        // Un desfase de zona horaria en la fecha de FAT no invalida la medida (como en Library). · A timezone offset in the FAT date does not invalidate the measurement (as in Library).
        return m.size == f.length() ? m : null;
    }

    /** {sonoridad LUFS, pico lineal} de la pista; NaN si aún no se midió. · {LUFS loudness, linear peak} of the track; NaN if not measured yet. */
    public static double[] pista(String path) {
        M m = get(path);
        return m == null ? new double[]{Double.NaN, Double.NaN} : new double[]{m.lufs, m.peak};
    }

    /** Sonoridad del álbum (media de energía ponderada por duración) y su pico; NaN si falta alguna. · Album loudness (duration-weighted energy average) and its peak; NaN if any is missing. */
    public static double[] album(Library.Album a) {
        if (a == null || a.tracks.isEmpty()) return new double[]{Double.NaN, Double.NaN};
        double e = 0, w = 0, peak = 0;
        for (Library.Track t : a.tracks) {
            M m = get(t.path);
            if (m == null) return new double[]{Double.NaN, Double.NaN};
            double d = Math.max(1, t.durationMs);
            e += d * Math.pow(10, m.lufs / 10);
            w += d;
            peak = Math.max(peak, m.peak);
        }
        return new double[]{10 * Math.log10(e / w), peak};
    }

    /** Programa la medición: primero lo que va a sonar, luego el resto de la biblioteca. · Schedules measurement: first what will play, then the rest of the library. */
    public static synchronized void programar(List<Library.Track> primero, List<Library.Track> todas) {
        List<Library.Track> out = new ArrayList<>();
        java.util.HashSet<String> vistos = new java.util.HashSet<>();
        for (List<Library.Track> l : new List[]{primero, todas}) {
            if (l == null) continue;
            for (Library.Track t : l) if (vistos.add(t.path) && get(t.path) == null) out.add(t);
        }
        pendientes = out;
        total = vistos.size();
        hechas = total - out.size();
        if (out.isEmpty() || (worker != null && worker.isAlive())) return;
        worker = new Thread(new Runnable() { @Override public void run() { trabajar(); } }, "medir volumen");
        worker.start();
    }

    private static void trabajar() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_LOWEST);
        long t0 = SystemClock.uptimeMillis();
        int n = 0;
        while (true) {
            Library.Track t;
            synchronized (Nivel.class) {
                List<Library.Track> p = pendientes;
                t = null;
                while (!p.isEmpty()) {
                    Library.Track c = p.remove(0);
                    if (get(c.path) == null) { t = c; break; }
                }
            }
            if (t == null) break;
            double[] r = medir(t.path);
            if (r == null) continue;
            File f = new File(t.path);
            M m = new M();
            m.size = f.length(); m.mtime = f.lastModified(); m.lufs = r[0]; m.peak = r[1];
            synchronized (Nivel.class) { medidas.put(t.path, m); }
            hechas++;
            if (++n % 20 == 0) guardar();
        }
        guardar();
        android.util.Log.i("volumen", "medidas " + n + " canciones en " + (SystemClock.uptimeMillis() - t0) / 1000 + " s");
    }

    private static synchronized void guardar() {
        File tmp = new File(file.getPath() + ".tmp");
        try {
            FileOutputStream os = new FileOutputStream(tmp);
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(os, "UTF-8"));
            for (java.util.Map.Entry<String, M> e : medidas.entrySet()) {
                M m = e.getValue();
                w.write(e.getKey() + "\t" + m.size + "\t" + m.mtime + "\t"
                        + String.format(Locale.ROOT, "%.2f\t%.5f", m.lufs, m.peak));
                w.newLine();
            }
            w.flush();
            os.getFD().sync();
            w.close();
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file); }
        } catch (Exception ignored) {}
    }

    /** Mide una canción: {LUFS integrados, pico}; null si no se pudo abrir. · Measures one track: {integrated LUFS, peak}; null if it could not be opened. */
    static double[] medir(String path) {
        DspDeck d = new DspDeck();
        long t0 = SystemClock.uptimeMillis();
        try {
            if (!d.abrirParaMedir(path)) return null;
            int fs = d.rate;
            K k = new K(fs);
            int blk = fs * 4 / 10, hop = fs / 10;
            // Energía ponderada por tramos de 100 ms; los bloques de 400 ms se arman con 4 seguidos. · Energy weighted in 100 ms chunks; 400 ms blocks are built from four consecutive chunks.
            ArrayList<Double> sub = new ArrayList<>();
            double peak = 0;
            short[] buf = new short[65536 * 2];
            long durMs = d.durationUs / 1000;
            boolean partes = durMs > 90000;
            int segs = partes ? SEGMENTS : 1;
            for (int s = 0; s < segs; s++) {
                long from = partes ? (durMs - SEG_MS) * s / (segs - 1) : 0;
                long frames = partes ? (long) fs * SEG_MS / 1000 : Long.MAX_VALUE;
                if (partes) d.applySeek((int) from);
                k.reset();
                double acc = 0;
                int inSub = 0;
                long got = 0;
                ArrayList<Double> seg = new ArrayList<>();
                boolean fin = false;
                long quieto = SystemClock.uptimeMillis();
                while (got < frames) {
                    int n = d.read(buf, 65536);
                    // Fin real antes de lo que decía la duración (MP3 VBR): se mide con lo que hay.
                    // Tras el final, el decodificador de MTK no acepta otro salto (error -1011).
                    //
                    // Real end before the stated duration (VBR MP3): measure what is there.
                    // After the end, the MTK decoder rejects another seek (error -1011).
                    if (n < 0) { fin = true; break; }
                    if (n == 0) {
                        if (SystemClock.uptimeMillis() - quieto > 3000) throw new IllegalStateException("el decodificador no avanza");
                        continue;
                    }
                    quieto = SystemClock.uptimeMillis();
                    for (int i = 0; i < n && got < frames; i++, got++) {
                        double l = buf[2 * i] / 32768.0, r = buf[2 * i + 1] / 32768.0;
                        double al = Math.abs(l), ar = Math.abs(r);
                        if (al > peak) peak = al;
                        if (ar > peak) peak = ar;
                        double kl = k.l(l), kr = k.r(r);
                        acc += kl * kl + kr * kr;
                        if (++inSub == hop) { seg.add(acc / hop); acc = 0; inSub = 0; }
                    }
                }
                // Los primeros 400 ms de cada tramo calientan los filtros: fuera. · The first 400 ms of each segment warm up the filters: discarded.
                for (int i = 4; i < seg.size(); i++) sub.add(seg.get(i));
                if (partes) sub.add(Double.NaN);    // separador: los bloques no cruzan tramos · separator: blocks do not cross segments
                if (fin) break;
            }
            ArrayList<Double> blocks = new ArrayList<>();
            for (int i = 0; i + 3 < sub.size(); i++) {
                double a = sub.get(i), b = sub.get(i + 1), c = sub.get(i + 2), e = sub.get(i + 3);
                if (Double.isNaN(a) || Double.isNaN(b) || Double.isNaN(c) || Double.isNaN(e)) continue;
                blocks.add((a + b + c + e) / 4);
            }
            double lufs = gated(blocks);
            if (Double.isNaN(lufs)) return null;
            android.util.Log.i("volumen", String.format(Locale.ROOT, "%.1f LUFS, pico %.2f, %d ms: %s",
                    lufs, peak, SystemClock.uptimeMillis() - t0, path));
            return new double[]{lufs, peak};
        } catch (Throwable e) {
            android.util.Log.w("volumen", "no se pudo medir " + path + ": " + e);
            return null;
        } finally {
            d.closeCodec();
        }
    }

    /** Compuerta absoluta −70 LUFS y relativa −10 LU (BS.1770-4). · Absolute gate −70 LUFS and relative gate −10 LU (BS.1770-4). */
    static double gated(List<Double> ms) {
        double sum = 0;
        int n = 0;
        for (double m : ms) if (-0.691 + 10 * Math.log10(m) > -70) { sum += m; n++; }
        if (n == 0) return Double.NaN;
        double rel = -0.691 + 10 * Math.log10(sum / n) - 10;
        sum = 0;
        n = 0;
        for (double m : ms) if (-0.691 + 10 * Math.log10(m) > rel && -0.691 + 10 * Math.log10(m) > -70) { sum += m; n++; }
        return n == 0 ? Double.NaN : -0.691 + 10 * Math.log10(sum / n);
    }

    /** Ponderación K para cualquier frecuencia (fórmulas de libebur128). · K-weighting for any frequency (libebur128 formulas). */
    static final class K {
        private final double b0, b1, b2, a1, a2, c1, c2;
        private double l1, l2, l3, l4, r1, r2, r3, r4;

        K(double fs) {
            double f0 = 1681.974450955533, G = 3.999843853973347, Q = 0.7071752369554196;
            double kk = Math.tan(Math.PI * f0 / fs), Vh = Math.pow(10, G / 20), Vb = Math.pow(Vh, 0.4996667741545416);
            double a0 = 1 + kk / Q + kk * kk;
            b0 = (Vh + Vb * kk / Q + kk * kk) / a0;
            b1 = 2 * (kk * kk - Vh) / a0;
            b2 = (Vh - Vb * kk / Q + kk * kk) / a0;
            a1 = 2 * (kk * kk - 1) / a0;
            a2 = (1 - kk / Q + kk * kk) / a0;
            double f1 = 38.13547087602444, Q1 = 0.5003270373238773, k1 = Math.tan(Math.PI * f1 / fs);
            double d = 1 + k1 / Q1 + k1 * k1;
            c1 = 2 * (k1 * k1 - 1) / d;
            c2 = (1 - k1 / Q1 + k1 * k1) / d;
        }

        void reset() { l1 = l2 = l3 = l4 = r1 = r2 = r3 = r4 = 0; }

        // Estante (forma directa transpuesta II) y luego paso alto [1, −2, 1]. · Shelf (transposed direct form II), then high-pass [1, −2, 1].
        double l(double x) {
            double y = b0 * x + l1; l1 = b1 * x - a1 * y + l2; l2 = b2 * x - a2 * y;
            double z = y + l3; l3 = -2 * y - c1 * z + l4; l4 = y - c2 * z;
            return z;
        }

        double r(double x) {
            double y = b0 * x + r1; r1 = b1 * x - a1 * y + r2; r2 = b2 * x - a2 * y;
            double z = y + r3; r3 = -2 * y - c1 * z + r4; r4 = y - c2 * z;
            return z;
        }
    }
}

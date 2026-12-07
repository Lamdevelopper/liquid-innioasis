package app.liquidy1.video;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import app.liquidy1.LiquidActivity;
import app.liquidy1.library.Library;
import app.liquidy1.screens.ListScreen;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.Look;

/**
 * Los vídeos de la tarjeta para el reproductor propio (VideoActivity). Busca en
 * las carpetas Videos/, Video/, Movies/ y Películas/ (y sus subcarpetas) de la
 * tarjeta y la memoria interna. La posición de cada vídeo se guarda en
 * «videos.xml», que comparten los dos procesos (Liquid y el reproductor).
 *
 * The card's videos for our own player (VideoActivity). Looks in the Videos/,
 * Video/, Movies/ and Películas/ folders (and their subfolders) on the card and
 * internal storage. Each video's position is stored in «videos.xml», shared by
 * both processes (Liquid and the player).
 */
public final class Videos {
    private Videos() {}

    private static final String[] FOLDERS = {"videos", "video", "movies", "películas", "peliculas", "films"};
    private static final String[] EXT = {".mp4", ".m4v", ".3gp", ".3g2", ".mkv", ".webm", ".avi", ".mov", ".flv"};
    private static final int MAX_DEPTH = 3;
    /** A menos de esto del final, el vídeo cuenta como visto y vuelve a empezar. · Closer than this to the end, the video counts as watched and starts over. */
    private static final int END_MS = 8000;

    private static List<File> cache;
    /** Archivos que Android 4.2 no puede abrir por su nombre (emoji). · Files Android 4.2 can't open by name (emoji). */
    private static int unreadable;

    public static boolean isVideo(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String e : EXT) if (n.endsWith(e)) return true;
        return false;
    }

    public static String title(String path) {
        String n = new File(path).getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        return n.replace('_', ' ').trim();
    }

    /** Lista en caché (la rehace rescan()). · Cached list (rescan() rebuilds it). */
    public static synchronized List<File> all() {
        if (cache == null) cache = scan();
        return cache;
    }

    public static synchronized List<File> rescan() {
        cache = scan();
        return cache;
    }

    private static List<File> scan() {
        unreadable = 0;
        List<File> out = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        List<File> roots = new ArrayList<>(Library.roots());
        for (String p : new String[]{"/storage/sdcard0", "/storage/sdcard1"}) roots.add(new File(p));
        for (File root : roots) {
            String[] names = root.list();
            if (names == null) continue;
            for (String d : names) {
                String low = d.toLowerCase(Locale.ROOT);
                boolean match = false;
                for (String f : FOLDERS) if (low.equals(f)) { match = true; break; }
                if (match) walk(new File(root, d), out, seen, 0);
            }
        }
        Collections.sort(out, (a, b) -> title(a.getPath()).compareToIgnoreCase(title(b.getPath())));
        return out;
    }

    private static void walk(File dir, List<File> out, HashSet<String> seen, int depth) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.getName().startsWith(".")) continue;
            // Un emoji en el nombre llega deformado (Dalvik no decodifica UTF-8 de 4 bytes) y el
            // archivo «no existe» para Java: se cuenta y no se lista. · An emoji in the name arrives
            // mangled (Dalvik can't decode 4-byte UTF-8) and the file «doesn't exist» for Java:
            // it is counted, not listed.
            if (!f.exists()) {
                if (isVideo(f.getName()) || f.getName().indexOf('�') >= 0) unreadable++;
                continue;
            }
            if (f.isDirectory()) {
                if (depth < MAX_DEPTH) walk(f, out, seen, depth + 1);
            } else if (isVideo(f.getName()) && f.length() > 0) {
                String key;
                try { key = f.getCanonicalPath().toLowerCase(Locale.ROOT); } catch (java.io.IOException e) { key = f.getAbsolutePath().toLowerCase(Locale.ROOT); }
                if (seen.add(key)) out.add(f);
            }
        }
    }

    // --- Posición guardada (multiproceso) · Saved position (multi-process) -------------------
    @SuppressWarnings("deprecation")
    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("videos", Context.MODE_MULTI_PROCESS);
    }

    public static int position(Context c, String path) { return sp(c).getInt("pos:" + path, 0); }

    public static int duration(Context c, String path) { return sp(c).getInt("dur:" + path, 0); }

    public static String last(Context c) { return sp(c).getString("ultimo", ""); }

    /** Guarda dónde se quedó; cerca del final, lo da por visto. commit(): el otro proceso lo lee enseguida. · Saves where it stopped; near the end, marks it watched. commit(): the other process reads it right away. */
    static void save(Context c, String path, int pos, int dur) {
        SharedPreferences.Editor e = sp(c).edit().putString("ultimo", path);
        if (dur > 0) e.putInt("dur:" + path, dur);
        if (pos <= 0 || (dur > 0 && pos > dur - END_MS)) e.remove("pos:" + path);
        else e.putInt("pos:" + path, pos);
        e.commit();
    }

    static void watched(Context c, String path) {
        sp(c).edit().putString("ultimo", path).remove("pos:" + path).commit();
    }

    public static String clock(int ms) {
        int s = Math.max(0, ms / 1000);
        int h = s / 3600, m = (s / 60) % 60, ss = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, ss) : String.format(Locale.ROOT, "%d:%02d", m, ss);
    }

    // --- Lista · List ----------------------------------------------------------------------
    private static long lastPlay;

    public static void play(Context c, File f) {
        // Un doble clic no abre dos reproductores (el proceso «:video» puede estar cerrándose). · A double click doesn't open two players (the «:video» process may be shutting down).
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastPlay < 1000) return;
        lastPlay = now;
        Intent i = new Intent(c, VideoActivity.class).putExtra(VideoActivity.EXTRA_PATH, f.getAbsolutePath());
        c.startActivity(i);
    }

    /** La lista de Apps → Vídeos. Arriba, «Seguir» con el último vídeo a medias. · The Apps → Videos list. On top, «Seguir» with the last unfinished video. */
    public static ListScreen list(final LiquidActivity app) {
        List<ListScreen.Item> it = new ArrayList<>();
        List<File> files = rescan();
        String last = last(app);
        for (final File f : files) {
            if (f.getAbsolutePath().equals(last) && position(app, last) > 0) {
                it.add(new ListScreen.Item("Seguir: " + title(f.getPath())).icon("play")
                        .value(() -> clock(position(app, f.getAbsolutePath())))
                        .preview((c, ls, item) -> drawPreview(c, ls, app, f))
                        .onSelect(() -> play(app, f)));
                break;
            }
        }
        for (final File f : files) {
            it.add(new ListScreen.Item(title(f.getPath())).icon("video")
                    .value(() -> {
                        int p = position(app, f.getAbsolutePath());
                        if (p > 0) return clock(p);
                        int d = duration(app, f.getAbsolutePath());
                        return d > 0 ? clock(d) : "";
                    })
                    .preview((c, ls, item) -> drawPreview(c, ls, app, f))
                    .onSelect(() -> play(app, f)));
        }
        if (unreadable > 0) {
            it.add(new ListScreen.Item(unreadable == 1 ? "1 vídeo con emoji en el nombre: renómbralo"
                    : unreadable + " vídeos con emoji en el nombre: renómbralos").icon("info"));
        }
        ListScreen s = new ListScreen(app, "Vídeos", it);
        s.empty = "Copia MP4 a la carpeta Videos/";
        return s;
    }

    private static final android.graphics.RectF rr = new android.graphics.RectF();

    /**
     * Vista previa a la derecha de la lista: la miniatura grande (16:9) con la barra de lo
     * visto, el título y la duración o el punto donde sigue. · Preview to the right of the list:
     * the big thumbnail (16:9) with the watched bar, the title and the duration or resume point.
     */
    private static void drawPreview(android.graphics.Canvas c, ListScreen ls, LiquidActivity app, File f) {
        String path = f.getAbsolutePath();
        float x = 348 - VideoThumbs.W / 2f, y = 78;
        android.graphics.Bitmap b = VideoThumbs.get(app, path, ls);
        // Sombra suave bajo la miniatura, como las carátulas. · Soft shadow under the thumbnail, like covers.
        Look.drawPanel(c, x, y, VideoThumbs.W, VideoThumbs.H, VideoThumbs.R, 0.45f, false);
        if (b != null) {
            c.drawBitmap(b, x, y, Look.bmp);
        } else {
            float ic = 40;
            Icons.draw(c, VideoThumbs.hasFailed(path) ? "video" : "play",
                    x + (VideoThumbs.W - ic) / 2f, y + (VideoThumbs.H - ic) / 2f, ic, 0x99FCF9F5);
        }
        int pos = position(app, path), dur = duration(app, path);
        android.graphics.Paint p = Look.fill;
        if (pos > 0 && dur > 0) {
            float bx0 = x + 12, bx1 = x + VideoThumbs.W - 12, by = y + VideoThumbs.H - 12;
            rr.set(bx0, by - 2, bx1, by + 2);
            p.setColor(0x66000000);
            c.drawRoundRect(rr, 2, 2, p);
            rr.right = bx0 + (bx1 - bx0) * Math.min(1f, pos / (float) dur);
            p.setColor(Look.CREAM);
            c.drawRoundRect(rr, 2, 2, p);
        }
        float cx = 348, ty = y + VideoThumbs.H + 30;
        Look.text(Look.semibold, 16, Look.captionInk());
        Look.drawTextCentered(c, title(path), cx, ty, 228);
        Look.text(Look.medium, 13, Look.captionInk2());
        String l2 = pos > 0 ? "Sigue en " + clock(pos) + (dur > 0 ? " de " + clock(dur) : "") : dur > 0 ? clock(dur) : "";
        Look.drawTextCentered(c, l2, cx, ty + 21, 228);
    }

    /** Para la tarjeta de Apps. Sin lista aún, la busca en segundo plano: el carrusel no espera a la tarjeta. · For the Apps card. With no list yet, it scans in the background: the carousel doesn't wait for the card. */
    public static String countLine() {
        List<File> c;
        synchronized (Videos.class) { c = cache; }
        if (c == null) {
            new Thread(new Runnable() { @Override public void run() { all(); } }, "videos").start();
            return "Vídeos de la tarjeta";
        }
        int n = c.size();
        return n == 1 ? "1 vídeo" : n + " vídeos";
    }
}

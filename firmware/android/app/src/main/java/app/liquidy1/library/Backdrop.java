package app.liquidy1.library;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.renderscript.Allocation;
import android.renderscript.Element;
import android.renderscript.RenderScript;
import android.renderscript.ScriptIntrinsicBlur;
import android.util.LruCache;
import android.view.View;

import java.io.File;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fondo de Now Playing: la portada del álbum desenfocada y oscurecida, al
 * tamaño exacto de la pantalla (480 × 360). Se calcula una vez por álbum en
 * un hilo aparte; en onDraw solo queda un drawBitmap. Solo para Now Playing:
 * el resto de fondos no se desenfoca (en el Y1 se ve borroso).
 *
 * Now Playing background: the album cover, blurred and darkened, at the exact
 * screen size (480 × 360). Computed once per album on a separate thread; in
 * onDraw only a drawBitmap remains. For Now Playing only: the other backgrounds
 * are not blurred (on the Y1 it looks blurry).
 */
public final class Backdrop {
    private Backdrop() {}

    private static final int W = 480, H = 360;
    private static Context app;

    private static final LruCache<Long, Bitmap> cache = new LruCache<>(2);   // actual y anterior · current and previous
    private static final HashSet<Long> missing = new HashSet<>();
    private static final HashSet<Long> pending = new HashSet<>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    public static void init(Context c) { app = c.getApplicationContext(); }

    /** Devuelve el fondo si ya está listo; si no, lo pide y redibuja `who` al llegar. · Returns the background if it is ready; otherwise requests it and redraws `who` when it arrives. */
    public static Bitmap get(final Library.Album a, final View who) {
        if (a == null) return null;
        final long key = a.id;
        Bitmap b = cache.get(key);
        if (b != null || missing.contains(key)) return b;
        if (pending.add(key)) {
            worker.execute(new Runnable() {
                @Override public void run() {
                    Bitmap out;
                    try { out = build(a); } catch (OutOfMemoryError e) { cache.evictAll(); out = null; }
                    final Bitmap res = out;
                    main.post(new Runnable() {
                        @Override public void run() {
                            pending.remove(key);
                            if (res == null) missing.add(key); else cache.put(key, res);
                            if (who != null) who.invalidate();
                        }
                    });
                }
            });
        }
        return null;
    }

    /** true si el álbum no tiene portada (o no hay álbum): se usa el degradado. · true if the album has no cover (or there is no album): the gradient is used. */
    public static boolean isMissing(Library.Album a) {
        return a == null || missing.contains(a.id);
    }

    private static Bitmap build(Library.Album a) {
        Bitmap src = source(a);
        if (src == null) return null;
        // Recorte centrado a 4:3 y reducción a 120 × 90. · Center crop to 4:3 and downscale to 120 × 90.
        int sw = src.getWidth(), sh = src.getHeight();
        int cw = sw, ch = sw * 3 / 4;
        if (ch > sh) { ch = sh; cw = sh * 4 / 3; }
        Bitmap crop = Bitmap.createBitmap(src, (sw - cw) / 2, (sh - ch) / 2, Math.max(1, cw), Math.max(1, ch));
        Bitmap small = Bitmap.createScaledBitmap(crop, 120, 90, true).copy(Bitmap.Config.ARGB_8888, true);
        // ScriptIntrinsicBlur repite el píxel del borde: un filo de la portada
        // podía volverse una banda bajo la barra de estado. Se desenfoca con un
        // margen en espejo y luego se recorta el centro.
        //
        // ScriptIntrinsicBlur repeats the edge pixel: a cover edge could turn into a
        // band under the status bar. It is blurred with a mirrored margin and then the
        // center is cropped.
        Bitmap padded = mirrorPad(small, PAD);
        Bitmap blurred;
        try {
            RenderScript rs = RenderScript.create(app);
            try {
                ScriptIntrinsicBlur blur = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs));
                Allocation in = Allocation.createFromBitmap(rs, padded), out = Allocation.createTyped(rs, in.getType());
                blur.setRadius(12f); blur.setInput(in); blur.forEach(out);
                blur.setInput(out); blur.forEach(in); in.copyTo(padded);   // segunda pasada · second pass
                // Liberar antes de rs.destroy() (si no, rsAssert en rsType/rsElement). · Free before rs.destroy() (otherwise, rsAssert in rsType/rsElement).
                in.destroy(); out.destroy(); blur.destroy();
            } finally {
                rs.destroy();
            }
            blurred = Bitmap.createBitmap(padded, PAD, PAD, small.getWidth(), small.getHeight());
        } catch (RuntimeException e) {
            // Plan B sin RenderScript: tres pasadas de caja (≈ gaussiana). Antes se
            // reducía a 24 × 18 y se ampliaba ×20, y el bilineal dejaba bandas.
            //
            // Plan B without RenderScript: three box passes (≈ Gaussian). It used to
            // downscale to 24 × 18 and upscale ×20, and bilinear left bands.
            boxBlur(padded, 7, 3);
            blurred = Bitmap.createBitmap(padded, PAD, PAD, small.getWidth(), small.getHeight());
        }
        Bitmap full = Bitmap.createScaledBitmap(blurred, W, H, true);
        if (!full.isMutable()) full = full.copy(Bitmap.Config.ARGB_8888, true);
        // Oscurecido horneado: 50 % en toda la pantalla y degradado abajo para la barra y el pie. · Baked darkening: 50% over the whole screen and a gradient at the bottom for the bar and footer.
        Canvas c = new Canvas(full);
        c.drawColor(0x80000000);
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 160, 0, 360, 0x00000000, 0x73000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 160, W, H, p);
        return full;
    }

    /** Margen del espejo: dos radios de desenfoque (12 px × 2 pasadas). · Mirror margin: two blur radii (12 px × 2 passes). */
    private static final int PAD = 24;

    /** Copia `b` con un margen de `pad` px que refleja sus bordes (y esquinas). · Copies `b` with a `pad` px margin that mirrors its edges (and corners). */
    private static Bitmap mirrorPad(Bitmap b, int pad) {
        int w = b.getWidth(), h = b.getHeight();
        Bitmap out = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        for (int sx = -1; sx <= 1; sx++) {
            for (int sy = -1; sy <= 1; sy++) {
                c.save();
                // Centro en (pad, pad); los vecinos, reflejados respecto al borde común. · Center at (pad, pad); neighbors mirrored about the shared edge.
                c.translate(pad + sx * w, pad + sy * h);
                if (sx != 0) { c.translate(w, 0); c.scale(-1, 1); }
                if (sy != 0) { c.translate(0, h); c.scale(1, -1); }
                c.drawBitmap(b, 0, 0, null);
                c.restore();
            }
        }
        return out;
    }

    /** Desenfoque de caja de radio `r`, `passes` veces en horizontal y en vertical (sobre `b`, mutable). · Box blur of radius `r`, `passes` times horizontally and vertically (on `b`, mutable). */
    private static void boxBlur(Bitmap b, int r, int passes) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h], tmp = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int p = 0; p < passes; p++) {
            boxPass(px, tmp, w, h, r, 1, w);     // filas · rows
            boxPass(tmp, px, h, w, r, w, 1);     // columnas · columns
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    /**
     * Una pasada de caja a lo largo de `len` píxeles separados `step`, en `lines`
     * líneas separadas `lineStep`. El borde se repite (el margen en espejo ya lo cubre).
     *
     * One box pass along `len` pixels spaced `step`, over `lines` lines spaced
     * `lineStep`. The edge is repeated (the mirror margin already covers it).
     */
    private static void boxPass(int[] in, int[] out, int len, int lines, int r, int step, int lineStep) {
        int n = 2 * r + 1;
        for (int line = 0; line < lines; line++) {
            int base = line * lineStep;
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int k = -r; k <= r; k++) {
                int c = in[base + Math.max(0, Math.min(len - 1, k)) * step];
                sa += c >>> 24; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF;
            }
            for (int i = 0; i < len; i++) {
                out[base + i * step] = (sa / n) << 24 | (sr / n) << 16 | (sg / n) << 8 | (sb / n);
                int add = in[base + Math.min(len - 1, i + r + 1) * step];
                int sub = in[base + Math.max(0, i - r) * step];
                sa += (add >>> 24) - (sub >>> 24);
                sr += ((add >> 16) & 0xFF) - ((sub >> 16) & 0xFF);
                sg += ((add >> 8) & 0xFF) - ((sub >> 8) & 0xFF);
                sb += (add & 0xFF) - (sub & 0xFF);
            }
        }
    }

    /** Portada fuente (como ArtCache.decode): archivo de carátula → incrustada → folder/cover. · Source cover (like ArtCache.decode): art file → embedded → folder/cover. */
    private static Bitmap source(Library.Album a) {
        Bitmap src = null;
        if (a.artPath != null && new File(a.artPath).exists()) src = sample(a.artPath, null);
        if (src == null && !a.tracks.isEmpty()) {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(a.tracks.get(0).path);
                byte[] pic = r.getEmbeddedPicture();
                if (pic != null) src = sample(null, pic);
            } catch (RuntimeException ignored) {
            } finally {
                try { r.release(); } catch (Exception ignored) {}
            }
        }
        if (src == null && !a.tracks.isEmpty()) {
            File dir = new File(a.tracks.get(0).path).getParentFile();
            if (dir != null) {
                for (String n : new String[]{"folder.jpg", "cover.jpg", "Folder.jpg", "Cover.jpg", "folder.png", "cover.png"}) {
                    File f = new File(dir, n);
                    if (f.exists()) { src = sample(f.getAbsolutePath(), null); break; }
                }
            }
        }
        return src;
    }

    private static Bitmap sample(String path, byte[] data) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        if (path != null) BitmapFactory.decodeFile(path, o); else BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0) return null;
        int s = 1;
        while (o.outWidth / (s * 2) >= 120 && o.outHeight / (s * 2) >= 120) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        return path != null ? BitmapFactory.decodeFile(path, o) : BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }
}

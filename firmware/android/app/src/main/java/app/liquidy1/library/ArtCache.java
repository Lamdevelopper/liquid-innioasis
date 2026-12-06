package app.liquidy1.library;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;

import java.io.File;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Carátulas al tamaño exacto en que se dibujan, con las esquinas ya
 * redondeadas: se decodifican en un hilo aparte y se guardan en una caché
 * LRU. Así la rueda nunca espera a la tarjeta SD y nada se escala al dibujar.
 * Orden: carátula de MediaStore → imagen incrustada → folder.jpg / cover.jpg.
 *
 * Covers at the exact size they are drawn, with corners already rounded:
 * decoded on a separate thread and kept in an LRU cache. That way the wheel
 * never waits for the SD card and nothing is scaled while drawing.
 * Order: MediaStore art → embedded picture → folder.jpg / cover.jpg.
 */
public final class ArtCache {
    private ArtCache() {}

    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getRowBytes() * b.getHeight(); }
    };
    private static final HashSet<String> missing = new HashSet<>();
    private static final HashSet<String> pending = new HashSet<>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** Devuelve la carátula si ya está lista; si no, la pide y redibuja `who` al llegar. · Returns the cover if it is ready; otherwise requests it and redraws `who` when it arrives. */
    public static Bitmap get(final Library.Album a, final int size, final int radius, final View who) {
        if (a == null) return null;
        final String key = a.id + "@" + size + "r" + radius;
        Bitmap b = cache.get(key);
        if (b != null || missing.contains(key)) return b;
        if (pending.add(key)) {
            worker.execute(new Runnable() {
                @Override public void run() {
                    Bitmap o;
                    try { o = decode(a, size, radius); } catch (OutOfMemoryError e) { cache.evictAll(); o = null; }
                    final Bitmap out = o;
                    main.post(new Runnable() {
                        @Override public void run() {
                            pending.remove(key);
                            if (out == null) missing.add(key); else cache.put(key, out);
                            if (who != null) who.invalidate();
                        }
                    });
                }
            });
        }
        return null;
    }

    public static void clear() {
        cache.evictAll();
        missing.clear();
    }

    private static Bitmap decode(Library.Album a, int size, int radius) {
        Bitmap src = null;
        try {
            if (a.artPath != null && new File(a.artPath).exists()) src = sample(a.artPath, null, size);
            if (src == null && !a.tracks.isEmpty()) {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(a.tracks.get(0).path);
                    byte[] pic = r.getEmbeddedPicture();
                    if (pic != null) src = sample(null, pic, size);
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
                        if (f.exists()) { src = sample(f.getAbsolutePath(), null, size); break; }
                    }
                }
            }
        } catch (OutOfMemoryError e) {
            cache.evictAll();
            return null;
        }
        if (src == null) return null;
        return rounded(src, size, radius);
    }

    private static Bitmap sample(String path, byte[] data, int size) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        if (path != null) BitmapFactory.decodeFile(path, o); else BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0) return null;
        int s = 1;
        while (o.outWidth / (s * 2) >= size && o.outHeight / (s * 2) >= size) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        return path != null ? BitmapFactory.decodeFile(path, o) : BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }

    /** Recorta al centro, escala a size × size una sola vez y redondea las esquinas. · Crops to the center, scales to size × size once and rounds the corners. */
    private static Bitmap rounded(Bitmap src, int size, int radius) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader sh = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        int side = Math.min(src.getWidth(), src.getHeight());
        float k = (float) size / side;
        Matrix m = new Matrix();
        m.setScale(k, k);
        m.postTranslate(-(src.getWidth() - side) / 2f * k, -(src.getHeight() - side) / 2f * k);
        sh.setLocalMatrix(m);
        p.setShader(sh);
        c.drawRoundRect(new RectF(0, 0, size, size), radius, radius, p);
        return out;
    }

    /** Color medio de la carátula, para el fondo de Now Playing. · Average color of the cover, for the Now Playing background. */
    public static int average(Bitmap b) {
        if (b == null) return Color.rgb(40, 46, 58);
        Bitmap one = Bitmap.createScaledBitmap(b, 1, 1, true);
        return one.getPixel(0, 0) | 0xFF000000;
    }
}

package app.liquidy1.video;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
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
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.concurrent.LinkedBlockingDeque;

/**
 * Miniaturas de los vídeos para la vista previa de la lista. Se sacan con
 * MediaMetadataRetriever en un hilo aparte: el decodificador corre en
 * mediaserver, así que un archivo dañado no tumba Liquid. Cada miniatura se
 * guarda en caché (JPEG en cacheDir/miniaturas) y en memoria ya redondeada.
 * Al moverse rápido por la lista se atiende primero la última pedida.
 *
 * Video thumbnails for the list preview. Grabbed with MediaMetadataRetriever on
 * a separate thread: the decoder runs in mediaserver, so a broken file cannot take
 * Liquid down. Each thumbnail is cached (JPEG in cacheDir/miniaturas) and kept in
 * memory already rounded. When scrolling fast, the latest request goes first.
 */
public final class VideoThumbs {
    private VideoThumbs() {}

    public static final int W = 232, H = 131, R = 16;

    private static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(16 * W * H * 4) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getRowBytes() * b.getHeight(); }
    };
    private static final HashSet<String> pending = new HashSet<>(), failed = new HashSet<>();
    private static final LinkedBlockingDeque<String> queue = new LinkedBlockingDeque<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Thread worker;
    private static File dir;
    private static View target;

    /** La miniatura de `path`, o null si aún no está (se pide y `v` se redibuja al llegar). · The thumbnail for `path`, or null if not ready (it is requested and `v` redraws when it arrives). */
    public static synchronized Bitmap get(Context c, String path, View v) {
        Bitmap b = mem.get(path);
        if (b != null) return b;
        target = v;
        if (failed.contains(path)) return null;
        if (pending.add(path)) queue.addLast(path);
        else { queue.remove(path); queue.addLast(path); }   // la última pedida, primero · latest request first
        if (dir == null) {
            dir = new File(c.getApplicationContext().getCacheDir(), "miniaturas");
            dir.mkdirs();
        }
        if (worker == null) {
            worker = new Thread(VideoThumbs::loop, "miniaturas");
            worker.setPriority(Thread.MIN_PRIORITY);
            worker.start();
        }
        return null;
    }

    public static synchronized boolean hasFailed(String path) { return failed.contains(path); }

    private static void loop() {
        while (true) {
            String path;
            try { path = queue.takeLast(); } catch (InterruptedException e) { return; }
            Bitmap b = null;
            try { b = load(path); } catch (Throwable t) { android.util.Log.w("Miniaturas", path, t); }
            final Bitmap done = b;
            synchronized (VideoThumbs.class) {
                pending.remove(path);
                if (done != null) mem.put(path, done); else failed.add(path);
            }
            main.post(new Runnable() {
                @Override public void run() { View v = target; if (v != null) v.invalidate(); }
            });
        }
    }

    private static Bitmap load(String path) throws Exception {
        File f = new File(path);
        File cached = new File(dir, Integer.toHexString((path + f.lastModified()).hashCode()) + ".jpg");
        Bitmap frame = cached.exists() ? BitmapFactory.decodeFile(cached.getPath()) : null;
        if (frame == null) {
            frame = grab(path);
            if (frame == null) return null;
            FileOutputStream out = new FileOutputStream(cached);
            try { frame.compress(Bitmap.CompressFormat.JPEG, 85, out); } finally { out.close(); }
        }
        return rounded(frame);
    }

    /** Un cuadro al 10 % del vídeo (el primero suele ser negro), recortado a 16:9. · A frame at 10 % of the video (the first is often black), cropped to 16:9. */
    private static Bitmap grab(String path) throws Exception {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        FileInputStream in = new FileInputStream(path);
        try {
            r.setDataSource(in.getFD());
            long dur = 0;
            try { dur = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)); } catch (RuntimeException ignored) {}
            long at = dur > 0 ? Math.min(dur / 10, 60000) : 1000;
            Bitmap src = r.getFrameAtTime(at * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (src == null) src = r.getFrameAtTime();
            if (src == null) return null;
            Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(out);
            float k = Math.max(W / (float) src.getWidth(), H / (float) src.getHeight());
            Matrix m = new Matrix();
            m.setScale(k, k);
            m.postTranslate((W - src.getWidth() * k) / 2f, (H - src.getHeight() * k) / 2f);
            c.drawBitmap(src, m, new Paint(Paint.FILTER_BITMAP_FLAG));
            src.recycle();
            return out;
        } finally {
            try { r.release(); } catch (RuntimeException ignored) {}
            in.close();
        }
    }

    private static Bitmap rounded(Bitmap frame) {
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new BitmapShader(frame, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawRoundRect(new RectF(0, 0, W, H), R, R, p);
        frame.recycle();
        return out;
    }
}

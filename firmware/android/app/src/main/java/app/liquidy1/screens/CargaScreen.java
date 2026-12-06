package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.Library;
import app.liquidy1.nav.Screen;
import android.graphics.Bitmap;

import java.util.ArrayList;
import java.util.List;

import app.liquidy1.library.ArtCache;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Look;

/**
 * «Preparando tu música»: solo aparece cuando hay muchas canciones nuevas
 * que leer (la primera vez, o tras copiar un disco grande). Muestra el
 * progreso real; la barra se suaviza de forma continua (τ = 120 ms) para no
 * avanzar a saltos. Las cinco barras del icono respiran mientras trabaja
 * (quietas con «Menos movimiento»). ↩ entra en Liquid sin esperar: la
 * lectura sigue detrás.
 *
 * «Preparando tu música»: only appears when there are many new tracks to read
 * (the first time, or after copying a large disk). Shows real progress; the bar
 * is smoothed continuously (τ = 120 ms) so it does not jump. The icon's five
 * bars breathe while it works (still with «Menos movimiento»). ↩ enters Liquid
 * without waiting: reading continues behind.
 */
public final class CargaScreen extends Screen {
    private final RectF r = new RectF();
    private final long born = SystemClock.uptimeMillis();
    // Barra: suavizado exponencial (τ = 120 ms) que nunca retrocede. · Bar: exponential smoothing (τ = 120 ms) that never goes back.
    private float shown;
    private long lastDraw;
    // Portadas que aparecen: álbum provisional y hora de aparición de cada una. · Covers that appear: provisional album and appearance time of each.
    private final List<Library.Album> covers = new ArrayList<>();
    private final List<Long> coverAt = new ArrayList<>();
    private boolean done, finishing;
    private Runnable after;

    public CargaScreen(LiquidActivity app) {
        super(app, "Preparando tu música");
    }

    @Override public void onWheel(int dir, int speed) { app.click.edge(); }

    @Override public void onCenter() { app.click.edge(); }

    /** La biblioteca terminó: la barra llega a 1, pausa de 250 ms y luego `after`. · The library finished: the bar reaches 1, a 250 ms pause, then `after`. */
    public void finishThen(Runnable after) {
        this.after = after;
        done = true;
        invalidate();
    }

    private static String eta(Library lib) {
        if (lib.newDone < 10 || lib.firstNewAt == 0) return null;
        float secs = (SystemClock.uptimeMillis() - lib.firstNewAt) / 1000f;
        if (secs < 2) return null;
        float rate = lib.newDone / secs;
        float rest = (lib.scanNew - lib.newDone) / rate;
        if (rest < 10) return "unos segundos";
        if (rest < 60) return "unos " + Math.max(10, Math.round(rest / 5f) * 5) + " s";
        return "unos " + Math.round(rest / 60f) + " min";
    }

    /** Fila de hasta 8 portadas de 40 px que entran escalonadas (≥ 60 ms entre una y otra). · Row of up to eight 40 px covers entering staggered (≥ 60 ms apart). */
    private boolean drawCovers(Canvas c, Library lib, boolean still) {
        long now = SystemClock.uptimeMillis();
        while (covers.size() < lib.scanCovers.size() && covers.size() < 8) {
            String path = lib.scanCovers.get(covers.size());
            Library.Album a = new Library.Album();
            a.id = path.hashCode();
            a.artPath = path;
            a.title = "";
            long at = covers.isEmpty() ? now : Math.max(now, coverAt.get(coverAt.size() - 1) + 60);
            covers.add(a);
            coverAt.add(at);
        }
        int n = covers.size();
        if (n == 0) return false;
        boolean moving = false;
        float x0 = 240 - (n * 40 + (n - 1) * 8) / 2f;
        for (int i = 0; i < n; i++) {
            long since = now - coverAt.get(i);
            if (since < 0) { moving = true; continue; }
            Bitmap b = ArtCache.get(covers.get(i), 40, 8, this);
            if (b == null) { moving = true; continue; }
            float k = Ease.OUT.getInterpolation(Math.min(1f, since / 240f));
            if (k < 1) moving = true;
            float x = x0 + i * 48, y = 258;
            int save = c.save();
            if (!still) {
                float sc = 0.94f + 0.06f * k;
                c.scale(sc, sc, x + 20, y + 20);
            }
            Paint bp = Look.bmp;
            int old = bp.getAlpha();
            bp.setAlpha((int) (k * 255));
            c.drawBitmap(b, x, y, bp);
            bp.setAlpha(old);
            c.restoreToCount(save);
        }
        return moving;
    }

    @Override protected void onDraw(Canvas c) {
        Library lib = Library.get();
        Look.drawWallpaper(c, 0.72f);

        // Icono: cinco barras como el de Now Playing, cada una con su fase. · Icon: five bars like Now Playing's, each with its own phase.
        long t = SystemClock.uptimeMillis() - born;
        boolean still = Prefs.reduced();
        float[] base = {0.35f, 0.7f, 1f, 0.6f, 0.3f};
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Look.CREAM);
        for (int i = 0; i < 5; i++) {
            float k = still ? base[i] : 0.3f + 0.7f * (0.5f + 0.5f * (float) Math.sin(t / 1100.0 * 2 * Math.PI + i * 0.9));
            float h = 8 + 30 * k, x = 216 + i * 11;
            r.set(x, 120 - h / 2, x + 5, 120 + h / 2);
            c.drawRoundRect(r, 2.5f, 2.5f, p);
        }

        Look.text(Look.semibold, 20, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 182, 420);

        // Progreso real con suavizado exponencial (τ = 120 ms), sin retroceder. · Real progress with exponential smoothing (τ = 120 ms), never going back.
        float target = done ? 1f : lib.scanNew > 0 ? Math.min(1f, lib.newDone / (float) lib.scanNew) : 0f;
        long now = SystemClock.uptimeMillis();
        float dt = lastDraw == 0 ? 0 : Math.min(0.25f, (now - lastDraw) / 1000f);
        lastDraw = now;
        shown = Math.max(shown, shown + (target - shown) * (1f - (float) Math.exp(-dt / 0.12f)));
        if (target - shown < 0.001f) shown = Math.max(shown, target);
        float k = shown;
        p.setColor(0x40FFFFFF);
        r.set(120, 204, 360, 208);
        c.drawRoundRect(r, 2, 2, p);
        p.setColor(Look.CREAM);
        r.set(120, 204, 120 + 240 * k, 208);
        c.drawRoundRect(r, 2, 2, p);

        Look.text(Look.medium, 13, Look.CREAM_2);
        String left = eta(lib);
        String detail = lib.scanNew > 0
                ? lib.newDone + " de " + lib.scanNew + " canciones nuevas" + (left != null ? " · " + left : "")
                : "Buscando canciones…";
        Look.drawTextCentered(c, detail, 240, 232, 400);
        boolean coversMoving = drawCovers(c, lib, still);
        Look.text(Look.medium, 12, Look.CREAM_2);
        Look.drawTextCentered(c, lib.fresh
                ? "La primera vez tarda un poco · ↩ para usar Liquid mientras tanto"
                : "Hay canciones nuevas en la tarjeta · ↩ para usar Liquid mientras tanto", 240, 334, 440);

        if (done && shown >= 0.999f && !finishing && after != null) {
            finishing = true;
            postDelayed(after, 250);
        }
        boolean barMoving = target - shown > 0.001f;
        if (!app.isSleeping()) {
            // 30 fps bastan para un indicador; con «Menos movimiento», sin animar, más despacio. · 30 fps is enough for an indicator; with «Menos movimiento», no animation and slower.
            postInvalidateDelayed(still && !barMoving && !coversMoving ? 250 : 33);
        }
    }
}

package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Library;
import app.liquidy1.library.Library.Album;
import app.liquidy1.library.Library.Track;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Look;

/**
 * Cover Flow: la rueda pasa álbumes y un resorte con razón de amortiguación
 * 0,85 y respuesta 0,3 s lleva la fila hasta la carátula elegida, con la inercia de la rueda. La
 * selección cambia en el mismo paso; solo el desplazamiento anima, y
 * cualquier otra tecla lo deja en su sitio. El centro da la vuelta al álbum
 * y muestra sus pistas; ⏮ ⏭ saltan de letra.
 *
 * Cover Flow: the wheel moves through albums and a spring with 0.85 damping ratio
 * and 0.3 s response carries the row to the chosen cover, with the wheel's
 * inertia. Selection changes on the same step; only the displacement animates,
 * and any other key settles it. Center flips the album and shows its tracks;
 * ⏮ ⏭ skip by letter.
 */
public final class CoverFlowScreen extends Screen {
    private static final int SIZE = 168, R = 8;

    private final List<Album> albums;
    private int sel;
    private float pos, vel;
    private long lastFrame;
    private boolean flipped;
    private int trackSel, trackTop;
    private final Camera camera = new Camera();
    private final Matrix m = new Matrix();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint bg = new Paint();
    private final RectF coverRect = new RectF(0, 0, SIZE, SIZE);
    private static final int TRACK_ROWS = 5;
    // Resorte (Apple): razón de amortiguación 0,85 y respuesta 0,30 s. · Spring (Apple): 0.85 damping ratio and 0.30 s response.
    private static final float OMEGA = (float) (2 * Math.PI / 0.30);   // 20,944 rad/s · 20.944 rad/s
    private static final float STIFF = OMEGA * OMEGA;                    // 438,65 s⁻² · 438.65 s⁻²
    private static final float DAMP = 2 * 0.85f * OMEGA;                 // 35,605 s⁻¹ · 35.605 s⁻¹
    private static final float SUBSTEP = 1f / 240f;
    private float stepDebt;   // tiempo aún sin integrar, en s · time not yet integrated, in s

    public CoverFlowScreen(LiquidActivity app, long startAlbumId) {
        super(app, "Cover Flow");
        albums = Library.get().albums;
        for (int i = 0; i < albums.size(); i++) if (albums.get(i).id == startAlbumId) sel = i;
        pos = sel;
        bg.setShader(new LinearGradient(0, 0, 0, 360, 0xFF1C2230, 0xFF07090D, Shader.TileMode.CLAMP));
    }

    private Album album() { return albums.isEmpty() ? null : albums.get(sel); }

    // --- Entrada · Input ----------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        if (albums.isEmpty()) { app.click.edge(); return; }
        if (flipped) {
            int n = album().tracks.size();
            int t = Math.max(0, Math.min(n - 1, trackSel + dir));
            if (t == trackSel) { app.click.edge(); return; }
            trackSel = t;
            if (trackSel < trackTop) trackTop = trackSel;
            if (trackSel >= trackTop + TRACK_ROWS) trackTop = trackSel - TRACK_ROWS + 1;
            app.click.step(speed);
            invalidate();
            return;
        }
        boolean accel = Prefs.wheelAccel() && albums.size() > 30 && speed >= 6;
        moveTo(sel + dir * (accel ? 3 : 1), speed);
    }

    private void moveTo(int target, int speed) {
        int t = Math.max(0, Math.min(albums.size() - 1, target));
        if (t == sel) { app.click.edge(); return; }
        sel = t;
        app.click.step(speed);
        if (Prefs.reduced()) { pos = sel; vel = 0; }
        animate(true);
    }

    @Override public boolean onPrevNext(int dir) {
        if (flipped || albums.isEmpty()) return false;
        String l = album().letter;
        int i = sel;
        if (dir > 0) { while (i < albums.size() - 1 && l.equals(albums.get(i).letter)) i++; }
        else {
            while (i > 0 && l.equals(albums.get(i - 1).letter)) i--;
            if (i == sel && i > 0) { i--; String pl = albums.get(i).letter; while (i > 0 && pl.equals(albums.get(i - 1).letter)) i--; }
        }
        if (i == sel) { app.click.edge(); return true; }
        moveTo(i, 0);
        app.overlay.letter(albums.get(i).letter);
        return true;
    }

    @Override public void onCenter() {
        Album a = album();
        if (a == null) { app.click.edge(); return; }
        pos = sel; vel = 0;   // el resorte llega al instante · the spring arrives instantly
        if (!flipped) {
            flipped = true;
            trackSel = 0;
            trackTop = 0;
            app.click.step(0);
            invalidate();
        } else {
            app.playAlbumAndOpen(a.tracks, trackSel);
        }
    }

    @Override public boolean onBack() {
        if (flipped) { flipped = false; invalidate(); return true; }
        return false;
    }

    @Override public List<MenuItem> menu() {
        final Album a = album();
        if (a == null) return null;
        // Vuelta (lista de pistas): la pista elegida a la fila de reproducción. · Flip (track list): the chosen track to the playback row.
        if (flipped && trackSel >= 0 && trackSel < a.tracks.size()) {
            final Track t = a.tracks.get(trackSel);
            final List<Track> one = Collections.singletonList(t);
            return Arrays.asList(
                    new MenuItem("A continuación", "queue", () -> { app.player.queueNext(one); app.toast("A continuación"); }),
                    new MenuItem("Al final", "list", () -> { app.player.queueLast(one); app.toast("Al final de la cola"); }),
                    new MenuItem("Reproducir", "play", () -> app.playAlbumAndOpen(a.tracks, trackSel)),
                    new MenuItem("Ver la lista", "list", () -> app.nav.push(Screens.album(app, a))));
        }
        return Arrays.asList(
                new MenuItem("Reproducir", "play", () -> app.playAndOpen(a.tracks, 0)),
                new MenuItem("Aleatorio", "shuffle", () -> {
                    List<Track> q = new ArrayList<>(a.tracks);
                    Collections.shuffle(q);
                    app.playAndOpen(q, 0);
                }),
                new MenuItem("A continuación", "queue", () -> { app.player.queueNext(a.tracks); app.toast("A continuación"); }),
                new MenuItem("Al final", "list", () -> { app.player.queueLast(a.tracks); app.toast("Al final de la cola"); }),
                new MenuItem("Ver la lista", "list", () -> app.nav.push(Screens.album(app, a))));
    }

    @Override public void onHidden() { pos = sel; vel = 0; stepDebt = 0; running = false; }

    // --- Resorte · Spring -----------------------------------------------------------------
    private boolean running;   // el resorte se movía en el último cuadro · the spring was moving on the last frame

    private void animate(boolean kick) {
        // Solo se reinicia el reloj si estaba parado: en marcha, cada muesca tiraría el tiempo ya transcurrido. · The clock is only reset if it was stopped: while running, each notch would throw away the elapsed time.
        if (kick && !running) lastFrame = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    /** Avanza el resorte; devuelve true si sigue en movimiento. · Advances the spring; returns true if it is still moving. */
    private boolean step() {
        long now = SystemClock.uptimeMillis();
        stepDebt += Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        while (stepDebt >= SUBSTEP) {
            float acc = STIFF * (sel - pos) - DAMP * vel;
            vel += acc * SUBSTEP;
            pos += vel * SUBSTEP;
            stepDebt -= SUBSTEP;
        }
        if (Math.abs(sel - pos) < 0.002f && Math.abs(vel) < 0.01f) { pos = sel; vel = 0; stepDebt = 0; return false; }
        return true;
    }

    // --- Dibujo · Drawing -------------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        boolean moving = step();
        running = moving;
        c.drawRect(0, 0, 480, 360, bg);
        Look.text(Look.semibold, 14, Look.CREAM);
        c.drawText(Look.clock(), 18, 26, Look.text);
        Look.drawBattery(c, 462, 21, Look.CREAM);
        if (albums.isEmpty()) {
            Look.text(Look.medium, 16, Look.CREAM_2);
            Look.drawTextCentered(c, Library.get().loaded ? "Sin álbumes" : "Leyendo la música…", 240, 180, 400);
            return;
        }
        int center = Math.round(pos);
        // De los bordes hacia el centro, para que el del medio quede encima. · From the edges toward the center, so the middle one stays on top.
        for (int k = 5; k >= 1; k--) {
            drawCover(c, center - k);
            drawCover(c, center + k);
        }
        drawCover(c, center);

        Album a = album();
        if (flipped) {
            drawTracks(c, a);
        } else {
            Look.text(Look.semibold, 18, Look.CREAM);
            Look.drawTextCentered(c, a.title, 240, 300, 440);
            Look.text(Look.medium, 14, Look.CREAM_2);
            Look.drawTextCentered(c, a.artist + (a.year > 0 ? " · " + a.year : ""), 240, 322, 440);
        }
        if (moving) animate(false);
    }

    private void drawCover(Canvas c, int i) {
        if (i < 0 || i >= albums.size()) return;
        float d = i - pos;                       // distancia al centro, fraccionaria · distance to center, fractional
        float ad = Math.abs(d);
        if (ad > 5.5f) return;
        float side = Math.min(1f, ad);           // 0 = centro, 1 = de lado · 0 = center, 1 = at the side
        float sign = Math.signum(d);
        float x = 240 + sign * (side * 112 + Math.max(0, ad - 1) * 36);
        float angle = -sign * side * 62;
        float scale = 1f - side * 0.14f;
        float cy = 158;

        Album a = albums.get(i);
        Bitmap b = ArtCache.get(a, SIZE, R, this);
        c.save();
        m.reset();
        camera.save();
        camera.rotateY(angle);
        camera.getMatrix(m);
        camera.restore();
        m.preTranslate(-SIZE / 2f, -SIZE / 2f);
        m.postScale(scale, scale);
        m.postTranslate(x, cy);
        c.concat(m);
        if (flipped && i != sel) p.setAlpha(64); else p.setAlpha(255);
        if (b != null) c.drawBitmap(b, 0, 0, p);
        else {
            int al = p.getAlpha();
            // Sin carátula también se atenúa al girar un álbum, como las que la tienen. · Without a cover it also dims when flipping an album, like the ones that have one.
            int layer = al < 255 ? c.saveLayerAlpha(0, 0, SIZE, SIZE, al, Canvas.ALL_SAVE_FLAG) : -1;
            ListScreen.drawArtPlaceholder(c, a.title, 0, 0, SIZE, R);
            if (layer >= 0) c.restoreToCount(layer);
            p.setAlpha(al);
        }
        // Sombra hacia el fondo en las de los lados. · Shadow toward the background on the side ones.
        if (side > 0) {
            p.setColor(0x000000);
            p.setAlpha((int) (side * 110 * (flipped && i != sel ? 0.4f : 1f)));
            c.drawRoundRect(coverRect, R, R, p);
        }
        p.setAlpha(255);
        c.restore();
    }

    private void drawTracks(Canvas c, Album a) {
        Look.drawPanel(c, 90, 56, 300, 268, 22, 0.82f, false);
        Look.text(Look.semibold, 15, Look.CREAM);
        Look.drawTextCentered(c, a.title, 240, 82, 270);
        int n = Math.min(TRACK_ROWS, a.tracks.size() - trackTop);
        for (int k = 0; k < n; k++) {
            int i = trackTop + k;
            Track t = a.tracks.get(i);
            float y = 94 + k * Look.ROW_PITCH;
            if (i == trackSel) Look.drawLens(c, 96, y, 288, false, false);
            Look.text(i == trackSel ? Look.semibold : Look.medium, 15, Look.CREAM);
            Look.drawText(c, (t.number > 0 ? t.number : i + 1) + ". " + t.title, 112, y + 26, 210);
            Look.text(Look.medium, 13, Look.CREAM_2).setTextAlign(Paint.Align.RIGHT);
            c.drawText(Library.fmt(t.durationMs), 372, y + 26, Look.text);
            Look.text.setTextAlign(Paint.Align.LEFT);
        }
    }
}

package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import app.liquidy1.ui.L;
import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.Library;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.Tiles;
import app.liquidy1.ui.Look;
import app.liquidy1.video.Videos;

/**
 * Extras como carrusel vertical, como el de la referencia (iPod con Liquid
 * Glass): la tarjeta enfocada es de vidrio claro, con la baldosa grande, su
 * halo de color, el título y dos líneas de información; las vecinas no llevan
 * tarjeta: solo baldosa y nombre, en la misma columna, y asoman arriba y abajo.
 * Al moverse, la tarjeta brota de la baldosa y vuelve a ella. La rueda mueve una posición por muesca y un resorte críticamente
 * amortiguado (ζ = 1, respuesta 0,25 s) desliza las tarjetas e interpola su
 * tamaño según la distancia al centro. En los extremos, rebote corto de 6 px.
 * El centro hunde la tarjeta (0,97) y al soltar abre el elemento. ⏮ ⏭ van al
 * primero y al último. Con «Menos movimiento» el foco salta y el contenido
 * entra con un fundido de 120 ms.
 *
 * Extras as a vertical carousel, like the reference (iPod with Liquid Glass):
 * the focused card is clear glass, with the large tile, its colored halo, the
 * title and two info lines; neighbors carry no card: just tile and name, in the
 * same column, peeking above and below. On move, the card grows out of the tile
 * and returns to it. The wheel moves one position per notch and a critically
 * damped spring (ζ = 1, 0.25 s response) slides the cards and interpolates their
 * size by distance to center. At the ends, a short 6 px bounce. Center sinks the
 * card (0.97) and on release opens the item. ⏮ ⏭ go to first and last. With
 * «Menos movimiento» focus jumps and content enters with a 120 ms fade.
 */
public final class ExtrasScreen extends Screen {
    // Resorte (Apple): razón de amortiguación 1,0 y respuesta 0,25 s. · Spring (Apple): 1.0 damping ratio and 0.25 s response.
    private static final float OMEGA = (float) (2 * Math.PI / 0.25);   // 25,133 rad/s · 25.133 rad/s
    private static final float STIFF = OMEGA * OMEGA;                    // 631,65 s⁻² · 631.65 s⁻²
    private static final float DAMP = 2 * 1.0f * OMEGA;                  // 50,265 s⁻¹ · 50.265 s⁻¹
    private static final float SUBSTEP = 1f / 240f;

    // Geometría (480 × 360). Enfocada: 400 × 150, radio 32, centro en y 184. · Geometry (480 × 360). Focused: 400 × 150, radius 32, center at y 184.
    private static final float FOCUS_W = 400, FOCUS_H = 150, FOCUS_R = 32, FOCUS_L = 40;
    // Baldosa: 104 px enfocada, 64 px las vecinas; todas centradas en la misma columna. · Tile: 104 px focused, 64 px neighbors; all centered in the same column.
    private static final float TILE_BIG = 104, TILE_SMALL = 64, TILE_CX = FOCUS_L + 24 + TILE_BIG / 2;
    // Centro vertical de cada posición: d = −2, −1, 0, +1, +2 (la de arriba queda cortada, como en la referencia). · Vertical center of each position: d = −2, −1, 0, +1, +2 (the top one is cut off, as in the reference).
    private static final float[] SLOT_CY = {-58, 62, 184, 306, 426};
    private static final float[] SLOT_A = {0.5f, 1f, 1f, 1f, 0.5f};

    // Rebote en los extremos: 6 px hacia fuera en 90 ms y vuelta en 160 ms. · Bounce at the ends: 6 px outward in 90 ms and back in 160 ms.
    private static final float BUMP_PX = 6;
    private static final long BUMP_OUT = 90, BUMP_BACK = 160;
    // Pulsación del centro: escala 0,97 en 100 ms. · Center press: 0.97 scale in 100 ms.
    private static final long PRESS_MS = 100;
    private static final long FADE_MS = 120;

    /** Texto que se recalcula al mostrar la pantalla (o mientras corre el cronómetro). · Text recomputed when the screen is shown (or while the stopwatch runs). */
    interface Text { String get(); }

    static final class Entry {
        final String name, icon, icon1, icon2;
        final Text line1, line2;
        final Runnable open;
        String l1 = "", l2 = "";
        int glow;            // color del halo: el más vivo de la baldosa (0 = sin calcular) · halo color: the most vivid in the tile (0 = not computed)

        Entry(String name, String icon, String icon1, Text line1, String icon2, Text line2, Runnable open) {
            this.name = name; this.icon = icon;
            this.icon1 = icon1; this.line1 = line1;
            this.icon2 = icon2; this.line2 = line2;
            this.open = open;
        }

        void refresh() { l1 = line1.get(); l2 = line2.get(); }
    }

    private final List<Entry> entries = new ArrayList<>();
    private int sel;
    private float pos, vel, stepDebt;
    private long lastFrame;
    private int bumpDir;
    private long bumpAt;
    private boolean pressed;
    private long pressAt;
    private float pressFrom, pressNow;
    private long fadeAt;

    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearGradient spec = new LinearGradient(0, 0, 0, 1,
            new int[]{0x6BFFFFFF, 0x14FFFFFF, 0x1FFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
    private final Matrix specM = new Matrix();
    private final RectF r = new RectF();

    public ExtrasScreen(final LiquidActivity app) {
        super(app, "Apps");
        final String tal = "Se abre tal cual · ↩ vuelve";
        entries.add(new Entry("Libros", "ebook",
                "book", ReaderScreen::lastLine,
                "info", ReaderScreen::lastPct,
                () -> app.nav.push(ReaderScreen.list(app))));
        entries.add(new Entry("Estadísticas", "stats",
                "note", () -> Library.get().tracks.size() + " canciones",
                "star", () -> "Lo que más suena",
                () -> app.nav.push(Screens.stats(app))));
        entries.add(new Entry("Bloques", "blocks",
                "star", () -> "Récord " + Prefs.integer("bloquesRecord", 0),
                "info", () -> "Rueda mueve · ⏮ ⏭ giran",
                () -> app.nav.push(new BloquesScreen(app))));
        entries.add(new Entry("Calculadora gráfica", "graph",
                "info", () -> "Escribe y dibuja funciones",
                "sliders", () -> "⏭ ⏮ zoom · ⏯ traza",
                () -> app.nav.push(new GraficaScreen(app))));
        entries.add(new Entry("Cronómetro", "watch",
                "clock", CronometroScreen::shown,
                "info", () -> CronometroScreen.isRunning() ? "Centro: ver" : "Centro: empezar",
                () -> app.nav.push(new CronometroScreen(app))));
        entries.add(stock(app, "Fotos", "photo", "com.innioasis.y1/com.innioasis.y1.activity.PhotosActivity", () -> tal));
        // Vídeos: reproductor propio (VideoActivity), no depende de la app de serie. · Videos: our own player (VideoActivity), independent of the stock app.
        entries.add(new Entry("Vídeos", "video",
                "play", Videos::countLine,
                "info", () -> "⏮ ⏭ 10 s · rueda: volumen",
                () -> app.nav.push(Videos.list(app))));
        entries.add(stock(app, "E-book", "ebook", "com.innioasis.y1/com.innioasis.y1_eBook.ui.main.MainActivity", () -> tal));
        entries.add(stock(app, "Calculadora", "calc", "com.innioasis.y1/com.innioasis.y1_calculator.ui.CalculatorActivity", () -> tal));
        entries.add(stock(app, "Calendario", "cal", "com.innioasis.y1/com.innioasis.y1_calendar.ui.CalendarActivity", ExtrasScreen::today));
        for (Entry e : entries) e.refresh();
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1f);
        edge.setShader(spec);
    }

    /** Herramienta del firmware de serie: se abre tal cual y ↩ vuelve a Liquid. · Stock firmware tool: opens as-is and ↩ returns to Liquid. */
    private static Entry stock(final LiquidActivity app, final String name, String icon, final String component, Text line2) {
        return new Entry(name, icon, "info", () -> "Del firmware de serie", "cal".equals(icon) ? "cal" : "sync", line2,
                () -> app.openStock(component, name));
    }

    /** «Domingo 22». · «Domingo 22». */
    private static String today() {
        String s = new SimpleDateFormat("EEEE d", L.locale()).format(new Date());
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // --- Entrada · Input ------------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) { moveTo(sel + dir, speed, dir); }

    @Override public boolean onPrevNext(int dir) {
        moveTo(dir > 0 ? entries.size() - 1 : 0, 0, dir);
        return true;
    }

    private void moveTo(int target, int speed, int dir) {
        int t = Math.max(0, Math.min(entries.size() - 1, target));
        if (t == sel) {
            app.click.edge();
            if (!Prefs.reduced()) { bumpDir = dir > 0 ? 1 : -1; bumpAt = SystemClock.uptimeMillis(); animate(true); }
            return;
        }
        sel = t;
        app.click.step(speed);
        if (Prefs.reduced()) { pos = sel; vel = 0; fadeAt = SystemClock.uptimeMillis(); }
        animate(true);
    }

    @Override public void onCenter() {
        Entry e = entries.get(sel);
        e.open.run();
    }

    @Override public void setHolding(boolean on) {
        if (on == pressed) return;
        pressFrom = pressNow;
        pressed = on;
        pressAt = SystemClock.uptimeMillis();
        animate(true);
    }

    @Override public void onShown() {
        for (Entry e : entries) e.refresh();
        invalidate();
    }

    @Override public void onHidden() {
        pos = sel; vel = 0; stepDebt = 0; bumpDir = 0; running = false;
        pressed = false; pressNow = 0; pressFrom = 0;
    }

    // --- Resorte · Spring -------------------------------------------------------------------
    private boolean running;   // hubo animación en el último cuadro · there was animation on the last frame

    private void animate(boolean kick) {
        // Solo se reinicia el reloj si estaba parado: en marcha, cada muesca tiraría el tiempo ya transcurrido. · The clock is only reset if it was stopped: while running, each notch would throw away the elapsed time.
        if (kick && !running) lastFrame = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    /** Avanza el resorte; devuelve true si sigue en movimiento. · Advances the spring; returns true if it is still moving. */
    private boolean step(long now) {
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

    /** Desplazamiento del rebote en px (con signo); 0 cuando termina. · Bounce displacement in px (signed); 0 when it ends. */
    private float bump(long now) {
        if (bumpDir == 0) return 0;
        long t = now - bumpAt;
        if (t >= BUMP_OUT + BUMP_BACK) { bumpDir = 0; return 0; }
        float k = t < BUMP_OUT ? Ease.OUT.getInterpolation(t / (float) BUMP_OUT)
                : 1f - Ease.OUT.getInterpolation((t - BUMP_OUT) / (float) BUMP_BACK);
        return bumpDir * BUMP_PX * k;
    }

    /** 0…1 de hundimiento por la pulsación del centro. · 0…1 sink from the center press. */
    private float press(long now) {
        float to = pressed ? 1f : 0f;
        float t = Math.min(1f, (now - pressAt) / (float) PRESS_MS);
        pressNow = pressFrom + (to - pressFrom) * Ease.OUT.getInterpolation(t);
        return pressNow;
    }

    // --- Dibujo · Drawing ------------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        boolean moving = step(now);
        float bump = bump(now);
        float pr = Prefs.reduced() ? 0f : press(now);
        boolean pressing = !Prefs.reduced() && (now - pressAt) < PRESS_MS;
        float fade = Math.min(1f, (now - fadeAt) / (float) FADE_MS);

        c.drawBitmap(backdrop(), 0, 0, null);

        // De fuera hacia dentro: la enfocada queda encima. · From outside in: the focused one stays on top.
        int lo = Math.max(0, (int) Math.floor(pos) - 3), hi = Math.min(entries.size() - 1, (int) Math.ceil(pos) + 3);
        for (int ring = 3; ring >= 0; ring--) {
            for (int i = lo; i <= hi; i++) {
                float d = i - pos;
                int nearest = Math.round(Math.abs(d));
                if (nearest != ring) continue;
                if (Math.abs(d) >= 3f) continue;
                drawEntry(c, entries.get(i), d, i == sel ? bump : 0, i == sel ? pr : 0, fade);
            }
        }

        drawBar(c);

        boolean clock = entries.get(sel).name.equals("Cronómetro") && CronometroScreen.isRunning();
        if (clock) entries.get(sel).refresh();
        running = moving || bumpDir != 0 || pressing || fade < 1f;
        if (running) animate(false);
        else if (clock && !app.isSleeping()) postInvalidateDelayed(100);
    }

    // --- Fondo: el de pantalla difuminado con un degradado, como el de la referencia · Background: the wallpaper blurred with a gradient, as in the reference ---
    private static Bitmap back;
    private static String backKey;

    /** Fondo difuminado + degradado (aire arriba, más denso abajo). Lo refractan las tarjetas. · Blurred background + gradient (air on top, denser below). Cards refract it. */
    private static Bitmap backdrop() {
        String key = Prefs.wallpaper();
        if (back != null && key.equals(backKey)) return back;
        back = Bitmap.createBitmap(Look.W, Look.H, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(back);
        g.drawBitmap(Look.blurredWallpaper(), 0, 0, null);
        Paint p = new Paint();
        // Fondo claro: apenas se oscurece abajo, y el texto pasa a tinta (ink()). · Light background: barely darkens below, and text becomes ink (ink()).
        p.setShader(new LinearGradient(0, 0, 0, Look.H, Look.lightGlass()
                ? new int[]{0x0AFFFFFF, 0x0A0A0D14, 0x260A0D14} : new int[]{0x0AFFFFFF, 0x260A0D14, 0x990A0D14},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        g.drawRect(0, 0, Look.W, Look.H, p);
        // Un velo de luz arriba a la izquierda: el aire de la referencia. · A light veil at the top left: the reference's air.
        p.setShader(new android.graphics.RadialGradient(90, 40, 320, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        g.drawRect(0, 0, Look.W, Look.H, p);
        backKey = key;
        return back;
    }

    // Borde superior como en iOS: sin barra de vidrio; las tarjetas se funden con
    // el fondo al llegar arriba (el propio fondo, con un degradado de alfa), y
    // encima solo la hora y la batería.
    //
    // Top edge as in iOS: no glass bar; cards blend into the background at the top
    // (the background itself, with an alpha gradient), and on top only the clock
    // and battery.
    private Paint edgeFade;
    private Bitmap edgeFor;

    private void drawBar(Canvas c) {
        Bitmap bg = backdrop();
        if (edgeFade == null || edgeFor != bg) {
            edgeFor = bg;
            edgeFade = new Paint();
            Shader img = new android.graphics.BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Shader mask = new LinearGradient(0, 0, 0, 64, new int[]{0xFF000000, 0xE6000000, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            edgeFade.setShader(new android.graphics.ComposeShader(img, mask, android.graphics.PorterDuff.Mode.DST_IN));
        }
        c.drawRect(0, 0, Look.W, 64, edgeFade);
        Look.text(Look.semibold, 14, ink());
        c.drawText(Look.clock(), 20, 26, Look.text);
        Look.drawBattery(c, 462, 21, ink());
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    /** Tinta del texto: oscura sobre fondos claros (la tarjeta enfocada es vidrio claro). · Text ink: dark on light backgrounds (the focused card is clear glass). */
    private static int ink() { return Look.lightGlass() ? Look.INK : Look.CREAM; }
    private static int ink2() { return Look.lightGlass() ? Look.INK_2 : Look.CREAM_2; }

    /** Interpola entre las posiciones fijas (d de −2 a +2; fuera se desvanece). · Interpolates between fixed positions (d from −2 to +2; outside it fades). */
    private static float slot(float[] v, float d) {
        float x = Math.max(-2f, Math.min(2f, d)) + 2f;
        int i = Math.min(3, (int) Math.floor(x));
        return lerp(v[i], v[i + 1], x - i);
    }

    private static int alpha(int color, float a) {
        int base = color >>> 24;
        return ((int) (base * Math.max(0f, Math.min(1f, a)))) << 24 | (color & 0xFFFFFF);
    }

    private void drawEntry(Canvas c, Entry e, float d, float bump, float press, float fade) {
        float f = Math.max(0f, 1f - Math.abs(d));          // 1 enfocada, 0 vecina · 1 focused, 0 neighbor
        float a = slot(SLOT_A, d);
        if (Math.abs(d) > 2f) a *= 3f - Math.abs(d);         // de la 2.ª a la 3.ª se desvanece · from the 2nd to the 3rd it fades
        float cy = slot(SLOT_CY, d) + bump;
        if (Math.abs(d) > 2f) cy += (Math.abs(d) - 2f) * Math.signum(d) * 120f;
        float ts = lerp(TILE_SMALL, TILE_BIG, f);
        float tx = TILE_CX - ts / 2, ty = cy - ts / 2;

        c.save();
        if (press > 0) {
            float s = 1f - 0.03f * press;
            c.scale(s, s, 240, cy);
        }

        // Tarjeta de vidrio claro que brota de la baldosa: a f = 0 mide lo mismo que
        // ella (queda oculta debajo) y a f = 1 es la tarjeta entera. Las vecinas, sin tarjeta.
        //
        // Clear glass card growing out of the tile: at f = 0 it measures the same as the
        // tile (hidden below it) and at f = 1 it is the whole card. Neighbors have no card.
        if (f > 0.04f) {
            float w = lerp(ts, FOCUS_W, f), h = lerp(ts, FOCUS_H, f);
            float left = lerp(tx, FOCUS_L, f), top = cy - h / 2;
            float rad = lerp(ts * 0.25f, FOCUS_R, f);
            int veil = Math.round(lerp(0x20, 0x5C, f));
            Look.drawLiquidLens(c, backdrop(), 0, 0, left, top, w, h, rad, false, vel * 160f, press, veil);
        }

        // Halo del color de la app bajo la baldosa enfocada (el rosa de Música en la referencia). · Halo of the app's color under the focused tile (Music's pink in the reference).
        if (f > 0.04f && a >= 0.99f) {
            if (e.glow == 0) e.glow = vivid(e.icon);
            float gr = ts * 0.78f;
            glowP.setShader(new android.graphics.RadialGradient(TILE_CX, cy + ts * 0.08f, gr,
                    new int[]{alpha(e.glow, 0.85f * f), alpha(e.glow, 0.36f * f), e.glow & 0xFFFFFF},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(TILE_CX, cy + ts * 0.08f, gr, glowP);
        }

        // Baldosa de app (la misma de Home), o la de vidrio si no hay. · App tile (the same as Home), or the glass one if missing.
        if (!Tiles.drawScaled(c, e.icon, tx, ty, ts, Math.round(255 * a), "color")) {   // colores de Apple · Apple colors
            float tr = ts * 0.25f;
            card.setColor(alpha(0xFF10141C, a * 0.45f));
            r.set(tx, ty, tx + ts, ty + ts);
            c.drawRoundRect(r, tr, tr, card);
            edge.setAlpha((int) (255 * a));
            specM.setScale(1f, ts);
            specM.postTranslate(0, ty);
            spec.setLocalMatrix(specM);
            r.set(tx + 0.5f, ty + 0.5f, tx + ts - 0.5f, ty + ts - 0.5f);
            c.drawRoundRect(r, tr, tr, edge);
            float is = ts * 0.46f;
            Icons.draw(c, e.icon, tx + (ts - is) / 2, ty + (ts - is) / 2, is, alpha(Look.CREAM, a));
        }

        // Nombre: Medium 18 crema la vecina (junto a su baldosa) → SemiBold 22 enfocada. · Name: Medium 18 cream for the neighbor (next to its tile) → SemiBold 22 focused.
        float nx = tx + ts + lerp(16, 20, f);
        float ny = lerp(cy + 6, cy - 19, f);
        float right = lerp(440, FOCUS_L + FOCUS_W - 20, f);
        // «Menos movimiento»: el contenido de la enfocada entra con un fundido. · «Menos movimiento»: the focused content enters with a fade.
        Look.text(f > 0.5f ? Look.semibold : Look.medium, lerp(18, 22, f), alpha(ink(), a * (Math.abs(d) < 0.5f ? fade : 1f)));
        Look.drawText(c, e.name, nx, ny, right - nx);

        // Dos líneas de información, solo cerca del centro. · Two info lines, only near the center.
        float ia = a * f * f * fade;
        if (ia > 0.02f) {
            float lx = nx, iw = right - lx - 20;
            Look.text(Look.medium, 14, alpha(ink2(), ia));
            Icons.draw(c, e.icon1, lx, ny + 26 - 12, 14, alpha(ink2(), ia));
            Look.drawText(c, e.l1, lx + 20, ny + 26, iw);
            Icons.draw(c, e.icon2, lx, ny + 48 - 12, 14, alpha(ink2(), ia));
            Look.drawText(c, e.l2, lx + 20, ny + 48, iw);
        }
        c.restore();
    }

    private final Paint glowP = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** El color más vivo de la baldosa (saturación × brillo), para su halo. Una vez por app. · The most vivid color in the tile (saturation × brightness), for its halo. Once per app. */
    private static int vivid(String icon) {
        Bitmap b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        if (!Tiles.drawScaled(new Canvas(b), icon, 0, 0, 16, 255, "color")) return 0xFFFFFFFF;
        int best = 0xFFFFFFFF;
        float score = -1;
        float[] hsv = new float[3];
        for (int y = 2; y < 14; y++) for (int x = 2; x < 14; x++) {
            int p = b.getPixel(x, y);
            if ((p >>> 24) < 200) continue;
            android.graphics.Color.colorToHSV(p, hsv);
            float s = hsv[1] * hsv[2];
            if (s > score) { score = s; best = p | 0xFF000000; }
        }
        b.recycle();
        return best;
    }

    /** Mezcla dos colores ARGB (t de 0 a 1). · Blends two ARGB colors (t from 0 to 1). */
    private static int blend(int x, int y, float t) {
        int ax = x >>> 24, ay = y >>> 24;
        int a = (int) lerp(ax, ay, t);
        return a << 24 | (y & 0xFFFFFF);
    }
}

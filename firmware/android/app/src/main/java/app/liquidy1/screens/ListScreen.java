package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

import app.liquidy1.ui.L;
import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Library;
import app.liquidy1.nav.Screen;
import app.liquidy1.input.KeyRouter;
import app.liquidy1.ui.Anim;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Motion;
import app.liquidy1.ui.Spring;
import app.liquidy1.ui.Tiles;

/**
 * Lista con panel de vidrio a la izquierda y vista previa a la derecha, como
 * el Innioasis. Siete filas fijas de 44 px, sin subtítulos: el valor o la
 * carátula de la fila elegida se ven en la vista previa. ⏮ ⏭ saltan de letra
 * y la rueda acelera solo en listas de más de 30.
 *
 * List with a glass panel on the left and a preview on the right, like the
 * Innioasis. Seven fixed 44 px rows, no subtitles: the chosen row's value or
 * cover is shown in the preview. ⏮ ⏭ skip by letter and the wheel accelerates
 * only in lists over 30.
 */
public class ListScreen extends Screen {

    public interface Text { String get(); }
    public interface Pct { int get(); }
    public interface Preview { void draw(Canvas c, ListScreen s, Item it); }
    public interface Menu { List<MenuItem> get(); }

    public static class Item {
        public Text label;
        public String icon, prefix, letter;
        public boolean chev;
        public Library.Album album;
        public String caption;
        public Text value;
        public Preview preview;
        public Runnable onSelect;
        public Menu menu;

        public Item(final String label) { this.label = () -> label; }
        public Item(Text label) { this.label = label; }

        public Item icon(String i) { icon = i; return this; }
        public Item prefix(String p) { prefix = p; return this; }
        public Item letter(String l) { letter = l; return this; }
        public Item chev() { chev = true; return this; }
        public Item album(Library.Album a, String cap) { album = a; caption = cap; return this; }
        public Item value(Text v) { value = v; return this; }
        public Item preview(Preview p) { preview = p; return this; }
        public Item onSelect(Runnable r) { onSelect = r; return this; }
        public Item menu(Menu m) { menu = m; return this; }
        /** Anillo de batería tras el nombre: 0–100, o −1 para no dibujarlo. · Battery ring after the name: 0–100, or −1 for none. */
        public Pct ring;
        public Item ring(Pct r) { ring = r; return this; }
    }

    public final List<Item> items;
    public int sel, top;
    /** Centro mantenido: la lente se llena en 400 ms, lo que tarda la pulsación larga. · Held center: the lens fills in 400 ms, the long-press time. */
    protected final Anim holdA = new Anim(0);
    /** Texto si la lista está vacía. · Text if the list is empty. */
    public String empty = "Nada por aquí";

    // Geometría: barra superior a lo ancho, panel debajo. · Geometry: full-width top bar, panel below.
    protected int panelY = 40, panelH = 317, rowY0 = 44;
    protected boolean bar = true;
    protected float tint = 0.55f, dim = 0.25f;
    protected int previewTop = 36;

    public ListScreen(LiquidActivity app, String title, List<Item> items) {
        super(app, title);
        this.items = items == null ? new ArrayList<Item>() : items;
        fadePaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
    }

    public Item selected() { return sel >= 0 && sel < items.size() ? items.get(sel) : null; }

    // --- Entrada · Input ----------------------------------------------------------------
    // Scroll rápido alfabético: la rueda girada deprisa y sin pausa pasa a
    // saltar de letra en letra (dos muescas por letra), con la burbuja de la
    // letra en el centro. Se sale al bajar el ritmo o tras 350 ms quieta.
    //
    // Calibrado con la rueda real del Y1 (23-11-2026): girando rápido a mano
    // da una muesca cada 80–100 ms; con calma, 140–170 ms. Por eso se mide el
    // intervalo medio de las últimas muescas, no cuántas caben en 260 ms
    // (a mano casi nunca pasaban de 4 o 5, y el umbral pedía 6).
    // Intervalos de menos de 15 ms son rebotes del sensor y no cuentan.
    //
    // Fast alphabetic scroll: a wheel turned fast and without pause starts jumping
    // letter by letter (two notches per letter), with the letter bubble in the
    // center. It exits when the rhythm drops or after 350 ms still.
    //
    // Calibrated with the real Y1 wheel (23-11-2026): turning fast by hand gives one
    // notch every 80–100 ms; calmly, 140–170 ms. So it measures the average interval
    // of the last notches, not how many fit in 260 ms (by hand it almost never went
    // past 4 or 5, and the threshold asked for 6). Intervals under 15 ms are sensor
    // bounces and do not count.
    private static final int LETTER_MS = 105, LETTER_EXIT_MS = 180, ACCEL_MS = 130;
    // Lente directa desde 3 muescas en 260 ms (≈ 90 ms por muesca, ritmo rápido a mano). · Lens goes direct from 3 notches in 260 ms (≈ 90 ms per notch, fast by hand).
    private static final int SNAP_SPEED = 3;
    private static final int LETTER_RUN = 8, STEPS_PER_LETTER = 2, AVG_N = 6;
    private final long[] gaps = new long[AVG_N];
    private int gapCount, run, letterSteps;
    private boolean letterMode;
    private long lastWheel;
    private int lastDir;

    /** Intervalo medio de las últimas k muescas (ms); grande si aún no hay datos. · Average interval of the last k notches (ms); large if no data yet. */
    private long avgGap(int k) {
        int m = Math.min(k, gapCount);
        if (m == 0) return Long.MAX_VALUE;
        long sum = 0;
        for (int i = 0; i < m; i++) sum += gaps[(gapCount - 1 - i) % AVG_N];
        return sum / m;
    }

    @Override public void onWheel(int dir, int speed) {
        int n = items.size();
        long now = android.os.SystemClock.uptimeMillis();
        long gap = now - lastWheel;
        if (gap > 350 || dir != lastDir) { gapCount = 0; run = 0; letterMode = false; }
        else if (gap >= 15) { gaps[gapCount % AVG_N] = gap; gapCount++; }
        lastWheel = now;
        lastDir = dir;
        run++;
        Item cur = selected();
        boolean lettered = Prefs.wheelAccel() && n > 30 && cur != null && cur.letter != null;
        if (!lettered) letterMode = false;
        else if (letterMode && avgGap(3) > LETTER_EXIT_MS) letterMode = false;   // bajó el ritmo · rhythm dropped
        else if (!letterMode && run >= LETTER_RUN && avgGap(AVG_N) <= LETTER_MS) { letterMode = true; letterSteps = 0; }
        if (letterMode) {
            if (++letterSteps % STEPS_PER_LETTER == 0) jumpLetter(dir, speed);
            return;
        }
        boolean accel = Prefs.wheelAccel() && n > 30 && gapCount >= 3 && avgGap(3) <= ACCEL_MS;
        move(dir * (accel ? 3 : 1), speed);
    }

    protected void move(int delta, int speed) {
        int before = sel;
        sel = Math.max(0, Math.min(items.size() - 1, sel + delta));
        if (sel == before) { app.click.edge(); edgeKick(delta); return; }
        if (speed >= SNAP_SPEED || Math.abs(delta) > 1) lensSnap = true;   // rápido: la lente no persigue · fast: the lens does not chase
        app.click.step(speed);
        if (sel < top) top = sel;
        if (sel >= top + Look.ROWS) top = sel - Look.ROWS + 1;
        invalidate();
    }

    @Override public void onCenter() {
        Item it = selected();
        if (it != null && it.onSelect != null) it.onSelect.run();
        else app.click.edge();
    }

    @Override public List<MenuItem> menu() {
        Item it = selected();
        return it != null && it.menu != null ? it.menu.get() : null;
    }

    @Override public boolean onPrevNext(int dir) { return jumpLetter(dir, 0); }

    /** Va a la primera fila de la letra siguiente (dir > 0) o de esta/la anterior. · Goes to the first row of the next letter (dir > 0) or of this/previous one. */
    private boolean jumpLetter(int dir, int speed) {
        Item cur = selected();
        if (cur == null || cur.letter == null) return false;
        int i = sel;
        String l = cur.letter;
        if (dir > 0) {
            while (i < items.size() - 1 && l.equals(items.get(i).letter)) i++;
        } else {
            while (i > 0 && l.equals(items.get(i - 1).letter)) i--;
            if (i == sel && i > 0) {
                i--;
                String prev = items.get(i).letter;
                while (i > 0 && prev != null && prev.equals(items.get(i - 1).letter)) i--;
            }
        }
        if (i == sel) { app.click.edge(); edgeKick(dir); return true; }
        sel = i;
        top = Math.max(0, Math.min(i, items.size() - Look.ROWS));
        lensSnap = true;
        app.click.step(speed);
        invalidate();
        app.overlay.letter(items.get(i).letter, dir);
        return true;
    }

    // --- Lente líquida · Liquid lens ---------------------------------------------------
    // Una gota de vidrio sobre un muelle (amortiguación 0,72, respuesta 0,24 s):
    // sale hacia la fila nueva, se estira con la velocidad y se estrecha para
    // conservar el volumen, se pasa un pelo y se asienta. Interrumpible: cada
    // muesca parte de la posición y la velocidad que se ven. Contra el tope
    // recibe un empujón y rebota (goma). Mientras se mueve refracta más y la luz
    // se desliza por el canto. Pulsar el centro la abomba (muelle 0,55 / 0,28 s).
    // Con la rueda rápida, los saltos de letra y «Menos movimiento», va directa.
    //
    // A glass drop on a spring (0.72 damping, 0.24 s response): it leaves toward the
    // new row, stretches with velocity and narrows to keep its volume, overshoots
    // slightly and settles. Interruptible: each notch starts from the visible
    // position and velocity. At the end it gets a push and bounces (rubber). While
    // moving it refracts more and light slides along the edge. Pressing center
    // bulges it (spring 0.55 / 0.28 s). With a fast wheel, letter jumps and
    // «Menos movimiento», it goes direct.
    private static final int LENS_X = 8, LENS_W = 200;
    private final Spring lensY = new Spring(-1, 0.72f, 0.24f);
    private final Spring press = new Spring(0, 0.55f, 0.28f).precision(0.002f);
    private boolean lensSnap = true;

    private void edgeKick(int dir) {
        if (Prefs.reduced()) return;
        lensY.kick(dir > 0 ? 260f : -260f);
        invalidate();
    }

    private void drawSelLens(Canvas c, boolean light) {
        if (sel < top || sel >= top + Look.ROWS) return;
        float ty = rowY0 + (sel - top) * Look.ROW_PITCH;
        if (lensSnap || Prefs.reduced() || lensY.target() < 0) { lensY.snap(ty); lensSnap = false; }
        else if (lensY.target() != ty) lensY.to(ty);
        float ly = lensY.get(), v = lensY.velocity(), p = press.get();
        float stretch = Math.min(12f, Math.abs(v) * 0.012f);
        float h = Look.ROW_H + stretch + 3f * p;
        float w = LENS_W - stretch * 0.9f + 6f * p;
        float topY = ly - stretch / 2f + Math.signum(v) * stretch * 0.35f - 1.5f * p;
        float x = LENS_X + (LENS_W - w) / 2f;
        android.graphics.Bitmap back = Look.listBackdrop(dim, panelY, panelH, tint, light);
        Look.drawLiquidLens(c, back, x, topY, w, h, LENS_W, light, v, p);
        float hk = holdA.get();
        if (hk > 0) Look.drawLensGlow(c, LENS_X, ty, LENS_W, hk);
        if (holdA.running() || lensY.running() || press.running()) postInvalidateOnAnimation();
    }

    @Override public void setHolding(boolean on) {
        if (on) holdA.to(1, KeyRouter.HOLD_MS, Anim.LINEAR); else holdA.snap(0);
        press.to(on ? 1f : 0f);
        invalidate();
    }

    /** Y de la fila elegida: el menú ⋯ se abre junto a ella. · Y of the chosen row: the ⋯ menu opens next to it. */
    public float selectedY() { return rowY0 + (sel - top) * Look.ROW_PITCH + Look.ROW_H / 2f; }

    // --- Dibujo · Drawing ----------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        boolean light = Look.lightSupport();
        Look.drawWallpaper(c, dim);
        drawPreviewArea(c);
        Look.drawPanel(c, 3, panelY, 210, panelH, 26, tint, light);
        if (bar) drawBar(c);
        else drawPanelStatus(c, light);
        drawRows(c, light);
    }

    protected void drawBar(Canvas c) {
        boolean light = Look.lightSupport();
        int ink = light ? Look.INK : Look.CREAM;
        Look.drawPanel(c, 3, 3, 474, 32, 16, 0.5f, light);
        Look.text(Look.semibold, 14, ink);
        c.drawText(Look.clock(), 18, 24, Look.text);
        Look.text(Look.semibold, 15, ink);
        Look.drawTextCentered(c, title == null ? "" : title, 240, 24, 250);
        drawStatusRight(c, 466, 19, ink);
    }

    protected void drawPanelStatus(Canvas c, boolean light) {
        int ink = light ? Look.INK : Look.CREAM;
        Look.text(Look.semibold, 15, ink);
        c.drawText(Look.clock(), 20, 27, Look.text);
        drawStatusRight(c, 200, 22, ink);
    }

    protected void drawStatusRight(Canvas c, float right, float cy, int ink) {
        float x = Look.drawBattery(c, right, cy, ink) - 8 - 12;   // 8 px de aire, icono de 12 · 8 px gap, 12 px icon
        if (app.player.playing) {
            Icons.draw(c, "play", x, cy - 6, 12, ink);
            x -= 20;
        }
        if (app.player.sleepAt > 0) {
            Icons.draw(c, "timer", x - 1, cy - 7, 14, ink);
            x -= 20;
        }
        if (app.isLocked()) Icons.draw(c, "lock", x - 1, cy - 7, 14, ink);
    }

    protected void drawRows(Canvas c, boolean light) {
        int ink = light ? Look.INK : Look.CREAM;
        int ink2 = light ? Look.INK_2 : Look.CREAM_2;
        if (items.isEmpty()) {
            // La pista de una lista vacía se lee entera, en varias líneas. · An empty list's hint is read whole, across several lines.
            Look.text(Look.medium, 15, ink2);
            String rest = L.t(empty);
            float y = rowY0 + 27;
            while (!rest.isEmpty() && y < panelY + panelH - 10) {
                int n = Look.text.breakText(rest, true, 180, null);
                if (n < rest.length()) { int sp = rest.lastIndexOf(' ', n); if (sp > 0) n = sp; }
                c.drawText(rest.substring(0, n).trim(), 22, y, Look.text);
                rest = rest.substring(n).trim();
                y += 21;
            }
            return;
        }
        drawSelLens(c, light);
        int n = Math.min(Look.ROWS, items.size() - top);
        for (int k = 0; k < n; k++) {
            int i = top + k;
            Item it = items.get(i);
            float y = rowY0 + k * Look.ROW_PITCH;
            float x = 22;
            if (it.icon != null) {
                Icons.draw(c, it.icon, 20, y + 12, 18, ink);
                x = 50;
            } else if (it.prefix != null) {
                Look.text(Look.medium, 13, ink2).setTextAlign(Paint.Align.RIGHT);
                c.drawText(it.prefix, 38, y + 26, Look.text);
                Look.text.setTextAlign(Paint.Align.LEFT);
                x = 48;
            }
            float right = it.chev ? 184 : 200;
            int pct = it.ring != null ? it.ring.get() : -1;
            if (pct >= 0) right -= RING + 8;   // sitio para el anillo · room for the ring
            Look.text(i == sel ? Look.semibold : Look.medium, 17, ink);
            if (pct >= 0) {
                float w = Math.min(Look.text.measureText(L.t(it.label.get())), right - x);
                drawRing(c, x + w + 8 + RING / 2f, y + 21, pct);
            }
            if (i == sel) drawMarquee(c, L.t(it.label.get()), x, y, right - x);
            else Look.drawText(c, it.label.get(), x, y + 27, right - x);
            if (it.chev) Icons.draw(c, "chev", 188, y + 15, 12, ink2);
        }
    }

    /** Diámetro del anillo de batería (algo menor que el texto). · Battery ring diameter (a bit smaller than the text). */
    private static final float RING = 13;
    private static final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.RectF ringBox = new android.graphics.RectF();

    /** Anillo como el de iOS: pista oscura y arco desde arriba; rojo con 20 % o menos. · iOS-like ring. */
    protected static void drawRing(Canvas c, float cx, float cy, int pct) {
        float r = RING / 2f - 1;
        ringBox.set(cx - r, cy - r, cx + r, cy + r);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(2.2f);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);
        ringPaint.setColor(0x40FCF9F5);   // pista · track
        c.drawOval(ringBox, ringPaint);
        ringPaint.setColor(pct <= 20 ? 0xFFFF453A : 0xFF30D158);
        c.drawArc(ringBox, -90, Math.max(4, 360f * pct / 100f), false, ringPaint);
    }

    private int marqueeSel = -1;
    private long marqueeStart;

    /** Al volver a la lista, la marquesina empieza desde el principio. · On returning to the list, the marquee starts from the beginning. */
    @Override public void onHidden() { marqueeSel = -1; lensSnap = true; letterMode = false; }
    private final Paint fadePaint = new Paint();
    private android.graphics.Shader fadeR, fadeL;
    private float fadeFor = -1;
    private static final float FADE = 20;

    /**
     * Texto de la fila elegida que no cabe: espera 0,9 s, se desplaza a 30 px/s
     * hasta el final, espera 0,9 s, se desvanece (150 ms), vuelve al principio
     * invisible y reaparece con fundido (150 ms). Bordes difuminados de 20 px (con 12 se leía como un corte)
     * por el lado donde queda texto. Con «Menos movimiento» se corta con «…».
     *
     * Chosen row text that does not fit: waits 0.9 s, scrolls at 30 px/s to the
     * end, waits 0.9 s, fades (150 ms), returns to the start invisible and
     * reappears with a fade (150 ms). 20 px blurred edges (12 read as a cut) on
     * the side where text remains. With «Menos movimiento» it is cut with «…».
     */
    private void drawMarquee(Canvas c, String label, float x, float y, float avail) {
        float w = Look.text.measureText(label);
        long now = android.os.SystemClock.uptimeMillis();
        // Antes de salir: al volver a una fila larga, el ciclo empieza de cero (sin saltos). · Before leaving: on returning to a long row, the cycle starts from zero (no jumps).
        if (marqueeSel != sel) { marqueeSel = sel; marqueeStart = now; }
        if (w <= avail || Prefs.reduced()) { Look.drawText(c, label, x, y + 27, avail); return; }
        float over = w - avail + 10;
        long scroll = (long) (over / 30f * 1000), wait = 900;
        long fade = 150, cycle = wait + scroll + wait + fade + fade;
        long t = (now - marqueeStart) % cycle;
        float off, alpha = 1f;
        if (t < wait) off = 0;
        else if (t < wait + scroll) off = over * (t - wait) / scroll;
        else if (t < wait + scroll + wait) off = over;
        else if (t < wait + scroll + wait + fade) { off = over; alpha = 1f - Ease.OUT.getInterpolation((t - wait - scroll - wait) / (float) fade); }
        else { off = 0; alpha = Ease.OUT.getInterpolation((t - wait - scroll - wait - fade) / (float) fade); }
        int layer = c.saveLayer(x, y, x + avail, y + Look.ROW_H, null, Canvas.ALL_SAVE_FLAG);
        c.clipRect(x, y, x + avail, y + Look.ROW_H);
        int oldA = Look.text.getAlpha();
        Look.text.setAlpha((int) (oldA * alpha));
        c.drawText(label, x - off, y + 27, Look.text);
        Look.text.setAlpha(oldA);
        if (fadeFor != avail) {
            fadeR = new android.graphics.LinearGradient(avail - FADE, 0, avail, 0, 0x00000000, 0xFF000000, android.graphics.Shader.TileMode.CLAMP);
            fadeL = new android.graphics.LinearGradient(0, 0, FADE, 0, 0xFF000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP);
            fadeFor = avail;
        }
        c.translate(x, y);
        if (off < over - 0.5f) { fadePaint.setShader(fadeR); c.drawRect(avail - FADE, 0, avail, Look.ROW_H, fadePaint); }
        if (off > 0.5f) { fadePaint.setShader(fadeL); c.drawRect(0, 0, FADE, Look.ROW_H, fadePaint); }
        c.restoreToCount(layer);
        if (!app.isSleeping()) {
            // En las esperas, solo al empezar el siguiente tramo; si no, 33 ms. · During waits, only when the next segment starts; otherwise 33 ms.
            long next;
            if (t < wait) next = wait - t;
            else if (t >= wait + scroll && t < wait + scroll + wait) next = wait + scroll + wait - t;
            else next = 33;
            postInvalidateDelayed(next);
        }
    }

    /** Vista previa de la derecha: carátula, valor o icono de la fila elegida. · Right preview: cover, value or icon of the chosen row. */
    protected void drawPreviewArea(Canvas c) {
        Item it = selected();
        if (it != null) {
            if (it.preview != null) it.preview.draw(c, this, it);
            else if (it.album != null) drawArtCard(c, it.album, it.album.title, it.caption != null ? it.caption : it.album.artist);
            else if (it.value != null) drawValue(c, it.label.get(), it.value.get());
            else if (it.icon != null) drawTile(c, it.icon, it.label.get());
        }
        if (items.size() > Look.ROWS) drawScroll(c);
    }

    public void drawArtCard(Canvas c, Library.Album a, String line1, String line2) {
        int size = 200, x = 248, y = previewTop + 20;
        Bitmap b = ArtCache.get(a, size, 14, this);
        if (b != null) c.drawBitmap(b, x, y, Look.bmp);
        else drawArtPlaceholder(c, a == null ? line1 : a.title, x, y, size, 14);
        Look.text(Look.semibold, 17, Look.captionInk());
        captionShadow();
        Look.drawTextCentered(c, line1, x + size / 2f, y + size + 28, 250);
        Look.text(Look.medium, 14, Look.captionInk2());
        captionShadow();
        Look.drawTextCentered(c, line2 == null ? "" : line2, x + size / 2f, y + size + 49, 250);
        Look.text.clearShadowLayer();
    }

    // Sin objetos por cuadro: degradados cacheados por (tono, tamaño) y colocados con una Matrix. · No per-frame objects: gradients cached by (hue, size) and placed with a Matrix.
    private static final RectF phRect = new RectF();
    private static final android.graphics.Matrix phMatrix = new android.graphics.Matrix();
    private static final java.util.HashMap<Integer, android.graphics.Shader> phShaders = new java.util.HashMap<>();

    public static void drawArtPlaceholder(Canvas c, String seed, float x, float y, int size, int r) {
        int hue = Look.hue(seed);
        Paint p = Look.fill;
        p.setStyle(Paint.Style.FILL);
        int key = hue * 1000 + size;
        android.graphics.Shader shader = phShaders.get(key);
        if (shader == null) {
            shader = new android.graphics.LinearGradient(0, 0, size, size,
                    Look.hsl(hue, 0.35f, 0.34f), Look.hsl((hue + 30) % 360, 0.4f, 0.16f), android.graphics.Shader.TileMode.CLAMP);
            phShaders.put(key, shader);
        }
        phMatrix.setTranslate(x, y);
        shader.setLocalMatrix(phMatrix);
        p.setShader(shader);
        phRect.set(x, y, x + size, y + size);
        c.drawRoundRect(phRect, r, r, p);
        p.setShader(null);
        float ic = size * 0.36f;
        Icons.draw(c, "note", x + (size - ic) / 2, y + (size - ic) / 2, ic, 0x99FCF9F5);
    }

    protected void drawValue(Canvas c, String label, String value) {
        float cx = 348, cy = 190;
        Look.drawPanel(c, cx - 112, cy - 60, 224, 120, 28, 0.5f, false);
        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.drawTextCentered(c, label, cx, cy - 22, 200);
        Look.text(Look.semibold, value.length() > 12 ? 20 : 26, Look.CREAM);
        Look.drawTextCentered(c, value, cx, cy + 22, 200);
    }

    public void drawTile(Canvas c, String icon, String label) {
        float cx = 348, cy = 170;
        // Baldosa de app si la hay; si no, el vidrio con el icono de trazo. · App tile if there is one; otherwise the glass with the line icon.
        Tiles.init(app);
        if (Tiles.has(icon) || Tiles.appearance().equals("predeterminada")) {
            Tiles.draw(c, icon, cx - 56, cy - 56, 112);   // sin baldosa: baldosa de paleta · no tile: palette tile
        } else {
            Look.drawPanel(c, cx - 56, cy - 56, 112, 112, 28, 0.45f, false);
            Icons.draw(c, icon, cx - 26, cy - 26, 52, Look.CREAM);
        }
        captionShadow();
        Look.text(Look.semibold, 16, Look.captionInk());
        captionShadow();
        Look.drawTextCentered(c, label, cx, cy + 92, 240);
        Look.text.clearShadowLayer();
    }

    private void drawScroll(Canvas c) {
        int n = items.size();
        float y0 = previewTop + 38, y1 = 330, h = y1 - y0;
        Look.text(Look.medium, 12, Look.captionInk());
        captionShadow();
        Look.text.setTextAlign(Paint.Align.RIGHT);
        // Encima de la carátula (que empieza en previewTop + 20), no sobre ella. · Above the cover (which starts at previewTop + 20), not on it.
        c.drawText((sel + 1) + "/" + n, 472, previewTop + 15, Look.text);
        Look.text.setTextAlign(Paint.Align.LEFT);
        Look.text.clearShadowLayer();
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        scrollRect.set(467, y0, 470, y1);
        c.drawRoundRect(scrollRect, 1.5f, 1.5f, p);
        float th = Math.max(24, h * Look.ROWS / n);
        float ty = y0 + (h - th) * top / Math.max(1, n - Look.ROWS);
        p.setColor(0xD9FFFFFF);
        scrollRect.set(467, ty, 470, ty + th);
        c.drawRoundRect(scrollRect, 1.5f, 1.5f, p);
    }

    private final RectF scrollRect = new RectF();   // reutilizado: sin objetos por cuadro · reused: no per-frame objects

    /** Sombra para leer crema sobre la foto; sobre un fondo claro va en tinta y sin sombra. · Shadow to read cream over the photo; on a light background it goes in ink and without shadow. */
    protected static void captionShadow() {
        if (Look.captionInk() == Look.INK) { Look.text.clearShadowLayer(); return; }
        Look.text.setShadowLayer(4, 0, 1, 0x99000000);
    }
}

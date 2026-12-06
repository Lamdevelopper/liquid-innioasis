package app.liquidy1.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.audio.Ajustes;
import app.liquidy1.audio.Perfiles;
import app.liquidy1.media.Sound;

/**
 * Ecualizador: hoja centrada para elegir el preajuste. Con el motor Liquid, los
 * perfiles de sonido (audio/Perfiles): la curva es la respuesta real de sus
 * filtros y debajo del título se dice qué hace cada uno.
 *
 * - Brota del control que la abrió (la cápsula «Sonido» del Centro de control
 *   o la fila de Ajustes) y se cierra por el mismo camino: 0,9 → 1 con
 *   fundido, 240 / 180 ms, curva de cajón, sin rebote.
 * - Respuesta continua: al girar, el preajuste suena ya. El centro lo guarda;
 *   ↩ vuelve al que había.
 * - Arriba, la curva real de cada preajuste (las bandas del ecualizador del
 *   Y1, leídas del sistema), para entender qué hace antes de elegir.
 * - Vidrio líquido: la hoja se hornea una vez con refracción real
 *   (GlassBake.sheet) y la lente es la gota de las listas, sobre un muelle,
 *   refractando la hoja. Con la rueda rápida o «Menos movimiento», directa.
 *
 * Equalizer: centered sheet to choose the preset. With the Liquid engine, the
 * sound profiles (audio/Perfiles): the curve is the real response of their
 * filters and below the title it says what each one does.
 *
 * - It grows out of the control that opened it (the «Sonido» pill in Control
 *   Center or the Settings row) and closes the same way: 0.9 → 1 with a fade,
 *   240 / 180 ms, drawer curve, no bounce.
 * - Continuous response: turning makes the preset sound already. Center saves
 *   it; ↩ returns to the previous one.
 * - At the top, the real curve of each preset (the Y1 equalizer bands, read from
 *   the system), to understand what it does before choosing.
 * - Liquid glass: the sheet is baked once with real refraction
 *   (GlassBake.sheet) and the lens is the lists' drop, on a spring, refracting
 *   the sheet. With a fast wheel or «Menos movimiento», direct.
 */
public final class EqSheet extends View {
    private static final float X = 70, Y = 22, W = 340, H = 316;
    private static final float ROW = 34, LIST_Y = 172;
    private static final int VISIBLE = 4;

    private final LiquidActivity app;
    private final Anim openA = new Anim(0), curveA = new Anim(1);
    /** Posición de la lente en px desde LIST_Y (muelle 0,72 / 0,24 s, como en las listas). · Lens position in px from LIST_Y (spring 0.72 / 0.24 s, as in the lists). */
    private final Spring lensS = new Spring(0, 0.72f, 0.24f);
    private static Bitmap bake;
    private static String bakeKey;
    private static boolean baking;
    private boolean open;
    private float ox = 240, oy = 180;
    private int original, sel, top;
    private short[] fromLv, toLv;            // curva que se ve: interpola de una a otra · curve shown: interpolates from one to the other
    private final RectF r = new RectF();

    // Motor Liquid: perfiles. Si lo que suena está personalizado, la primera fila es «Personalizado». · Liquid engine: profiles. If what is playing is customized, the first row is «Personalizado».
    private boolean liquid, custom;
    private int[] foto;
    private static final int PTS = 64;
    private static final double[] FR = new double[PTS];
    static { for (int k = 0; k < PTS; k++) FR[k] = 20 * Math.pow(1000, k / (double) (PTS - 1)); }
    private final double[] fromDb = new double[PTS], toDb = new double[PTS], tmpDb = new double[PTS];
    private final android.graphics.Path path = new android.graphics.Path();

    public EqSheet(LiquidActivity app) {
        super(app);
        this.app = app;
        setWillNotDraw(false);
        postDelayed(new Runnable() { @Override public void run() { bake(); } }, 2500);
    }

    /** Hornea la hoja en un hilo aparte; hasta que esté, se dibuja el panel de siempre. · Bakes the sheet on a separate thread; until it is ready, the usual panel is drawn. */
    private void bake() {
        final String key = Prefs.wallpaper();
        if (baking || (bake != null && key.equals(bakeKey))) return;
        baking = true;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try { b = GlassBake.sheet(X, Y, (int) W, (int) H, 28, 0xA014181F, 0.6f); }
                catch (Throwable e) { android.util.Log.w("EqSheet", "sin vidrio horneado: " + e); }
                final Bitmap done = b;
                post(new Runnable() {
                    @Override public void run() {
                        baking = false;
                        if (done != null) { bake = done; bakeKey = key; invalidate(); }
                    }
                });
            }
        }, "hornear ecualizador").start();
    }

    public boolean isOpen() { return open; }

    /** Abre desde (x, y): el centro del control que la pidió. · Opens from (x, y): the center of the control that asked for it. */
    public void openFrom(float x, float y) {
        if (open) return;
        open = true;
        ox = x;
        oy = y;
        liquid = Ajustes.liquid();
        if (liquid) {
            foto = Perfiles.foto();
            custom = Perfiles.actual() < 0;
            original = custom ? -1 : Perfiles.actual();
            sel = custom ? 0 : original;
            Perfiles.curva(Perfiles.efectivo(original), FR, toDb);
            System.arraycopy(toDb, 0, fromDb, 0, PTS);
        } else {
            original = Sound.preset();
            sel = original + 1;              // 0 = Apagado · 0 = Apagado
        }
        top = Math.max(0, Math.min(sel - 1, count() - VISIBLE));
        lensS.snap((sel - top) * ROW);
        bake();
        toLv = fromLv = levelsFor(sel);
        curveA.snap(1);
        openA.to(1, Motion.SHEET_POP_IN, Ease.DRAWER);
        invalidate();
    }

    public void close(boolean save) {
        if (!open) return;
        open = false;
        if (!save) {
            if (liquid) Perfiles.volver(foto); else Sound.set(original);
        }
        openA.to(0, Motion.SHEET_POP_OUT, Ease.DRAWER);
        app.refresh();
        invalidate();
    }

    public void finishAnimations() { openA.finish(); curveA.finish(); invalidate(); }

    private int count() { return liquid ? Perfiles.TODOS.size() + (custom ? 1 : 0) : Sound.presets().length + 1; }

    /** Fila → perfil (−1: «Personalizado», lo que había). · Row → profile (−1: «Personalizado», what was there). */
    private int perfil(int i) { return custom ? i - 1 : i; }

    private String label(int i) {
        if (liquid) return perfil(i) < 0 ? "Personalizado" : Perfiles.TODOS.get(perfil(i)).nombre;
        return i == 0 ? "Apagado" : Sound.presets()[i - 1];
    }

    /** La fila que estaba guardada al abrir (lleva un punto). · The row that was saved on open (has a dot). */
    private int savedRow() { return liquid ? (custom ? 0 : original) : original + 1; }

    private short[] levelsFor(int i) {
        if (liquid) return new short[1];
        short[] lv = i == 0 ? null : Sound.levels(i - 1);
        if (lv == null) lv = new short[Math.max(1, Sound.freqs().length)];
        return lv;
    }

    public void onWheel(int dir, int speed) {
        int n = Math.max(0, Math.min(count() - 1, sel + dir));
        if (n == sel) { app.click.edge(); return; }
        sel = n;
        if (sel < top) top = sel;
        if (sel >= top + VISIBLE) top = sel - VISIBLE + 1;
        if (speed >= 3 || Prefs.reduced()) lensS.snap((sel - top) * ROW);
        else lensS.to((sel - top) * ROW);
        // La curva viaja de la que se ve a la nueva; el sonido cambia ya. · The curve travels from the one shown to the new one; the sound changes already.
        fromLv = currentLevels();
        toLv = levelsFor(sel);
        if (liquid) {
            currentDb(fromDb);
            if (perfil(sel) < 0) { Perfiles.volver(foto); java.util.Arrays.fill(toDb, 0); }
            else { Perfiles.aplicar(perfil(sel)); Perfiles.curva(Perfiles.efectivo(perfil(sel)), FR, toDb); }
        }
        curveA.snap(0);
        curveA.to(1, Motion.LENS + 60, Ease.OUT);
        if (!liquid) Sound.set(sel - 1);
        app.click.step(speed);
        invalidate();
    }

    public void onCenter() { app.click.step(0); close(true); }

    public void onBack() { close(false); }

    private short[] currentLevels() {
        float t = curveA.get();
        int n = toLv.length;
        short[] out = new short[n];
        for (int b = 0; b < n; b++) {
            float a = b < fromLv.length ? fromLv[b] : 0;
            out[b] = (short) (a + (toLv[b] - a) * t);
        }
        return out;
    }

    // --- Dibujo · Drawing ----------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        float k = openA.get();
        if (k <= 0f) return;
        boolean anim = openA.running() || lensS.running() || curveA.running();
        boolean reduced = Prefs.reduced();
        c.drawColor(((int) (k * 0.6f * 255)) << 24);    // atenúa: es una tarea modal · dims: it is a modal task
        int layer = k < 1f ? c.saveLayerAlpha(0, 0, 480, 360, (int) (k * 255), Canvas.ALL_SAVE_FLAG) : c.save();
        if (!reduced) {
            float s = 0.9f + 0.1f * k;
            c.scale(s, s, ox, oy);
        }

        boolean baked = bake != null && Prefs.wallpaper().equals(bakeKey);
        if (baked) c.drawBitmap(bake, X - GlassBake.SHEET_PAD, Y - GlassBake.SHEET_PAD, null);
        else Look.drawPanel(c, X, Y, (int) W, (int) H, 28, 0.92f, false);
        Look.text(Look.semibold, 16, Look.CREAM);
        c.drawText(L.t(liquid ? "Perfil de sonido" : "Ecualizador"), X + 22, Y + 32, Look.text);

        if (liquid) drawProfile(c); else drawCurve(c);
        drawList(c);

        Look.text(Look.medium, 12, Look.CREAM_2);
        Look.drawTextCentered(c, "Gira para oír · centro: usar · ↩ cancelar", 240, Y + H - 14, W - 30);
        c.restoreToCount(layer);
        if (anim) postInvalidateOnAnimation();
    }

    private void currentDb(double[] out) {
        float t = curveA.get();
        for (int k = 0; k < PTS; k++) out[k] = fromDb[k] + (toDb[k] - fromDb[k]) * t;
    }

    /**
     * Perfil: qué hace en una línea, lo que suma además del ecualizador y la curva
     * de respuesta real (20 Hz – 20 kHz, ±12 dB) con marcas en 100 Hz, 1 kHz y 10 kHz.
     *
     * Profile: what it does in one line, what it adds besides the equalizer and
     * the real response curve (20 Hz – 20 kHz, ±12 dB) with marks at 100 Hz,
     * 1 kHz and 10 kHz.
     */
    private void drawProfile(Canvas c) {
        int p = perfil(sel);
        String resumen = p < 0 ? "Tus ajustes de Sonido, tal como los dejaste"
                : Perfiles.esAuto(p) ? Perfiles.motivoAuto() : Perfiles.TODOS.get(p).resumen;
        String extras = p < 0 ? "" : Perfiles.extras(Perfiles.efectivo(p));
        Look.text(Look.medium, 12, Look.CREAM_2);
        Look.drawText(c, resumen, X + 22, Y + 52, W - 44);
        if (!extras.isEmpty()) {
            Look.text(Look.medium, 11, Look.CREAM_2);
            Look.drawText(c, extras, X + 22, Y + 68, W - 44);
        }
        float left = X + 22, right = X + W - 22, mid = Y + 104, half = 22, range = 12;
        Paint f = Look.fill;
        f.setShader(null);
        f.setStyle(Paint.Style.FILL);
        f.setColor(0x26FFFFFF);
        c.drawRect(left, mid - 0.5f, right, mid + 0.5f, f);             // 0 dB · 0 dB
        Look.text(Look.medium, 10, Look.CREAM_2);
        Look.text.setTextAlign(Paint.Align.CENTER);
        double span = Math.log10(FR[PTS - 1] / FR[0]);
        for (int hz : new int[]{100, 1000, 10000}) {
            float x = left + (float) (Math.log10(hz / FR[0]) / span) * (right - left);
            f.setColor(0x1AFFFFFF);
            c.drawRect(x - 0.5f, mid - half, x + 0.5f, mid + half, f);
            c.drawText(hz >= 1000 ? (hz / 1000) + "k" : String.valueOf(hz), x, mid + half + 14, Look.text);
        }
        Look.text.setTextAlign(Paint.Align.LEFT);
        currentDb(tmpDb);
        path.rewind();
        for (int k = 0; k < PTS; k++) {
            float x = left + (right - left) * k / (PTS - 1);
            double db = Math.max(-range, Math.min(range, tmpDb[k]));
            float y = mid - (float) (db / range) * half;
            if (k == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        f.setStyle(Paint.Style.STROKE);
        f.setStrokeWidth(2.5f);
        f.setStrokeCap(Paint.Cap.ROUND);
        f.setStrokeJoin(Paint.Join.ROUND);
        f.setColor(p == 0 ? 0x66FCF9F5 : Look.CREAM);
        c.drawPath(path, f);
        f.setStyle(Paint.Style.FILL);
        f.setStrokeWidth(0);
    }

    /** Barras por banda alrededor de 0 dB; «Apagado» se ve plano y tenue. · Bars per band around 0 dB; «Apagado» looks flat and dim. */
    private void drawCurve(Canvas c) {
        int[] fq = Sound.freqs();
        short[] lv = currentLevels();
        int n = Math.min(fq.length, lv.length);
        if (n == 0) return;
        float left = X + 30, right = X + W - 30, mid = Y + 86, half = 32;
        float step = (right - left) / n, bw = Math.min(26, step - 14);
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x26FFFFFF);
        c.drawRect(left, mid - 0.5f, right, mid + 0.5f, p);   // 0 dB · 0 dB
        boolean off = sel == 0;
        float range = Sound.peak();     // el preajuste más fuerte llena el alto · the strongest preset fills the top
        for (int b = 0; b < n; b++) {
            float cx = left + step * (b + 0.5f);
            float h = Math.max(3f, Math.abs(lv[b]) / range * half);
            float y0 = lv[b] >= 0 ? mid - h : mid, y1 = lv[b] >= 0 ? mid : mid + h;
            if (Math.abs(lv[b]) < 30) { y0 = mid - 1.5f; y1 = mid + 1.5f; }
            p.setColor(off ? 0x40FCF9F5 : Look.CREAM);
            r.set(cx - bw / 2, y0, cx + bw / 2, y1);
            c.drawRoundRect(r, 4, 4, p);
            Look.text(Look.medium, 10, Look.CREAM_2);
            Look.text.setTextAlign(Paint.Align.CENTER);
            c.drawText(hz(fq[b]), cx, mid + half + 16, Look.text);
            Look.text.setTextAlign(Paint.Align.LEFT);
        }
    }

    private static String hz(int f) {
        if (f < 1000) return String.valueOf(f);
        float k = f / 1000f;
        return (k >= 10 ? String.valueOf(Math.round(k)) : String.format(java.util.Locale.ROOT, "%.1f", k)) + "k";
    }

    private void drawList(Canvas c) {
        float lx = X + 12, lw = W - 34;  // deja sitio a la barra de desplazamiento · leaves room for the scrollbar
        float ly = LIST_Y + lensS.get(), v = lensS.velocity();
        float lensY = ly - (Look.ROW_H - ROW) / 2f;
        if (bake != null && Prefs.wallpaper().equals(bakeKey)) {
            // Gota: se estira con la velocidad y se estrecha para conservar el volumen. · Drop: stretches with velocity and narrows to keep its volume.
            float stretch = Math.min(10f, Math.abs(v) * 0.012f);
            Look.drawLiquidLens(c, bake, X - GlassBake.SHEET_PAD, Y - GlassBake.SHEET_PAD,
                    lx + stretch * 0.45f, lensY - stretch / 2f + Math.signum(v) * stretch * 0.35f,
                    lw - stretch * 0.9f, Look.ROW_H + stretch, -1, false, v, 0f, -1);
        } else {
            Look.drawLens(c, lx, lensY, (int) lw, false, false);
        }
        c.save();
        c.clipRect(X, LIST_Y - 4, X + W, LIST_Y + VISIBLE * ROW + 2);
        for (int k = 0; k < VISIBLE && top + k < count(); k++) {
            int i = top + k;
            float y = LIST_Y + k * ROW;
            boolean cur = i == sel;
            Look.text(cur ? Look.semibold : Look.medium, 16, cur ? Look.CREAM : Look.CREAM_2);
            Look.drawText(c, label(i), lx + 16, y + 23, lw - 60);
            if (i == savedRow()) {         // el que estaba guardado: un punto · the saved one: a dot
                Paint p = Look.fill;
                p.setShader(null);
                p.setStyle(Paint.Style.FILL);
                p.setColor(cur ? Look.CREAM : Look.CREAM_2);
                c.drawCircle(lx + lw - 18, y + 17, 3.5f, p);
            }
        }
        c.restore();
        // Hay más arriba o abajo: una barra fina a la derecha. · There is more above or below: a thin bar on the right.
        if (count() > VISIBLE) {
            Paint p = Look.fill;
            p.setColor(0x33FFFFFF);
            float y0 = LIST_Y, y1 = LIST_Y + VISIBLE * ROW, h = y1 - y0;
            r.set(X + W - 8, y0, X + W - 6, y1);
            c.drawRoundRect(r, 1, 1, p);
            float th = h * VISIBLE / count(), ty = y0 + (h - th) * top / Math.max(1, count() - VISIBLE);
            p.setColor(0xB3FFFFFF);
            r.set(X + W - 8, ty, X + W - 6, ty + th);
            c.drawRoundRect(r, 1, 1, p);
        }
    }
}

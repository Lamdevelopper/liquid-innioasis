package app.liquidy1.ui;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;

/**
 * Brillo: hoja que sube desde abajo, por encima del Centro de control o de
 * Ajustes, con el valor grande y un regulador con mando de vidrio.
 * La rueda ajusta 1 % por muesca (5 % si va rápida) y aplica el brillo a la
 * ventana en vivo; el centro guarda en el sistema y ↩ restaura el de antes.
 *
 * Entra en 280 ms y sale en 200 ms con la curva de cajón, por el mismo
 * camino; el fondo se atenúa al 40 %. Abierta desde el Centro de control,
 * brota del botón de brillo (0,9 → 1 y fundido, 240 / 180 ms).
 *
 * Mando como en iOS 26: quieto es un disco blanco; al girar se hincha y se
 * vuelve vidrio claro que aumenta la pista que tiene debajo (lente líquida
 * sobre una tira horneada con la pista y el relleno), se ensancha con la
 * velocidad de la rueda y, quieto 400 ms, vuelve a ser blanco en 200 ms.
 * La hoja es vidrio horneado (GlassBake.sheet). «Menos movimiento»: solo
 * fundido y el mando sin transformarse.
 *
 * Brightness: a sheet sliding up from the bottom, over Control Center or
 * Settings, with the large value and a slider with a glass knob. The wheel
 * adjusts 1% per notch (5% if fast) and applies brightness to the window live;
 * center saves to the system and ↩ restores the previous one.
 *
 * It enters in 280 ms and leaves in 200 ms with the drawer curve, the same way;
 * the background dims to 40%. Opened from Control Center, it grows out of the
 * brightness button (0.9 → 1 with a fade, 240 / 180 ms).
 *
 * Knob as in iOS 26: at rest it is a white disc; when turned it swells and
 * becomes clear glass that magnifies the track below (a liquid lens over a strip
 * baked with the track and fill), widens with wheel speed and, still for 400 ms,
 * goes back to white in 200 ms. The sheet is baked glass (GlassBake.sheet).
 * «Menos movimiento»: fade only and the knob without transforms.
 */
public final class BrightnessSheet extends View {
    private static final int MIN = 5, MAX = 100;
    private static final float TRACK_L = 40, TRACK_R = 440, TRACK_T = 262, TRACK_B = 282;
    private static final int KNOB = 26, KNOB_PAD = 4;

    private final LiquidActivity app;
    private final Anim openA = new Anim(0), fillA = new Anim(0), edgeA = new Anim(0);
    private final Anim liftA = new Anim(0), widthA = new Anim(0);
    private boolean pop;                   // abierta desde un botón: brota de él · opened from a button: grows out of it
    private float popX, popY;
    private final Runnable settle = new Runnable() {
        @Override public void run() {
            liftA.to(0, Motion.KNOB_DROP, Ease.OUT);
            widthA.to(0, Motion.KNOB_DROP, Ease.OUT);
            invalidate();
        }
    };
    private boolean open;
    private int original, value, edgeDir;
    private final RectF r = new RectF();
    private Bitmap knob;

    // --- Vidrio horneado · Baked glass ----------------------------------------------
    private static final float PX = 8, PY = 96;
    private static final int PW = 464, PH = 256;
    private static Bitmap bake;
    private static String bakeKey;
    private static boolean baking;
    /** Tira bajo el mando (hoja + pista + relleno): lo que la lente aumenta. · Strip under the knob (sheet + track + fill): what the lens magnifies. */
    private static final int SX = 10, SY = 232, SW = 460, SH = 80;
    private Bitmap strip;
    private float stripFill = -1;

    private boolean baked() { return bake != null && Prefs.wallpaper().equals(bakeKey); }

    private void bake() {
        final String key = Prefs.wallpaper();
        if (baking || (bake != null && key.equals(bakeKey))) return;
        baking = true;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try { b = GlassBake.sheet(PX, PY, PW, PH, 28, 0x8410141C, 0.4f); }
                catch (Throwable e) { android.util.Log.w("BrightnessSheet", "sin vidrio horneado: " + e); }
                final Bitmap done = b;
                post(new Runnable() {
                    @Override public void run() {
                        baking = false;
                        if (done != null) { bake = done; bakeKey = key; stripFill = -1; invalidate(); }
                    }
                });
            }
        }, "hornear brillo").start();
    }

    /** Rehace la tira cuando cambia el relleno (solo mientras el mando es lente). · Rebuilds the strip when the fill changes (only while the knob is a lens). */
    private Bitmap strip(float fill) {
        if (strip == null) strip = Bitmap.createBitmap(SW, SH, Bitmap.Config.ARGB_8888);
        if (fill == stripFill) return strip;
        stripFill = fill;
        strip.eraseColor(0);
        Canvas g = new Canvas(strip);
        g.drawBitmap(bake, PX - GlassBake.SHEET_PAD - SX, PY - GlassBake.SHEET_PAD - SY, null);
        g.translate(-SX, -SY);
        drawTrack(g, fill);
        return strip;
    }

    private final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Pista (vidrio hundido) y relleno crema. · Track (sunken glass) and cream fill. */
    private void drawTrack(Canvas c, float fill) {
        Paint p = trackP;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x40FFFFFF);
        r.set(TRACK_L, TRACK_T, TRACK_R, TRACK_B);
        c.drawRoundRect(r, 10, 10, p);
        p.setColor(Look.CREAM);
        r.set(TRACK_L, TRACK_T, TRACK_L + (TRACK_R - TRACK_L) * fill, TRACK_B);
        c.drawRoundRect(r, 10, 10, p);
        // Hundida: sombra fina arriba por dentro, luz abajo. · Sunken: thin shadow inside on top, light below.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(0x33000000);
        r.set(TRACK_L + 0.5f, TRACK_T + 0.5f, TRACK_R - 0.5f, TRACK_B - 0.5f);
        c.save();
        c.clipRect(TRACK_L, TRACK_T, TRACK_R, TRACK_T + 6);
        c.drawRoundRect(r, 10, 10, p);
        c.restore();
        c.save();
        c.clipRect(TRACK_L, TRACK_B - 6, TRACK_R, TRACK_B);
        p.setColor(0x26FFFFFF);
        c.drawRoundRect(r, 10, 10, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);
    }

    public BrightnessSheet(LiquidActivity app) {
        super(app);
        this.app = app;
        setWillNotDraw(false);
        postDelayed(new Runnable() { @Override public void run() { bake(); } }, 3000);
    }

    public boolean isOpen() { return open; }

    public void open() {
        if (open) return;
        pop = false;
        start();
    }

    /** Desde un botón (Centro de control): la hoja brota de (x, y). · From a button (Control Center): the sheet grows out of (x, y). */
    public void openFrom(float x, float y) {
        if (open) return;
        pop = true;
        popX = x;
        popY = y;
        start();
    }

    private void start() {
        open = true;
        bake();
        liftA.snap(0);
        widthA.snap(0);
        original = app.brightness();
        value = Math.max(MIN, Math.min(MAX, original));
        fillA.snap(value / 100f);
        edgeA.snap(0);
        openA.to(1, pop ? Motion.SHEET_POP_IN : Motion.CC_IN, Ease.DRAWER);
        invalidate();
    }

    /** Cierra; con save escribe el ajuste del sistema, si no restaura el de antes. · Closes; with save it writes the system setting, otherwise it restores the previous one. */
    public void close(boolean save) {
        if (!open) return;
        open = false;
        removeCallbacks(edgeBack);
        removeCallbacks(settle);
        liftA.snap(0);
        widthA.snap(0);
        if (save) app.setBrightness(value);
        else app.previewBrightness(original);
        openA.to(0, pop ? Motion.SHEET_POP_OUT : Motion.CC_OUT, Ease.DRAWER);
        invalidate();
    }

    public void finishAnimations() { openA.finish(); invalidate(); }

    private final Runnable edgeBack = new Runnable() {
        @Override public void run() { edgeA.to(0, Motion.VOL_EDGE_OUT); invalidate(); }
    };

    public void onWheel(int dir, int speed) {
        int step = speed >= 4 ? 5 : 1;
        int n = Math.max(MIN, Math.min(MAX, value + dir * step));
        if (n == value) {
            // Tope: el mando se pasa 4 px y vuelve. · End: the knob overshoots 4 px and returns.
            edgeDir = dir > 0 ? 1 : -1;
            edgeA.snap(0);
            edgeA.to(1, Motion.VOL_EDGE_IN, Ease.OUT);
            removeCallbacks(edgeBack);
            postDelayed(edgeBack, 90);
            app.click.edge();
            invalidate();
            return;
        }
        value = n;
        fillA.to(n / 100f, Motion.VOL_FILL, Ease.OUT);
        if (!Prefs.reduced()) {
            liftA.to(1, Motion.KNOB_LIFT, Ease.OUT);
            widthA.to(Math.min(1f, speed / 8f), Motion.KNOB_LIFT, Ease.OUT);
            removeCallbacks(settle);
            postDelayed(settle, Motion.KNOB_REST);
        }
        app.previewBrightness(n);
        app.click.step(speed);
        invalidate();
    }

    public void onCenter() {
        app.click.step(0);
        close(true);
    }

    public void onBack() { close(false); }

    // --- Dibujo · Drawing ----------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        float k = openA.get();
        if (k <= 0f) return;
        if (openA.running() || fillA.running() || edgeA.running() || liftA.running() || widthA.running()) postInvalidateOnAnimation();
        boolean reduced = Prefs.reduced();
        c.drawColor(((int) (k * 0.4f * 255)) << 24);
        boolean fade = reduced || pop;
        // El fundido solo mientras se mueve: abierta del todo, sin capa (cara en el Mali-400). · The fade only while moving: fully open, no layer (expensive on the Mali-400).
        int layer = fade && k < 1f ? c.saveLayerAlpha(0, 0, 480, 360, (int) (k * 255), Canvas.ALL_SAVE_FLAG) : c.save();
        if (pop && !reduced) {
            float s = 0.9f + 0.1f * k;
            c.scale(s, s, popX, popY);
        } else if (!reduced) {
            c.translate(0, (1f - k) * 256f);
        }

        boolean baked = baked();
        if (baked) c.drawBitmap(bake, PX - GlassBake.SHEET_PAD, PY - GlassBake.SHEET_PAD, null);
        else Look.drawPanel(c, PX, PY, PW, PH, 28, 0.62f, false);
        Look.text(Look.semibold, 16, Look.CREAM);
        c.drawText(L.t("Brillo"), 28, 128, Look.text);
        Icons.draw(c, "sun", 240 - 17, 152 - 17, 34, Look.CREAM);
        Look.text(Look.semibold, 56, Look.CREAM);
        Look.drawTextCentered(c, value + " %", 240, 238, 400);

        // Regulador: pista, relleno (sigue al mando en 80 ms) y mando. · Slider: track, fill (follows the knob in 80 ms) and knob.
        float w = TRACK_R - TRACK_L;
        float fill = Math.max(0f, Math.min(1f, fillA.get()));
        drawTrack(c, fill);
        // El mando va con el relleno (antes saltaba al valor y el relleno lo perseguía). · The knob moves with the fill (before it jumped to the value and the fill chased it).
        float over = reduced ? 0 : edgeA.get() * 4f * edgeDir;
        float kx = TRACK_L + w * fill + over, ky = (TRACK_T + TRACK_B) / 2f;
        float lift = liftA.get();
        if (lift > 0.01f && baked) {
            // Disco blanco → lente de vidrio claro que aumenta la pista. · White disc → clear glass lens that magnifies the track.
            float kw = KNOB + 24 * lift + 16 * widthA.get() * lift, kh = KNOB + 8 * lift;
            int veil = Math.round(0xE6 * (1f - lift) + 0x12 * lift);
            Look.drawLiquidLens(c, strip(fill), SX, SY, kx - kw / 2f, ky - kh / 2f, kw, kh, -1, false, 0f, 0f, veil);
        } else {
            c.drawBitmap(knob(), kx - KNOB / 2f - KNOB_PAD, ky - KNOB / 2f - KNOB_PAD, null);
        }

        Look.text(Look.medium, 13, 0xA8FCF9F5);
        Look.drawTextCentered(c, "Centro: guardar · ↩ cancelar", 240, 330, 440);
        c.restoreToCount(layer);
    }

    /** Mando de vidrio claro: blanco 85 %, filo especular arriba, sombra 0 1 3 negro 15 %. Horneado una vez. · Clear glass knob: 85% white, specular edge on top, shadow 0 1 3 black 15%. Baked once. */
    private Bitmap knob() {
        if (knob != null) return knob;
        int s = KNOB + KNOB_PAD * 2;
        knob = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(knob);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = s / 2f, cy = s / 2f, rad = KNOB / 2f;
        p.setColor(0x26000000);
        p.setMaskFilter(new BlurMaskFilter(3, BlurMaskFilter.Blur.NORMAL));
        g.drawCircle(cx, cy + 1, rad, p);
        p.setMaskFilter(null);
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        g.drawCircle(cx, cy, rad, p);
        p.setXfermode(null);
        p.setColor(0xD9FFFFFF);
        g.drawCircle(cx, cy, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setShader(new LinearGradient(0, cy - rad, 0, cy + rad,
                new int[]{0xFFFFFFFF, 0x1AFFFFFF, 0x33FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        g.drawCircle(cx, cy, rad - 0.5f, p);
        return knob;
    }
}

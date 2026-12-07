package app.liquidy1.ui;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.AudioManager;
import android.view.View;

import app.liquidy1.Prefs;
import app.liquidy1.audio.Ajustes;
import app.liquidy1.audio.Perfiles;
import app.liquidy1.LiquidActivity;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Library;
import app.liquidy1.media.Player;
import app.liquidy1.media.Sound;
import app.liquidy1.screens.BluetoothScreen;
import app.liquidy1.screens.ListScreen;

/**
 * Centro de control: lo que se cambia mientras se escucha, a un gesto.
 * Bloqueo, linterna, temporizador y brillo arriba; Bluetooth y Sonido;
 * debajo, lo que suena. La rueda mueve el foco, el centro actúa, ↩ cierra.
 *
 * Como en la referencia (iPod con Liquid Glass): sin título ni panel; los
 * controles flotan sobre el fondo de pantalla apenas atenuado, con la hora y
 * la fecha arriba a la izquierda.
 *
 * Baja desde arriba en 280 ms con la curva de cajón y el fondo se atenúa
 * al 60 %; se cierra por el mismo camino en 200 ms. Interrumpible.
 *
 * Control Center: what you change while listening, one gesture away. Lock,
 * flashlight, timer and brightness at the top; Bluetooth and Sound; below,
 * what is playing. The wheel moves focus, center acts, ↩ closes.
 *
 * As in the reference (iPod with Liquid Glass): no title or panel; controls
 * float over the barely dimmed wallpaper, with the clock and date at the top
 * left.
 *
 * It slides down from the top in 280 ms with the drawer curve and the
 * background dims to 60%; it closes the same way in 200 ms. Interruptible.
 */
public final class ControlCenter extends View {
    private static final float DIM = 0.18f;
    private static final int TINT = 0x2E0C0F16;   // 18 % de ahumado; crece solo sobre lo claro · 18% smoked; grows only over light areas
    private static final int TINT_LIGHT = 0x66F4F6FA;   // vidrio claro, sobre fondos claros · clear glass, over light backgrounds
    private static final int TINT_VERY = 0x335C626C;    // fondo muy claro: vidrio apenas más oscuro que él · very light background: glass barely darker than it
    private static final boolean[] veryLight = new boolean[8];
    private static final float VERY_AT = 0.74f;

    // Vidrio adaptable (como Liquid Glass): cada control mira la luminosidad de lo que
    // tiene detrás al hornearse. Claro → vidrio claro y tinta oscura; oscuro → ahumado y crema.
    // Índices: 0-3 botones redondos, BT, SOUND, MINI; [7] la barra de estado.
    //
    // Adaptive glass (like Liquid Glass): each control looks at the brightness of what
    // is behind it when baked. Light → clear glass and dark ink; dark → smoked and cream.
    // Indices: 0-3 round buttons, BT, SOUND, MINI; [7] the status bar.
    private static final boolean[] light = new boolean[8];
    private static final float LIGHT_AT = 0.52f;   // medido sobre el fondo ya atenuado (DIM) · measured over the already dimmed background (DIM)

    /** Luminosidad media (0…1) de un rectángulo, muestreando cada 3 px. · Average brightness (0…1) of a rectangle, sampling every 3 px. */
    private static float lum(int[] px, int W, float x, float y, float w, float h) {
        long sum = 0; int n = 0;
        for (int yy = (int) y; yy < y + h; yy += 3) for (int xx = (int) x; xx < x + w; xx += 3) {
            int c = px[yy * W + xx];
            sum += (((c >> 16) & 0xff) * 54 + ((c >> 8) & 0xff) * 183 + (c & 0xff) * 19) >> 8;
            n++;
        }
        return n == 0 ? 0f : sum / (n * 255f);
    }

    private static int ink(int i) { return light[i] ? Look.INK : Look.CREAM; }
    private static int ink2(int i) { return light[i] ? Look.INK_2 : Look.CREAM_2; }   // atenuación del fondo: se ve el paisaje, como en la referencia · background dim: the landscape shows, as in the reference
    public static final int LOCK = 0, LIGHT = 1, TIMER = 2, BRIGHT = 3, BT = 4, SOUND = 5, MINI = 6;
    private static final int[] TIMERS = {0, 15, 30, 45, 60};
    private static final int[] BRIGHTS = {25, 50, 75, 100};

    // Geometría (480 × 360). Botones redondos de 80 px; cápsulas de 62; reproductor de 104. · Geometry (480 × 360). 80 px round buttons; 62 px pills; 104 px player.
    private static final float RB = 40, RB_Y = 92;
    private static final float CAP_Y = 160, CAP_H = 62, CAP_W = 212, CAP_L = 22, CAP_R2 = 246;
    private static final float MINI_Y = 236, MINI_H = 104, MINI_W = 436, MINI_R = 34;
    private static float rbX(int i) { return 70 + i * (340f / 3f); }

    private final LiquidActivity app;
    private final Anim openA = new Anim(0);
    private boolean open;
    private int focus;
    private final RectF r = new RectF();

    public ControlCenter(LiquidActivity app) {
        super(app);
        this.app = app;
        setWillNotDraw(false);
        postDelayed(new Runnable() { @Override public void run() { bake(); } }, 1500);
    }

    // --- Vidrio horneado · Baked glass ----------------------------------------------
    // Fondo, panel y botones no se mueven: se hornean una vez con refracción
    // real píxel a píxel (GlassBake) en un hilo aparte, y abrir el Centro de
    // control es un solo drawBitmap. Se rehace si cambia el fondo de pantalla.
    // Mientras no está, se dibuja como antes (vectorial y plano).
    //
    // Background, panel and buttons do not move: baked once with real per-pixel
    // refraction (GlassBake) on a separate thread, and opening Control Center is a
    // single drawBitmap. Rebuilt if the wallpaper changes. While it is not ready, it
    // is drawn as before (vector and flat).
    private static Bitmap base;
    private static String baseKey;
    private static boolean baking;

    private void bake() {
        final String key = Prefs.wallpaper();
        if (baking || (base != null && key.equals(baseKey))) return;
        baking = true;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b;
                try {
                    b = bakeBase();
                } catch (Throwable e) {          // sin memoria: se queda el dibujo plano · out of memory: the flat drawing stays
                    android.util.Log.w("ControlCenter", "sin vidrio horneado: " + e);
                    b = null;
                }
                final Bitmap done = b;
                post(new Runnable() {
                    @Override public void run() {
                        baking = false;
                        if (done != null) { base = done; baseKey = key; invalidate(); }
                    }
                });
            }
        }, "hornear vidrio").start();
    }

    private static Bitmap bakeBase() {
        int W = Look.W, H = Look.H;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        // Sin panel: el fondo de pantalla, apenas atenuado, y los controles encima. · No panel: the barely dimmed wallpaper, controls on top.
        Look.drawWallpaper(g, DIM);
        Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Sombra de contacto suave bajo cada control. · Soft contact shadow under each control.
        sp.setColor(0x38000000);
        sp.setMaskFilter(new android.graphics.BlurMaskFilter(6, android.graphics.BlurMaskFilter.Blur.NORMAL));
        for (int i = 0; i < 4; i++) g.drawCircle(rbX(i), RB_Y + 2, RB, sp);
        g.drawRoundRect(new RectF(CAP_L, CAP_Y + 2, CAP_L + CAP_W, CAP_Y + CAP_H + 2), CAP_H / 2, CAP_H / 2, sp);
        g.drawRoundRect(new RectF(CAP_R2, CAP_Y + 2, CAP_R2 + CAP_W, CAP_Y + CAP_H + 2), CAP_H / 2, CAP_H / 2, sp);
        g.drawRoundRect(new RectF(CAP_L, MINI_Y + 2, CAP_L + MINI_W, MINI_Y + MINI_H + 2), MINI_R, MINI_R, sp);
        int[] src = GlassBake.pixels(b);
        // El fondo entero, apenas desenfocado (como en la referencia): se reconoce el
        // paisaje, pero pasa a segundo plano y los controles destacan.
        //
        // The whole background, slightly blurred (as in the reference): the landscape is
        // recognizable, but it recedes and the controls stand out.
        for (int k = 0; k < 2; k++) GlassBake.boxBlur(src, W, H, 1);
        b.setPixels(src, 0, W, 0, 0, W, H);
        int[] dst = src.clone();
        // Material «regular» de Apple: lo de detrás, esmerilado y con vibrancia; el canto
        // lo dobla; el tinte es leve y se vuelve más denso solo sobre zonas claras.
        //
        // Apple's «regular» material: what is behind, frosted with vibrancy; the edge
        // bends it; the tint is light and grows denser only over light areas.
        int[] look = GlassBake.frosted(src, W, H, 6);
        for (int i = 0; i < 4; i++) light[i] = lum(look, W, rbX(i) - RB, RB_Y - RB, 2 * RB, 2 * RB) > LIGHT_AT;
        light[BT] = lum(look, W, CAP_L, CAP_Y, CAP_W, CAP_H) > LIGHT_AT;
        light[SOUND] = lum(look, W, CAP_R2, CAP_Y, CAP_W, CAP_H) > LIGHT_AT;
        light[MINI] = lum(look, W, CAP_L, MINI_Y, MINI_W, MINI_H) > LIGHT_AT;
        light[7] = lum(look, W, 0, 0, W, 40) > LIGHT_AT;
        float[][] rects = {{rbX(0) - RB, RB_Y - RB, 2 * RB, 2 * RB}, {rbX(1) - RB, RB_Y - RB, 2 * RB, 2 * RB},
                {rbX(2) - RB, RB_Y - RB, 2 * RB, 2 * RB}, {rbX(3) - RB, RB_Y - RB, 2 * RB, 2 * RB},
                {CAP_L, CAP_Y, CAP_W, CAP_H}, {CAP_R2, CAP_Y, CAP_W, CAP_H}, {CAP_L, MINI_Y, MINI_W, MINI_H}};
        for (int i = 0; i < rects.length; i++)
            veryLight[i] = lum(look, W, rects[i][0], rects[i][1], rects[i][2], rects[i][3]) > VERY_AT;
        for (int i = 0; i < 4; i++)
            GlassBake.glass(src, look, dst, W, H, rbX(i) - RB, RB_Y - RB, 2 * RB, 2 * RB, RB, 16, 10, tint(i), 1f, false);
        GlassBake.glass(src, look, dst, W, H, CAP_L, CAP_Y, CAP_W, CAP_H, CAP_H / 2, 14, 9, tint(BT), 1f, false);
        GlassBake.glass(src, look, dst, W, H, CAP_R2, CAP_Y, CAP_W, CAP_H, CAP_H / 2, 14, 9, tint(SOUND), 1f, false);
        GlassBake.glass(src, look, dst, W, H, CAP_L, MINI_Y, MINI_W, MINI_H, MINI_R, 16, 10, tint(MINI), 1f, false);
        b.setPixels(dst, 0, W, 0, 0, W, H);
        return b;
    }

    private static int tint(int i) { return veryLight[i] ? TINT_VERY : light[i] ? TINT_LIGHT : TINT; }

    public boolean isOpen() { return open; }

    // Estado del sistema leído al abrir y tras cambiarlo, no en cada cuadro
    // (Bluetooth y audio son llamadas al sistema).
    //
    // System state read on open and after changing it, not every frame (Bluetooth
    // and audio are system calls).
    private String btSub = "";

    private void readStatus() {
        BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        int st = bt == null ? -1 : bt.getState();
        String name = app.player.btName();
        btSub = bt == null ? "No disponible"
                : st == BluetoothAdapter.STATE_TURNING_ON ? "Encendiendo…"
                : st == BluetoothAdapter.STATE_TURNING_OFF ? "Apagando…"
                : !bt.isEnabled() ? "Apagado"
                : app.player.btConectando ? "Conectando…"
                : am.isBluetoothA2dpOn() ? (name != null ? name : "Conectado") : "Encendido";
    }

    // Mientras está abierto, los cambios de Bluetooth (encender tarda segundos; conectar,
    // más) se leen al llegar, no una vez a los 800 ms.
    //
    // While open, Bluetooth changes (turning on takes seconds; connecting, more) are
    // read as they arrive, not once after 800 ms.
    private final android.content.BroadcastReceiver btRx = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, android.content.Intent i) {
            removeCallbacks(reread);
            post(reread);
            postDelayed(reread, 1500);   // el nombre llega un poco después de conectar · the name arrives a bit after connecting
        }
    };
    private boolean btRxOn;

    private void listenBt(boolean on) {
        if (on == btRxOn) return;
        btRxOn = on;
        if (on) {
            android.content.IntentFilter f = new android.content.IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
            f.addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
            getContext().registerReceiver(btRx, f);
        } else {
            try { getContext().unregisterReceiver(btRx); } catch (IllegalArgumentException ignored) { }
        }
    }

    /** Centro mantenido: en Bluetooth abre la lista de dispositivos. · Held center: on Bluetooth opens the device list. */
    public void onCenterLong() {
        if (focus != BT) { app.click.edge(); return; }
        close();
        app.click.step(0);
        app.nav.push(new BluetoothScreen(app));
    }

    private final Runnable reread = new Runnable() {
        @Override public void run() { readStatus(); invalidate(); }
    };

    private boolean covering;

    // --- Foco líquido · Liquid focus --------------------------------------------------
    // Una sola gota de vidrio viaja de un control al siguiente sobre un muelle
    // (amortiguación 0,74, respuesta 0,26 s) y cambia de forma por el camino
    // (círculo → cápsula → caja): se interpolan el rectángulo, el radio y el
    // velo. Se pasa un pelo y se asienta; refracta lo que tiene debajo.
    // Interrumpible: parte de lo que se ve. Con «Menos movimiento», salta.
    //
    // A single glass drop travels from one control to the next on a spring (0.74
    // damping, 0.26 s response) and changes shape along the way (circle → pill →
    // box): rectangle, radius and veil are interpolated. It overshoots slightly and
    // settles; it refracts what is below. Interruptible: starts from what is
    // visible. With «Menos movimiento», it jumps.
    private final Spring slide = new Spring(1, 0.74f, 0.26f).precision(0.002f);
    private final float[] from = new float[5], to = new float[5], now = new float[5];
    private int prevFocus = -1;

    /** Geometría del foco: izquierda, arriba, derecha, abajo, radio. · Focus geometry: left, top, right, bottom, radius. */
    private static void geom(int f, float[] o) {
        if (f <= BRIGHT) { float cx = rbX(f); o[0] = cx - RB; o[1] = RB_Y - RB; o[2] = cx + RB; o[3] = RB_Y + RB; o[4] = RB; }
        else if (f == BT) { o[0] = CAP_L; o[1] = CAP_Y; o[2] = CAP_L + CAP_W; o[3] = CAP_Y + CAP_H; o[4] = CAP_H / 2; }
        else if (f == SOUND) { o[0] = CAP_R2; o[1] = CAP_Y; o[2] = CAP_R2 + CAP_W; o[3] = CAP_Y + CAP_H; o[4] = CAP_H / 2; }
        else { o[0] = CAP_L; o[1] = MINI_Y; o[2] = CAP_L + MINI_W; o[3] = MINI_Y + MINI_H; o[4] = MINI_R; }
    }

    /** Cuánto es «botón redondo» el foco (1) frente a caja (0), para el color. · How much the focus is «round button» (1) vs box (0), for the color. */
    private static float roundness(int f) { return f <= BRIGHT ? 1f : 0f; }

    private void current(float[] o) {
        float t = slide.get();
        for (int i = 0; i < 5; i++) o[i] = from[i] + (to[i] - from[i]) * t;
    }

    private void moveFocus(int n, boolean animate) {
        if (animate && !Prefs.reduced()) {
            current(from);
            prevFocus = focus;
            geom(n, to);
            slide.snap(0);
            slide.to(1);
        } else {
            geom(n, from);
            geom(n, to);
            slide.snap(1);
            prevFocus = -1;
        }
        focus = n;
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int ca = (a >>> sh) & 0xff, cb = (b >>> sh) & 0xff;
            r |= (Math.round(ca + (cb - ca) * t) & 0xff) << sh;
        }
        return r;
    }

    private void drawFocus(Canvas c) {
        current(now);
        float t = slide.get(), tc = Math.max(0f, Math.min(1f, t));
        float round = prevFocus < 0 ? roundness(focus) : roundness(prevFocus) + (roundness(focus) - roundness(prevFocus)) * tc;
        // Botón redondo: disco claro (el icono pasa a tinta). Caja: vidrio que refracta. · Round button: clear disc (the icon becomes ink). Box: refracting glass.
        int veil = (int) (0x30 + (0xE0 - 0x30) * round);
        float vy = slide.velocity() * (to[1] - from[1]);
        Bitmap back = base != null && base.getWidth() == Look.W ? base : null;
        Look.drawLiquidLens(c, back, now[0], now[1], now[2] - now[0], now[3] - now[1],
                Math.max(4f, now[4]), 0, false, vy, 0f, veil);
        if (slide.running()) postInvalidateOnAnimation();
    }

    /** Color del icono de un botón redondo: tinta oscura cuando el foco claro lo cubre. · Icon color of a round button: dark ink when the clear focus covers it. */
    private int iconInk(int i) {
        float t = Math.max(0f, Math.min(1f, slide.get()));
        if (i == focus) return mix(ink(i), Look.INK, prevFocus < 0 ? 1f : t);
        if (i == prevFocus && t < 1f) return mix(Look.INK, ink(i), t);
        return ink(i);
    }

    public void open() {
        readStatus();
        listenBt(true);
        open = true;
        Prefs.put("ccUsed", true);   // la pista de primer uso se retira · the first-use hint is removed
        app.overlay.ccHint(false);
        moveFocus(LOCK, false);
        openA.to(1, Motion.CC_IN, Ease.DRAWER);
        app.click.step(0);
        invalidate();
    }

    public void close() {
        if (!open) return;
        open = false;
        removeCallbacks(reread);
        listenBt(false);
        if (covering) { covering = false; app.coverScreens(false); }   // antes de que empiece a subir · before it starts to rise
        openA.to(0, Motion.CC_OUT, Ease.DRAWER);
        invalidate();
    }

    public void finishAnimations() { openA.finish(); slide.snap(slide.target()); invalidate(); }

    @Override protected void onDetachedFromWindow() {
        listenBt(false);
        if (covering) { covering = false; app.coverScreens(false); }
        super.onDetachedFromWindow();
    }

    public void onWheel(int dir) {
        int n = Math.max(0, Math.min(MINI, focus + dir));
        if (n == focus) { app.click.edge(); return; }
        moveFocus(n, true);
        app.click.step(0);
        invalidate();
    }

    public void onCenter() {
        Player p = app.player;
        app.click.step(0);
        switch (focus) {
            case LOCK:
                close();
                app.setLocked(true);
                return;
            case LIGHT:
                close();
                app.setLight(true);
                return;
            case TIMER: {
                int cur = p.sleepMinutesLeft(), next = 0;
                for (int t : TIMERS) if (t > cur) { next = t; break; }
                p.setSleepTimer(next);
                app.toast(next == 0 ? "Temporizador apagado" : "Se pausará en " + next + " min, con fundido");
                break;
            }
            case BRIGHT:
                app.brightnessSheet.openFrom(rbX(BRIGHT), RB_Y);   // brota del botón; el Centro queda debajo · grows out of the button; the Center stays below
                break;
            case BT: {
                BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
                if (bt == null) { app.toast("Sin Bluetooth"); break; }
                try {
                    if (bt.isEnabled()) { bt.disable(); app.toast("Bluetooth apagado"); }
                    else { bt.enable(); app.toast("Bluetooth encendido · se conecta a lo último"); }
                } catch (SecurityException e) {
                    app.toast("Sin permiso para Bluetooth");
                }
                removeCallbacks(reread);
                postDelayed(reread, 800);   // el cambio de Bluetooth tarda · the Bluetooth change takes a while
                break;
            }
            case SOUND:
                // Brota de la cápsula «Sonido»; el Centro queda debajo. Con el motor Liquid, los perfiles. · Grows out of the «Sonido» pill; the Center stays below. With the Liquid engine, the profiles.
                app.eqSheet.openFrom(CAP_R2 + CAP_W / 2, CAP_Y + CAP_H / 2);
                break;
            case MINI:
                close();
                app.idaYVueltaDesde(CAP_L + 52, MINI_Y + MINI_H / 2);
                return;
        }
        invalidate();
    }

    // --- Dibujo · Drawing ----------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        float k = openA.get();
        if (k <= 0f) return;
        if (openA.running()) postInvalidateOnAnimation();
        boolean full = open && k >= 1f && !openA.running();
        if (full != covering) { covering = full; app.coverScreens(full); }
        boolean reduced = Prefs.reduced();
        c.drawColor(((int) (k * 0.6f * 255)) << 24);
        int layer = reduced ? c.saveLayerAlpha(0, 0, 480, 360, (int) (k * 255), Canvas.ALL_SAVE_FLAG) : c.save();
        if (!reduced) c.translate(0, -(1f - k) * 360f);

        boolean baked = base != null && Prefs.wallpaper().equals(baseKey);
        if (baked) c.drawBitmap(base, 0, 0, null);
        else { bake(); Look.drawWallpaper(c, DIM); }
        // Barra de estado de la referencia: hora y fecha a la izquierda, batería a la derecha. · Reference status bar: clock and date on the left, battery on the right.
        Look.text(Look.semibold, 15, ink(7));
        String clock = Look.clock();
        c.drawText(clock, 22, 28, Look.text);
        float dx = 22 + Look.text.measureText(clock) + 8;
        Look.text(Look.medium, 15, ink2(7));
        c.drawText(date(), dx, 28, Look.text);
        Look.drawBattery(c, 462, 23, ink(7));
        // Fondos sin foco; luego el foco líquido; luego iconos y texto encima. · Backgrounds without focus; then the liquid focus; then icons and text on top.
        Player p = app.player;
        Paint pt = Look.fill;
        if (!baked) {
            for (int i = 0; i < 4; i++) {
                float cx = rbX(i);
                pt.setShader(null);
                pt.setStyle(Paint.Style.FILL);
                pt.setColor(0x40161A22);
                c.drawCircle(cx, RB_Y, RB, pt);
                pt.setStyle(Paint.Style.STROKE);
                pt.setStrokeWidth(1);
                pt.setColor(0x40FFFFFF);
                c.drawCircle(cx, RB_Y, RB, pt);
            }
            drawGlassBox(c, CAP_L, CAP_Y, CAP_W, CAP_H, CAP_H / 2, false);
            drawGlassBox(c, CAP_R2, CAP_Y, CAP_W, CAP_H, CAP_H / 2, false);
            drawGlassBox(c, CAP_L, MINI_Y, MINI_W, MINI_H, MINI_R, false);
        }
        if (p.sleepAt > 0) {                 // temporizador activo: su botón se ilumina · timer active: its button lights up
            pt.setShader(null);
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(0x33FFFFFF);
            c.drawCircle(rbX(TIMER), RB_Y, RB, pt);
        }
        drawFocus(c);

        String[] icons = {"lock", "light", "timer", "sun"};
        for (int i = 0; i < 4; i++) {
            float cx = rbX(i);
            Icons.draw(c, icons[i], cx - 15, RB_Y - 15, 30, iconInk(i));
            String badge = i == TIMER && p.sleepAt > 0 ? p.sleepMinutesLeft() + " min"
                    : i == BRIGHT ? app.brightness() + " %" : null;
            if (badge != null) {
                Look.text(Look.medium, 11, ink2(7));
                Look.drawTextCentered(c, badge, cx, RB_Y + RB + 14, 90);
            }
        }
        drawCapsuleContent(c, CAP_L, CAP_Y, CAP_W, "bt", "Bluetooth", btSub, BT);
        drawCapsuleContent(c, CAP_R2, CAP_Y, CAP_W, "sliders", "Sonido",
                Ajustes.liquid() ? Perfiles.nombreActual() : Sound.presetName(), SOUND);

        // Lo que suena: portada, título y artista, y a la derecha la salida de audio. · What is playing: cover, title and artist, and on the right the audio output.
        Library.Track t = p.current();
        if (t == null) t = p.lastSaved();
        float my = MINI_Y + MINI_H / 2;
        if (t == null) {
            Icons.draw(c, "wave", CAP_L + 24, my - 12, 24, ink(MINI));
            Look.text(Look.semibold, 16, ink(MINI));
            c.drawText(L.t("Nada sonando"), CAP_L + 62, my + 6, Look.text);
        } else {
            Library.Album a = Library.get().albumById.get(t.albumId);
            int as = 68;
            Bitmap art = ArtCache.get(a, as, 12, this);
            float ax = CAP_L + 18, ay = my - as / 2f;
            if (art != null) c.drawBitmap(art, ax, ay, Look.bmp);
            else ListScreen.drawArtPlaceholder(c, t.album, ax, ay, as, 12);
            float tx = ax + as + 16, tw = CAP_L + MINI_W - 60 - tx;
            Look.text(Look.semibold, 18, ink(MINI));
            Look.drawText(c, t.title, tx, my - 4, tw);
            Look.text(Look.medium, 15, ink2(MINI));
            Look.drawText(c, t.artist, tx, my + 18, tw);
            String out = p.salida();
            Icons.draw(c, out, CAP_L + MINI_W - 46, my - 11, 22, p.playing ? ink(MINI) : ink2(MINI));
        }
        c.restoreToCount(layer);
    }

    /** «dom 6 dic», en el idioma de la interfaz. · «dom 6 dic», in the UI language. */
    private static String date() {
        return new java.text.SimpleDateFormat("EEE d MMM", L.locale()).format(new java.util.Date());
    }

    private void drawGlassBox(Canvas c, float x, float y, float w, float h, float rad, boolean focused) {
        Paint pt = Look.fill;
        pt.setShader(null);
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(focused ? 0x4DFFFFFF : 0x1FFFFFFF);
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, rad, rad, pt);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(focused ? 2 : 1);
        pt.setColor(focused ? 0xF2FFFFFF : 0x33FFFFFF);
        c.drawRoundRect(r, rad, rad, pt);
    }

    private void drawCapsuleContent(Canvas c, float x, float y, float w, String icon, String title, String sub, int ctl) {
        // Como en la referencia: icono a la izquierda, sin divisor; título y estado. · As in the reference: icon on the left, no divider; title and state.
        float cy = y + CAP_H / 2;
        Icons.draw(c, icon, x + 20, cy - 12, 24, ink(ctl));
        Look.text(Look.semibold, 16, ink(ctl));
        Look.drawText(c, title, x + 58, cy - 3, w - 72);
        Look.text(Look.medium, 13, ink2(ctl));
        Look.drawText(c, sub, x + 58, cy + 16, w - 72);
    }
}

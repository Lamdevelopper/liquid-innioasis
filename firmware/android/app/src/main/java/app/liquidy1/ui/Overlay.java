package app.liquidy1.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.List;

import app.liquidy1.Prefs;
import app.liquidy1.nav.Screen.MenuItem;

/**
 * Capa por encima de las pantallas: aviso, letra del salto alfabético, barra
 * de pulsación mantenida, volumen, menú ⋯, asomo del Centro de control,
 * linterna y pantalla apagada.
 *
 * Movimiento (curvas de salida, entrar algo más rápido que salir):
 * - aviso: 180 ms de entrada bajando 6 px, 220 ms de salida;
 * - letra: brota con rebote (0,86 → 1) en 100 ms, sale en 300 ms; al cambiar,
 *   la letra nueva entra por el lado del giro en 140 ms;
 * - menú ⋯: crece de 0,96 a 1 desde la fila que lo abrió en 160 ms; se cierra en 120 ms;
 * - pantalla apagada: fundido a negro en 200 ms; al despertar, instantáneo.
 * Todo parte del valor actual y nada bloquea la rueda.
 *
 * Layer above the screens: toast, alphabetic-jump letter, long-press bar,
 * volume, ⋯ menu, Control Center peek, flashlight and screen off.
 *
 * Motion (exit curves, entering a bit faster than leaving):
 * - toast: 180 ms in, dropping 6 px, 220 ms out;
 * - letter: grows with a bounce (0.86 → 1) in 100 ms, leaves in 300 ms; on
 *   change, the new letter enters from the turn's side in 140 ms;
 * - ⋯ menu: grows from 0.96 to 1 from the row that opened it in 160 ms; closes
 *   in 120 ms;
 * - screen off: fade to black in 200 ms; on wake, instant.
 * Everything starts from the current value and nothing blocks the wheel.
 */
public final class Overlay extends View {
    private String toast, hold, letter;
    private final Anim toastA = new Anim(0), holdA = new Anim(0), letterA = new Anim(0), volumeA = new Anim(0);
    private final Anim menuA = new Anim(0), sleepA = new Anim(0), peekA = new Anim(0), lightA = new Anim(0);
    private int volume, volumeMax = 15;
    private final Anim volFill = new Anim(0), volEdge = new Anim(0);
    /** Barra de apagado (centro de 3 a 5 s): powerA = visible, powerFill = relleno. · Power-off bar (center 3 to 5 s): powerA = visible, powerFill = fill. */
    private final Anim powerA = new Anim(0), powerFill = new Anim(0);
    private boolean volEdgeHigh;           // el tope es el máximo (si no, el 0) · the end is max (otherwise 0)

    public List<MenuItem> menu;
    private List<MenuItem> menuShown;      // sigue dibujándose mientras el menú se cierra · keeps drawing while the menu closes
    public int menuSel;
    private float menuY;
    /** Lente del menú: y relativa a la primera fila (muelle 0,72 / 0,24 s). · Menu lens: y relative to the first row (spring 0.72 / 0.24 s). */
    private final Spring menuLens = new Spring(0, 0.72f, 0.24f);
    private boolean menuLensSnap = true;
    /** El volumen se hincha mientras cambia (muelle 0,6 / 0,3 s) y se asienta al soltar. · Volume swells while changing (spring 0.6 / 0.3 s) and settles on release. */
    private final Spring volPress = new Spring(0, 0.6f, 0.3f).precision(0.002f);
    private final Runnable volSettle = new Runnable() {
        @Override public void run() { volPress.to(0f); invalidate(); }
    };
    private final android.graphics.Paint sepPaint = new android.graphics.Paint();

    public boolean sleeping, light;
    private int peekSteps;
    private String peekText;
    private final RectF r = new RectF();

    public Overlay(Context c) {
        super(c);
        setWillNotDraw(false);
    }

    private final Runnable hideToast = new Runnable() {
        @Override public void run() { toastA.to(0, Motion.TOAST_OUT); invalidate(); }
    };
    private final Runnable hideLetter = new Runnable() {
        @Override public void run() { letterA.to(0, Motion.LETTER_OUT); invalidate(); }
    };
    private final Runnable hideVolume = new Runnable() {
        @Override public void run() { volumeA.to(0, Motion.VOLUME_OUT); invalidate(); }
    };

    // Pista de primer uso del Centro de control. · Control Center first-use hint.
    private final Anim hintA = new Anim(0);
    private final Anim letterSlide = new Anim(0);
    private String letterOld;
    private int letterDir;
    private final Runnable hideHint = new Runnable() {
        @Override public void run() { hintA.to(0, Motion.HINT_OUT); invalidate(); }
    };

    public void ccHint(boolean on) {
        removeCallbacks(hideHint);
        if (on) {
            hintA.to(1, Motion.HINT_IN, Ease.OUT);
            postDelayed(hideHint, 3000);
        } else {
            hintA.snap(0);
        }
        invalidate();
    }

    private void drawCcHint(Canvas c) {
        float a = hintA.get();
        if (a <= 0) return;
        int save = c.saveLayerAlpha(288, 0, 480, 52, (int) (a * 255), Canvas.ALL_SAVE_FLAG);
        if (!Prefs.reduced()) c.translate(0, (a - 1f) * 4f);
        Look.drawPanel(c, 300, 12, 166, 28, 14, 0.7f, false);
        Icons.draw(c, "up", 312, 19, 14, Look.CREAM);
        Look.text(Look.medium, 12, Look.CREAM);
        Look.text.setTextAlign(Paint.Align.LEFT);
        c.drawText(L.t("Gira tres muescas hacia arriba"), 332, 31, Look.text);
        c.restoreToCount(save);
    }

    public void toast(String s) {
        toast = s;
        toastA.to(1, Motion.TOAST_IN);
        removeCallbacks(hideToast);
        postDelayed(hideToast, 1600);
        invalidate();
    }

    public void letter(String s) { letter(s, 0); }

    /**
     * Burbuja de la letra. Brota con un leve rebote (0,86 → 1); si ya está a
     * la vista, la letra nueva entra por el lado del giro y la vieja sale por
     * el otro (140 ms), como un tambor bajo el vidrio.
     *
     * Letter bubble. Grows with a slight bounce (0.86 → 1); if already visible,
     * the new letter enters from the turn's side and the old one leaves through
     * the other (140 ms), like a drum under glass.
     */
    public void letter(String s, int dir) {
        boolean shown = letterA.get() > 0.5f && letter != null;
        if (shown && !s.equals(letter) && dir != 0 && !Prefs.reduced()) {
            letterOld = letter;
            letterDir = dir > 0 ? 1 : -1;
            letterSlide.snap(1);
            letterSlide.to(0, Motion.LETTER_SLIDE, Ease.OUT);
        } else if (!shown) {
            letterSlide.snap(0);           // brota desde lo que se ve, sin parpadeo · grows from what is visible, without flicker
        }
        letter = s;
        letterA.to(1, Motion.LETTER_IN, Ease.SPRING);
        removeCallbacks(hideLetter);
        postDelayed(hideLetter, 600);
        invalidate();
    }

    public void hold(String s) {
        if (s != null) { hold = s; holdA.to(1, Motion.LABEL); } else holdA.to(0, Motion.LABEL);
        invalidate();
    }

    public void volume(int v, int max) {
        volume = v;
        volumeMax = Math.max(1, max);
        // Oculta, la pista aparece ya en su valor; visible, sigue el paso desde lo que se ve. · Hidden, the track appears already at its value; visible, it follows the step from what is visible.
        if (volumeA.get() <= 0) volFill.snap(v / (float) volumeMax);
        else volFill.to(v / (float) volumeMax, Motion.VOL_FILL, Ease.OUT);
        volumeA.to(1, Motion.VOLUME_IN, Ease.OUT);
        volPress.to(1f);
        removeCallbacks(volSettle);
        postDelayed(volSettle, 350);
        removeCallbacks(hideVolume);
        postDelayed(hideVolume, 1200);
        invalidate();
    }

    private final Runnable volEdgeBack = new Runnable() {
        @Override public void run() { volEdge.to(0, Motion.VOL_EDGE_OUT); invalidate(); }
    };

    /** Paso contra el tope: la pista se estira 3 px hacia fuera y vuelve. · Step against the end: the track stretches 3 px outward and returns. */
    public void volumeEdge() {
        volEdgeHigh = volume >= volumeMax;
        volEdge.snap(0);
        volEdge.to(1, Motion.VOL_EDGE_IN, Ease.OUT);
        removeCallbacks(volEdgeBack);
        postDelayed(volEdgeBack, 90);
        volumeA.to(1, Motion.VOLUME_IN, Ease.OUT);
        removeCallbacks(hideVolume);
        postDelayed(hideVolume, 1200);
        invalidate();
    }

    public void openMenu(List<MenuItem> items, float originY) {
        menu = menuShown = items;
        menuSel = 0;                       // nunca empezar sobre un separador · never start on a separator
        while (menuSel < items.size() - 1 && items.get(menuSel).label == null) menuSel++;
        menuY = originY;
        menuLensSnap = true;
        menuA.snap(0);
        menuA.to(1, Motion.MENU_IN);
        invalidate();
    }

    public void closeMenu() {
        if (menu == null) return;
        menu = null;                       // la entrada deja de ir al menú al instante · input stops going to the menu instantly
        menuA.to(0, Motion.MENU_OUT);
        invalidate();
    }

    /** Mueve la selección del menú. Devuelve false si toca el tope. · Moves the menu selection. Returns false if it hits the end. */
    public boolean moveMenu(int dir) {
        if (menu == null || menu.isEmpty()) return false;
        int n = Math.max(0, Math.min(menu.size() - 1, menuSel + dir));
        // La rueda salta la línea separadora (label == null). · The wheel skips the separator line (label == null).
        int step = dir > 0 ? 1 : -1;
        while (n >= 0 && n < menu.size() && menu.get(n).label == null) n += step;
        if (n < 0 || n >= menu.size()) n = menuSel;
        if (n == menuSel) return false;
        menuSel = n;
        invalidate();
        return true;
    }

    /**
     * Centro mantenido más de 2 s: la barra se llena en `ms` (hasta los 5 s).
     * Al soltar (on = false), el relleno vuelve atrás desde donde estaba.
     *
     * Center held more than 2 s: the bar fills in `ms` (up to 5 s). On release
     * (on = false), the fill goes back from where it was.
     */
    public void power(boolean on, long ms) {
        if (on) {
            powerFill.snap(0);
            powerFill.to(1, ms, Anim.LINEAR);
            powerA.to(1, Motion.LABEL);
        } else {
            powerFill.to(0, Motion.POWER_BACK, Ease.OUT);
            powerA.to(0, Motion.POWER_BACK, Ease.OUT);
        }
        invalidate();
    }

    public void setSleeping(boolean on) {
        sleeping = on;
        if (on) sleepA.to(1, Motion.SLEEP_FADE); else sleepA.snap(0);   // despertar no espera · waking does not wait
        invalidate();
    }

    public void setLight(boolean on) {
        light = on;
        if (on) lightA.to(1, Motion.LIGHT_IN); else lightA.snap(0);
        invalidate();
    }

    /** Asomo del Centro de control: crece con cada muesca hacia arriba (0 = oculto). · Control Center peek: grows with each notch up (0 = hidden). */
    public void peek(int steps, String text) {
        peekSteps = steps;
        if (text != null) peekText = text;
        peekA.to(steps, Motion.PEEK);
        invalidate();
    }

    /** Cualquier tecla: todo a su estado final. · Any key: everything to its final state. */

    // --- Carga (al conectar el cable) · Charging (on cable connect) -----------------
    // Como en iOS: el fondo se difumina, el anillo se materializa (0,82 → 1 con
    // un muelle suave), el arco verde barre hasta el % en 900 ms y el rayo brota
    // con rebote 120 ms después. Se queda 2,6 s y se va por el mismo camino.
    // Cualquier botón la cierra (LiquidActivity se traga esa pulsación).
    //
    // As in iOS: the background blurs, the ring materializes (0.82 → 1 with a soft
    // spring), the green arc sweeps to the % in 900 ms and the bolt grows with a
    // bounce 120 ms later. It stays 2.6 s and leaves the same way. Any button
    // closes it (LiquidActivity swallows that press).
    private final Anim chargeA = new Anim(0), chargeArc = new Anim(0);
    private final Spring chargeRing = new Spring(0, 0.72f, 0.42f).precision(0.002f);
    private final Spring chargeBolt = new Spring(0, 0.5f, 0.36f).precision(0.002f);
    private boolean charge;
    private int chargePct;
    private final Paint chargeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF chargeOval = new RectF();
    private final Runnable boltIn = new Runnable() {
        @Override public void run() { chargeBolt.to(1f); invalidate(); }
    };
    private final Runnable chargeOut = new Runnable() {
        @Override public void run() { hideCharge(); }
    };

    public void charge(int pct) {
        charge = true;
        chargePct = pct;
        chargeA.to(1, Motion.CHARGE_IN, Ease.OUT);
        chargeArc.snap(0);
        chargeArc.to(Math.max(0.02f, pct / 100f), Motion.CHARGE_ARC, Ease.OUT);
        chargeRing.snap(0.82f);
        chargeRing.to(1f);
        chargeBolt.snap(0f);
        removeCallbacks(boltIn);
        removeCallbacks(chargeOut);
        postDelayed(boltIn, 120);
        postDelayed(chargeOut, 2600);
        invalidate();
    }

    public boolean chargeShowing() { return charge; }

    public void hideCharge() {
        if (!charge) return;
        charge = false;
        removeCallbacks(boltIn);
        removeCallbacks(chargeOut);
        chargeA.to(0, Motion.CHARGE_OUT, Ease.OUT);
        chargeRing.to(0.94f);
        invalidate();
    }

    private void drawCharge(Canvas c, float a) {
        int al = (int) (a * 255);
        // Fondo difuminado y atenuado, como la pantalla de carga de iOS. · Blurred and dimmed background, like the iOS charging screen.
        chargeP.setShader(null);
        chargeP.setStyle(Paint.Style.FILL);
        chargeP.setAlpha(al);
        c.drawBitmap(Look.blurredWallpaper(), 0, 0, chargeP);
        c.drawColor(((int) (a * 0x66)) << 24);

        float cx = 240, cy = 158, rad = 76;
        c.save();
        float s = chargeRing.get();
        c.scale(s, s, cx, cy);
        chargeOval.set(cx - rad, cy - rad, cx + rad, cy + rad);
        chargeP.setStyle(Paint.Style.STROKE);
        chargeP.setStrokeWidth(13);
        chargeP.setStrokeCap(Paint.Cap.ROUND);
        chargeP.setColor(0x47FFFFFF);
        chargeP.setAlpha((int) (a * 0x47));
        c.drawCircle(cx, cy, rad, chargeP);
        chargeP.setColor(Look.CHARGE_GREEN);
        chargeP.setAlpha(al);
        c.drawArc(chargeOval, -90, 360f * chargeArc.get(), false, chargeP);
        // Rayo. · Bolt.
        float b = chargeBolt.get();
        if (b > 0.01f) {
            c.save();
            c.scale(b, b, cx, cy);
            chargeP.setStyle(Paint.Style.FILL);
            Look.drawBolt(c, cx - 24, cy - 33, 48, 66, chargeP);
            c.restore();
        }
        c.restore();
        chargeP.setStrokeCap(Paint.Cap.BUTT);

        String label = chargePct >= 100 ? (L.english() ? "Fully Charged" : "Carga completa")
                : L.english() ? chargePct + "% Charged" : chargePct + " % cargado";
        Look.text(Look.medium, 18, Look.CREAM);
        Look.text.setAlpha(al);
        Look.drawTextCentered(c, label, 240, 276, 400);
        Look.text.setAlpha(255);
    }

    public void finishAnimations() {
        menuA.finish();
        peekA.finish();
    }

    @Override protected void onDraw(Canvas c) {
        boolean anim = false;
        float sl = sleepA.get();
        anim |= sleepA.running();
        if (sl >= 1f) {
            c.drawColor(0xFF000000);
            drawHold(c);
            float pa = powerA.get();
            if (pa > 0) drawPower(c, pa);
            if (holdA.running() || powerA.running() || (pa > 0 && powerFill.running())) postInvalidateOnAnimation();
            return;
        }
        float lt = lightA.get();
        if (lt > 0) {
            c.drawColor(((int) (lt * 255) << 24) | 0xFFFFFF);
            if (lt >= 1f) {
                Look.text(Look.medium, 13, 0x99000000);
                Look.drawTextCentered(c, "Linterna · cualquier botón la apaga", 240, 340, 440);
                return;
            }
            anim = true;
        }

        float m = menuA.get();
        if (m > 0 && menuShown != null) drawMenu(c, m);
        else if (m == 0) menuShown = null;
        anim |= menuA.running();

        float pk = peekA.get();
        if (pk > 0.01f) drawPeek(c, pk);
        anim |= peekA.running();

        float la = letterA.get();
        if (la > 0 && letter != null) drawLetter(c, la);
        anim |= letterA.running() || letterSlide.running();

        float va = volumeA.get();
        if (va > 0) drawVolume(c, va);
        anim |= volumeA.running() || (va > 0 && (volFill.running() || volEdge.running()));

        drawHold(c);
        anim |= holdA.running();

        float ta = toastA.get();
        if (ta > 0 && toast != null) {
            c.save();
            if (!Prefs.reduced()) c.translate(0, (ta - 1f) * 6f);
            drawPill(c, toast, 28, 13, ta);
            c.restore();
        }
        anim |= toastA.running();

        drawCcHint(c);
        anim |= hintA.running();

        float ca = chargeA.get();
        if (ca > 0) drawCharge(c, ca);
        anim |= chargeA.running() || (ca > 0 && (chargeArc.running() || chargeRing.running() || chargeBolt.running()));

        if (sl > 0) c.drawColor(((int) (sl * 255)) << 24);
        float pa = powerA.get();               // por encima del fundido a negro · above the fade to black
        if (pa > 0) drawPower(c, pa);
        anim |= powerA.running() || (pa > 0 && powerFill.running());
        Look.text.setTextAlign(Paint.Align.LEFT);
        if (anim) postInvalidateOnAnimation();
    }

    private void drawLetter(Canvas c, float la) {
        int save = c.saveLayerAlpha(180, 120, 300, 240, (int) (Math.min(1f, la) * 255), Canvas.ALL_SAVE_FLAG);
        if (!Prefs.reduced()) {            // la escala sigue el rebote; el fundido no pasa de 1 · the scale follows the bounce; the fade does not exceed 1
            float sc = 0.86f + 0.14f * la;
            c.scale(sc, sc, 240, 180);
        }
        Look.drawPanel(c, 192, 132, 96, 96, 26, 0.6f, false);
        Look.text(Look.semibold, 54, Look.CREAM).setTextAlign(Paint.Align.CENTER);
        float sl = letterSlide.get();
        if (sl > 0 && letterOld != null) {
            c.save();
            c.clipRect(196, 136, 284, 224);
            int a = Look.text.getAlpha();
            Look.text.setAlpha((int) (a * sl));
            c.drawText(letterOld, 240, 200 - letterDir * 40 * (1 - sl), Look.text);
            Look.text.setAlpha((int) (a * (1 - sl)));
            c.drawText(letter, 240, 200 + letterDir * 40 * sl, Look.text);
            Look.text.setAlpha(a);
            c.restore();
        } else {
            c.drawText(letter, 240, 200, Look.text);
        }
        Look.text.setTextAlign(Paint.Align.LEFT);
        c.restoreToCount(save);
    }

    private void drawHold(Canvas c) {
        float ha = holdA.get();
        if (ha > 0 && hold != null) drawPill(c, hold, 330, 13, ha);
    }

    /**
     * Cápsula de vidrio claro arriba a la derecha (288…466 × 40…84), junto al
     * indicador de estado: brota desde su esquina (466, 40) al entrar, la pista
     * sigue cada paso y se estira en el tope. «Menos movimiento»: solo fundido.
     *
     * Clear glass pill at the top right (288…466 × 40…84), next to the status
     * indicator: grows from its corner (466, 40) on entry, the track follows each
     * step and stretches at the end. «Menos movimiento»: fade only.
     */
    private void drawVolume(Canvas c, float a) {
        boolean reduced = Prefs.reduced();
        boolean light = Look.lightGlass();
        int ink = light ? Look.INK : Look.CREAM;
        int save = c.saveLayerAlpha(260, 20, 480, 104, (int) (a * 255), Canvas.ALL_SAVE_FLAG);
        if (!reduced) {
            // Entra y sale por el mismo camino desde su esquina; mientras cambia, se hincha. · Enters and leaves the same way from its corner; while changing, it swells.
            float s = (0.94f + 0.06f * a) * (1f + 0.05f * volPress.get());
            c.scale(s, s, 466, 40);
        }
        float stretch = reduced ? 0 : volEdge.get() * 4f;
        float x0 = 288 - (volEdgeHigh ? 0 : stretch), x1 = 466 + (volEdgeHigh ? stretch : 0);
        // Vidrio transparente (sin tinte de color): lo de detrás se ve tal cual, con
        // un velo oscuro muy leve para leer, y canto, espesor y brillo de la lente.
        //
        // Clear glass (no color tint): what is behind shows as-is, with a very light
        // dark veil to read, plus edge, thickness and lens shine.
        Paint dim = Look.fill;
        dim.setShader(null);
        dim.setStyle(Paint.Style.FILL);
        dim.setColor(light ? 0x14000000 : 0x2E000000);
        r.set(x0, 40, x1, 84);
        c.drawRoundRect(r, 22, 22, dim);
        Look.drawLiquidLens(c, null, 0, 0, x0, 40, x1 - x0, 44, 22, light, 0f, volPress.get(), light ? 0x33 : 0x14);
        // Pista hundida dentro de la cápsula y relleno blanco que la llena como un líquido. · Sunken track inside the pill and white fill that fills it like a liquid.
        float tl = x0 + 6, tr = x1 - 6, tt = 46, tb = 78, tw = tr - tl;
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(light ? 0x38000000 : 0x24FFFFFF);       // claro: pista oscura, el blanco destaca · light: dark track, the white stands out
        r.set(tl, tt, tr, tb);
        c.drawRoundRect(r, 16, 16, p);
        float f = Math.max(0f, Math.min(1f, volFill.get()));
        float fr = tl;
        if (f > 0) {
            fr = tl + Math.max(32f, tw * f);           // empieza como un círculo, como en iOS · starts as a circle, as in iOS
            p.setColor(0xF2FFFFFF);
            r.set(tl, tt, fr, tb);
            c.drawRoundRect(r, 16, 16, p);
            // Menisco: brillo en el borde de avance del líquido. · Meniscus: shine at the liquid's leading edge.
            p.setColor(0x66FFFFFF);
            r.set(fr - 3, tt + 4, fr - 1, tb - 4);
            c.drawRoundRect(r, 1, 1, p);
        }
        String icon = volume <= 0 ? "speaker-off" : volume * 2 <= volumeMax ? "speaker-1" : "speaker-2";
        Icons.draw(c, icon, tl + 8, 52, 20, fr > tl + 30 ? Look.INK : ink);
        Look.text(Look.semibold, 13, fr > tr - 24 ? Look.INK : ink).setTextAlign(Paint.Align.RIGHT);
        c.drawText(String.valueOf(volume), tr - 12, 67, Look.text);   // solo el nivel, sin «/13» · only the level, without «/13»
        Look.text.setTextAlign(Paint.Align.LEFT);
        c.restoreToCount(save);
        if (volPress.running()) postInvalidateOnAnimation();
    }

    /**
     * «Mantén para apagar»: cápsula de vidrio claro (como la del volumen),
     * centrada, con el relleno crema avanzando y su filo especular.
     *
     * «Mantén para apagar»: clear glass pill (like the volume one), centered,
     * with the cream fill advancing and its specular edge.
     */
    private void drawPower(Canvas c, float a) {
        int save = c.saveLayerAlpha(100, 120, 380, 240, (int) (Math.min(1f, a) * 255), Canvas.ALL_SAVE_FLAG);
        Look.text(Look.medium, 15, Look.CREAM);
        Look.drawTextCentered(c, "Mantén para apagar", 240, 160, 260);
        Look.drawCapsuleGlass(c, 140, 176, 200, 28, false);
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        r.set(150, 186, 330, 194);
        c.drawRoundRect(r, 4, 4, p);
        float f = Math.max(0f, Math.min(1f, powerFill.get()));
        if (f > 0) {
            float right = 150 + 180 * f;
            p.setColor(Look.CREAM);
            r.set(150, 186, Math.max(158, right), 194);
            c.drawRoundRect(r, 4, 4, p);
            p.setColor(0xCCFFFFFF);                  // filo especular en la mitad de arriba · specular edge on the upper half
            r.set(152, 186.5f, Math.max(156, right - 2), 188);
            c.drawRoundRect(r, 1, 1, p);
        }
        c.restoreToCount(save);
    }

    /** Píldora de texto centrada; y = línea base. · Centered text pill; y = baseline. */
    private void drawPill(Canvas c, String s, float y, float size, float alpha) {
        s = L.t(s);                        // el ancho se mide con el texto ya traducido · the width is measured with the text already translated
        Look.text(Look.medium, size, Look.CREAM);
        float w = Math.min(440, Look.text.measureText(s) + 32);
        int save = c.saveLayerAlpha(240 - w / 2 - 12, y - 34, 240 + w / 2 + 12, y + 22, (int) (alpha * 255), Canvas.ALL_SAVE_FLAG);
        Look.drawPanel(c, 240 - w / 2, y - 22, (int) w, 32, 16, 0.78f, false);
        Look.text(Look.medium, size, Look.CREAM);
        Look.drawTextCentered(c, s, 240, y - 1, w - 24);
        c.restoreToCount(save);
    }

    /** Asomo arriba: «Sigue girando…». Crece 14 px por muesca. · Peek at the top: «Sigue girando…». Grows 14 px per notch. */
    private void drawPeek(Canvas c, float steps) {
        float h = 8 + steps * 14;
        int save = c.saveLayerAlpha(0, 0, 480, h + 12, (int) (Math.min(1f, steps) * 255), Canvas.ALL_SAVE_FLAG);
        Look.drawPanel(c, 3, -20, 474, (int) (h + 20), 18, 0.72f, false);
        if (h > 26 && peekText != null) {
            Look.text(Look.medium, 13, Look.CREAM);
            Icons.draw(c, "chev", 128, h - 21, 12, Look.CREAM_2);
            Look.drawTextCentered(c, peekText, 248, h - 10, 300);
        }
        c.restoreToCount(save);
    }

    private void drawMenu(Canvas c, float t) {
        List<MenuItem> items = menuShown;
        int n = items.size(), seps = 0;
        for (MenuItem it : items) if (it.label == null) seps++;
        int h = (n - seps) * 40 + seps * 13 + 12, w = 250;
        float y = Math.max(8, Math.min(360 - h - 8, menuY - h / 2f));
        float x = 240 - w / 2f;
        c.drawColor(((int) (t * 0x59)) << 24);
        // Crece desde la altura de la fila que lo abrió, no desde el centro. · Grows from the height of the row that opened it, not from the center.
        float s = Prefs.reduced() ? 1f : 0.96f + 0.04f * t;
        int save = c.saveLayerAlpha(x - 18, y - 18, x + w + 18, y + h + 18, (int) (t * 255), Canvas.ALL_SAVE_FLAG);
        c.scale(s, s, 240, Math.max(y, Math.min(y + h, menuY)));
        // Vidrio horneado (refracción real en el canto); mientras se hornea, el panel de siempre. · Baked glass (real refraction at the edge); while baking, the usual panel.
        Bitmap sheet = GlassBake.sheetAsync(x, 180 - h / 2f, w, h, 24, 0x9414181F, 0.35f, this);
        float bx = x - GlassBake.SHEET_PAD, by = y - GlassBake.SHEET_PAD;
        if (sheet != null) c.drawBitmap(sheet, bx, by, null);
        else Look.drawPanel(c, x, y, w, h, 24, 0.86f, false);
        // Lente: la gota de las listas, sobre un muelle, refractando la hoja. · Lens: the lists' drop, on a spring, refracting the sheet.
        float target = 0, ry = y + 6;
        for (int i = 0; i < n; i++) {
            if (i == menuSel) { target = ry - y; break; }
            ry += items.get(i).label == null ? 13 : 40;
        }
        if (menuLensSnap || Prefs.reduced()) { menuLens.snap(target); menuLensSnap = false; }
        else if (menuLens.target() != target) menuLens.to(target);
        if (menuSel >= 0 && menuSel < n) {
            float ly = y + menuLens.get() - 1 + (40 - Look.ROW_H) / 2f, v = menuLens.velocity();
            float stretch = Math.min(10f, Math.abs(v) * 0.012f);
            if (sheet != null) {
                Look.drawLiquidLens(c, sheet, bx, by, x + 5 + stretch * 0.45f,
                        ly - stretch / 2f + Math.signum(v) * stretch * 0.35f, w - 10 - stretch * 0.9f,
                        Look.ROW_H + stretch, -1, false, v, 0f, -1);
            } else {
                Look.drawLens(c, x + 5, ly, w - 10, false, false);
            }
            if (menuLens.running()) postInvalidateOnAnimation();
        }
        ry = y + 6;
        for (int i = 0; i < n; i++, ry += 40) {
            MenuItem it = items.get(i);
            if (it.label == null) {        // separador: línea de 1 px, blanco 15 %, 6 px de margen · separator: 1 px line, white 15%, 6 px margin
                sepPaint.setColor(0x26FFFFFF);
                c.drawRect(x + 16, ry + 6, x + w - 16, ry + 7, sepPaint);
                ry += 13 - 40;
                continue;
            }
            Icons.draw(c, it.icon, x + 20, ry + 11, 18, Look.CREAM);
            Look.text(i == menuSel ? Look.semibold : Look.medium, 16, Look.CREAM);
            Look.drawText(c, it.label, x + 50, ry + 26, w - 66);
        }
        c.restoreToCount(save);
    }
}

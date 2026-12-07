package app.liquidy1.input;

import android.os.Handler;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;

import app.liquidy1.Prefs;

/**
 * Traduce las teclas del Y1 a los botones de Liquid Y1, con pulsación corta,
 * larga (400 ms) y los umbrales del centro. Es el mismo mapa que el simulador.
 *
 * El firmware cambia de keylayout según el launcher (Stock.kl o Rockbox.kl):
 * la misma muesca de la rueda llega como DPAD_LEFT/RIGHT o como
 * MEDIA_PLAY/PAUSE, y el volumen como VOLUME_* o como DPAD_UP/DOWN. Por eso,
 * si la tecla viene del teclado interno («mtk-kpd»), se traduce por escáner
 * físico, que no cambia. Lo demás (mandos, emulador) va por código de tecla.
 *
 * Translates Y1 keys into Liquid Y1 buttons, with short press, long press (400 ms)
 * and the center thresholds. Same map as the simulator.
 *
 * The firmware changes keylayout depending on the launcher (Stock.kl or
 * Rockbox.kl): the same wheel notch arrives as DPAD_LEFT/RIGHT or as
 * MEDIA_PLAY/PAUSE, and volume as VOLUME_* or as DPAD_UP/DOWN. So, if the key
 * comes from the internal keypad («mtk-kpd»), it is translated by physical
 * scancode, which does not change. The rest (controllers, emulator) goes by key
 * code.
 */
public final class KeyRouter {

    public static final int NONE = 0, CENTER = 1, BACK = 2, PREV = 3, NEXT = 4, PLAY = 5;
    public static final int WHEEL_UP = 10, WHEEL_DOWN = 11, VOL_UP = 12, VOL_DOWN = 13;
    public static final String[] NAMES = {"—", "Centro", "Atrás", "Anterior", "Siguiente", "Play/Pausa"};

    public static String meaning(int k) {
        switch (k) {
            case WHEEL_UP: return "Rueda ↑";
            case WHEEL_DOWN: return "Rueda ↓";
            case VOL_UP: return "Volumen +";
            case VOL_DOWN: return "Volumen −";
        }
        return k >= 0 && k < NAMES.length ? NAMES[k] : "—";
    }

    public static final long HOLD_MS = 400;
    public static final long SCREEN_OFF_MS = 2000;   // apagar la pantalla (antes 3 s) · turn the screen off (was 3 s)
    /** Centro mantenido 5 s: apaga el Y1 (la barra se llena de los 3 a los 5 s). · Center held 5 s: turns the Y1 off (the bar fills from 3 to 5 s). */
    public static final long POWER_OFF_MS = 5000;
    /** ↩ mantenido estos segundos: cambia entre Liquid y el launcher de serie. · ↩ held this many seconds: switches between Liquid and the stock launcher. */
    public static final int SWITCH_S = 5;

    public interface Listener {
        /** Un paso de la rueda. dir: +1 abajo, −1 arriba. speed: pasos en los últimos 260 ms. · One wheel step. dir: +1 down, −1 up. speed: steps in the last 260 ms. */
        void onWheel(int dir, int speed);
        void onPress(int btn);
        /** Se cumple la pulsación larga (400 ms) con el botón aún pulsado. · The long press (400 ms) is reached with the button still held. */
        void onHold(int btn);
        /** Centro mantenido SCREEN_OFF_MS (2 s): apagar la pantalla. · Center held SCREEN_OFF_MS (2 s): turn the screen off. */
        void onCenterLong3s();
        /** Centro mantenido 5 s: apagar el aparato. · Center held 5 s: turn the device off. */
        void onCenterLong5s();
        /** ↩ sigue mantenido: segundos que lleva (2…5). A los 5 s, cambio de launcher. · ↩ still held: seconds so far (2…5). At 5 s, launcher switch. */
        void onBackStillHeld(int seconds);
        void onRelease(int btn, boolean wasHold, long heldMs);
        /** Volumen lateral (en el layout de Rockbox llega como DPAD_UP/DOWN). · Side volume (in the Rockbox layout it arrives as DPAD_UP/DOWN). */
        void onVolume(int dir);
    }

    /** Para «Prueba de botones»: ve todo antes de traducir. · For «Prueba de botones»: sees everything before translation. */
    public interface RawSpy {
        void onRaw(KeyEvent e, String meaning);
    }

    private final Handler h = new Handler();
    private final Listener l;
    private RawSpy spy;
    private final long[] steps = new long[16];
    private int stepCount = 0;

    private int heldBtn = NONE;
    private long heldAt;
    private boolean heldLong;
    private final Runnable holdTimer = new Runnable() {
        @Override public void run() {
            heldLong = true;
            l.onHold(heldBtn);
        }
    };
    private final Runnable offTimer = new Runnable() {
        @Override public void run() { if (heldBtn == CENTER) l.onCenterLong3s(); }
    };
    private final Runnable powerTimer = new Runnable() {
        @Override public void run() { if (heldBtn == CENTER) l.onCenterLong5s(); }
    };

    private final Runnable backTimer = new Runnable() {
        @Override public void run() {
            if (heldBtn != BACK) return;
            int s = (int) ((SystemClock.uptimeMillis() - heldAt + 100) / 1000);
            l.onBackStillHeld(s);
            if (s < SWITCH_S) h.postDelayed(this, 1000);
        }
    };

    public KeyRouter(Listener l) { this.l = l; }

    public void setSpy(RawSpy s) { spy = s; }

    /** Devuelve true si la tecla es nuestra. · Returns true if the key is ours. */
    public boolean dispatch(KeyEvent e) {
        int k = classify(e);
        if (spy != null && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) spy.onRaw(e, meaning(k));
        if (k == VOL_UP || k == VOL_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) l.onVolume(k == VOL_UP ? 1 : -1);
            return true;
        }
        int wheel = k == WHEEL_UP ? -1 : k == WHEEL_DOWN ? 1 : 0;
        int btn = wheel != 0 ? NONE : k;
        if (wheel != 0) {
            // La rueda manda un DOWN por muesca; el UP no cuenta. · The wheel sends one DOWN per notch; UP does not count.
            if (e.getAction() == KeyEvent.ACTION_DOWN) l.onWheel(Prefs.wheelInvert() ? -wheel : wheel, speed());
            return true;
        }
        if (btn == NONE) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() > 0 || heldBtn == btn) return true;   // repetición automática · auto-repeat
            if (heldBtn != NONE) cancelHold();
            heldBtn = btn;
            heldAt = SystemClock.uptimeMillis();
            heldLong = false;
            h.postDelayed(holdTimer, HOLD_MS);
            if (btn == CENTER) {
                h.postDelayed(offTimer, SCREEN_OFF_MS);
                h.postDelayed(powerTimer, POWER_OFF_MS);
            }
            if (btn == BACK) h.postDelayed(backTimer, 2000);
            l.onPress(btn);
        } else if (e.getAction() == KeyEvent.ACTION_UP) {
            if (heldBtn != btn) return true;
            long ms = SystemClock.uptimeMillis() - heldAt;
            boolean wasLong = heldLong;
            cancelHold();
            l.onRelease(btn, wasLong, ms);
        }
        return true;
    }

    public boolean isHeld(int btn) { return heldBtn == btn; }

    /** Olvida el botón mantenido (la ventana perdió el foco antes de soltarlo). · Forgets the held button (the window lost focus before it was released). */
    public void reset() { cancelHold(); }

    private void cancelHold() {
        h.removeCallbacks(holdTimer);
        h.removeCallbacks(offTimer);
        h.removeCallbacks(powerTimer);
        h.removeCallbacks(backTimer);
        heldBtn = NONE;
    }

    private int speed() {
        long now = SystemClock.uptimeMillis();
        steps[stepCount % steps.length] = now;
        stepCount++;
        int n = 0;
        for (int i = 0; i < Math.min(stepCount, steps.length); i++) if (now - steps[i] < 260) n++;
        return n;
    }

    public static boolean fromKeypad(KeyEvent e) {
        InputDevice d = e.getDevice();
        if (d == null || d.getName() == null) return false;
        String name = d.getName().toLowerCase();
        // «mtk-kpd», «mtk-tpd» y «mtk-tpd-kpd»: los tres son controles del propio Y1. · «mtk-kpd», «mtk-tpd» and «mtk-tpd-kpd»: all three are Y1's own controls.
        return name.startsWith("mtk-") || name.contains("keypad");
    }

    /** Escáner físico del teclado del Y1 → botón. Sacado de Stock.kl y Rockbox.kl. · Y1 keypad physical scancode → button. Taken from Stock.kl and Rockbox.kl. */
    private static int byScanCode(int scan) {
        switch (scan) {
            // Medido en un Y1 tipo A: la rueda, ↩ y ⏯ llegan por «mtk-tpd»; el centro, por «mtk-kpd». · Measured on a type-A Y1: the wheel, ↩ and ⏯ arrive through «mtk-tpd»; the center, through «mtk-kpd».
            case 103: return WHEEL_UP;      // Stock: DPAD_LEFT · Rockbox: MEDIA_PLAY
            case 108: return WHEEL_DOWN;    // Stock: DPAD_RIGHT · Rockbox: MEDIA_PAUSE
            case 105: return PREV;          // MEDIA_PREVIOUS
            case 106: return NEXT;          // MEDIA_NEXT
            case 158: return BACK;
            case 232: return CENTER;        // ENTER
            case 114: return VOL_DOWN;      // Stock: VOLUME_DOWN · Rockbox: DPAD_UP
            case 115: return VOL_UP;        // Stock: VOLUME_UP · Rockbox: DPAD_DOWN
            case 164: return PLAY;          // MEDIA_PLAY_PAUSE (mtk-tpd)
            case 102:                       // MOVE_HOME
            case 107:                       // MOVE_END
            case 139:                       // MENU: por si ⏯ llega por mtk-kpd · MENU: in case ⏯ arrives through mtk-kpd
                return PLAY;
        }
        return NONE;
    }

    /** Traduce una tecla a botón, rueda o volumen. Público para el receptor multimedia. · Translates a key to button, wheel or volume. Public for the media receiver. */
    public static int classify(KeyEvent e) {
        if (fromKeypad(e)) {
            int k = byScanCode(e.getScanCode());
            if (k != NONE) return k;
        }
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_UP:
                return WHEEL_UP;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return WHEEL_DOWN;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return CENTER;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_DEL:
                return BACK;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                return PREV;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                return NEXT;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                return PLAY;
        }
        return NONE;   // volumen de otros dispositivos: lo gestiona el sistema · other devices' volume: managed by the system
    }
}

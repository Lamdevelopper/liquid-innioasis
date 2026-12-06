package app.liquidy1.ui;

import android.animation.TimeInterpolator;
import android.os.SystemClock;

import app.liquidy1.Prefs;

/**
 * Un valor animado que se dibuja en onDraw (sin objetos por cuadro).
 * Interrumpible: cada nuevo destino parte del valor que se ve en pantalla,
 * no del destino anterior, así que no hay saltos. Con «Menos movimiento»
 * las duraciones se acortan a 120 ms (solo fundidos).
 */
public final class Anim {
    public static final TimeInterpolator LINEAR = new TimeInterpolator() {
        @Override public float getInterpolation(float t) { return t; }
    };

    private float from, to;
    private long start, dur;
    private TimeInterpolator ease = Ease.OUT;

    public Anim(float value) { from = to = value; }

    /** Va hacia `target` en `ms`, desde el valor actual. */
    public void to(float target, long ms, TimeInterpolator e) {
        if (target == to && !running()) return;
        float cur = get();
        from = cur;
        to = target;
        start = SystemClock.uptimeMillis();
        dur = Prefs.reduced() ? Math.min(ms, Motion.REDUCED) : ms;
        ease = e;
    }

    public void to(float target, long ms) { to(target, ms, Ease.OUT); }

    /** Salta al valor sin animar. */
    public void snap(float v) { from = to = v; dur = 0; }

    /** Termina ya (cualquier tecla). */
    public void finish() { snap(to); }

    public float target() { return to; }

    public boolean running() { return dur > 0 && SystemClock.uptimeMillis() - start < dur; }

    public float get() {
        if (dur <= 0) return to;
        float t = (SystemClock.uptimeMillis() - start) / (float) dur;
        if (t >= 1f) return to;
        return from + (to - from) * ease.getInterpolation(Math.max(0f, t));
    }
}

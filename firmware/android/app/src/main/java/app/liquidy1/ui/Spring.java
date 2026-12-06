package app.liquidy1.ui;

import android.os.SystemClock;

import app.liquidy1.Prefs;

/**
 * Muelle con los dos parámetros de Apple: amortiguación (1 = sin rebote,
 * menos de 1 rebota) y respuesta (s, lo rápido que llega; no es una duración).
 * Interrumpible: un destino nuevo conserva la posición y la velocidad que se
 * ven en pantalla, así que nunca hay saltos ni frenazos en seco.
 * Se integra en get() con pasos de ≤ 4 ms: sin hilos ni objetos por cuadro.
 *
 * Spring with Apple's two parameters: damping (1 = no bounce, below 1 bounces)
 * and response (s, how fast it arrives; it is not a duration). Interruptible: a
 * new target keeps the position and velocity visible on screen, so there are
 * never jumps or hard stops. Integrated in get() with steps ≤ 4 ms: no threads,
 * no per-frame objects.
 */
public final class Spring {
    private float x, v, target;
    private float k, c;               // rigidez y fricción con masa 1 · stiffness and friction with mass 1
    private long last;
    private boolean moving;
    private float eps = 0.05f;        // reposo: 0,05 px por defecto · rest: 0.05 px by default

    public Spring(float value, float damping, float response) {
        x = target = value;
        tune(damping, response);
    }

    public void tune(float damping, float response) {
        float w = (float) (2 * Math.PI / response);
        k = w * w;
        c = 2 * damping * w;
    }

    /** Hacia `t` desde lo que se ve ahora. Con «Menos movimiento» llega de golpe. · Toward `t` from what is visible now. With «Menos movimiento» it arrives instantly. */
    public void to(float t) {
        if (Prefs.reduced()) { snap(t); return; }
        if (t == target && moving) return;
        step();
        target = t;
        if (!moving) { moving = true; last = SystemClock.uptimeMillis(); }
    }

    /** Empujón: suma velocidad (px/s) sin cambiar el destino. · Kick: adds velocity (px/s) without changing the target. */
    public void kick(float velocity) {
        if (Prefs.reduced()) return;
        step();
        v += velocity;
        if (!moving) { moving = true; last = SystemClock.uptimeMillis(); }
    }

    /** Margen de reposo, para muelles de 0…1 (por defecto 0,05, pensado en px). · Rest margin, for 0…1 springs (default 0.05, meant for px). */
    public Spring precision(float e) { eps = e; return this; }

    public void snap(float t) { x = target = t; v = 0; moving = false; }

    public float target() { return target; }

    public boolean running() { step(); return moving; }

    public float get() { step(); return x; }

    /** Velocidad actual en unidades por segundo. · Current velocity in units per second. */
    public float velocity() { step(); return v; }

    private void step() {
        if (!moving) return;
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.064f, (now - last) / 1000f);   // tras una pausa larga, no explota · after a long pause, it does not blow up
        last = now;
        while (dt > 0) {
            float h = Math.min(dt, 0.004f);
            float a = -k * (x - target) - c * v;
            v += a * h;                                         // Euler semiimplícito: estable · semi-implicit Euler: stable
            x += v * h;
            dt -= h;
        }
        if (Math.abs(x - target) < eps && Math.abs(v) < eps * 40f) { x = target; v = 0; moving = false; }
    }
}

package app.liquidy1.ui;

import android.animation.TimeInterpolator;

/**
 * Curva Bézier cúbica como interpolador: API 17 no tiene PathInterpolator.
 * DRAWER (0.32, 0.72, 0, 1) para la ida y vuelta; OUT (0.23, 1, 0.32, 1) para niveles.
 *
 * Cubic Bézier curve as interpolator: API 17 has no PathInterpolator. DRAWER
 * (0.32, 0.72, 0, 1) for back and forth; OUT (0.23, 1, 0.32, 1) for levels.
 */
public final class Ease implements TimeInterpolator {
    public static final Ease DRAWER = new Ease(0.32f, 0.72f, 0f, 1f);
    public static final Ease OUT = new Ease(0.23f, 1f, 0.32f, 1f);
    /** Salida con un leve rebote (pasa ~6 % y vuelve): burbujas que brotan. · Exit with a slight bounce (overshoots ~6% and returns): bubbles growing out. */
    public static final Ease SPRING = new Ease(0.34f, 1.35f, 0.64f, 1f);

    private final float x1, y1, x2, y2;

    public Ease(float x1, float y1, float x2, float y2) {
        this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
    }

    private static float bez(float t, float a, float b) {
        float u = 1 - t;
        return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t;
    }

    @Override
    public float getInterpolation(float x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        // Bisección sobre x(t): 12 iteraciones dan error < 1/4096. · Bisection on x(t): 12 iterations give error < 1/4096.
        float lo = 0, hi = 1, t = x;
        for (int i = 0; i < 12; i++) {
            t = (lo + hi) / 2;
            if (bez(t, x1, x2) < x) lo = t; else hi = t;
        }
        return bez(t, y1, y2);
    }
}

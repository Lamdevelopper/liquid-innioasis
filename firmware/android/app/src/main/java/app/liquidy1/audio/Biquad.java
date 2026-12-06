package app.liquidy1.audio;

/**
 * Filtro bicuadrático estéreo en doble precisión (fórmulas de R. Bristow-Johnson,
 * forma directa transpuesta II). En doble precisión el ruido de redondeo queda
 * muy por debajo de los 16 bits también en graves de 20-30 Hz, donde un filtro
 * en coma flotante simple ya se oye.
 *
 * Stereo biquad filter in double precision (R. Bristow-Johnson formulas,
 * transposed direct form II). In double precision the rounding noise stays far
 * below 16 bits even in 20-30 Hz bass, where a single-precision float filter is
 * already audible.
 */
final class Biquad {
    double b0 = 1, b1, b2, a1, a2;
    private double zl1, zl2, zr1, zr2;

    boolean isIdentity() { return b0 == 1 && b1 == 0 && b2 == 0 && a1 == 0 && a2 == 0; }

    void identity() { b0 = 1; b1 = b2 = a1 = a2 = 0; }

    void reset() { zl1 = zl2 = zr1 = zr2 = 0; }

    /** Copia los coeficientes de otro (el estado se conserva: cambio sin chasquidos). · Copies another filter's coefficients (state is kept: change without clicks). */
    void take(Biquad o) { b0 = o.b0; b1 = o.b1; b2 = o.b2; a1 = o.a1; a2 = o.a2; }

    private void set(double nb0, double nb1, double nb2, double na0, double na1, double na2) {
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0;
    }

    /** Campana: ganancia en dB en f, ancho Q. · Peaking: gain in dB at f, width Q. */
    void peaking(double fs, double f, double q, double db) {
        if (db == 0) { identity(); return; }
        double A = Math.pow(10, db / 40), w = 2 * Math.PI * clampF(f, fs) / fs;
        double al = Math.sin(w) / (2 * q), cw = Math.cos(w);
        set(1 + al * A, -2 * cw, 1 - al * A, 1 + al / A, -2 * cw, 1 - al / A);
    }

    /** Estante de graves. · Low shelf. */
    void lowShelf(double fs, double f, double q, double db) {
        if (db == 0) { identity(); return; }
        double A = Math.pow(10, db / 40), w = 2 * Math.PI * clampF(f, fs) / fs;
        double cw = Math.cos(w), al = Math.sin(w) / (2 * q), s = 2 * Math.sqrt(A) * al;
        set(A * ((A + 1) - (A - 1) * cw + s), 2 * A * ((A - 1) - (A + 1) * cw), A * ((A + 1) - (A - 1) * cw - s),
                (A + 1) + (A - 1) * cw + s, -2 * ((A - 1) + (A + 1) * cw), (A + 1) + (A - 1) * cw - s);
    }

    /** Estante de agudos. · High shelf. */
    void highShelf(double fs, double f, double q, double db) {
        if (db == 0) { identity(); return; }
        double A = Math.pow(10, db / 40), w = 2 * Math.PI * clampF(f, fs) / fs;
        double cw = Math.cos(w), al = Math.sin(w) / (2 * q), s = 2 * Math.sqrt(A) * al;
        set(A * ((A + 1) + (A - 1) * cw + s), -2 * A * ((A - 1) + (A + 1) * cw), A * ((A + 1) + (A - 1) * cw - s),
                (A + 1) - (A - 1) * cw + s, 2 * ((A - 1) - (A + 1) * cw), (A + 1) - (A - 1) * cw - s);
    }

    void lowPass(double fs, double f, double q) {
        double w = 2 * Math.PI * clampF(f, fs) / fs, cw = Math.cos(w), al = Math.sin(w) / (2 * q);
        set((1 - cw) / 2, 1 - cw, (1 - cw) / 2, 1 + al, -2 * cw, 1 - al);
    }

    void highPass(double fs, double f, double q) {
        double w = 2 * Math.PI * clampF(f, fs) / fs, cw = Math.cos(w), al = Math.sin(w) / (2 * q);
        set((1 + cw) / 2, -(1 + cw), (1 + cw) / 2, 1 + al, -2 * cw, 1 - al);
    }

    private static double clampF(double f, double fs) { return Math.max(10, Math.min(f, fs * 0.45)); }

    double left(double x) {
        double y = b0 * x + zl1;
        zl1 = b1 * x - a1 * y + zl2;
        zl2 = b2 * x - a2 * y;
        return y;
    }

    double right(double x) {
        double y = b0 * x + zr1;
        zr1 = b1 * x - a1 * y + zr2;
        zr2 = b2 * x - a2 * y;
        return y;
    }

    /** |H(f)| en dB, para calcular el margen (precorte automático) y dibujar la curva. · |H(f)| in dB, to compute headroom (auto precut) and draw the curve. */
    double gainDb(double fs, double f) {
        double w = 2 * Math.PI * f / fs;
        double c1 = Math.cos(w), s1 = Math.sin(w), c2 = Math.cos(2 * w), s2 = Math.sin(2 * w);
        double nr = b0 + b1 * c1 + b2 * c2, ni = -(b1 * s1 + b2 * s2);
        double dr = 1 + a1 * c1 + a2 * c2, di = -(a1 * s1 + a2 * s2);
        return 10 * Math.log10((nr * nr + ni * ni) / (dr * dr + di * di));
    }
}

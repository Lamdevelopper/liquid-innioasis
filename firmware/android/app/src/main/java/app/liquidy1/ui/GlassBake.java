package app.liquidy1.ui;

import android.graphics.Bitmap;

/**
 * Vidrio líquido horneado píxel a píxel, para piezas que no se mueven
 * (Centro de control). Se calcula una vez en un hilo aparte y luego cada
 * cuadro es un solo drawBitmap. Por cada píxel de la forma (rectángulo
 * redondeado, su distancia al canto con signo):
 *   · refracción en el bisel: cerca del canto se ve lo que hay un poco más
 *     allá, doblado hacia dentro (perfil cuadrático, como un canto curvo);
 *   · dispersión: rojo y azul se desvían algo distinto, solo en el bisel;
 *   · tinte del cuerpo (oscuro para paneles, blanco para botones);
 *   · luz especular según hacia dónde mira el canto (luz de arriba a la
 *     izquierda) y un reflejo más tenue en el lado opuesto;
 *   · borde antialias con la cobertura de la distancia.
 * Como el material Liquid Glass de Apple (y no plástico transparente): lo de
 * detrás llega desenfocado (look), con algo más de color (vibrancia); el
 * tinte oscuro crece sobre fondos claros para que el texto se lea; y el filo
 * no es un trazo igual en todo el contorno: brilla donde el canto mira a la
 * luz, refleja en el lado opuesto y casi desaparece en los costados.
 * Lee de una copia del fondo (src) y escribe en dst: las piezas no se
 * refractan entre sí salvo que se horneen en orden.
 *
 * Liquid glass baked pixel by pixel, for pieces that do not move (Control
 * Center). Computed once on a separate thread and then each frame is a single
 * drawBitmap. For each pixel of the shape (rounded rectangle, its signed
 * distance to the edge):
 *   · bevel refraction: near the edge you see what is a little beyond, bent
 *     inward (quadratic profile, like a curved edge);
 *   · dispersion: red and blue deviate slightly differently, only on the bevel;
 *   · body tint (dark for panels, white for buttons);
 *   · specular light depending on where the edge faces (light from top left)
 *     and a dimmer reflection on the opposite side;
 *   · antialias border with the distance coverage.
 * Like Apple's Liquid Glass material (and not clear plastic): what is behind
 * arrives blurred (look), with a bit more color (vibrancy); the dark tint grows
 * over light backgrounds so text can be read; and the edge is not a uniform
 * stroke all around: it shines where the edge faces the light, reflects on the
 * opposite side and almost disappears on the sides.
 * Reads from a copy of the background (src) and writes to dst: pieces do not
 * refract each other unless baked in order.
 */
public final class GlassBake {
    private GlassBake() {}

    // Luz de arriba y algo a la izquierda (normalizada). · Light from above and slightly left (normalized).
    private static final float LX = -0.36f, LY = -0.93f;

    /**
     * @param bevel   ancho del bisel en px
     * @param bend    desplazamiento máximo en el canto (px)
     * @param tint    color ARGB que se mezcla en el cuerpo (su alfa es la mezcla)
     * @param spec    fuerza de la luz del canto (0…1)
     *
     * @param bevel   bevel width in px
     * @param bend    maximum displacement at the edge (px)
     * @param tint    ARGB color blended into the body (its alpha is the blend)
     * @param spec    edge light strength (0…1)
     */
    public static void glass(int[] src, int[] dst, int stride, int height,
                             float x, float y, float w, float h, float r,
                             float bevel, float bend, int tint, float spec) {
        glass(src, dst, stride, height, x, y, w, h, r, bevel, bend, tint, spec, false);
    }

    /**
     * alphaOut: la pieza va en un bitmap propio con lo de fuera transparente
     * (hojas emergentes): el borde antialias va al alfa en vez de mezclarse.
     *
     * alphaOut: the piece goes into its own bitmap with the outside transparent
     * (pop-up sheets): the antialias border goes to alpha instead of blending.
     */
    public static void glass(int[] src, int[] dst, int stride, int height,
                             float x, float y, float w, float h, float r,
                             float bevel, float bend, int tint, float spec, boolean alphaOut) {
        glass(src, src, dst, stride, height, x, y, w, h, r, bevel, bend, tint, spec, alphaOut);
    }

    /** Desenfoque «regular» del material: copia de src con tres pasadas de caja de radio r. · «Regular» material blur: copy of src with three box passes of radius r. */
    public static int[] frosted(int[] src, int w, int h, int r) {
        int[] p = src.clone();
        for (int k = 0; k < 3; k++) boxBlur(p, w, h, r);
        return p;
    }

    /**
     * look: lo que se ve a través del vidrio (src desenfocado para el material
     * esmerilado; el mismo src para vidrio transparente). src solo da el borde.
     *
     * look: what is seen through the glass (src blurred for frosted material; src
     * itself for clear glass). src only provides the edge.
     */
    public static void glass(int[] src, int[] look, int[] dst, int stride, int height,
                             float x, float y, float w, float h, float r,
                             float bevel, float bend, int tint, float spec, boolean alphaOut) {
        boolean darkTint = ((tint >> 16) & 0xff) + ((tint >> 8) & 0xff) + (tint & 0xff) < 200;
        float cx = x + w / 2f, cy = y + h / 2f;
        float hx = w / 2f - r, hy = h / 2f - r;
        int ta = tint >>> 24, tr = (tint >> 16) & 0xff, tg = (tint >> 8) & 0xff, tb = tint & 0xff;
        float tk = ta / 255f;
        int x0 = Math.max(0, (int) Math.floor(x) - 1), x1 = Math.min(stride - 1, (int) Math.ceil(x + w) + 1);
        int y0 = Math.max(0, (int) Math.floor(y) - 1), y1 = Math.min(height - 1, (int) Math.ceil(y + h) + 1);
        for (int py = y0; py <= y1; py++) {
            float dy = py + 0.5f - cy;
            float qy = Math.abs(dy) - hy;
            for (int px = x0; px <= x1; px++) {
                float dx = px + 0.5f - cx;
                float qx = Math.abs(dx) - hx;
                // Distancia con signo al rectángulo redondeado y normal hacia fuera. · Signed distance to the rounded rectangle and outward normal.
                float mx = Math.max(qx, 0f), my = Math.max(qy, 0f);
                float outer = (float) Math.sqrt(mx * mx + my * my);
                float sd = outer + Math.min(Math.max(qx, qy), 0f) - r;
                if (sd > 0.5f) continue;
                float nx, ny;
                if (outer > 0f) { nx = mx / outer; ny = my / outer; }
                else if (qx > qy) { nx = 1f; ny = 0f; }
                else { nx = 0f; ny = 1f; }
                if (dx < 0) nx = -nx;
                if (dy < 0) ny = -ny;
                float depth = -sd;                                  // > 0 dentro · > 0 inside
                float t = Math.max(0f, Math.min(1f, depth / bevel));
                float edge = (1f - t) * (1f - t);                   // 1 en el canto, 0 dentro · 1 at the edge, 0 inside
                float d = bend * edge;
                int i = py * stride + px;
                int base = look[i];
                int R, G, B;
                if (d > 0.05f) {
                    // Se ve lo de un poco más allá del canto; rojo y azul, algo distinto. · You see a little beyond the edge; red and blue, slightly different.
                    G = (sample(look, stride, height, px + nx * d, py + ny * d) >> 8) & 0xff;
                    R = (sample(look, stride, height, px + nx * d * 1.12f, py + ny * d * 1.12f) >> 16) & 0xff;
                    B = sample(look, stride, height, px + nx * d * 0.88f, py + ny * d * 0.88f) & 0xff;
                } else {
                    R = (base >> 16) & 0xff; G = (base >> 8) & 0xff; B = base & 0xff;
                }
                // Vibrancia: el color de detrás, un 25 % más saturado. · Vibrancy: the color behind, 25% more saturated.
                int lum = (R * 54 + G * 183 + B * 19) >> 8;
                R = lum + (R - lum) * 5 / 4; G = lum + (G - lum) * 5 / 4; B = lum + (B - lum) * 5 / 4;
                // Cuerpo; el tinte oscuro se adapta: más denso cuanto más claro es lo de detrás. · Body; the dark tint adapts: denser the lighter what is behind.
                float k = tk;
                if (darkTint && lum > 140) k = Math.min(0.9f, tk + (lum - 140) / 255f * 0.85f);
                R += (int) ((tr - R) * k); G += (int) ((tg - G) * k); B += (int) ((tb - B) * k);
                // Luz del canto: brilla donde mira a la luz, refleja en el lado opuesto y
                // casi se apaga en los costados (un trazo uniforme parecería plástico).
                //
                // Edge light: it shines where it faces the light, reflects on the opposite side
                // and almost goes out on the sides (a uniform stroke would look like plastic).
                float facing = nx * LX + ny * LY;
                float toL = Math.max(0f, facing), away = Math.max(0f, -facing);
                float lit = (toL * toL * 0.70f + away * away * 0.30f) * edge * edge;
                if (depth < 1.4f) lit += 0.04f + 0.60f * toL * toL + 0.32f * away * away;
                lit *= spec;
                R += (int) ((255 - R) * Math.min(1f, lit));
                G += (int) ((255 - G) * Math.min(1f, lit));
                B += (int) ((255 - B) * Math.min(1f, lit));
                // Borde antialias. · Antialias border.
                float cov = Math.max(0f, Math.min(1f, 0.5f - sd));
                if (alphaOut) {
                    dst[i] = Math.round(cov * 255) << 24 | clamp(R) << 16 | clamp(G) << 8 | clamp(B);
                    continue;
                }
                if (cov < 1f) {
                    int o = dst[i];
                    R = (int) (((o >> 16) & 0xff) + (R - ((o >> 16) & 0xff)) * cov);
                    G = (int) (((o >> 8) & 0xff) + (G - ((o >> 8) & 0xff)) * cov);
                    B = (int) ((o & 0xff) + (B - (o & 0xff)) * cov);
                }
                dst[i] = 0xFF000000 | clamp(R) << 16 | clamp(G) << 8 | clamp(B);
            }
        }
    }

    private static int clamp(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

    /** Muestra bilineal (con el borde de la imagen repetido). · Bilinear sample (with the image edge repeated). */
    private static int sample(int[] p, int stride, int height, float fx, float fy) {
        fx = Math.max(0f, Math.min(stride - 1.001f, fx));
        fy = Math.max(0f, Math.min(height - 1.001f, fy));
        int ix = (int) fx, iy = (int) fy;
        float ax = fx - ix, ay = fy - iy;
        int a = p[iy * stride + ix], b = p[iy * stride + ix + 1];
        int c = p[(iy + 1) * stride + ix], d = p[(iy + 1) * stride + ix + 1];
        int out = 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            float top = ((a >> sh) & 0xff) * (1 - ax) + ((b >> sh) & 0xff) * ax;
            float bot = ((c >> sh) & 0xff) * (1 - ax) + ((d >> sh) & 0xff) * ax;
            out |= ((int) (top * (1 - ay) + bot * ay) & 0xff) << sh;
        }
        return out;
    }

    /** Desenfoque de caja de radio r, horizontal y luego vertical (en el sitio). · Box blur of radius r, horizontal then vertical (in place). */
    public static void boxBlur(int[] p, int w, int h, int r) {
        int[] tmp = new int[Math.max(w, h)];
        for (int pass = 0; pass < 2; pass++) {
            int lines = pass == 0 ? h : w, len = pass == 0 ? w : h;
            for (int l = 0; l < lines; l++) {
                int sr = 0, sg = 0, sb = 0;
                for (int k = -r; k <= r; k++) {
                    int c = p[idx(pass, l, Math.max(0, Math.min(len - 1, k)), w)];
                    sr += (c >> 16) & 0xff; sg += (c >> 8) & 0xff; sb += c & 0xff;
                }
                int n = 2 * r + 1;
                for (int i = 0; i < len; i++) {
                    tmp[i] = 0xFF000000 | (sr / n) << 16 | (sg / n) << 8 | (sb / n);
                    int out = p[idx(pass, l, Math.max(0, i - r), w)], in = p[idx(pass, l, Math.min(len - 1, i + r + 1), w)];
                    sr += ((in >> 16) & 0xff) - ((out >> 16) & 0xff);
                    sg += ((in >> 8) & 0xff) - ((out >> 8) & 0xff);
                    sb += (in & 0xff) - (out & 0xff);
                }
                for (int i = 0; i < len; i++) p[idx(pass, l, i, w)] = tmp[i];
            }
        }
    }

    private static int idx(int pass, int line, int i, int w) { return pass == 0 ? line * w + i : i * w + line; }

    /** Margen alrededor de una hoja horneada (sombra). · Margin around a baked sheet (shadow). */
    public static final int SHEET_PAD = 16;

    /**
     * Hoja emergente de vidrio (ecualizador, brillo): debajo hay la pantalla
     * atenuada, que no se conoce al hornear; se usa el fondo de pantalla muy
     * difuminado y oscurecido igual que la atenuación (dim). Es lo que hace un
     * material de Apple: lo de detrás llega desenfocado. El bisel lo refracta,
     * el cuerpo lo tiñe y el canto lleva la luz. Fuera, transparente con sombra.
     * El bitmap empieza en (x − SHEET_PAD, y − SHEET_PAD).
     *
     * Glass pop-up sheet (equalizer, brightness): below there is the dimmed
     * screen, unknown when baking; the wallpaper is used, very blurred and
     * darkened like the dim. That is what an Apple material does: what is behind
     * arrives blurred. The bevel refracts it, the body tints it and the edge
     * carries the light. Outside, transparent with a shadow. The bitmap starts at
     * (x − SHEET_PAD, y − SHEET_PAD).
     */
    public static Bitmap sheet(float x, float y, int w, int h, float r, int tint, float dim) {
        int P = SHEET_PAD, bw = w + 2 * P, bh = h + 2 * P;
        Bitmap blur = Look.blurredWallpaper();
        Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas g = new android.graphics.Canvas(b);
        g.drawBitmap(blur, -(x - P), -(y - P), null);
        g.drawColor(Math.round(dim * 255) << 24);
        int[] src = pixels(b), dst = new int[src.length];
        glass(src, src, dst, bw, bh, P, P, w, h, r, 18, 11, tint, 1f, true);
        b.setPixels(dst, 0, bw, 0, 0, bw, bh);
        // Sombra de elevación por debajo de la hoja. · Elevation shadow under the sheet.
        android.graphics.Paint sp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        sp.setColor(0x66000000);
        sp.setMaskFilter(new android.graphics.BlurMaskFilter(10, android.graphics.BlurMaskFilter.Blur.NORMAL));
        sp.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OVER));
        g.drawRoundRect(new android.graphics.RectF(P, P + 4, P + w, P + h + 4), r, r, sp);
        return b;
    }

    // --- Hojas horneadas a demanda (menú ⋯, volumen) · Baked sheets on demand (⋯ menu, volume) --
    private static final android.util.LruCache<String, Bitmap> sheets = new android.util.LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getRowBytes() * b.getHeight(); }
    };
    private static final java.util.Set<String> pending = new java.util.HashSet<>();
    private static final java.util.concurrent.ExecutorService baker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

    /**
     * Hoja de w × h ya horneada, o null mientras se hornea (en un hilo aparte;
     * al terminar se redibuja `v`). Se hornea con el fondo en (x, y): como lo
     * de detrás llega muy difuminado, sirve aunque luego se dibuje en otra y.
     *
     * w × h sheet already baked, or null while baking (on a separate thread; when
     * done, `v` is redrawn). Baked with the background at (x, y): since what is
     * behind arrives very blurred, it works even if drawn at another y later.
     */
    public static Bitmap sheetAsync(final float x, final float y, final int w, final int h, final float r,
                                    final int tint, final float dim, final android.view.View v) {
        final String key = app.liquidy1.Prefs.wallpaper() + "|" + w + "x" + h + "|" + r + "|" + tint + "|" + dim;
        Bitmap b = sheets.get(key);
        if (b != null) return b;
        if (pending.add(key)) {
            baker.execute(new Runnable() {
                @Override public void run() {
                    Bitmap s = null;
                    try { s = sheet(x, y, w, h, r, tint, dim); }
                    catch (Throwable e) { android.util.Log.w("GlassBake", "sin hoja horneada: " + e); }
                    final Bitmap done = s;
                    main.post(new Runnable() {
                        @Override public void run() {
                            pending.remove(key);
                            if (done != null) sheets.put(key, done);
                            v.invalidate();
                        }
                    });
                }
            });
        }
        return null;
    }

    /** Copia de los píxeles de un bitmap. · Copy of a bitmap's pixels. */
    public static int[] pixels(Bitmap b) {
        int[] p = new int[b.getWidth() * b.getHeight()];
        b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        return p;
    }
}

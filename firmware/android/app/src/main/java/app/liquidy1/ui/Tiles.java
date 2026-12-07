package app.liquidy1.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;

import app.liquidy1.Prefs;

/**
 * Baldosas de app con el lenguaje de iOS 26, horneadas en
 * exportar_firmware.py (repositorio del tema, liquid-y1) y copiadas a
 * assets/baldosas/&lt;apariencia&gt;/&lt;nombre&gt;_&lt;tamaño&gt;.png.
 *
 * Cada PNG mide tamaño + 2 · margen (la sombra exterior va horneada) y se
 * dibuja 1:1, nunca escalado. Si falta, se cae al panel de vidrio con el
 * icono de trazo de siempre.
 *
 * App tiles in the iOS 26 language, baked in
 * exportar_firmware.py (theme repository, liquid-y1) and copied to
 * assets/baldosas/&lt;appearance&gt;/&lt;name&gt;_&lt;size&gt;.png.
 *
 * Each PNG measures size + 2 · margin (the outer shadow is baked) and is drawn
 * 1:1, never scaled. If missing, it falls back to the glass panel with the
 * usual line icon.
 */
public final class Tiles {
    public static final String[] APPEARANCES = {"Predeterminada", "Oscura", "Tintada", "Transparente"};
    private static final int[] SIZES = {36, 52, 64, 104, 112};
    private static final HashMap<String, Bitmap> cache = new HashMap<>();
    private static final HashMap<String, String> NAMES = new HashMap<>();
    private static Context app;

    static {
        // Icono de trazo del firmware → baldosa. · Firmware line icon → tile.
        NAMES.put("wave", "nowPlaying");
        NAMES.put("note", "music");
        NAMES.put("shuffle", "shuffleQuick");
        NAMES.put("book", "audiobooks");
        NAMES.put("radio", "fm");
        NAMES.put("gear", "settings");
        NAMES.put("bt", "bluetooth");
        NAMES.put("folder", "fileManager");
        NAMES.put("photo", "photos");
        NAMES.put("video", "video");
        NAMES.put("calc", "calculator");
        NAMES.put("cal", "calendar");
        NAMES.put("stats", "tuMusica");
        NAMES.put("watch", "cronometro");
        NAMES.put("ebook", "ebook");
        NAMES.put("graph", "graficadora");
        NAMES.put("blocks", "bloques");          // E-book (Apps): libro, no el micrófono de Podcasts · E-book (Apps): book, not the Podcasts microphone
    }

    private Tiles() {}

    public static void init(Context c) { app = c.getApplicationContext(); }

    /** Margen de sombra horneado alrededor de una baldosa de `size`. · Baked shadow margin around a `size` tile. */
    public static int pad(int size) { return Math.round(size * 0.08f); }

    /** Apariencia elegida en Ajustes → Pantalla → Iconos (en minúsculas). · Appearance chosen in Ajustes → Pantalla → Iconos (lowercase). */
    public static String appearance() {
        return Prefs.str("iconos", "Predeterminada").toLowerCase(Locale.ROOT);
    }

    private static String folder() {
        String a = appearance();
        if (a.equals("tintada")) {
            return "tintada-" + Look.slug(Prefs.wallpaper());
        }
        return a;
    }

    private static boolean exact(int size) {
        for (int s : SIZES) if (s == size) return true;
        return false;
    }

    private static Bitmap load(String tile, int size) { return load(folder(), tile, size); }

    private static Bitmap load(String folder, String tile, int size) {
        String key = folder + "/" + tile + "_" + size;
        if (cache.containsKey(key)) return cache.get(key);
        Bitmap b = null;
        if (app != null && exact(size)) {
            try {
                InputStream in = app.getAssets().open("baldosas/" + key + ".png");
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false;
                b = BitmapFactory.decodeStream(in, null, o);
                in.close();
            } catch (Exception e) {
                b = null;
            }
        }
        cache.put(key, b);
        return b;
    }

    /** ¿Hay baldosa para este icono de trazo? · Is there a tile for this line icon? */
    public static boolean has(String icon) { return NAMES.containsKey(icon); }

    /**
     * Dibuja la baldosa de `icon` (nombre de icono de trazo o de baldosa) con
     * su esquina en (x, y) y lado `size`. Devuelve false si cayó al dibujo
     * de siempre.
     *
     * Draws the tile for `icon` (line icon or tile name) with its corner at
     * (x, y) and side `size`. Returns false if it fell back to the usual drawing.
     */
    public static boolean draw(Canvas c, String icon, float x, float y, int size) {
        String tile = NAMES.containsKey(icon) ? NAMES.get(icon) : icon;
        Bitmap b = load(tile, size);
        boolean glass = appearance().equals("transparente");
        if (b == null) {
            if (appearance().equals("predeterminada")) {
                drawPalette(c, icon, x, y, size);
                return true;
            }
            Look.drawPanel(c, x, y, size, size, Math.round(size * 0.25f), 0.45f, false);
            float ic = size * 0.46f;
            Icons.draw(c, icon, x + (size - ic) / 2, y + (size - ic) / 2, ic, Look.CREAM);
            return false;
        }
        // Transparente: vidrio claro real detrás y el primer plano encima. · Transparent: real clear glass behind and the foreground on top.
        if (glass) Look.drawPanel(c, x, y, size, size, Math.round(size * 0.2237f), 0.18f, true);
        int p = pad(size);
        c.drawBitmap(b, x - p, y - p, Look.bmp);
        return true;
    }

    // --- Paleta «Analog Cupertino» para los iconos de menú sin baldosa ---------------
    // Los mismos neutros que las baldosas horneadas (liquid_glass.py):
    // Midnight Slate, Steel, Graphite y Silver; Signal solo para lo musical.
    //
    // The same neutrals as the baked tiles (liquid_glass.py): Midnight Slate,
    // Steel, Graphite and Silver; Signal only for music.
    private static final int SLATE = 0xFF263440, STEEL = 0xFF536B82, GRAPHITE = 0xFF353638,
            SILVER = 0xFFB8BEC2, SIGNAL = 0xFFE76A29;
    private static final HashMap<String, int[]> PALETTE = new HashMap<>();   // icono → {fondo, tinta} · icon → {background, ink}

    static {
        int w = Look.CREAM;
        for (String s : new String[]{"clock", "list", "disc", "flow", "star", "search"}) PALETTE.put(s, new int[]{SLATE, w});
        PALETTE.put("note", new int[]{SLATE, SIGNAL});
        PALETTE.put("heart", new int[]{SLATE, SIGNAL});
        for (String s : new String[]{"person", "folder", "sync", "repeat"}) PALETTE.put(s, new int[]{STEEL, w});
        for (String s : new String[]{"keys", "power", "sliders"}) PALETTE.put(s, new int[]{GRAPHITE, w});
        for (String s : new String[]{"timer", "sun", "info", "help"}) PALETTE.put(s, new int[]{SILVER, SLATE});
    }

    private static int shade(int c, float t, int to) {
        int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, b = c & 0xff;
        int tr = (to >> 16) & 0xff, tg = (to >> 8) & 0xff, tb = to & 0xff;
        return 0xFF000000 | Math.round(r + (tr - r) * t) << 16 | Math.round(g + (tg - g) * t) << 8 | Math.round(b + (tb - b) * t);
    }

    /**
     * Baldosa de paleta horneada una vez por (icono, tamaño): degradado suave
     * (+18 % de blanco arriba, −8 % abajo, como tile_face), filo especular
     * arriba, contraluz abajo, sombra, y el icono de trazo al 46 %. Se dibuja 1:1.
     *
     * Palette tile baked once per (icon, size): soft gradient (+18% white on top,
     * −8% below, like tile_face), specular edge on top, backlight below, shadow,
     * and the line icon at 46%. Drawn 1:1.
     */
    private static void drawPalette(Canvas c, String icon, float x, float y, int size) {
        String key = "pal/" + icon + "_" + size;
        Bitmap b = cache.get(key);
        if (b == null) {
            int[] pc = PALETTE.containsKey(icon) ? PALETTE.get(icon) : new int[]{STEEL, Look.CREAM};
            int p = pad(size), s = size + 2 * p;
            float rad = size * 0.2237f;
            b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas g = new Canvas(b);
            android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            android.graphics.RectF rect = new android.graphics.RectF(p, p, p + size, p + size);
            paint.setColor(0x47000000);
            paint.setMaskFilter(new android.graphics.BlurMaskFilter(size * 0.04f + 0.5f, android.graphics.BlurMaskFilter.Blur.NORMAL));
            g.drawRoundRect(new android.graphics.RectF(rect.left, rect.top + size * 0.02f, rect.right, rect.bottom + size * 0.02f), rad, rad, paint);
            paint.setMaskFilter(null);
            paint.setShader(new android.graphics.LinearGradient(0, rect.top, 0, rect.bottom,
                    shade(pc[0], 0.18f, 0xFFFFFF), shade(pc[0], 0.08f, 0x000000), android.graphics.Shader.TileMode.CLAMP));
            g.drawRoundRect(rect, rad, rad, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setShader(new android.graphics.LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{0xB3FFFFFF, 0x00FFFFFF, 0x52FFFFFF}, new float[]{0f, 0.5f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            g.drawRoundRect(new android.graphics.RectF(rect.left + 0.5f, rect.top + 0.5f, rect.right - 0.5f, rect.bottom - 0.5f), rad, rad, paint);
            float ic = size * 0.46f;
            Icons.draw(g, icon, p + (size - ic) / 2, p + (size - ic) / 2, ic, pc[1]);
            cache.put(key, b);
        }
        int p = pad(size);
        c.drawBitmap(b, x - p, y - p, Look.bmp);
    }

    private static final android.graphics.Rect tileSrc = new android.graphics.Rect();
    private static final android.graphics.RectF tileDst = new android.graphics.RectF();

    /**
     * Baldosa a cualquier tamaño (para tarjetas que crecen): la horneada más
     * cercana por arriba, escalada con filtro. A un tamaño exacto, 1:1.
     * Devuelve false si no hay baldosa (el que llama dibuja la de siempre).
     *
     * Tile at any size (for growing cards): the nearest baked size above, scaled
     * with filtering. At an exact size, 1:1. Returns false if there is no tile
     * (the caller draws the usual one).
     */
    public static boolean drawScaled(Canvas c, String icon, float x, float y, float size, int alpha) {
        return drawScaled(c, icon, x, y, size, alpha, null);
    }

    /** Como drawScaled, de una carpeta concreta («color»: las baldosas de Apps). · Like drawScaled, from a specific folder («color»: the Apps tiles). */
    public static boolean drawScaled(Canvas c, String icon, float x, float y, float size, int alpha, String folder) {
        if (!NAMES.containsKey(icon)) return false;
        int pick = size <= 36.5f ? 36 : size <= 52.5f ? 52 : size <= 64.5f ? 64 : size <= 104.5f ? 104 : 112;
        Bitmap b = folder != null ? load(folder, NAMES.get(icon), pick) : load(NAMES.get(icon), pick);
        if (b == null && folder != null) b = load(NAMES.get(icon), pick);
        if (b == null) return false;
        if (folder == null && appearance().equals("transparente")) Look.drawPanel(c, x, y, Math.round(size), Math.round(size), Math.round(size * 0.2237f), 0.18f, true);
        float k = size / pick, p = pad(pick) * k;
        tileSrc.set(0, 0, b.getWidth(), b.getHeight());
        tileDst.set(x - p, y - p, x - p + b.getWidth() * k, y - p + b.getHeight() * k);
        int old = Look.bmp.getAlpha();
        Look.bmp.setAlpha(alpha);
        c.drawBitmap(b, tileSrc, tileDst, Look.bmp);
        Look.bmp.setAlpha(old);
        return true;
    }

    private static final android.graphics.Paint glyphShadow = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
    private static final android.graphics.Paint glyphInk = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
    private static int glyphInkColor;

    /**
     * Solo el glifo, sin baldosa (Home): las capas de vidrio del icono flotan
     * sobre el fondo. En crema con una sombra corta para leerse sobre la foto;
     * sobre un fondo claro, en tinta oscura (mismas capas, mismo alfa).
     *
     * Only the glyph, no tile (Home): the icon's glass layers float over the
     * background. In cream with a short shadow to read over the photo; on a light
     * background, in dark ink (same layers, same alpha).
     */
    public static void drawGlyph(Canvas c, String icon, float x, float y, int size, int ink) {
        Bitmap b = NAMES.containsKey(icon) ? load("transparente", NAMES.get(icon), size) : null;
        boolean dark = ink == Look.INK;
        if (b == null) {                     // sin glifo horneado: el de trazo · no baked glyph: the line one
            float ic = size * 0.56f;
            Icons.draw(c, icon, x + (size - ic) / 2, y + (size - ic) / 2, ic, ink);
            return;
        }
        int p = pad(size);
        if (!dark) {
            if (glyphShadow.getColorFilter() == null) {
                glyphShadow.setColorFilter(new android.graphics.PorterDuffColorFilter(0x59000000, android.graphics.PorterDuff.Mode.SRC_IN));
            }
            c.drawBitmap(b, x - p, y - p + 2, glyphShadow);
            c.drawBitmap(b, x - p, y - p, Look.bmp);
        } else {
            if (glyphInkColor != ink) {
                glyphInkColor = ink;
                glyphInk.setColorFilter(new android.graphics.PorterDuffColorFilter(ink, android.graphics.PorterDuff.Mode.SRC_IN));
            }
            c.drawBitmap(b, x - p, y - p, glyphInk);
        }
    }

    /** Al cambiar de apariencia o de fondo. · When the appearance or background changes. */
    public static void clear() { cache.clear(); }
}

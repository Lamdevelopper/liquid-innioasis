package app.liquidy1.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

import app.liquidy1.Prefs;

/**
 * Material Liquid Glass del launcher. Todo se dibuja a 1:1 en la pantalla de
 * 480 × 360 (mdpi): el panel y la lente se precalculan una vez como bitmaps
 * y luego solo se copian con drawBitmap, que es lo barato en el Mali-400.
 * Vidrio claro, no esmerilado: el fondo se ve nítido y atenuado.
 */
public final class Look {
    private Look() {}

    public static final int W = 480, H = 360;
    public static final int ROWS = 7, ROW_PITCH = 44, ROW_H = 42;

    public static final int CREAM = 0xFFFCF9F5;
    public static final int CREAM_2 = 0xA8FCF9F5;    // 66 %
    public static final int INK = 0xFF1B1D22;
    public static final int INK_2 = 0x991B1D22;      // 60 %
    public static final int LIKE = 0xFFFF375F;

    public static Typeface medium = Typeface.DEFAULT, semibold = Typeface.DEFAULT_BOLD;
    public static final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public static final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    public static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    public static final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private static Context app;
    private static Bitmap wallpaper;
    private static String wallpaperName;
    /** Luminancia media de la zona del panel: decide si el vidrio es claro u oscuro. */
    public static float wallLum = 0.2f;
    /** Luminancia media de la zona de vista previa (derecha). */
    public static float previewLum = 0.2f;

    /** Rótulos sobre el fondo de la vista previa: tinta si es claro, crema si no. */
    public static int captionInk() { wallpaper(); return previewLum > 0.6f ? INK : CREAM; }
    public static int captionInk2() { wallpaper(); return previewLum > 0.6f ? INK_2 : CREAM_2; }
    // Con límite en bytes: el asomo (alto animado) y las píldoras (ancho del texto) crean claves nuevas.
    private static final android.util.LruCache<String, Bitmap> glass = new android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getRowBytes() * b.getHeight(); }
    };

    public static int battery = 70;
    public static boolean charging = false;

    public static void init(Context c) {
        app = c.getApplicationContext();
        try {
            medium = Typeface.createFromAsset(app.getAssets(), "fuentes/InterLG-Medium.ttf");
            semibold = Typeface.createFromAsset(app.getAssets(), "fuentes/Inter-SemiBold.ttf");
        } catch (RuntimeException e) {
            // Sin la fuente seguimos con la del sistema.
        }
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        loadWallpaper();
    }

    // --- Fondo ------------------------------------------------------------------
    public static Bitmap wallpaper() {
        if (!Prefs.wallpaper().equals(wallpaperName)) loadWallpaper();
        return wallpaper;
    }

    /** Fondos que se dibujan por código: siempre están, también en la versión pública. */
    public static final String[] GENERATED = {"Liquid", "Liquid claro"};

    /** Los fondos que hay: los generados y los de assets/fondos (que no se publican). */
    public static String[] wallpapers() {
        java.util.List<String> out = new java.util.ArrayList<>(java.util.Arrays.asList(GENERATED));
        java.util.Set<String> files = new java.util.HashSet<>();
        try {
            String[] list = app.getAssets().list("fondos");
            if (list != null) files.addAll(java.util.Arrays.asList(list));
        } catch (Exception ignored) {}
        for (String n : Prefs.WALLPAPERS) if (files.contains(slug(n) + ".png")) out.add(n);
        return out.toArray(new String[0]);
    }

    /** El fondo `name` a 480 × 360, recién creado; null si no existe. */
    public static Bitmap wallpaperBitmap(String name) {
        if (GENERATED[0].equals(name)) return generated(false);
        if (GENERATED[1].equals(name)) return generated(true);
        try {
            InputStream in = app.getAssets().open("fondos/" + slug(name) + ".png");
            Bitmap b = BitmapFactory.decodeStream(in);
            in.close();
            if (b.getWidth() != W || b.getHeight() != H) b = Bitmap.createScaledBitmap(b, W, H, true);
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Fondo «Liquid»: tres manchas de luz de color sobre un degradado, muy
     * desenfocadas, como el fondo de un iPhone. Oscuro o claro.
     */
    private static Bitmap generated(boolean light) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, W, H,
                light ? 0xFFF1F3F8 : 0xFF0B1022, light ? 0xFFE6E9F2 : 0xFF161B36, Shader.TileMode.CLAMP));
        g.drawRect(0, 0, W, H, p);
        int[][] blobs = light
                ? new int[][]{{110, 70, 230, 0xB39CC7FF}, {390, 110, 240, 0x99C9B6FF}, {300, 340, 210, 0x99FFC9A8}}
                : new int[][]{{110, 80, 230, 0x8C2BD4C8}, {390, 120, 250, 0x807B5CFF}, {300, 340, 210, 0x59FF5FA2}};
        for (int[] o : blobs) {
            p.setShader(new android.graphics.RadialGradient(o[0], o[1], o[2], o[3], o[3] & 0x00FFFFFF, Shader.TileMode.CLAMP));
            g.drawCircle(o[0], o[1], o[2], p);
        }
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        for (int k = 0; k < 3; k++) GlassBake.boxBlur(px, W, H, 6);
        b.setPixels(px, 0, W, 0, 0, W, H);
        return b;
    }

    private static void loadWallpaper() {
        wallpaperName = Prefs.wallpaper();
        Bitmap b = wallpaperBitmap(wallpaperName);
        if (b == null) b = generated(true);   // un fondo que no está (p. ej. Nácar sin compilar): Liquid claro
        wallpaper = b;
        // Mide la zona del panel (izquierda) en una miniatura.
        Bitmap s = Bitmap.createScaledBitmap(wallpaper, 48, 36, true);
        double sum = 0;
        int n = 0;
        for (int y = 0; y < 36; y++) for (int x = 0; x < 22; x++) {
            int p = s.getPixel(x, y);
            sum += (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0;
            n++;
        }
        wallLum = (float) (sum / n);
        // La vista previa (derecha): sus rótulos van en tinta si el fondo es claro.
        sum = 0;
        n = 0;
        for (int y = 0; y < 36; y++) for (int x = 26; x < 48; x++) {
            int p = s.getPixel(x, y);
            sum += (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0;
            n++;
        }
        previewLum = (float) (sum / n);
        glass.evictAll();
    }

    private static Bitmap blurred;
    private static String blurredName;

    /**
     * Fondo muy difuminado para capas modales (pantalla de carga): se reduce a
     * 120 × 90, se desenfoca con tres pasadas de caja (≈ gaussiano) y se amplía
     * con filtro. Se calcula una vez por fondo.
     */
    public static synchronized Bitmap blurredWallpaper() {
        Bitmap w = wallpaper();
        if (blurred == null || !wallpaperName.equals(blurredName)) {
            int sw = 120, sh = 90;
            Bitmap small = Bitmap.createScaledBitmap(w, sw, sh, true);
            int[] px = new int[sw * sh];
            small.getPixels(px, 0, sw, 0, 0, sw, sh);
            for (int k = 0; k < 3; k++) GlassBake.boxBlur(px, sw, sh, 4);
            Bitmap blurSmall = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888);
            blurred = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            new Canvas(blurred).drawBitmap(blurSmall, null, new RectF(0, 0, W, H), new Paint(Paint.FILTER_BITMAP_FLAG));
            blurredName = wallpaperName;
        }
        return blurred;
    }

    /** Nombre visible → nombre de archivo: «Índigo» → «indigo», «Cápsulas» → «capsulas». */
    public static String slug(String name) {
        String n = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    public static boolean lightGlass() { return wallLum > 0.55f; }

    /**
     * Fondo muy claro (blanco, cápsulas pastel): el vidrio claro no puede ser más
     * blanco que lo de detrás, o parece plástico lechoso. Pasa a un gris claro, un
     * poco más oscuro que el fondo, y así se lee como vidrio.
     */
    public static boolean veryLight() { return wallLum > 0.7f; }

    /**
     * Soporte de las listas (la columna y la barra): claro sobre fondos claros, pero
     * oscuro otra vez sobre fondos muy claros, donde un panel claro se pierde. La
     * gota de selección se adapta sola encima.
     */
    public static boolean lightSupport() { return lightGlass() && !veryLight(); }

    public static void drawWallpaper(Canvas c, float dim) {
        c.drawBitmap(wallpaper(), 0, 0, null);
        if (dim > 0) c.drawColor(Color.argb((int) (dim * 255), 10, 13, 20));
    }

    // --- Vidrio -----------------------------------------------------------------
    private static final int PAD = 12;   // margen para la sombra

    /** Panel de vidrio de w × h con radio r, en (x, y). tint: opacidad del vidrio oscuro. */
    public static void drawPanel(Canvas c, float x, float y, int w, int h, int r, float tint, boolean light) {
        String key = "p" + w + "x" + h + "r" + r + "t" + tint + (light ? (veryLight() ? "V" : "L") : "D");
        Bitmap b = glass.get(key);
        if (b == null) {
            b = Bitmap.createBitmap(w + PAD * 2, h + PAD * 2, Bitmap.Config.ARGB_8888);
            Canvas g = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF rect = new RectF(PAD, PAD, PAD + w, PAD + h);
            // Sombra suave (0 2 10 negro 28 %).
            p.setColor(0x47000000);
            p.setMaskFilter(new BlurMaskFilter(8, BlurMaskFilter.Blur.NORMAL));
            g.drawRoundRect(new RectF(rect.left, rect.top + 2, rect.right, rect.bottom + 2), r, r, p);
            p.setMaskFilter(null);
            // El hueco de la sombra bajo el vidrio se borra para que el fondo se vea limpio.
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            g.drawRoundRect(rect, r, r, p);
            p.setXfermode(null);
            p.setColor(light ? (veryLight() ? Color.argb(150, 210, 214, 221) : Color.argb(158, 250, 250, 252))
                    : Color.argb((int) (tint * 255), 16, 20, 28));
            g.drawRoundRect(rect, r, r, p);
            // Grosor del vidrio: banda interior de 5 px, luz arriba y rebote abajo.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(5f);
            p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{0x26FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x14FFFFFF},
                    new float[]{0f, Math.min(0.3f, 40f / h), Math.max(0.7f, 1f - 40f / h), 1f}, Shader.TileMode.CLAMP));
            g.drawRoundRect(new RectF(rect.left + 2.5f, rect.top + 2.5f, rect.right - 2.5f, rect.bottom - 2.5f), r - 2.5f, r - 2.5f, p);
            p.setShader(null);
            // Especular: luz vertical arriba, contraluz abajo.
            p.setStrokeWidth(1f);
            p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{0x6BFFFFFF, 0x14FFFFFF, 0x1FFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            g.drawRoundRect(new RectF(rect.left + 0.5f, rect.top + 0.5f, rect.right - 0.5f, rect.bottom - 0.5f), r, r, p);
            glass.put(key, b);
        }
        c.drawBitmap(b, x - PAD, y - PAD, null);
    }

    /**
     * Cápsula de vidrio claro (volumen): cuerpo blanco 22 → 10 % (70 % sobre
     * fondos claros), filo especular arriba que se apaga hacia los lados,
     * contraluz abajo y sombra suave. Radio h / 2. Horneada y cacheada.
     */
    public static void drawCapsuleGlass(Canvas c, float x, float y, int w, int h, boolean light) {
        String key = "c" + w + "x" + h + (light ? "L" : "D");
        Bitmap b = glass.get(key);
        if (b == null) {
            float r = h / 2f;
            b = Bitmap.createBitmap(w + PAD * 2, h + PAD * 2, Bitmap.Config.ARGB_8888);
            Canvas g = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF rect = new RectF(PAD, PAD, PAD + w, PAD + h);
            // Sombra suave (0 2 8 negro 28 %), con el hueco bajo el vidrio borrado.
            p.setColor(0x47000000);
            p.setMaskFilter(new BlurMaskFilter(8, BlurMaskFilter.Blur.NORMAL));
            g.drawRoundRect(new RectF(rect.left, rect.top + 2, rect.right, rect.bottom + 2), r, r, p);
            p.setMaskFilter(null);
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            g.drawRoundRect(rect, r, r, p);
            p.setXfermode(null);
            // Cuerpo.
            if (light) p.setColor(0xB3FFFFFF);
            else p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0x38FFFFFF, 0x1AFFFFFF, Shader.TileMode.CLAMP));
            g.drawRoundRect(rect, r, r, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            RectF edge = new RectF(rect.left + 0.5f, rect.top + 0.5f, rect.right - 0.5f, rect.bottom - 0.5f);
            // Filo especular arriba: blanco 75 % en el centro, apagado en los lados.
            g.save();
            g.clipRect(rect.left, rect.top, rect.right, rect.centerY());
            p.setShader(new LinearGradient(rect.left, 0, rect.right, 0,
                    new int[]{0x00FFFFFF, 0xBFFFFFFF, 0xBFFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            g.drawRoundRect(edge, r, r, p);
            g.restore();
            // Contraluz abajo: blanco 25 %.
            g.save();
            g.clipRect(rect.left, rect.centerY(), rect.right, rect.bottom);
            p.setShader(null);
            p.setColor(0x40FFFFFF);
            g.drawRoundRect(edge, r, r, p);
            g.restore();
            glass.put(key, b);
        }
        c.drawBitmap(b, x - PAD, y - PAD, null);
    }

    /** Lente de selección horneada (las listas la deslizan con drawLensTall). */
    public static void drawLens(Canvas c, float x, float y, int w, boolean light, boolean holding) {
        c.drawBitmap(lensBitmap(w, light, holding), x - 4, y - 4, null);
    }

    private static Bitmap lensBitmap(int w, boolean light, boolean holding) {
        String key = "l" + w + (light ? "L" : "D") + (holding ? "H" : "");
        Bitmap b = glass.get(key);
        if (b == null) {
            int h = ROW_H, r = ROW_H / 2;
            b = Bitmap.createBitmap(w + 8, h + 8, Bitmap.Config.ARGB_8888);
            Canvas g = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF rect = new RectF(4, 4, 4 + w, 4 + h);
            p.setColor(light ? 0x26000000 : 0x40000000);
            p.setMaskFilter(new BlurMaskFilter(2, BlurMaskFilter.Blur.NORMAL));
            g.drawRoundRect(new RectF(rect.left, rect.top + 1, rect.right, rect.bottom + 1), r, r, p);
            p.setMaskFilter(null);
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            g.drawRoundRect(rect, r, r, p);
            p.setXfermode(null);
            int base = light ? (holding ? 0xB3FFFFFF : 0xD9FFFFFF) : (holding ? 0x57FFFFFF : 0x29FFFFFF);
            p.setColor(base);
            g.drawRoundRect(rect, r, r, p);
            p.setStyle(Paint.Style.STROKE);
            // Espesor: luz que entra arriba y rebota abajo, por dentro del canto.
            p.setStrokeWidth(4f);
            p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{0x4DFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x2EFFFFFF}, new float[]{0f, 0.38f, 0.66f, 1f}, Shader.TileMode.CLAMP));
            g.drawRoundRect(new RectF(rect.left + 2, rect.top + 2, rect.right - 2, rect.bottom - 2), r - 2, r - 2, p);
            // Borde cromático en los extremos.
            p.setStrokeWidth(1.2f);
            p.setShader(new LinearGradient(rect.left, 0, rect.right, 0,
                    new int[]{0x66FFA070, 0x00FFFFFF, 0x00FFFFFF, 0x6670C8FF}, new float[]{0f, 0.1f, 0.9f, 1f}, Shader.TileMode.CLAMP));
            g.drawRoundRect(new RectF(rect.left + 1.4f, rect.top + 1.4f, rect.right - 1.4f, rect.bottom - 1.4f), r - 1.4f, r - 1.4f, p);
            p.setStrokeWidth(1f);
            p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{light ? 0xFFFFFFFF : 0xBFFFFFFF, 0x1AFFFFFF, light ? 0x33FFFFFF : 0x40FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            g.drawRoundRect(new RectF(rect.left + 0.5f, rect.top + 0.5f, rect.right - 0.5f, rect.bottom - 0.5f), r, r, p);
            glass.put(key, b);
        }
        return b;
    }

    private static final android.graphics.Rect lensSrc = new android.graphics.Rect();
    private static final RectF lensDst = new RectF();

    /**
     * Lente de alto h (≥ ROW_H) para el deslizamiento líquido: las dos mitades
     * del bitmap horneado van a 1:1 y solo la fila central se estira (un
     * nine-patch hecho en código), así que no hay bordes borrosos.
     */
    public static void drawLensTall(Canvas c, float x, float y, int w, float h, boolean light) {
        if (h <= ROW_H + 0.5f) { drawLens(c, x, y, w, light, false); return; }
        Bitmap b = lensBitmap(w, light, false);
        int half = 4 + ROW_H / 2, bw = b.getWidth(), bh = b.getHeight();
        lensSrc.set(0, 0, bw, half);
        lensDst.set(x - 4, y - 4, x - 4 + bw, y - 4 + half);
        c.drawBitmap(b, lensSrc, lensDst, null);
        lensSrc.set(0, half - 1, bw, half);
        lensDst.set(x - 4, y - 4 + half, x - 4 + bw, y + h + 4 - (bh - half));
        c.drawBitmap(b, lensSrc, lensDst, null);
        lensSrc.set(0, half, bw, bh);
        lensDst.set(x - 4, y + h + 4 - (bh - half), x - 4 + bw, y + h + 4);
        c.drawBitmap(b, lensSrc, lensDst, null);
    }

    // --- Lente líquida (refracción real) ----------------------------------------------
    // El vidrio de Apple no es un chip translúcido: dobla lo que tiene debajo.
    // Aquí lo que hay debajo de la lente se conoce (fondo + panel, estáticos),
    // así que se vuelve a dibujar a través de la lente con BitmapShader:
    //   · anillos concéntricos con más aumento hacia el canto (un bisel que
    //     curva la imagen, sobre todo en vertical, como una varilla de vidrio);
    //   · la imagen se arrastra un poco con la velocidad (inercia del líquido);
    //   · espesor: luz interior arriba, contraluz abajo, filo especular que se
    //     desliza con el movimiento y un leve borde cromático en los extremos.
    // Todo vectorial y con objetos reutilizados: ningún objeto nuevo por cuadro.
    private static final float[] RING_INSET = {0f, 2f, 4.5f, 8f};
    private static final float[] RING_SX = {1.09f, 1.065f, 1.045f, 1.03f};
    private static final float[] RING_SY = {1.55f, 1.32f, 1.15f, 1.06f};
    private static final Bitmap[] lensBack = new Bitmap[2];
    private static final BitmapShader[][] ringShaders = new BitmapShader[2][RING_INSET.length];
    private static int lensSlot;
    private static final android.graphics.Matrix lensM = new android.graphics.Matrix();
    private static final Paint lensP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final RectF lensR = new RectF();
    private static final android.graphics.Rect shSrc = new android.graphics.Rect();
    // Degradados en coordenadas 0…1; cada cuadro solo se les cambia la matriz.
    private static final LinearGradient gThick = new LinearGradient(0, 0, 0, 1,
            new int[]{0x4DFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x2EFFFFFF}, new float[]{0f, 0.38f, 0.66f, 1f}, Shader.TileMode.CLAMP);
    private static final LinearGradient gRim = new LinearGradient(0, 0, 0, 1,
            // Filo de Liquid Glass: brilla arriba, se apaga en los costados (un trazo
            // uniforme todo alrededor lo hacía parecer plástico) y refleja abajo.
            new int[]{0xCCFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x4DFFFFFF}, new float[]{0f, 0.42f, 0.62f, 1f}, Shader.TileMode.CLAMP);
    private static final LinearGradient gFringe = new LinearGradient(0, 0, 1, 0,
            new int[]{0x66FFA070, 0x00FFFFFF, 0x00FFFFFF, 0x6670C8FF}, new float[]{0f, 0.1f, 0.9f, 1f}, Shader.TileMode.CLAMP);
    private static final LinearGradient gSpec = new LinearGradient(0, 0, 1, 0,
            new int[]{0x00FFFFFF, 0xFFFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
    private static final LinearGradient gCaustic = new LinearGradient(0, 0, 1, 0,
            new int[]{0x00FFFFFF, 0xFFFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);

    /**
     * Lo que se ve bajo las filas de una lista (fondo atenuado + panel), para
     * refractarlo. 220 px de ancho bastan: la lente vive en el panel izquierdo.
     */
    public static Bitmap listBackdrop(float dim, int panelY, int panelH, float tint, boolean light) {
        String key = "b" + dim + "y" + panelY + "h" + panelH + "t" + tint + (light ? "L" : "D") + wallpaperName;
        Bitmap b = glass.get(key);
        if (b == null) {
            b = Bitmap.createBitmap(220, H, Bitmap.Config.RGB_565);
            Canvas g = new Canvas(b);
            drawWallpaper(g, dim);
            drawPanel(g, 3, panelY, 210, panelH, 26, tint, light);
            glass.put(key, b);
        }
        return b;
    }

    private static Bitmap lensShadow(int w, boolean light) {
        String key = "s" + w + (light ? "L" : "D");
        Bitmap b = glass.get(key);
        if (b == null) {
            int h = ROW_H, r = ROW_H / 2;
            b = Bitmap.createBitmap(w + 16, h + 16, Bitmap.Config.ARGB_8888);
            Canvas g = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF rect = new RectF(8, 8, 8 + w, 8 + h);
            // Sombra de contacto (cerca y oscura) + sombra de elevación (amplia y suave).
            p.setColor(light ? 0x1F000000 : 0x33000000);
            p.setMaskFilter(new BlurMaskFilter(6, BlurMaskFilter.Blur.NORMAL));
            g.drawRoundRect(new RectF(rect.left + 2, rect.top + 3, rect.right - 2, rect.bottom + 3), r, r, p);
            p.setColor(light ? 0x26000000 : 0x4D000000);
            p.setMaskFilter(new BlurMaskFilter(1.5f, BlurMaskFilter.Blur.NORMAL));
            g.drawRoundRect(new RectF(rect.left, rect.top + 1, rect.right, rect.bottom + 1), r, r, p);
            p.setMaskFilter(null);
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            g.drawRoundRect(rect, r, r, p);
            glass.put(key, b);
        }
        return b;
    }

    private static void unit(Shader sh, float x, float y, float w, float h) {
        lensM.setScale(w, h);
        lensM.postTranslate(x, y);
        sh.setLocalMatrix(lensM);
    }

    /**
     * Lente líquida en (x, y) de w × h. backdrop: lo que hay debajo en
     * coordenadas de pantalla (null = sin refracción). baseW: ancho en reposo.
     * vy: velocidad vertical en px/s (arrastra la imagen y mueve los brillos).
     * press: 0…1, el dedo «apoyado»: la lente se abomba, aumenta y se ilumina.
     */
    public static void drawLiquidLens(Canvas c, Bitmap backdrop, float x, float y, float w, float h,
                                      int baseW, boolean light, float vy, float press) {
        drawLiquidLens(c, backdrop, x, y, w, h, -1, baseW, light, vy, press, -1);
    }

    /** Esquina en pantalla del backdrop siguiente (hojas con bitmap propio); vuelve a 0 tras dibujar. */
    private static float backX, backY;

    public static void drawLiquidLens(Canvas c, Bitmap backdrop, float bx, float by, float x, float y, float w, float h,
                                      float rr, boolean light, float vy, float press, int veilA) {
        backX = bx;
        backY = by;
        try {
            drawLiquidLens(c, backdrop, x, y, w, h, rr, 0, light, vy, press, veilA);
        } finally {
            backX = backY = 0;
        }
    }

    /**
     * Como la anterior, con radio r (−1 = cápsula), sin sombra si baseW ≤ 0 y
     * con el velo blanco veil (alfa 0…255; −1 = el de siempre).
     */
    public static void drawLiquidLens(Canvas c, Bitmap backdrop, float x, float y, float w, float h, float rr,
                                      int baseW, boolean light, float vy, float press, int veilA) {
        // Enteros: el renderizador de 4.2 cachea las formas por tamaño.
        x = Math.round(x); y = Math.round(y); w = Math.round(w); h = Math.round(h);
        float r = rr < 0 ? Math.min(h, w) / 2f : Math.min(Math.round(rr), Math.min(h, w) / 2f);
        float cx = x + w / 2f, cy = y + h / 2f;
        float speed = Math.max(-1f, Math.min(1f, vy / 900f));   // −1…1

        // 1. Sombra horneada (nine-slice vertical; se estrecha con la lente).
        if (baseW > 0) drawLensShadow(c, x, y, w, h, baseW, light);
        drawLensBody(c, backdrop, x, y, w, h, r, cx, cy, speed, light, vy, press, veilA);
    }

    private static void drawLensShadow(Canvas c, float x, float y, float w, float h, int baseW, boolean light) {
        Bitmap sh = lensShadow(baseW, light);
        int bw = sh.getWidth(), bh = sh.getHeight(), half = 8 + ROW_H / 2;
        float sx0 = x - 8, sx1 = x + w + 8;
        shSrc.set(0, 0, bw, half);
        lensR.set(sx0, y - 8, sx1, y - 8 + half);
        c.drawBitmap(sh, shSrc, lensR, bmp);
        if (h > ROW_H) {
            shSrc.set(0, half - 1, bw, half);
            lensR.set(sx0, y - 8 + half, sx1, y + h + 8 - (bh - half));
            c.drawBitmap(sh, shSrc, lensR, bmp);
        }
        shSrc.set(0, half, bw, bh);
        lensR.set(sx0, y + h + 8 - (bh - half), sx1, y + h + 8);
        c.drawBitmap(sh, shSrc, lensR, bmp);
    }

    private static void drawLensBody(Canvas c, Bitmap backdrop, float x, float y, float w, float h, float r,
                                     float cx, float cy, float speed, boolean light, float vy, float press, int veilA) {
        // 2. Refracción: del canto al centro, cada anillo con menos aumento.
        lensP.setStyle(Paint.Style.FILL);
        if (backdrop != null) {
            int slot = backdrop == lensBack[0] ? 0 : backdrop == lensBack[1] ? 1 : -1;
            if (slot < 0) {
                slot = lensSlot;
                lensSlot ^= 1;
                lensBack[slot] = backdrop;
                for (int i = 0; i < RING_INSET.length; i++) {
                    ringShaders[slot][i] = new BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                }
            }
            BitmapShader[] ringShader = ringShaders[slot];
            float lag = Math.max(-7f, Math.min(7f, -vy * 0.008f));
            float swell = 1f + 0.8f * press + 0.5f * Math.abs(speed);
            lensP.setColor(0xFFFFFFFF);
            for (int i = 0; i < RING_INSET.length; i++) {
                float in = RING_INSET[i];
                if (in * 2 >= h - 2) break;
                float sx = 1f + (RING_SX[i] - 1f) * swell, sy = 1f + (RING_SY[i] - 1f) * swell;
                lensM.setTranslate(backX - cx, backY - cy - lag * (1f - i * 0.2f));
                lensM.postScale(sx, sy);
                lensM.postTranslate(cx, cy);
                ringShader[i].setLocalMatrix(lensM);
                lensP.setShader(ringShader[i]);
                lensR.set(x + in, y + in, x + w - in, y + h - in);
                c.drawRoundRect(lensR, r - in, r - in, lensP);
            }
        }

        // 3. Cuerpo: un velo blanco (más en vidrio claro); se ilumina al pulsar.
        lensP.setShader(null);
        int veil = veilA >= 0 ? veilA : backdrop == null ? (light ? 0xD9 : 0x29) : (light ? 0x80 : 0x1C);
        veil = Math.min(255, veil + (int) (press * 0x26));
        lensP.setColor(veil << 24 | 0xFFFFFF);   // la gota siempre clara; con fondos muy claros se oscurece la columna (drawPanel)
        lensR.set(x, y, x + w, y + h);
        c.drawRoundRect(lensR, r, r, lensP);

        // 4. Espesor: luz que entra arriba y rebota abajo, por dentro del canto.
        lensP.setColor(0xFFFFFFFF);
        lensP.setStyle(Paint.Style.STROKE);
        lensP.setStrokeWidth(4f);
        unit(gThick, 0, y, 1, h);
        lensP.setShader(gThick);
        lensR.set(x + 2, y + 2, x + w - 2, y + h - 2);
        c.drawRoundRect(lensR, r - 2, r - 2, lensP);

        // 5. Borde cromático en los extremos (cálido a la izquierda, frío a la derecha).
        lensP.setStrokeWidth(1.2f);
        unit(gFringe, x, 0, w, 1);
        lensP.setShader(gFringe);
        lensR.set(x + 1.4f, y + 1.4f, x + w - 1.4f, y + h - 1.4f);
        c.drawRoundRect(lensR, r - 1.4f, r - 1.4f, lensP);

        // 6. Filo: luz arriba, apagado a media altura, contraluz abajo.
        lensP.setStrokeWidth(1f);
        unit(gRim, 0, y, 1, h);
        lensP.setShader(gRim);
        lensR.set(x + 0.5f, y + 0.5f, x + w - 0.5f, y + h - 0.5f);
        c.drawRoundRect(lensR, r, r, lensP);

        // 7. Brillo especular arriba y cáustica abajo: con el movimiento, la luz
        //    se desliza a lo largo del canto como en un líquido que se mece.
        float hx = 0.3f - 0.14f * speed, spread = w * 0.55f;
        lensP.setStrokeWidth(1.6f);
        int specA = (int) (0xE6 * (1f - 0.35f * Math.max(0f, speed)) + 0x19 * press);
        lensP.setAlpha(Math.min(255, specA));
        unit(gSpec, x + hx * w - spread / 2, 0, spread, 1);
        lensP.setShader(gSpec);
        c.save();
        c.clipRect(x - 1, y - 1, x + w + 1, y + h * 0.45f);
        c.drawRoundRect(lensR, r, r, lensP);
        c.restore();
        lensP.setAlpha(Math.min(255, (int) (0x4D + 0x80 * Math.abs(speed) + 0x33 * press)));
        unit(gCaustic, x + (1f - hx) * w - spread / 2, 0, spread, 1);
        lensP.setShader(gCaustic);
        c.save();
        c.clipRect(x - 1, y + h * 0.55f, x + w + 1, y + h + 1);
        c.drawRoundRect(lensR, r, r, lensP);
        c.restore();
        lensP.setShader(null);
        lensP.setAlpha(255);
        lensP.setStyle(Paint.Style.FILL);
    }

    private static final RectF glowRect = new RectF();

    /** Brillo extra sobre la lente (0…1): la pulsación larga «cargándose». */
    public static void drawLensGlow(Canvas c, float x, float y, int w, float amount) {
        fill.setShader(null);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(((int) (amount * 0x40)) << 24 | 0xFFFFFF);
        glowRect.set(x, y, x + w, y + ROW_H);
        c.drawRoundRect(glowRect, ROW_H / 2f, ROW_H / 2f, fill);
    }

    // --- Texto ------------------------------------------------------------------
    public static TextPaint text(Typeface tf, float size, int color) {
        text.setTypeface(tf);
        text.setTextSize(size);
        text.setColor(color);
        text.setTextAlign(Paint.Align.LEFT);
        text.clearShadowLayer();
        return text;
    }

    /** Dibuja `s` recortado con «…» a `maxW` px. La línea base es y. */
    public static void drawText(Canvas c, CharSequence s, float x, float y, float maxW) {
        CharSequence t = TextUtils.ellipsize(L.t(s), text, maxW, TextUtils.TruncateAt.END);
        c.drawText(t, 0, t.length(), x, y, text);
    }

    /** Como drawText, centrado en cx. */
    public static void drawTextCentered(Canvas c, CharSequence s, float cx, float y, float maxW) {
        CharSequence t = TextUtils.ellipsize(L.t(s), text, maxW, TextUtils.TruncateAt.END);
        Paint.Align old = text.getTextAlign();
        text.setTextAlign(Paint.Align.CENTER);
        c.drawText(t, 0, t.length(), cx, y, text);
        text.setTextAlign(old);
    }

    private static final SimpleDateFormat CLOCK24 = new SimpleDateFormat("H:mm", Locale.getDefault());
    private static final SimpleDateFormat CLOCK12 = new SimpleDateFormat("h:mm", Locale.getDefault());
    private static final Date clockDate = new Date();
    private static String clockText;
    private static long clockMinute = -1;
    private static boolean clockWas24;

    /** Hora de la barra. Se formatea una vez por minuto: antes creaba objetos en cada cuadro. */
    public static String clock() {
        long now = System.currentTimeMillis(), minute = now / 60000;
        boolean h24 = Prefs.clock24();
        if (minute != clockMinute || h24 != clockWas24 || clockText == null) {
            clockMinute = minute;
            clockWas24 = h24;
            clockDate.setTime(now);
            clockText = (h24 ? CLOCK24 : CLOCK12).format(clockDate);
        }
        return clockText;
    }

    private static final RectF battRect = new RectF();   // reutilizado: sin objetos por cuadro
    public static final int GREEN = 0xFF34C759, CHARGE_GREEN = 0xFF6EDC6E, RED = 0xFFFF453A;

    /** Rayo en una caja de 1 × 1 (se escala al dibujar): el de la carga de iOS. */
    public static final android.graphics.Path BOLT = new android.graphics.Path();
    static {
        BOLT.moveTo(0.62f, 0f);
        BOLT.lineTo(0.10f, 0.58f);
        BOLT.lineTo(0.47f, 0.58f);
        BOLT.lineTo(0.36f, 1f);
        BOLT.lineTo(0.90f, 0.40f);
        BOLT.lineTo(0.53f, 0.40f);
        BOLT.close();
    }

    /** Rayo de w × h con su esquina en (x, y). */
    public static void drawBolt(Canvas c, float x, float y, float w, float h, Paint p) {
        c.save();
        c.translate(x, y);
        c.scale(w, h);
        c.drawPath(BOLT, p);
        c.restore();
    }

    /**
     * Batería (y su %, si se muestra) alineada a la derecha en `right`.
     * Cargando: relleno verde con el rayo encima (recortado con un halo del
     * color del contorno, como en iOS). A partir del 20 % sin cargar, roja.
     * Devuelve el borde izquierdo de lo dibujado, para poner los iconos de
     * estado a su izquierda sin chocar (el ancho del % cambia: «9 %» / «100 %»).
     */
    public static float drawBattery(Canvas c, float right, float cy, int color) {
        float w = 22, h = 11;
        float x = right - w - 2, y = cy - h / 2;
        boolean low = battery <= 20 && !charging;
        Paint p = fill;
        p.setShader(null);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        battRect.set(x, y, x + w, y + h);
        c.drawRoundRect(battRect, 3, 3, p);
        p.setStyle(Paint.Style.FILL);
        c.drawRect(x + w + 0.5f, cy - 2, x + w + 2, cy + 2, p);
        float inner = (w - 4) * Math.max(0.06f, battery / 100f);
        p.setColor(charging ? GREEN : low ? RED : color);
        battRect.set(x + 2, y + 2, x + 2 + inner, y + h - 2);
        c.drawRoundRect(battRect, 1, 1, p);
        if (charging) {
            // Halo oscuro y rayo claro: se lee sobre el verde y sobre el hueco vacío.
            p.setColor(0xB3000000);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.17f);       // en unidades del rayo (se escala ×9): ≈ 1,5 px
            p.setStrokeJoin(Paint.Join.ROUND);
            drawBolt(c, x + w / 2 - 4.5f, cy - 6.5f, 9, 13, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            drawBolt(c, x + w / 2 - 4.5f, cy - 6.5f, 9, 13, p);
        }
        if (Prefs.batteryPct() || charging) {
            text(medium, 12, charging ? GREEN : low ? RED : color);
            text.setTextAlign(Paint.Align.RIGHT);
            String pct = battery + " %";
            c.drawText(pct, x - 6, cy + 4, text);
            text.setTextAlign(Paint.Align.LEFT);
            return x - 6 - text.measureText(pct);
        }
        return x;
    }

    /** Tono estable a partir de un texto: para carátulas que faltan. */
    public static int hue(String s) {
        return (s == null ? 0 : (s.hashCode() & 0x7fffffff)) % 360;
    }

    public static int hsl(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s;
        float x = c * (1 - Math.abs((h / 60f) % 2 - 1));
        float m = l - c / 2;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return Color.rgb((int) ((r + m) * 255), (int) ((g + m) * 255), (int) ((b + m) * 255));
    }
}

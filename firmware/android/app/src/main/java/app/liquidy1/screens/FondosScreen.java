package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.InputStream;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.ArtCache;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Tiles;

/**
 * Selector de fondo (Ajustes → Pantalla → Fondo), como el de iOS: a la
 * izquierda los nombres; a la derecha, una tarjeta con el fondo y una maqueta
 * diminuta de Home encima, para ver cómo queda antes de elegirlo. El centro lo
 * pone; el actual lleva ✓. Las miniaturas se hornean al verlas (redondeadas,
 * con filo de vidrio y sombra) y se guardan las últimas cuatro.
 *
 * Background picker (Ajustes → Pantalla → Fondo), like iOS: names on the left;
 * on the right, a card with the background and a tiny Home mockup on top, to see
 * how it looks before choosing. The center sets it; the current one has ✓.
 * Thumbnails are baked when seen (rounded, with a glass edge and shadow) and the
 * last four are cached.
 */
public final class FondosScreen extends ListScreen {
    private static final int CW = 232, CH = 174, CX = 236, CY = 64, R = 16, PAD = 8;
    private static final android.util.LruCache<String, Bitmap> cards = new android.util.LruCache<>(4);

    public FondosScreen(final LiquidActivity app) {
        super(app, "Fondo", null);
        final String[] names = Look.wallpapers();
        for (final String name : names) {
            items.add(new Item(name)
                    .value(() -> name.equals(Prefs.wallpaper()) ? "Actual" : "")
                    .preview((c, s, it) -> drawCard(c, name))
                    .onSelect(() -> {
                        if (name.equals(Prefs.wallpaper())) { app.click.edge(); return; }
                        Prefs.put("wallpaper", name);
                        ArtCache.clear();
                        Tiles.clear();
                        app.click.step(0);
                        app.toast("Fondo: " + name);
                        app.refresh();
                    }));
        }
        int cur = 0;
        for (int i = 0; i < names.length; i++) if (names[i].equals(Prefs.wallpaper())) cur = i;
        sel = cur;
        top = Math.max(0, Math.min(cur - 3, items.size() - Look.ROWS));
    }

    private void drawCard(Canvas c, String name) {
        Bitmap b = card(name);
        if (b != null) c.drawBitmap(b, CX - PAD, CY - PAD, Look.bmp);
        boolean current = name.equals(Prefs.wallpaper());
        Look.text(Look.semibold, 17, Look.captionInk());
        captionShadow();
        Look.drawTextCentered(c, name, CX + CW / 2f, CY + CH + 34, 240);
        Look.text(Look.medium, 14, Look.captionInk2());
        captionShadow();
        Look.drawTextCentered(c, current ? "En uso" : "Pulsa el centro para usarlo", CX + CW / 2f, CY + CH + 56, 240);
        Look.text.clearShadowLayer();
        if (current) {                       // ✓ en un disco verde, en la esquina de la tarjeta · ✓ on a green disc, in the card's corner
            Paint p = Look.fill;
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Look.GREEN);
            c.drawCircle(CX + CW - 18, CY + 18, 12, p);
            Icons.draw(c, "check", CX + CW - 25, CY + 11, 14, 0xFFFFFFFF);
        }
    }

    /** Miniatura horneada: fondo, maqueta de Home, filo de vidrio y sombra. · Baked thumbnail: background, Home mockup, glass edge and shadow. */
    private Bitmap card(String name) {
        Bitmap b = cards.get(name);
        if (b != null) return b;
        Bitmap wall = Look.wallpaperBitmap(name);
        if (wall == null) return null;
        b = Bitmap.createBitmap(CW + PAD * 2, CH + PAD * 2, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF r = new RectF(PAD, PAD, PAD + CW, PAD + CH);
        p.setColor(0x66000000);
        p.setMaskFilter(new android.graphics.BlurMaskFilter(6, android.graphics.BlurMaskFilter.Blur.NORMAL));
        g.drawRoundRect(new RectF(r.left, r.top + 3, r.right, r.bottom + 3), R, R, p);
        p.setMaskFilter(null);
        // Fondo escalado a la tarjeta, recortado en redondo. · Background scaled to the card, cropped rounded.
        BitmapShader sh = new BitmapShader(wall, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix();
        float k = CW / (float) Look.W;
        m.setScale(k, k);
        m.postTranslate(PAD, PAD);
        sh.setLocalMatrix(m);
        p.setShader(sh);
        g.drawRoundRect(r, R, R, p);
        p.setShader(null);
        // Maqueta de Home a escala: panel de vidrio con siete filas y la primera elegida. · Scaled Home mockup: glass panel with seven rows and the first one selected.
        boolean light = luminance(wall) > 0.55f;
        float px = PAD + 3 * k, py = PAD + 3 * k, pw = 210 * k, ph = 354 * k;
        p.setColor(light ? 0x9EFAFAFC : 0x6B10141C);
        g.drawRoundRect(new RectF(px, py, px + pw, py + ph), 26 * k, 26 * k, p);
        int ink = light ? 0x991B1D22 : 0x99FCF9F5;
        for (int i = 0; i < 7; i++) {
            float ry = PAD + (44 + i * 44) * k;
            if (i == 0) {
                p.setColor(light ? 0xD9FFFFFF : 0x33FFFFFF);
                g.drawRoundRect(new RectF(PAD + 8 * k, ry, PAD + 208 * k, ry + 42 * k), 21 * k, 21 * k, p);
            }
            p.setColor(ink);
            g.drawRoundRect(new RectF(PAD + 22 * k, ry + 17 * k, PAD + (22 + 110 - i * 7) * k, ry + 25 * k), 4 * k, 4 * k, p);
        }
        // Filo de vidrio: luz arriba, contraluz abajo. · Glass edge: light on top, backlight below.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom, new int[]{0xCCFFFFFF, 0x1FFFFFFF, 0x4DFFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        g.drawRoundRect(new RectF(r.left + 0.75f, r.top + 0.75f, r.right - 0.75f, r.bottom - 0.75f), R, R, p);
        wall.recycle();
        cards.put(name, b);
        return b;
    }

    /** Luminancia media de la zona del panel (como Look.lightGlass). · Average luminance of the panel area (like Look.lightGlass). */
    private static float luminance(Bitmap w) {
        Bitmap s = Bitmap.createScaledBitmap(w, 48, 36, true);
        double sum = 0;
        for (int y = 0; y < 36; y++) for (int x = 0; x < 22; x++) {
            int c = s.getPixel(x, y);
            sum += (0.2126 * ((c >> 16) & 0xff) + 0.7152 * ((c >> 8) & 0xff) + 0.0722 * (c & 0xff)) / 255.0;
        }
        return (float) (sum / (36 * 22));
    }

}

package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Anim;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.L;
import app.liquidy1.ui.Look;

/**
 * Primer inicio tras una instalación limpia: idioma y lo justo para usar el Y1
 * a ciegas (rueda, centro, ↩, menú ⋯, Centro de control, volver al software
 * original y cómo cargar música). Una idea por página, como la configuración
 * de un iPhone. El centro avanza, ↩ retrocede y la rueda elige el idioma en la
 * primera. Se muestra una sola vez (Prefs «bienvenida»); se repite desde
 * Ajustes → Sistema → «Ver la bienvenida».
 *
 * First launch after a clean install: language and just enough to use the Y1
 * blind (wheel, center, ↩, ⋯ menu, Control Center, return to the original
 * software and how to load music). One idea per page, like iPhone setup. Center
 * advances, ↩ goes back and the wheel picks the language on the first page.
 * Shown only once (Prefs «bienvenida»); repeatable from Ajustes → Sistema →
 * «Ver la bienvenida».
 */
public final class BienvenidaScreen extends Screen {
    public static final String KEY = "bienvenida";

    /** Pendiente solo en una instalación nueva: quien ya usaba Liquid (con ajustes guardados) no la ve. · Pending only on a new install: anyone already using Liquid (with saved settings) does not see it. */
    public static boolean pending() {
        if (Prefs.bool(KEY, false)) return false;
        if (Prefs.raw().getAll().size() > 3) { Prefs.put(KEY, true); return false; }
        return true;
    }

    private static final String[][] ES = {
            {null, null},
            {"Rueda, centro y ↩", "Gira la rueda para moverte por las listas. El centro elige. ↩ vuelve atrás.\n\nEn Now Playing la rueda cambia el volumen."},
            {"Mantén el centro", "Mantén pulsado el centro en cualquier pantalla para ver sus opciones: ir al álbum, letra, cola, aleatorio…"},
            {"Centro de control", "En la primera fila de Home, gira tres muescas hacia arriba para abrirlo. Ahí están el bloqueo, la linterna, el temporizador, el brillo, el Bluetooth y el sonido."},
            {"El software original", "Mantén ↩ cinco segundos para ir al software original (o a Rockbox). Para volver a Liquid, mantenlo otros cinco."},
            {"Tu música", "Conecta el Y1 al ordenador y copia tu música a la tarjeta, en carpetas o como quieras. Liquid la encuentra solo.\n\nPulsa el centro para empezar."},
    };
    private static final String[][] EN = {
            {null, null},
            {"Wheel, center and ↩", "Turn the wheel to move through lists. The center button selects. ↩ goes back.\n\nIn Now Playing the wheel changes the volume."},
            {"Hold the center", "Hold the center button on any screen to see its options: go to album, lyrics, queue, shuffle…"},
            {"Control Center", "On the first row of Home, turn the wheel up three clicks to open it. It holds the lock, flashlight, sleep timer, brightness, Bluetooth and sound."},
            {"The original software", "Hold ↩ for five seconds to switch to the original software (or Rockbox). Hold it again to come back to Liquid."},
            {"Your music", "Connect the Y1 to your computer and copy your music to the card, in folders or however you like. Liquid finds it on its own.\n\nPress the center button to begin."},
    };
    private static final String[] ICONS = {null, "c", "list", "sliders", "repeat", "note"};

    private int page;
    private int lang;                      // 0 Español, 1 English · 0 Spanish, 1 English
    private final Anim pageA = new Anim(1);
    private final app.liquidy1.ui.Spring langLens = new app.liquidy1.ui.Spring(0, 0.74f, 0.26f);
    private StaticLayout body;
    private int bodyFor = -1;
    private boolean bodyEnglish;

    public BienvenidaScreen(LiquidActivity app) {
        super(app, null);
        lang = L.english() ? 1 : 0;
        langLens.snap(lang);
    }

    @Override public boolean isHome() { return true; }   // no se sale con ↩ en la primera página · ↩ does not leave on the first page

    @Override public void onWheel(int dir, int speed) {
        if (page != 0) { app.click.edge(); return; }
        int n = Math.max(0, Math.min(1, lang + dir));
        if (n == lang) { app.click.edge(); return; }
        lang = n;
        Prefs.put("idioma", L.LANGS[lang]);
        L.clear();
        langLens.to(lang);
        app.click.step(0);
        invalidate();
    }

    @Override public void onCenter() {
        app.click.step(0);
        if (page < ES.length - 1) { go(page + 1); return; }
        Prefs.put(KEY, true);
        app.nav.pop();
    }

    @Override public boolean onBack() {
        if (page > 0) go(page - 1);
        else app.click.edge();
        return true;
    }

    private void go(int p) {
        page = p;
        if (Prefs.reduced()) pageA.snap(1);
        else { pageA.snap(0); pageA.to(1, 260L, Ease.OUT); }
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        boolean en = lang == 1;
        Look.drawWallpaper(c, 0.35f);
        Look.text(Look.semibold, 15, Look.CREAM);
        c.drawText(Look.clock(), 20, 27, Look.text);
        Look.drawBattery(c, 462, 22, Look.CREAM);

        float k = pageA.get();
        if (pageA.running()) postInvalidateOnAnimation();
        int save = c.saveLayerAlpha(0, 40, 480, 330, (int) (255 * k), Canvas.ALL_SAVE_FLAG);
        if (!Prefs.reduced()) c.translate((1f - k) * 24f, 0);
        if (page == 0) drawLanguage(c, en);
        else drawPage(c, en);
        c.restoreToCount(save);

        // Puntos de página y la pista de abajo. · Page dots and the hint below.
        Paint pt = Look.fill;
        pt.setShader(null);
        pt.setStyle(Paint.Style.FILL);
        int n = ES.length;
        float x0 = 240 - (n - 1) * 7f;
        for (int i = 0; i < n; i++) {
            pt.setColor(i == page ? Look.CREAM : 0x59FCF9F5);
            c.drawCircle(x0 + i * 14, 338, i == page ? 3.5f : 3f, pt);
        }
    }

    private void drawLanguage(Canvas c, boolean en) {
        Look.text(Look.semibold, 30, Look.CREAM);
        Paint.Align old = Look.text.getTextAlign();
        Look.text.setTextAlign(Paint.Align.CENTER);
        c.drawText(en ? "Hello" : "Hola", 240, 92, Look.text);
        Look.text(Look.medium, 15, Look.CREAM_2);
        Look.text.setTextAlign(Paint.Align.CENTER);
        c.drawText(en ? "Choose a language with the wheel" : "Elige el idioma con la rueda", 240, 120, Look.text);
        Look.text.setTextAlign(old);
        // Dos cápsulas; una gota de vidrio se desliza a la elegida. · Two pills; a glass drop slides to the chosen one.
        float y = 150, w = 300, h = 52, x = 90;
        Look.drawPanel(c, x, y, (int) w, (int) (2 * h + 12), 26, 0.4f, false);
        float ly = y + 6 + langLens.get() * (h + 0);
        Look.drawLiquidLens(c, null, 0, 0, x + 6, ly, w - 12, h - 6, -1, false, 0f, 0f, 0x40);
        if (langLens.running()) postInvalidateOnAnimation();
        String[] names = {"Español", "English"};
        for (int i = 0; i < 2; i++) {
            Look.text(i == lang ? Look.semibold : Look.medium, 18, Look.CREAM);
            c.drawText(names[i], x + 28, y + 6 + i * h + 31, Look.text);
            if (i == lang) Icons.draw(c, "check", x + w - 46, y + 6 + i * h + 14, 18, Look.CREAM);
        }
        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.text.setTextAlign(Paint.Align.CENTER);
        c.drawText(en ? "Center: continue" : "Centro: seguir", 240, 300, Look.text);
        Look.text.setTextAlign(old);
    }

    private void drawPage(Canvas c, boolean en) {
        String[] t = (en ? EN : ES)[page];
        Look.drawPanel(c, 30, 52, 420, 266, 28, 0.45f, false);
        Icons.draw(c, ICONS[page], 58, 80, 34, Look.CREAM);
        Look.text(Look.semibold, 24, Look.CREAM);
        c.drawText(t[0], 106, 106, Look.text);
        if (body == null || bodyFor != page || bodyEnglish != en) {
            TextPaint p = new TextPaint(Look.text);
            p.setTypeface(Look.medium);
            p.setTextSize(17);
            p.setColor(Look.CREAM);
            body = new StaticLayout(t[1], p, 364, Layout.Alignment.ALIGN_NORMAL, 1.22f, 0, false);
            bodyFor = page;
            bodyEnglish = en;
        }
        c.save();
        c.translate(58, 136);
        body.draw(c);
        c.restore();
    }
}

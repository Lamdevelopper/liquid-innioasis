package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.books.Book;
import app.liquidy1.books.PdfPages;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Look;

/**
 * Lector de EPUB y PDF de la carpeta books/.
 *
 * Texto (EPUB, y PDF con texto): la rueda avanza o retrocede línea a línea; el
 * centro y ⏭ pasan página, ⏮ vuelve. Al final de un capítulo se sigue con el
 * siguiente. Página dibujada (PDF sin texto): ⏮ ⏭ y la rueda pasan página y el
 * centro alterna entre la página entera y ampliada (×2), y ampliada la rueda
 * recorre la página de arriba abajo, columna a columna.
 *
 * Se carga y maqueta una unidad (capítulo o página) cada vez en un hilo aparte.
 * La posición se guarda como unidad y carácter: sobrevive a cambiar la letra.
 *
 * EPUB and PDF reader for the books/ folder.
 *
 * Text (EPUB, and PDF with text): the wheel advances or goes back line by line;
 * center and ⏭ turn the page, ⏮ goes back. At the end of a chapter it continues
 * with the next one. Drawn page (PDF without text): ⏮ ⏭ and the wheel turn the
 * page and the center toggles between the full page and zoomed (×2), and when
 * zoomed the wheel scrolls the page top to bottom, column by column.
 *
 * One unit (chapter or page) is loaded and laid out at a time on a separate
 * thread. The position is saved as unit and character: it survives changing the
 * font.
 */
public final class ReaderScreen extends Screen {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final int[] SIZES = {15, 17, 19, 22, 25};
    private static final int X = 24, TOP = 50, W = 432, H = 282;
    private static final int AT_END = -1;

    private final String path;
    private Book book;
    private int unit, gen;
    private boolean loading = true;
    private String error;
    private StaticLayout layout;
    private int topLine;
    // Página dibujada. · Drawn page.
    private Bitmap page;
    private boolean zoom;
    private int panX, panY;
    private boolean forceText;      // el usuario pidió ver como texto · the user asked to see it as text

    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();

    public ReaderScreen(LiquidActivity app, File file) {
        super(app, Book.fileTitle(file.getPath()));
        path = file.getPath();
        Prefs.put("libro.ultimo", path);
        final int g = ++gen;
        String saved = Prefs.str("libro:" + path, "0:0");
        final int u, off;
        int[] p = parse(saved);
        u = p[0];
        off = p[1];
        WORKER.execute(() -> {
            try {
                final Book b = Book.open(path);
                post(() -> {
                    if (g != gen) { b.close(); return; }
                    book = b;
                    title = b.title;
                    load(Math.max(0, Math.min(b.count() - 1, u)), off);
                });
            } catch (final Throwable e) {
                android.util.Log.w("libros", "no se pudo abrir " + path, e);
                post(() -> { loading = false; error = "No se pudo abrir este libro."; invalidate(); });
            }
        });
    }

    private static int[] parse(String s) {
        try {
            String[] a = s.split(":");
            return new int[]{Integer.parseInt(a[0]), Integer.parseInt(a[1])};
        } catch (Exception e) {
            return new int[]{0, 0};
        }
    }

    private static int fontSize() { return SIZES[Math.max(0, Math.min(SIZES.length - 1, Prefs.integer("libro.letra", 2)))]; }

    // Fondos: Vidrio (el fondo de pantalla con el panel), y tres de papel liso. · Backgrounds: Vidrio (the wallpaper with the panel), and three plain-paper ones.
    private static final String[] THEMES = {"Vidrio", "Sepia", "Claro", "Noche"};
    private static final int[] THEME_BG = {0, 0xFFF4ECD8, 0xFFFAFAF7, 0xFF000000};
    private static final int[] THEME_INK = {Look.CREAM, 0xFF5B4636, 0xFF1B1D22, 0xFFB4B4B4};
    private static final int[] THEME_INK2 = {Look.CREAM_2, 0xA05B4636, 0x991B1D22, 0x99B4B4B4};
    private static final String[] FONTS = {"Sans", "Serif", "Mono"};

    private static int theme() { return Math.max(0, Math.min(THEMES.length - 1, Prefs.integer("libro.tema", 0))); }

    private static int font() { return Math.max(0, Math.min(FONTS.length - 1, Prefs.integer("libro.fuente", 0))); }

    private static android.graphics.Typeface typeface() {
        switch (font()) {
            case 1: return android.graphics.Typeface.SERIF;
            case 2: return android.graphics.Typeface.MONOSPACE;
            default: return Look.medium;
        }
    }

    private TextPaint paint() {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(typeface());
        p.setTextSize(fontSize());
        p.setColor(THEME_INK[theme()]);
        return p;
    }

    /** Carga la unidad i y se coloca en el carácter off (AT_END: última página). · Loads unit i and places it at character off (AT_END: last page). */
    private void load(final int i, final int off) {
        final Book b = book;
        if (b == null) return;
        final int g = ++gen;
        loading = true;
        invalidate();
        final boolean text = forceText;
        WORKER.execute(() -> {
            try {
                CharSequence t = b.load(i);
                Bitmap bmp = null;
                StaticLayout l = null;
                if (!text && PdfPages.drawable(b, i, t)) {
                    float asp = PdfPages.aspect(b, i);
                    // Entera: que quepa en el área; ampliada, el doble. · Full: fits the area; zoomed, double.
                    int fitW = (int) Math.min(W, H * asp);
                    bmp = PdfPages.render(b, i, zoom ? fitW * 2 : fitW);
                } else {
                    l = new StaticLayout(t, paint(), W, Layout.Alignment.ALIGN_NORMAL, 1.3f, 0, false);
                }
                final Bitmap fb = bmp;
                final StaticLayout fl = l;
                post(() -> {
                    if (g != gen) { if (fb != null) fb.recycle(); return; }
                    if (page != null && page != fb) page.recycle();
                    page = fb;
                    layout = fl;
                    unit = i;
                    loading = false;
                    error = null;
                    if (fl != null) {
                        topLine = off == AT_END ? lastPageTop() : fl.getLineForOffset(Math.max(0, Math.min(off, fl.getText().length())));
                    } else {
                        panX = 0;
                        panY = off == AT_END && fb != null ? Math.max(0, fb.getHeight() - H) : 0;
                    }
                    save();
                    invalidate();
                });
            } catch (final Throwable e) {
                android.util.Log.w("libros", "no se pudo leer " + path + " #" + i, e);
                post(() -> {
                    if (g != gen) return;
                    unit = i;
                    layout = null;
                    page = null;
                    loading = false;
                    error = e instanceof OutOfMemoryError ? "Esta página no cabe en memoria." : "No se pudo leer esta parte del libro.";
                    invalidate();
                });
            }
        });
    }

    private void save() {
        if (book == null) return;
        int off = layout != null ? layout.getLineStart(Math.min(topLine, layout.getLineCount() - 1)) : 0;
        Prefs.put("libro:" + path, unit + ":" + off);
        Prefs.put("libro.pct:" + path, Math.round(percent()));
    }

    private float percent() {
        if (book == null || book.count() == 0) return 0;
        float in = 0;
        if (layout != null && layout.getLineCount() > 1) in = (float) Math.min(topLine, layout.getLineCount() - 1) / (layout.getLineCount() - 1);
        if (layout != null && pageEnd(topLine) >= layout.getLineCount() - 1) in = 1;
        if (page != null) in = 1;
        return Math.min(100, 100f * (unit + in) / book.count());
    }

    // --- Páginas de texto · Text pages ------------------------------------------------------
    /** Última línea que cabe entera empezando en top. · Last line that fully fits starting at top. */
    private int pageEnd(int top) {
        int n = layout.getLineCount();
        int y0 = layout.getLineTop(top), l = top;
        while (l + 1 < n && layout.getLineBottom(l + 1) - y0 <= H) l++;
        return l;
    }

    private int lastPageTop() {
        int n = layout.getLineCount();
        int s = n - 1, yb = layout.getLineBottom(n - 1);
        while (s > 0 && yb - layout.getLineTop(s - 1) <= H) s--;
        return s;
    }

    private void nextPage() {
        if (book == null || loading) return;
        if (page != null) { nextUnit(); return; }
        if (layout == null) { nextUnit(); return; }
        int end = pageEnd(topLine);
        if (end + 1 < layout.getLineCount()) {
            topLine = end + 1;
            app.click.step(0);
            save();
            invalidate();
        } else {
            nextUnit();
        }
    }

    private void prevPage() {
        if (book == null || loading) return;
        if (page != null || layout == null || topLine == 0) { prevUnit(); return; }
        int s = topLine, yb = layout.getLineBottom(topLine - 1);
        while (s > 0 && yb - layout.getLineTop(s - 1) <= H) s--;
        topLine = s;
        app.click.step(0);
        save();
        invalidate();
    }

    private void nextUnit() {
        if (unit + 1 >= book.count()) { app.click.edge(); app.toast("Fin del libro"); return; }
        app.click.step(0);
        load(unit + 1, 0);
    }

    private void prevUnit() {
        if (unit <= 0) { app.click.edge(); return; }
        app.click.step(0);
        load(unit - 1, AT_END);
    }

    // --- Entrada · Input -------------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        if (book == null || loading) return;
        if (page != null) {
            if (!zoom) { if (dir > 0) nextUnit(); else prevUnit(); return; }
            pan(dir * (speed >= 4 ? 90 : 40));
            return;
        }
        if (layout == null) { if (dir > 0) nextUnit(); else prevUnit(); return; }
        int step = speed >= 4 ? 3 : 1;
        int n = layout.getLineCount();
        if (dir > 0) {
            if (pageEnd(topLine) >= n - 1) { nextUnit(); return; }
            topLine = Math.min(n - 1, topLine + step);
        } else {
            if (topLine == 0) { prevUnit(); return; }
            topLine = Math.max(0, topLine - step);
        }
        app.click.step(speed);
        save();
        invalidate();
    }

    /** Ampliada: baja por la columna; al final de una, la siguiente desde arriba. · Zoomed: scrolls down the column; at the end of one, the next from the top. */
    private void pan(int dy) {
        int maxY = Math.max(0, page.getHeight() - H), maxX = Math.max(0, page.getWidth() - W);
        if (dy > 0) {
            if (panY < maxY) panY = Math.min(maxY, panY + dy);
            else if (panX < maxX) { panX = Math.min(maxX, panX + W - 40); panY = 0; }
            else { nextUnit(); return; }
        } else {
            if (panY > 0) panY = Math.max(0, panY + dy);
            else if (panX > 0) { panX = Math.max(0, panX - (W - 40)); panY = maxY; }
            else { prevUnit(); return; }
        }
        app.click.step(0);
        invalidate();
    }

    @Override public void onCenter() {
        if (book == null || loading) return;
        if (page != null) {
            zoom = !zoom;
            app.click.step(0);
            load(unit, 0);
            return;
        }
        nextPage();
    }

    @Override public boolean onPrevNext(int dir) {
        if (book != null && !loading) { if (dir > 0) nextPage(); else prevPage(); }
        return true;
    }

    @Override public List<MenuItem> menu() {
        if (book == null) return null;
        List<MenuItem> m = new ArrayList<>();
        boolean pdf = book.unitName().equals("Página");
        m.add(new MenuItem(pdf ? "Ir a página" : "Índice", "list", this::openIndex));
        if (page == null) {
            m.add(new MenuItem("Letra más grande", "sliders", () -> setSize(+1)));
            m.add(new MenuItem("Letra más pequeña", "sliders", () -> setSize(-1)));
            // Cada pulsación pasa al siguiente; el nombre dice el que viene. · Each press moves to the next; the name says which one comes.
            final int nt = (theme() + 1) % THEMES.length, nf = (font() + 1) % FONTS.length;
            m.add(new MenuItem("Fondo: " + THEMES[nt], "sun", () -> restyle("libro.tema", nt, "Fondo " + THEMES[nt])));
            m.add(new MenuItem("Fuente: " + FONTS[nf], "book", () -> restyle("libro.fuente", nf, "Fuente " + FONTS[nf])));
        }
        if (pdf) {
            if (page != null) m.add(new MenuItem("Ver como texto", "book", () -> { forceText = true; load(unit, 0); }));
            else if (forceText) m.add(new MenuItem("Ver la página", "photo", () -> { forceText = false; load(unit, 0); }));
        }
        m.add(new MenuItem("Al principio", "up", () -> load(0, 0)));
        return m;
    }

    private void setSize(int d) {
        int i = Math.max(0, Math.min(SIZES.length - 1, Prefs.integer("libro.letra", 2) + d));
        if (i == Prefs.integer("libro.letra", 2)) { app.click.edge(); return; }
        Prefs.put("libro.letra", i);
        int off = layout != null ? layout.getLineStart(topLine) : 0;
        load(unit, off);
        app.toast("Letra " + SIZES[i]);
    }

    /** Fondo o fuente nuevos: se vuelve a maquetar en el mismo sitio. · New background or font: laid out again at the same spot. */
    private void restyle(String key, int value, String toast) {
        Prefs.put(key, value);
        int off = layout != null ? layout.getLineStart(topLine) : 0;
        load(unit, off);
        app.toast(toast);
    }

    private void openIndex() {
        final Book b = book;
        List<ListScreen.Item> items = new ArrayList<>();
        for (int i = 0; i < b.count(); i++) {
            final int k = i;
            items.add(new ListScreen.Item(b.label(i)).onSelect(() -> {
                app.nav.pop();
                load(k, 0);
            }));
        }
        ListScreen s = new ListScreen(app, b.unitName().equals("Página") ? "Páginas" : "Índice", items);
        s.sel = Math.min(unit, items.size() - 1);
        s.top = Math.max(0, s.sel - 3);
        app.nav.push(s);
    }

    @Override public void onHidden() { save(); }

    // --- Dibujo · Drawing ------------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        // Las páginas dibujadas de PDF van siempre sobre vidrio: son imágenes con su propio color. · Drawn PDF pages always go over glass: they are images with their own color.
        int th = page != null ? 0 : theme();
        int ink = THEME_INK[th], ink2 = THEME_INK2[th];
        if (th == 0) {
            Look.drawWallpaper(c, 0.7f);
            Look.drawPanel(c, 3, 3, 474, 354, 26, 0.6f, false);
        } else {
            c.drawColor(THEME_BG[th]);
        }
        Look.text(Look.semibold, 15, ink);
        c.drawText(Look.clock(), 20, 27, Look.text);
        Look.text(Look.semibold, 16, ink);
        Look.drawTextCentered(c, title, 240, 27, 250);
        Look.drawBattery(c, 462, 22, ink);

        if (error != null) {
            Look.text(Look.medium, 17, ink2);
            Look.drawTextCentered(c, error, 240, 190, 420);
        } else if (loading && layout == null && page == null) {
            Look.text(Look.medium, 17, ink2);
            Look.drawTextCentered(c, "Abriendo…", 240, 190, 420);
        } else if (page != null) {
            c.save();
            c.clipRect(X, TOP, X + W, TOP + H);
            int pw = page.getWidth(), ph = page.getHeight();
            float x = pw <= W ? X + (W - pw) / 2f : X - panX;
            float y = ph <= H ? TOP + (H - ph) / 2f : TOP - panY;
            c.drawBitmap(page, x, y, bmpPaint);
            c.restore();
        } else if (layout != null) {
            int end = pageEnd(topLine);
            c.save();
            c.clipRect(X, TOP, X + W, TOP + layout.getLineBottom(end) - layout.getLineTop(topLine) + 1);
            c.translate(X, TOP - layout.getLineTop(topLine));
            layout.draw(c);
            c.restore();
        }

        if (book != null) {
            Look.text(Look.medium, 13, ink2);
            String where = book.unitName().equals("Página")
                    ? "Página " + (unit + 1) + " de " + book.count() + (page != null && zoom ? " · ×2" : "")
                    : (book.count() > 1 ? "Capítulo " + (unit + 1) + " de " + book.count() : "");
            Look.drawText(c, where, 24, 349, 300);
            Paint.Align a = Look.text.getTextAlign();
            Look.text.setTextAlign(Paint.Align.RIGHT);
            c.drawText(loading ? "…" : Math.round(percent()) + " %", 456, 349, Look.text);
            Look.text.setTextAlign(a);
        }
    }

    // --- La lista de libros · The book list -------------------------------------------------
    /** Lo que hay en books/, con «Seguir leyendo» arriba si hay uno a medias. · What is in books/, with «Seguir leyendo» on top if one is unfinished. */
    public static ListScreen list(final LiquidActivity app) {
        List<ListScreen.Item> it = new ArrayList<>();
        List<File> files = Book.all();
        String last = Prefs.str("libro.ultimo", "");
        for (final File f : files) {
            if (f.getPath().equals(last)) {
                it.add(0, new ListScreen.Item("Seguir: " + Book.fileTitle(f.getPath())).icon("play")
                        .value(() -> Prefs.integer("libro.pct:" + f.getPath(), 0) + " %")
                        .onSelect(() -> app.nav.push(new ReaderScreen(app, f))));
                break;
            }
        }
        for (final File f : files) {
            it.add(new ListScreen.Item(Book.fileTitle(f.getPath())).icon("book")
                    .value(() -> {
                        int p = Prefs.integer("libro.pct:" + f.getPath(), -1);
                        return p < 0 ? (f.getName().toLowerCase().endsWith(".pdf") ? "PDF" : "") : p + " %";
                    })
                    .onSelect(() -> app.nav.push(new ReaderScreen(app, f))));
        }
        ListScreen s = new ListScreen(app, "Libros", it);
        s.empty = "Copia EPUB o PDF a la carpeta books/";
        return s;
    }

    /** Para la tarjeta de Extras: el último libro y su avance. · For the Extras card: the last book and its progress. */
    public static String lastLine() {
        String last = Prefs.str("libro.ultimo", "");
        if (last.isEmpty() || !new File(last).exists()) return Book.all().size() + " libros";
        return Book.fileTitle(last);
    }

    public static String lastPct() {
        String last = Prefs.str("libro.ultimo", "");
        if (last.isEmpty()) return "EPUB y PDF";
        return Prefs.integer("libro.pct:" + last, 0) + " % leído";
    }
}

package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.Canvas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Library;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Tiles;

/**
 * Home de siete filas fijas, siempre en el mismo sitio: se usa a ciegas.
 * Sin título: la hora ocupa su lugar. A la derecha, vista previa viva.
 *
 * Home with seven fixed rows, always in the same place: used blind. No title:
 * the clock takes its place. On the right, a live preview.
 */
public final class HomeScreen extends ListScreen {

    public HomeScreen(final LiquidActivity app) {
        super(app, null, new ArrayList<Item>());
        bar = false;
        panelY = 3;
        panelH = 354;
        rowY0 = 39;
        tint = 0.42f;
        dim = 0f;
        previewTop = 0;

        items.add(new Item(() -> app.player.current() != null || app.player.lastSaved() == null ? "Now Playing" : "Reanudar")
                .icon("wave").preview((c, s, it) -> drawNowCard(c)).onSelect(app::idaYVuelta)
                .menu(() -> {
                    List<MenuItem> m = new ArrayList<>();
                    if (app.player.lastSaved() != null) m.add(new MenuItem("Reanudar desde el principio", "repeat", () -> {
                        if (app.player.current() == null && !app.player.restore()) { app.toast("Nada sonando"); return; }
                        app.player.seekTo(0);
                        app.player.resume();
                        if (!app.nav.top().isNowPlaying()) app.idaYVuelta();
                    }));
                    return m;
                }));
        items.add(new Item("Música").icon("note").preview((c, s, it) -> drawMosaic(c))
                .onSelect(() -> app.nav.push(Screens.music(app)))
                .menu(() -> {
                    List<MenuItem> m = new ArrayList<>();
                    m.add(new MenuItem("Cover Flow", "flow", () -> {
                        Library.Track t = app.player.current();
                        app.nav.push(new CoverFlowScreen(app, t != null ? t.albumId : -1));
                    }));
                    m.add(new MenuItem("Canciones", "note",
                            () -> app.nav.push(Screens.songs(app, "Canciones", Library.get().tracks, true))));
                    return m;
                }));
        items.add(new Item("Aleatorio").icon("shuffle").preview((c, s, it) -> drawTile(c, "shuffle", "Toda la biblioteca"))
                .onSelect(app::shuffleAll)
                .menu(() -> {
                    List<MenuItem> m = new ArrayList<>();
                    m.add(new MenuItem("Aleatorio de un álbum", "disc", () -> {
                        List<Library.Album> pool = new ArrayList<>();
                        for (Library.Album a : Library.get().albums) if (!a.tracks.isEmpty()) pool.add(a);
                        if (pool.isEmpty()) {
                            app.toast(Library.get().loaded ? "No hay música en la tarjeta" : "Leyendo la música…");
                            return;
                        }
                        Library.Album a = pool.get(new Random().nextInt(pool.size()));
                        List<Library.Track> q = new ArrayList<>(a.tracks);
                        Collections.shuffle(q);
                        app.playAndOpen(q, 0);
                        app.toast("Aleatorio · " + a.title);
                    }));
                    return m;
                }));
        items.add(new Item("Podcasts y libros").icon("book").preview((c, s, it) -> drawTile(c, "book", "Podcasts y libros"))
                .onSelect(() -> app.nav.push(Screens.podcasts(app))));
        items.add(new Item("Radio FM").icon("radio").preview((c, s, it) -> drawTile(c, "radio", "Radio FM"))
                .onSelect(app::openRadio));
        items.add(new Item("Apps").icon("grid").preview((c, s, it) -> drawTile(c, "grid", "Apps"))
                .onSelect(() -> app.nav.push(Screens.extras(app))));
        items.add(new Item("Ajustes").icon("gear").preview((c, s, it) -> drawTile(c, "gear", "Ajustes"))
                .onSelect(() -> app.nav.push(Screens.settings(app)))
                .menu(() -> {
                    List<MenuItem> m = new ArrayList<>();
                    m.add(new MenuItem("Brillo", "sun", () -> app.brightnessSheet.open()));
                    m.add(new MenuItem("Menos movimiento: " + (Prefs.reduced() ? "Sí" : "No"), "sliders",
                            () -> Prefs.put("reduced", !Prefs.reduced())));
                    return m;
                }));
    }

    /** Home: el icono grande va sin baldosa, solo el glifo sobre el fondo. · Home: the large icon has no tile, just the glyph over the background. */
    @Override public void drawTile(Canvas c, String icon, String label) {
        float cx = 348, cy = 170;
        Tiles.init(app);
        Tiles.drawGlyph(c, icon, cx - 56, cy - 56, 112, Look.captionInk());
        Look.text(Look.semibold, 16, Look.captionInk());
        captionShadow();
        Look.drawTextCentered(c, label, cx, cy + 92, 240);
        Look.text.clearShadowLayer();
    }

    @Override public boolean isHome() { return true; }

    @Override public boolean onBack() {
        app.click.edge();
        return true;
    }

    @Override public boolean onPrevNext(int dir) { return false; }

    private void drawNowCard(Canvas c) {
        Library.Track t = app.player.current();
        if (t == null) t = app.player.lastSaved();
        if (t == null) {
            drawTile(c, "wave", Library.get().loaded ? "Nada sonando" : "Leyendo la música…");
            return;
        }
        Library.Album a = Library.get().albumById.get(t.albumId);
        int size = 210, x = 243, y = 38;
        Bitmap b = ArtCache.get(a, size, 18, this);
        if (b != null) c.drawBitmap(b, x, y, Look.bmp);
        else drawArtPlaceholder(c, t.album, x, y, size, 18);
        Look.text(Look.semibold, 18, Look.CREAM);
        captionShadow();
        Look.drawTextCentered(c, t.title, x + size / 2f, y + size + 34, 250);
        Look.text(Look.medium, 15, Look.CREAM_2);
        captionShadow();
        Look.drawTextCentered(c, t.artist, x + size / 2f, y + size + 56, 250);
        int pos = app.player.shownPosition();
        if (!app.player.playing && pos > 0) {
            Look.text(Look.semibold, 20, Look.CREAM);
            captionShadow();
            Look.drawTextCentered(c, Library.fmt(pos), x + size / 2f, y + size + 82, 250);
        }
        Look.text.clearShadowLayer();
    }

    /** Mosaico de cuatro carátulas: lo reciente primero. · Mosaic of four covers: recent first. */
    private void drawMosaic(Canvas c) {
        Library lib = Library.get();
        List<Library.Album> pick = new ArrayList<>();
        for (Long id : app.player.recents()) {
            Library.Album a = lib.albumById.get(id);
            if (a != null && pick.size() < 4) pick.add(a);
        }
        for (Library.Album a : lib.albums) {
            if (pick.size() >= 4) break;
            if (!pick.contains(a)) pick.add(a);
        }
        if (pick.isEmpty()) {
            drawTile(c, "note", lib.loaded ? "Sin música" : "Leyendo la música…");
            return;
        }
        int s = 114, gap = 10, x0 = 230, y0 = 61;
        for (int i = 0; i < 4; i++) {
            float x = x0 + (i % 2) * (s + gap), y = y0 + (i / 2) * (s + gap);
            Library.Album a = i < pick.size() ? pick.get(i) : null;
            Bitmap b = a == null ? null : ArtCache.get(a, s, 14, this);
            if (b != null) c.drawBitmap(b, x, y, Look.bmp);
            else drawArtPlaceholder(c, a == null ? "·" + i : a.title, x, y, s, 14);
        }
    }
}

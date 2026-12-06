package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.liquidy1.LiquidActivity;
import app.liquidy1.input.KeyRouter;
import app.liquidy1.Prefs;
import app.liquidy1.library.Library;
import app.liquidy1.library.Library.Album;
import app.liquidy1.library.Library.Artist;
import app.liquidy1.library.Library.Track;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Anim;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.L;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Motion;

/**
 * Buscar (Música → Buscar), como el teclado de rueda del firmware original:
 * abajo, una tira de caracteres que la rueda desliza; el centro añade el
 * elegido. ↩ o ⏮ borran el último (con la consulta vacía, ↩ sale).
 *
 * Aceptar: **mantener el centro** abre la lista completa de resultados. También
 * la lupa, primera celda de la tira (una muesca arriba desde la A), y ⏭.
 *
 * Coincide cualquier palabra que empiece por lo escrito, sin tildes ni
 * mayúsculas («lipa» → Dua Lipa). En medio se ven los cinco primeros
 * resultados en vivo: artistas, luego álbumes y luego canciones.
 *
 * Search (Música → Buscar), like the original firmware's wheel keyboard: below,
 * a character strip that the wheel slides; center adds the chosen one. ↩ or ⏮
 * delete the last (with an empty query, ↩ exits).
 *
 * Accept: **holding center** opens the full results list. Also the magnifier,
 * the strip's first cell (one notch up from A), and ⏭.
 *
 * Any word starting with what is typed matches, without accents or case
 * («lipa» → Dua Lipa). In between, the first five results are shown live:
 * artists, then albums, then tracks.
 */
public final class SearchScreen extends Screen {
    /** Celda 0: la lupa (aceptar). Luego letras, números y espacio. · Cell 0: the magnifier (accept). Then letters, numbers and space. */
    private static final String CHARS = "@ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 ";
    private static final int ACCEPT = 0;
    private static final int CELL = 34, STRIP_Y = 306, MAX_LEN = 24, PREVIEW = 5;

    private final StringBuilder query = new StringBuilder();
    private int sel = 1;                   // empieza en la A · starts at A
    private final Anim slide = new Anim(0);

    // Claves ya plegadas (sin tildes, minúsculas), calculadas una vez. · Keys already folded (no accents, lowercase), computed once.
    private final List<Artist> artists;
    private final List<Album> albums;
    private final List<Track> tracks;
    private final String[] artistKeys, albumKeys, trackKeys;

    private final List<Object> hits = new ArrayList<>();
    private int hitArtists, hitAlbums, hitTracks;
    private final RectF r = new RectF();

    public SearchScreen(LiquidActivity app) {
        super(app, "Buscar");
        Library lib = Library.get();
        artists = lib.artists;
        albums = lib.albums;
        tracks = lib.tracks;
        artistKeys = new String[artists.size()];
        for (int i = 0; i < artistKeys.length; i++) artistKeys[i] = fold(artists.get(i).name);
        albumKeys = new String[albums.size()];
        for (int i = 0; i < albumKeys.length; i++) albumKeys[i] = fold(albums.get(i).title + " " + albums.get(i).artist);
        trackKeys = new String[tracks.size()];
        for (int i = 0; i < trackKeys.length; i++) {
            Track t = tracks.get(i);
            trackKeys[i] = fold(t.title + " " + t.artist);
        }
    }

    static String fold(String s) {
        if (s == null) return " ";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return " " + n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim() + " ";
    }

    /** Alguna palabra de la clave empieza por q (q ya plegada, sin espacios extremos). · Some word in the key starts with q (q already folded, no outer spaces). */
    private static boolean match(String key, String q) {
        return key.contains(" " + q);
    }

    private void search() {
        hits.clear();
        hitArtists = hitAlbums = hitTracks = 0;
        String q = fold(query.toString()).trim();
        if (q.isEmpty()) return;
        // En cada grupo, primero lo que empieza por lo escrito («D» → Daft Punk)
        // y luego lo que solo tiene una palabra que empieza así (AC/DC).
        //
        // In each group, first what starts with the query («D» → Daft Punk) and then
        // what only has a word that starts that way (AC/DC).
        hitArtists = collect(artistKeys, artists, q);
        hitAlbums = collect(albumKeys, albums, q);
        hitTracks = collect(trackKeys, tracks, q);
    }

    private int collect(String[] keys, List<?> items, String q) {
        int n = 0;
        String head = " " + q;
        for (int i = 0; i < keys.length; i++) if (keys[i].startsWith(head)) { hits.add(items.get(i)); n++; }
        for (int i = 0; i < keys.length; i++) if (!keys[i].startsWith(head) && match(keys[i], q)) { hits.add(items.get(i)); n++; }
        return n;
    }

    // --- Entrada · Input ----------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        int n = CHARS.length();
        float from = slide.get();
        sel = (sel + dir + n) % n;
        // La tira se desliza desde donde se ve (110 ms); rápido o con «Menos movimiento», directa. · The strip slides from where it is visible (110 ms); fast or with «Menos movimiento», direct.
        if (speed >= 3 || Prefs.reduced()) slide.snap(0);
        else { slide.snap(from + dir); slide.to(0, Motion.LENS, Ease.OUT); }
        app.click.step(speed);
        invalidate();
    }

    // Centro: corto añade la letra; mantenido 400 ms acepta (abre los resultados)
    // en cuanto se cumple, sin esperar a soltar. La pantalla gestiona el centro
    // ella misma, así que aquí no hay menú ⋯ ni apagado de 2 s.
    //
    // Center: short adds the letter; held 400 ms accepts (opens results) as soon as
    // the time is reached, without waiting for release. The screen handles the
    // center itself, so there is no ⋯ menu or 2 s power off here.
    private boolean accepted;
    private final Runnable acceptHold = new Runnable() {
        @Override public void run() { accepted = true; openResults(); }
    };

    @Override public boolean onCenterDown() {
        accepted = false;
        postDelayed(acceptHold, KeyRouter.HOLD_MS);
        return true;
    }

    @Override public void onCenterUp(long heldMs) {
        removeCallbacks(acceptHold);
        if (!accepted) onCenter();
    }

    @Override public void onCenter() {
        if (sel == ACCEPT) { openResults(); return; }
        if (query.length() >= MAX_LEN) { app.click.edge(); return; }
        char ch = CHARS.charAt(sel);
        if (ch == ' ' && (query.length() == 0 || query.charAt(query.length() - 1) == ' ')) { app.click.edge(); return; }
        query.append(ch);
        app.click.step(0);
        search();
        invalidate();
    }

    @Override public boolean onBack() {
        if (query.length() == 0) return false;   // vacía: sale · empty: exits
        erase();
        return true;
    }

    @Override public boolean onPrevNext(int dir) {
        if (dir < 0) {
            if (query.length() == 0) app.click.edge(); else erase();
            return true;
        }
        openResults();
        return true;
    }

    private void openResults() {
        if (hits.isEmpty()) {
            app.click.edge();
            app.toast(query.length() == 0 ? "Escribe algo primero" : "Sin resultados");
            return;
        }
        app.click.step(0);
        app.nav.push(results());
    }



    private void erase() {
        query.setLength(query.length() - 1);
        app.click.step(0);
        search();
        invalidate();
    }

    /** Lista completa: artistas y álbumes llevan a su pantalla; las canciones suenan como cola de resultados. · Full list: artists and albums lead to their screen; tracks play as the results queue. */
    private ListScreen results() {
        List<ListScreen.Item> it = new ArrayList<>();
        final List<Track> songs = new ArrayList<>();
        for (Object o : hits) if (o instanceof Track) songs.add((Track) o);
        for (Object o : hits) {
            if (o instanceof Artist) {
                final Artist ar = (Artist) o;
                it.add(new ListScreen.Item(ar.name).icon("person").chev()
                        .album(ar.albums.isEmpty() ? null : ar.albums.get(0), "Artista")
                        .onSelect(() -> app.nav.push(Screens.artist(app, ar))));
            } else if (o instanceof Album) {
                final Album a = (Album) o;
                it.add(new ListScreen.Item(a.title).icon("disc").chev().album(a, a.artist)
                        .onSelect(() -> app.nav.push(Screens.album(app, a))));
            }
        }
        for (int i = 0; i < songs.size(); i++) {
            ListScreen.Item item = Screens.trackItem(app, songs.get(i), songs, i, true);
            item.letter = null;
            it.add(item);
        }
        return new ListScreen(app, "«" + query.toString().trim() + "»", it);
    }

    // --- Dibujo · Drawing ----------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.3f);
        drawTopBar(c, title);

        // Consulta: cápsula de vidrio con el cursor. · Query: glass pill with the cursor.
        Look.drawPanel(c, 16, 46, 448, 44, 22, 0.55f, false);
        Icons.draw(c, "search", 30, 58, 20, Look.CREAM_2);
        String q = query.toString();
        if (q.isEmpty()) {
            Look.text(Look.medium, 17, Look.CREAM_2);
            Look.drawText(c, "Gira y pulsa el centro para escribir", 60, 75, 390);
        } else {
            Look.text(Look.semibold, 20, Look.CREAM);
            Look.drawText(c, q, 60, 76, 380);
            float w = Math.min(380, Look.text.measureText(q));
            Paint p = Look.fill;
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Look.CREAM);
            c.drawRect(62 + w, 56, 64 + w, 82, p);
        }

        drawPreview(c);
        drawStrip(c);
        if (slide.running()) postInvalidateOnAnimation();
    }

    /** Barra superior como la de las listas: hora, título y batería. · Top bar like the lists': clock, title and battery. */
    private void drawTopBar(Canvas c, String t) {
        Look.drawPanel(c, 3, 3, 474, 32, 16, 0.5f, false);
        Look.text(Look.semibold, 14, Look.CREAM);
        c.drawText(Look.clock(), 18, 24, Look.text);
        Look.text(Look.semibold, 15, Look.CREAM);
        Look.drawTextCentered(c, t, 240, 24, 250);
        Look.drawBattery(c, 466, 19, Look.CREAM);
    }

    private void drawPreview(Canvas c) {
        Look.text(Look.medium, 13, Look.CREAM_2);
        if (query.length() == 0) {
            Look.drawTextCentered(c, "Busca artistas, álbumes y canciones", 240, 170, 440);
            Look.drawTextCentered(c, "Centro: añadir · mantener: ver resultados · ↩ borrar", 240, 194, 440);
            return;
        }
        if (hits.isEmpty()) {
            Look.drawTextCentered(c, "Sin resultados", 240, 180, 440);
            return;
        }
        c.drawText(L.t(count(hits.size())), 24, 116, Look.text);
        Look.text.setTextAlign(Paint.Align.RIGHT);
        c.drawText(L.t("Mantén el centro para ver todos"), 456, 116, Look.text);
        Look.text.setTextAlign(Paint.Align.LEFT);
        for (int i = 0; i < Math.min(PREVIEW, hits.size()); i++) {
            Object o = hits.get(i);
            float y = 124 + i * 32;
            String icon, name, kind;
            if (o instanceof Artist) { icon = "person"; name = ((Artist) o).name; kind = "Artista"; }
            else if (o instanceof Album) { icon = "disc"; name = ((Album) o).title; kind = "Álbum"; }
            else { icon = "note"; name = ((Track) o).title; kind = ((Track) o).artist; }
            Icons.draw(c, icon, 24, y + 7, 16, Look.CREAM_2);
            Look.text(Look.semibold, 16, Look.CREAM);
            Look.drawText(c, name, 50, y + 21, 260);
            Look.text(Look.medium, 13, Look.CREAM_2);
            Look.text.setTextAlign(Paint.Align.RIGHT);
            Look.drawText(c, kind, 456, y + 21, 140);
            Look.text.setTextAlign(Paint.Align.LEFT);
        }
    }

    private static String count(int n) { return n == 1 ? "1 resultado" : n + " resultados"; }

    /** Tira de caracteres: la lente fija en el centro, la tira se desliza bajo ella. · Character strip: the lens fixed in the center, the strip slides under it. */
    private void drawStrip(Canvas c) {
        Look.drawPanel(c, 8, STRIP_Y - 10, 464, 58, 26, 0.6f, false);
        Look.drawLens(c, 240 - 22, STRIP_Y - 2, 44, false, false);
        int n = CHARS.length();
        float off = slide.get() * CELL;
        c.save();
        c.clipRect(16, STRIP_Y - 10, 464, STRIP_Y + 48);
        for (int k = -7; k <= 7; k++) {
            int i = ((sel + k) % n + n) % n;
            float cx = 240 + k * CELL + off;
            boolean cur = k == 0;
            float d = Math.abs(cx - 240) / (7f * CELL);
            int alpha = (int) (255 * Math.max(0.15f, 1f - d));
            Look.text(cur ? Look.semibold : Look.medium, cur ? 22 : 17, Look.CREAM);
            Look.text.setAlpha(cur ? 255 : (int) (alpha * 0.75f));
            char ch = CHARS.charAt(i);
            Look.text.setTextAlign(Paint.Align.CENTER);
            if (i == ACCEPT) {             // la lupa: aceptar · the magnifier: accept
                int a = cur ? 255 : (int) (alpha * 0.75f);
                Icons.draw(c, "search", cx - 10, STRIP_Y + 10, 20, (a << 24) | 0xFCF9F5);
            } else if (ch == ' ') {
                Paint p = Look.fill;
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor((Look.text.getAlpha() << 24) | 0xFCF9F5);
                r.set(cx - 9, STRIP_Y + 20, cx + 9, STRIP_Y + 26);
                c.drawRect(cx - 8, STRIP_Y + 24, cx + 8, STRIP_Y + 25, p);
            } else {
                c.drawText(String.valueOf(ch), cx, STRIP_Y + 27, Look.text);
            }
            Look.text.setTextAlign(Paint.Align.LEFT);
        }
        Look.text.setAlpha(255);
        c.restore();
    }
}

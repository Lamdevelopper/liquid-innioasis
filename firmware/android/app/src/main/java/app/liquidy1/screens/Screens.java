package app.liquidy1.screens;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import app.liquidy1.ui.L;
import app.liquidy1.LiquidActivity;
import app.liquidy1.audio.Ajustes;
import app.liquidy1.ui.Look;
import app.liquidy1.Prefs;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Library;
import app.liquidy1.library.Library.Album;
import app.liquidy1.library.Library.Artist;
import app.liquidy1.library.Library.Track;
import app.liquidy1.media.Sound;
import app.liquidy1.nav.Nav;
import app.liquidy1.nav.Screen;
import app.liquidy1.nav.Screen.MenuItem;
import app.liquidy1.ui.Tiles;
import app.liquidy1.screens.ListScreen.Item;

/** Las listas de Liquid Y1: Música, Podcasts y libros, Ajustes. · Liquid Y1's lists: Música, Podcasts y libros, Ajustes. */
public final class Screens {
    private Screens() {}

    // --- Música · Music -----------------------------------------------------------------
    public static ListScreen music(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(new Item("Buscar").icon("search").chev().onSelect(() -> app.nav.push(new SearchScreen(app))));
        it.add(new Item("Recientes").icon("clock").chev().onSelect(() -> app.nav.push(recents(app))));
        it.add(new Item("Artistas").icon("person").chev().onSelect(() -> app.nav.push(artists(app))));
        it.add(new Item("Géneros").icon("grid").chev().onSelect(() -> app.nav.push(genres(app))));
        it.add(new Item("Álbumes").icon("disc").chev().onSelect(() -> app.nav.push(albums(app, "Álbumes", Library.get().albums))));
        it.add(new Item("Canciones").icon("note").chev().onSelect(() -> app.nav.push(songs(app, "Canciones", Library.get().tracks, true))));
        it.add(new Item("Listas").icon("list").chev().onSelect(() -> app.nav.push(lists(app))));
        it.add(new Item("Cover Flow").icon("flow").chev().onSelect(() -> {
            Track t = app.player.current();
            app.nav.push(new CoverFlowScreen(app, t != null ? t.albumId : -1));
        }));
        it.add(new Item("Carpetas").icon("folder").chev().onSelect(() -> app.nav.push(folders(app, null))));
        return new ListScreen(app, "Música", it);
    }

    /** Por qué una lista de música está vacía, dicho en claro. · Why a music list is empty, said plainly. */
    static String emptyMusic(String plain) {
        Library lib = Library.get();
        if (!lib.loaded || lib.loading) return "Leyendo tu música…";
        if (!lib.storage) return "La tarjeta está conectada al ordenador. Desconecta el USB para escuchar.";
        if (lib.tracks.isEmpty()) return "Copia tu música a la carpeta Music de la tarjeta.";
        return plain;
    }

    // --- Extras · Extras ------------------------------------------------------------------
    /** Extras: carrusel vertical de tarjetas (ExtrasScreen), con las mismas acciones que antes. · Extras: vertical card carousel (ExtrasScreen), with the same actions as before. */
    public static Screen extras(final LiquidActivity app) {
        return new ExtrasScreen(app);
    }

    /** «Tu música»: lo que hay y lo que más suena (escuchas contadas por Liquid). · «Tu música»: what there is and what plays most (plays counted by Liquid). */
    static ListScreen stats(final LiquidActivity app) {
        final Library lib = Library.get();
        long ms = 0;
        for (Track t : lib.tracks) ms += t.durationMs;
        final long hours = ms / 3600000;
        final List<Track> top = new ArrayList<>(lib.tracks);
        Collections.sort(top, (a, b) -> app.player.plays(b) - app.player.plays(a));
        int total = 0;
        for (Track t : lib.tracks) total += app.player.plays(t);
        while (!top.isEmpty() && app.player.plays(top.get(top.size() - 1)) == 0) top.remove(top.size() - 1);
        if (top.size() > 50) top.subList(50, top.size()).clear();
        final int plays = total;
        List<Item> it = new ArrayList<>();
        it.add(new Item("Más escuchadas").icon("star").chev().value(() -> top.isEmpty() ? "Aún nada" : top.size() + " canciones")
                .onSelect(() -> {
                    ListScreen s = songs(app, "Más escuchadas", top, false);
                    s.empty = "Escucha algo entero y aparecerá aquí.";
                    app.nav.push(s);
                }));
        it.add(new Item("Canciones").icon("note").value(() -> String.valueOf(lib.tracks.size())));
        it.add(new Item("Álbumes").icon("disc").value(() -> String.valueOf(lib.albums.size())));
        it.add(new Item("Artistas").icon("person").value(() -> String.valueOf(lib.artists.size())));
        it.add(new Item("Horas de música").icon("clock").value(() -> hours + " h"));
        it.add(new Item("Escuchas").icon("wave").value(() -> String.valueOf(plays)));
        return new ListScreen(app, "Estadísticas", it);
    }

    static ListScreen recents(LiquidActivity app) {
        List<Album> list = new ArrayList<>();
        for (Long id : app.player.recents()) {
            Album a = Library.get().albumById.get(id);
            if (a != null) list.add(a);
        }
        ListScreen s = albums(app, "Recientes", list);
        s.empty = "Aún no has escuchado nada";
        for (Item i : s.items) i.letter = null;       // no es alfabética · not alphabetical
        return s;
    }

    /** Música → Géneros: cada género con la portada de su primer álbum y cuántas canciones tiene. · Música → Géneros: each genre with its first album's cover and how many tracks it has. */
    static ListScreen genres(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        for (final Library.Genre g : Library.get().genres) {
            it.add(new Item(g.name).letter(g.letter).chev()
                    .album(g.albums.get(0), g.tracks.size() == 1 ? "1 canción" : g.tracks.size() + " canciones")
                    .onSelect(() -> app.nav.push(genre(app, g)))
                    .menu(() -> Arrays.asList(
                            new MenuItem("Reproducir el género", "play", () -> playList(app, g.tracks, false)),
                            new MenuItem("Aleatorio en el género", "shuffle", () -> playList(app, g.tracks, true)))));
        }
        ListScreen s = new ListScreen(app, "Géneros", it);
        s.empty = emptyMusic("Sin géneros en las etiquetas");
        return s;
    }

    /** Un género: aleatorio arriba y luego sus álbumes. · A genre: shuffle on top, then its albums. */
    static ListScreen genre(final LiquidActivity app, final Library.Genre g) {
        ListScreen s = albums(app, g.name, g.albums);
        s.items.add(0, new Item("Aleatorio").icon("shuffle").value(() -> g.tracks.size() + " canciones")
                .onSelect(() -> playList(app, g.tracks, true)));
        return s;
    }

    static ListScreen artists(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        for (final Artist ar : Library.get().artists) {
            it.add(new Item(ar.name).letter(ar.letter).chev()
                    .album(ar.albums.get(0), ar.albums.size() == 1 ? "1 álbum" : ar.albums.size() + " álbumes")
                    .onSelect(() -> app.nav.push(artist(app, ar))));
        }
        ListScreen s = new ListScreen(app, "Artistas", it);
        s.empty = emptyMusic("Sin artistas");
        return s;
    }

    public static ListScreen artist(LiquidActivity app, Artist ar) {
        ListScreen s = albums(app, ar.name, ar.albums);
        for (Item i : s.items) i.letter = null;       // por año · by year
        // «Aleatorio» con todas sus pistas, sin importar el álbum. · «Aleatorio» with all its tracks, regardless of album.
        List<Track> all = new ArrayList<>();
        for (Album a : ar.albums) all.addAll(a.tracks);
        withShuffle(app, s, all);
        return s;
    }

    static ListScreen albums(final LiquidActivity app, String title, List<Album> albums) {
        List<Item> it = new ArrayList<>();
        for (Album a : albums) it.add(albumItem(app, a));
        ListScreen s = new ListScreen(app, title, it);
        s.empty = emptyMusic("Sin álbumes");
        return s;
    }

    static Item albumItem(final LiquidActivity app, final Album a) {
        return new Item(a.title).letter(a.letter).chev().album(a, a.artist)
                .onSelect(() -> app.nav.push(album(app, a)))
                .menu(() -> Arrays.asList(
                        new MenuItem("Reproducir", "play", () -> app.playAndOpen(a.tracks, 0)),
                        new MenuItem("Aleatorio", "shuffle", () -> {
                            List<Track> q = new ArrayList<>(a.tracks);
                            Collections.shuffle(q);
                            app.playAndOpen(q, 0);
                        }),
                        new MenuItem("A continuación", "queue", () -> { app.player.queueNext(a.tracks); app.toast("A continuación"); }),
                        new MenuItem("Al final", "list", () -> { app.player.queueLast(a.tracks); app.toast("Al final de la cola"); })));
    }

    public static ListScreen album(final LiquidActivity app, final Album a) {
        List<Item> it = new ArrayList<>();
        for (int i = 0; i < a.tracks.size(); i++) {
            final int idx = i;
            Track t = a.tracks.get(i);
            Item item = trackItem(app, t, a.tracks, i, false);
            item.prefix(t.number > 0 ? String.valueOf(t.number) : String.valueOf(idx + 1));
            item.letter = null;
            item.onSelect(() -> app.playAlbumAndOpen(a.tracks, idx));
            it.add(item);
        }
        return new ListScreen(app, a.title, it);
    }

    static ListScreen songs(LiquidActivity app, String title, List<Track> tracks, boolean letters) {
        List<Item> it = new ArrayList<>();
        for (int i = 0; i < tracks.size(); i++) {
            Item item = trackItem(app, tracks.get(i), tracks, i, true);
            if (!letters) item.letter = null;
            it.add(item);
        }
        ListScreen s = new ListScreen(app, title, it);
        s.empty = emptyMusic("Sin canciones");
        return s;
    }

    /**
     * Cola (lista de reproducción en curso), abierta desde el menú ⋯ de Now
     * Playing. Empieza en la canción que suena (marcada con la onda); el
     * centro salta a otra y vuelve a Now Playing. Número de orden a la izquierda.
     * Centro mantenido: quitar de la cola, mover a continuación, Me gusta, ir
     * al álbum. Tras quitar o mover, la lista se rehace en su sitio (sin salir).
     *
     * Queue (current playlist), opened from Now Playing's ⋯ menu. Starts at the
     * playing track (marked with the wave); center jumps to another and returns
     * to Now Playing. Order number on the left. Held center: remove from queue,
     * move next, Me gusta, go to album. After removing or moving, the list is
     * rebuilt in place (without leaving).
     */
    public static ListScreen queue(final LiquidActivity app) {
        final ListScreen s = new ListScreen(app, "Cola", new ArrayList<Item>());
        s.empty = "La cola está vacía";
        fillQueue(app, s);
        int cur = app.player.index;
        if (cur >= 0 && cur < s.items.size()) {
            s.sel = cur;
            s.top = Math.max(0, Math.min(cur, s.items.size() - Look.ROWS));
        }
        return s;
    }

    /** (Re)llena la lista con la cola actual del reproductor. · (Re)fills the list with the player's current queue. */
    private static void fillQueue(final LiquidActivity app, final ListScreen s) {
        final List<Track> q = app.player.queue;
        int cur = app.player.index;
        s.items.clear();
        for (int i = 0; i < q.size(); i++) {
            final int k = i;
            final Track t = q.get(i);
            final Album a = Library.get().albumById.get(t.albumId);
            Item item = new Item(t.title).album(a, t.artist)
                    .onSelect(() -> {
                        if (k != app.player.index) app.player.jumpTo(k);
                        app.nav.pop();
                    })
                    .menu(() -> {
                        List<MenuItem> m = new ArrayList<>();
                        boolean playing = k == app.player.index;
                        if (!playing) m.add(new MenuItem("Quitar de la cola", "stop", () -> {
                            app.player.removeAt(k);
                            fillQueue(app, s);
                            s.sel = Math.min(k, s.items.size() - 1);
                            s.top = Math.max(0, Math.min(s.top, Math.max(0, s.items.size() - Look.ROWS)));
                            if (s.sel < s.top) s.top = s.sel;
                            app.toast("Quitada de la cola");
                            s.invalidate();
                        }));
                        if (!playing && k != app.player.index + 1) m.add(new MenuItem("Mover a continuación", "queue", () -> {
                            app.player.moveNext(k);
                            fillQueue(app, s);
                            s.sel = Math.min(app.player.index + 1, s.items.size() - 1);
                            if (s.sel < s.top) s.top = s.sel;
                            if (s.sel >= s.top + Look.ROWS) s.top = s.sel - Look.ROWS + 1;
                            app.toast("A continuación");
                            s.invalidate();
                        }));
                        m.add(new MenuItem(app.player.isLiked(t) ? "Quitar de Me gusta" : "Me gusta", "heart", () -> app.player.toggleLike(t)));
                        if (a != null) m.add(new MenuItem("Ir al álbum", "disc", () -> app.nav.push(album(app, a))));
                        return m;
                    });
            if (i == cur) item.icon("wave"); else item.prefix(String.valueOf(i + 1));
            s.items.add(item);
        }
        s.title = "Cola · " + q.size();
    }

    static ListScreen liked(LiquidActivity app) {
        List<Track> list = new ArrayList<>();
        for (Track t : Library.get().tracks) if (app.player.isLiked(t)) list.add(t);
        ListScreen s = songs(app, "Me gusta", list, true);
        s.empty = "En Now Playing: centro → Me gusta";
        withShuffle(app, s, list);
        return s;
    }

    static Item trackItem(final LiquidActivity app, final Track t, final List<Track> queue, final int i, boolean showArtist) {
        final Album a = Library.get().albumById.get(t.albumId);
        return new Item(t.title).letter(t.letter).album(a, showArtist ? t.artist : Library.fmt(t.durationMs))
                .onSelect(() -> app.playAndOpen(queue, i))
                .menu(() -> {
                    List<MenuItem> m = new ArrayList<>();
                    m.add(new MenuItem("A continuación", "queue", () -> { app.player.queueNext(Collections.singletonList(t)); app.toast("A continuación"); }));
                    m.add(new MenuItem("Al final", "list", () -> { app.player.queueLast(Collections.singletonList(t)); app.toast("Al final de la cola"); }));
                    m.add(new MenuItem(app.player.isLiked(t) ? "Quitar de Me gusta" : "Me gusta", "heart", () -> app.player.toggleLike(t)));
                    if (a != null) m.add(new MenuItem("Ir al álbum", "disc", () -> app.nav.push(album(app, a))));
                    return m;
                });
    }

    // --- Listas: Me gusta y los .m3u de las carpetas Playlists y Music · Lists: Me gusta and the .m3u in Playlists and Music ---
    static ListScreen lists(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(new Item("Me gusta").icon("heart").chev().onSelect(() -> app.nav.push(liked(app))));
        for (final java.io.File f : Library.playlists()) {
            String name = Library.playlistName(f);
            final String title = name;
            it.add(new Item(name).icon("list").letter(Library.letterOf(name)).chev()
                    .onSelect(() -> {
                        List<Track> tracks = Library.get().readPlaylist(f);
                        ListScreen s = songs(app, title, tracks, false);
                        s.empty = "La lista no tiene canciones que existan en el Y1";
                        withShuffle(app, s, tracks);
                        app.nav.push(s);
                    })
                    .menu(() -> Arrays.asList(
                            new MenuItem("Reproducir", "play", () -> playList(app, Library.get().readPlaylist(f), false)),
                            new MenuItem("Aleatorio", "shuffle", () -> playList(app, Library.get().readPlaylist(f), true)))));
        }
        return new ListScreen(app, "Listas", it);
    }

    /**
     * Primera fila de una lista: «Aleatorio», que la reproduce mezclada. Es la
     * fila donde se abre la lista, así que basta con pulsar el centro.
     *
     * First row of a list: «Aleatorio», which plays it shuffled. It is the row
     * where the list opens, so pressing center is enough.
     */
    private static void withShuffle(final LiquidActivity app, ListScreen s, final List<Track> tracks) {
        if (tracks.isEmpty()) return;
        final String count = tracks.size() == 1 ? "1 canción" : tracks.size() + " canciones";
        s.items.add(0, new Item("Aleatorio").icon("shuffle")
                .preview((c, sc, it) -> sc.drawTile(c, "shuffle", count))
                .onSelect(() -> playList(app, tracks, true)));
    }

    private static void playList(LiquidActivity app, List<Track> q, boolean shuffle) {
        if (q.isEmpty()) { app.toast("Lista vacía"); return; }
        if (shuffle) { q = new ArrayList<>(q); Collections.shuffle(q); }
        app.playAndOpen(q, 0);
    }

    // --- Carpetas, como en Rockbox · Folders, as in Rockbox -------------------------------
    /** dir == null: los almacenamientos montados. Carpetas primero, luego audio. · dir == null: the mounted storages. Folders first, then audio. */
    static ListScreen folders(final LiquidActivity app, java.io.File dir) {
        List<Item> it = new ArrayList<>();
        if (dir == null) {
            List<java.io.File> roots = Library.roots();
            // Recién encendido, la tarjeta aún sin montar: se ve igual, desde la biblioteca. · Just booted, card not mounted yet: shown the same, from the library.
            for (java.io.File r : Library.get().cachedRoots()) {
                boolean have = false;
                for (java.io.File m : roots) have |= m.getAbsolutePath().equalsIgnoreCase(r.getAbsolutePath());
                if (!have) roots.add(r);
            }
            if (roots.size() == 1) {
                ListScreen s = folders(app, roots.get(0));
                s.title = "Carpetas";
                return s;
            }
            for (final java.io.File r : roots) {
                String name = r.getAbsolutePath().contains("sdcard1") ? "Memoria interna" : "Tarjeta";
                it.add(new Item(name).icon("folder").chev().onSelect(() -> app.nav.push(folders(app, r))));
            }
            ListScreen s = new ListScreen(app, "Carpetas", it);
            s.empty = "Sin almacenamiento: ¿está el Y1 conectado como disco USB?";
            return s;
        }
        java.io.File[] files = dir.listFiles();
        List<java.io.File> dirs = new ArrayList<>(), audio = new ArrayList<>();
        if (files != null && files.length > 0) for (java.io.File f : files) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) dirs.add(f);
            else if (Library.isAudio(f.getName())) audio.add(f);
        }
        else Library.get().cachedChildren(dir, dirs, audio);   // tarjeta aún sin montar · card not mounted yet
        final java.text.Collator col = java.text.Collator.getInstance(new java.util.Locale("es"));
        col.setStrength(java.text.Collator.PRIMARY);
        java.util.Comparator<java.io.File> byName = (a, b) -> col.compare(a.getName(), b.getName());
        Collections.sort(dirs, byName);
        Collections.sort(audio, byName);
        for (final java.io.File d : dirs) {
            it.add(new Item(d.getName()).icon("folder").letter(Library.letterOf(d.getName())).chev()
                    .onSelect(() -> app.nav.push(folders(app, d)))
                    .menu(() -> Arrays.asList(
                            new MenuItem("Reproducir la carpeta", "play", () -> playFolder(app, d, false)),
                            new MenuItem("Aleatorio en la carpeta", "shuffle", () -> playFolder(app, d, true)))));
        }
        final List<Track> queue = new ArrayList<>();
        for (java.io.File f : audio) queue.add(Library.get().trackFor(f));
        for (int i = 0; i < queue.size(); i++) {
            Item item = trackItem(app, queue.get(i), queue, i, true);
            item.label = new Item(audio.get(i).getName()).label;   // en Carpetas se ve el archivo · in Folders the file is shown
            item.letter = Library.letterOf(audio.get(i).getName());
            item.icon = "note";
            it.add(item);
        }
        ListScreen s = new ListScreen(app, dir.getName(), it);
        s.empty = "Carpeta vacía";
        return s;
    }

    /**
     * Reproduce el audio de una carpeta y sus subcarpetas, en orden de nombre (como
     * Rockbox). La tarjeta se recorre en otro hilo: una carpeta enorme no congela la
     * rueda. Si la tarjeta aún no está montada, sale de la biblioteca.
     *
     * Plays a folder's audio and its subfolders, in name order (like Rockbox). The
     * card is walked on another thread: a huge folder does not freeze the wheel.
     * If the card is not mounted yet, it comes from the library.
     */
    private static void playFolder(final LiquidActivity app, final java.io.File dir, final boolean shuffle) {
        new Thread(() -> {
            final List<java.io.File> files = new ArrayList<>();
            addFolderFiles(dir, files, 0, false);
            app.runOnUiThread(() -> {
                if (files.isEmpty()) addFolderFiles(dir, files, 0, true);
                List<Track> q = new ArrayList<>();
                for (java.io.File f : files) q.add(Library.get().trackFor(f));
                playList(app, q, shuffle);
            });
        }, "carpeta").start();
    }

    /** cached: desde la biblioteca (solo en el hilo de UI); si no, desde la tarjeta. · cached: from the library (UI thread only); otherwise from the card. */
    private static void addFolderFiles(java.io.File dir, List<java.io.File> out, int depth, boolean cached) {
        if (depth > 8) return;
        List<java.io.File> dirs = new ArrayList<>(), audio = new ArrayList<>();
        if (cached) Library.get().cachedChildren(dir, dirs, audio);
        else {
            java.io.File[] files = dir.listFiles();
            if (files == null) return;
            for (java.io.File f : files) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) dirs.add(f);
                else if (Library.isAudio(f.getName())) audio.add(f);
            }
        }
        final java.text.Collator col = java.text.Collator.getInstance(new java.util.Locale("es"));
        col.setStrength(java.text.Collator.PRIMARY);
        java.util.Comparator<java.io.File> byName = (a, b) -> col.compare(a.getName(), b.getName());
        Collections.sort(audio, byName);
        Collections.sort(dirs, byName);
        out.addAll(audio);
        for (java.io.File d : dirs) addFolderFiles(d, out, depth + 1, cached);
    }

    // --- Podcasts y libros: lo que hay en las carpetas Podcasts y Audiobooks · Podcasts and books: what is in Podcasts and Audiobooks ---
    public static ListScreen podcasts(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(new Item("Leer libros").icon("book").chev().value(() -> "EPUB y PDF")
                .onSelect(() -> app.nav.push(ReaderScreen.list(app))));
        for (Album a : Library.get().spoken) {
            String p = a.tracks.isEmpty() ? "" : a.tracks.get(0).path.toLowerCase();
            it.add(albumItem(app, a).icon(p.contains("/podcasts/") ? "radio" : "book"));
        }
        ListScreen s = new ListScreen(app, "Podcasts y libros", it);
        s.empty = "Copia episodios a Podcasts/ o Audiobooks/";
        return s;
    }

    // --- Ajustes · Settings ---------------------------------------------------------------
    /** Ajuste que recorre una lista de valores; el valor se ve en la vista previa. · Setting that cycles a list of values; the value is shown in the preview. */
    private static Item opt(final LiquidActivity app, String label, String icon, final String key, final String[] values, final String def, final Runnable after) {
        return new Item(label).icon(icon).value(() -> Prefs.str(key, def)).onSelect(() -> {
            Prefs.cycle(key, values, def);
            if (after != null) after.run();
            app.click.step(0);
            app.refresh();
        }).menu(() -> Collections.singletonList(new MenuItem("Restablecer este ajuste", "sync", () -> {
            Prefs.put(key, def);
            if (after != null) after.run();
            app.refresh();
        })));
    }

    private static Item yn(final LiquidActivity app, String label, String icon, final String key, final boolean def) {
        return new Item(label).icon(icon).value(() -> Prefs.bool(key, def) ? "Sí" : "No").onSelect(() -> {
            Prefs.toggle(key, def);
            app.click.step(0);
            app.refresh();
        }).menu(() -> Collections.singletonList(new MenuItem("Restablecer este ajuste", "sync", () -> {
            Prefs.put(key, def);
            app.refresh();
        })));
    }

    private static Item sub(final LiquidActivity app, final String label, String icon, final List<Item> items) {
        return new Item(label).icon(icon).chev().onSelect(() -> app.nav.push(new ListScreen(app, label, items)));
    }

    public static ListScreen settings(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(sub(app, "Rueda y botones", "disc", Arrays.asList(
                sub(app, "Sonido de la rueda", "speaker", Arrays.asList(
                        opt(app, "Tipo", "speaker", "clickType", Prefs.CLICK_TYPES, "Clásico", null),
                        opt(app, "Volumen", "speaker", "clickVolume", Prefs.CLICK_VOLUMES, "Medio", null),
                        yn(app, "Tono por velocidad", "sliders", "clickPitch", true),
                        yn(app, "Tope de lista", "list", "edgeSound", true))),
                yn(app, "Aceleración", "sliders", "wheelAccel", true),
                yn(app, "Invertir la rueda", "sync", "wheelInvert", false),
                yn(app, "Vibración", "wave", "vibration", true),
                new Item("Prueba de botones").icon("keys").chev().onSelect(() -> app.nav.push(new KeyTestScreen(app))))));
        it.add(new Item("Bluetooth").icon("bt").value(() -> btState(app)).onSelect(() -> {
            android.bluetooth.BluetoothAdapter bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
            if (bt == null) { app.toast("Sin Bluetooth"); return; }
            if (bt.isEnabled()) bt.disable(); else bt.enable();
            app.click.step(0);
            app.toast(bt.isEnabled() ? "Apagando Bluetooth" : "Encendiendo · se conecta a lo último emparejado");
            app.refresh();
        }));
        it.add(new Item("Sonido").icon("sliders").chev()
                .value(() -> Ajustes.liquid() ? "Motor Liquid" : "Android · " + Sound.presetName())
                .onSelect(() -> app.nav.push(Sonido.screen(app))));
        it.add(sub(app, "Pantalla", "sun", Arrays.asList(
                new Item("Brillo").icon("sun").value(() -> app.brightness() + " %").onSelect(() -> app.brightnessSheet.open()),
                new Item("Autoapagado").icon("timer").value(() -> timeoutLabel(app)).onSelect(() -> {
                    cycleTimeout(app);
                    app.click.step(0);
                    app.refresh();
                }),
                new Item("Fondo").icon("photo").value(Prefs::wallpaper).chev()
                        .onSelect(() -> app.nav.push(new FondosScreen(app))),
                opt(app, "Iconos", "grid", "iconos", Tiles.APPEARANCES, "Predeterminada", null),
                opt(app, "Idioma", "info", "idioma", L.LANGS, L.DEFAULT_LANGUAGE, L::clear),
                yn(app, "Menos movimiento", "sliders", "reduced", false),
                yn(app, "Reloj de 24 horas", "clock", "clock24", true),
                yn(app, "Porcentaje de batería", "info", "batteryPct", false))));
        it.add(sub(app, "Reproducción", "play", Arrays.asList(
                new Item("Repetir").icon("repeat").value(() -> new String[]{"No", "Todo", "Una"}[app.player.repeat])
                        .onSelect(() -> { app.player.cycleRepeat(); app.click.step(0); app.refresh(); }),
                new Item("Aleatorio").icon("shuffle").value(() -> app.player.shuffle ? "Sí" : "No")
                        .onSelect(() -> { app.player.toggleShuffle(); app.click.step(0); app.refresh(); }),
                yn(app, "Fundido al pausar", "wave", "fadePause", true),
                yn(app, "Sin silencios", "wave", "gapless", true),
                yn(app, "Pausa sin auriculares", "headphones", "pauseOnUnplug", true),
                new Item("Apagado programado").icon("timer")
                        .value(() -> app.player.sleepAt > 0 ? app.player.sleepMinutesLeft() + " min" : "No")
                        .onSelect(() -> {
                            int cur = app.player.sleepMinutesLeft(), next = 0;
                            for (int t : new int[]{15, 30, 45, 60, 90, 120}) if (t > cur) { next = t; break; }
                            app.player.setSleepTimer(next);
                            app.click.step(0);
                            app.refresh();
                        }))));
        it.add(sub(app, "Biblioteca", "note", Arrays.asList(
                new Item("Canciones").icon("note").value(() -> String.valueOf(Library.get().tracks.size())),
                new Item("Almacenamiento").icon("folder").value(Screens::storage),
                new Item("Reconstruir biblioteca").icon("sync").chev().onSelect(() -> app.nav.push(new ConfirmScreen(app,
                        "Reconstruir la biblioteca",
                        new String[]{"Se vuelven a leer las etiquetas de toda la música (la primera vez tarda unos minutos).",
                                "Tus Me gusta, la cola, las escuchas y los ajustes se conservan."},
                        app::rebuildLibrary))))));
        it.add(sub(app, "Sistema", "gear", Arrays.asList(
                // Reversible al momento (↩ 5 s): sin confirmación. · Reversible instantly (↩ 5 s): no confirmation.
                new Item("Ir a serie").icon("power").value(() -> "↩ 5 s").onSelect(app::returnToStock),
                new Item("Ver el recorrido").icon("help").chev().onSelect(() -> app.nav.push(new BienvenidaScreen(app))),
                new Item("Otro launcher").icon("grid").chev().onSelect(() -> app.nav.push(launchers(app))),
                new Item("Firmware").icon("sync").chev().onSelect(() -> app.nav.push(new ConfirmScreen(app,
                        "Volver al firmware de fábrica",
                        new String[]{"Solo si quieres quitarlo todo: para usar el launcher original o Rockbox basta con «Ir a serie» o ↩ 5 s.",
                                "Se guarda un respaldo de ajustes, cola y Me gusta en /Liquid/Backup. Tu música y tus temas no se tocan."},
                        () -> {
                            java.io.File dir = app.backup();
                            app.nav.setStack(Arrays.<Screen>asList(app.nav.snapshot().get(0), new TextScreen(app, "Listo",
                                    (dir != null ? "Respaldo guardado en /Liquid/Backup.\n\n" : "No se pudo escribir el respaldo en la tarjeta.\n\n")
                                            + "1. Conecta el Y1 al ordenador.\n"
                                            + "2. Abre Innioasis Updater e instala el firmware de serie (o Better-Y).\n"
                                            + "3. Si solo quieres quitar Liquid Y1: adb uninstall app.liquidy1.\n\n"
                                            + "Mientras tanto, ↩ mantenido 5 s cambia entre Liquid y el launcher de serie sin borrar nada.")),
                                    Nav.NONE);
                        }))),
                new Item("Ayuda").icon("help").chev().onSelect(() -> app.nav.push(new TextScreen(app, "Ayuda",
                        "↩ vuelve; mantenido, va a Home; 5 s, cambia al launcher de serie (y allí, 5 s, vuelve a Liquid).\n⏯ mantenido: ir a lo que suena y volver exactamente a donde estabas.\n"
                                + "⏮ ⏭ en listas: saltan de letra; mantenidos, avanzan o retroceden en la canción.\n"
                                + "Centro mantenido: menú de la fila; 2 s apaga la pantalla (los botones de música siguen funcionando). "
                                + "Lo que no se deshace se confirma manteniendo el centro 2 s."))),
                new Item("Acerca de").icon("info").chev().onSelect(() -> app.nav.push(new TextScreen(app, "Liquid Y1",
                        "La personalización de Rockbox, con la navegación y la UX de Apple, y la confiabilidad del Innioasis original.\n\n"
                                + "Versión " + app.version() + " · fase 1 (núcleo de uso).\nInter: SIL Open Font License."))))));
        return new ListScreen(app, "Ajustes", it);
    }

    static String btState(LiquidActivity app) {
        android.bluetooth.BluetoothAdapter bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        if (bt == null) return "No disponible";
        if (!bt.isEnabled()) return "Apagado";
        android.media.AudioManager am = (android.media.AudioManager) app.getSystemService(android.content.Context.AUDIO_SERVICE);
        return am.isBluetoothA2dpOn() ? "Conectado" : "Encendido";
    }

    private static final int[] TIMEOUTS = {10000, 15000, 30000, 60000, 120000, 300000, 600000};

    static String timeoutLabel(LiquidActivity app) {
        int ms = android.provider.Settings.System.getInt(app.getContentResolver(), android.provider.Settings.System.SCREEN_OFF_TIMEOUT, 30000);
        return ms < 60000 ? (ms / 1000) + " s" : (ms / 60000) + " min";
    }

    static void cycleTimeout(LiquidActivity app) {
        int cur = android.provider.Settings.System.getInt(app.getContentResolver(), android.provider.Settings.System.SCREEN_OFF_TIMEOUT, 30000);
        int next = TIMEOUTS[0];
        for (int t : TIMEOUTS) if (t > cur) { next = t; break; }
        try {
            android.provider.Settings.System.putInt(app.getContentResolver(), android.provider.Settings.System.SCREEN_OFF_TIMEOUT, next);
        } catch (RuntimeException e) {
            app.toast("Sin permiso para cambiarlo");
        }
    }

    /** Libre y total de la tarjeta de música. · Free and total of the music card. */
    static String storage() {
        List<java.io.File> roots = Library.roots();
        if (roots.isEmpty()) return "Sin tarjeta";
        android.os.StatFs st = new android.os.StatFs(roots.get(0).getAbsolutePath());
        double block = st.getBlockSize();
        double free = st.getAvailableBlocks() * block / 1e9, total = st.getBlockCount() * block / 1e9;
        return String.format(new java.util.Locale("es"), "%.1f de %.0f GB libres", free, total);
    }

    /**
     * Cambiar de launcher sin flashear: los demás launchers instalados
     * (el original de Better-Y, Rockbox…). Se quita Liquid Y1 como
     * predeterminado, así el botón de inicio vuelve a preguntar.
     *
     * Change launcher without flashing: the other installed launchers
     * (Better-Y's original, Rockbox…). Liquid Y1 is removed as default, so the
     * home button asks again.
     */
    static ListScreen launchers(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(new Item("Liquid Y1").icon("wave").value(() -> "En uso").onSelect(() -> app.toast("Ya estás en Liquid Y1")));
        PackageManager pm = app.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : pm.queryIntentActivities(home, 0)) {
            if (ri.activityInfo.packageName.equals(app.getPackageName())) continue;
            final String name = String.valueOf(ri.loadLabel(pm));
            final ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            it.add(new Item(name).icon(name.toLowerCase().contains("rockbox") ? "disc" : "grid").chev()
                    .value(() -> "Instalado")
                    .onSelect(() -> app.nav.push(new ConfirmScreen(app, "Cambiar a " + name,
                            new String[]{"El Y1 pasa a " + name + ". Tus temas, tu música y los ajustes de Liquid Y1 se quedan guardados.",
                                    "Para volver a Liquid Y1, mantén ↩ 5 s."},
                            () -> app.switchLauncher(cn)))));
        }
        return new ListScreen(app, "Cambiar de launcher", it);
    }
}

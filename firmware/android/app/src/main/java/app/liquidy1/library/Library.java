package app.liquidy1.library;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Biblioteca propia: el firmware del Y1 (Better-Y) no trae MediaStore, así
 * que Liquid recorre las carpetas de música y lee las etiquetas él mismo.
 * Las etiquetas se guardan en files/biblioteca.tsv por ruta, tamaño y fecha:
 * solo la primera vez es lenta; después se lee solo lo nuevo o cambiado.
 * No reorganiza ni toca nada en la tarjeta.
 *
 * Own library: the Y1 firmware (Better-Y) has no MediaStore, so Liquid walks the
 * music folders and reads the tags itself. Tags are stored in files/biblioteca.tsv
 * by path, size and date: only the first time is slow; afterwards only new or
 * changed files are read. It does not reorganize or touch anything on the card.
 */
public final class Library {

    public static final class Track {
        public long id, albumId;
        public String title, artist, album, path;
        public int number, durationMs, year;
        public String letter;
        /** Género tal como viene en la etiqueta, ya normalizado («Rock»); "" si no tiene. · Genre as it comes in the tag, already normalized («Rock»); "" if it has none. */
        public String genre = "";
    }

    /** Un género: sus álbumes (los que tienen al menos una canción de ese género) y canciones. · A genre: its albums (those with at least one track of that genre) and tracks. */
    public static final class Genre {
        public String name, letter;
        public final List<Album> albums = new ArrayList<>();
        public final List<Track> tracks = new ArrayList<>();
    }

    public static final class Album {
        public long id;
        public String title, artist, artPath;
        public int year;
        public String letter;
        public final List<Track> tracks = new ArrayList<>();
    }

    public static final class Artist {
        public String name, letter;
        public final List<Album> albums = new ArrayList<>();
    }

    public interface Listener { void onLibrary(); }

    private static final Library INSTANCE = new Library();
    public static Library get() { return INSTANCE; }

    /** Música (sin podcasts ni audiolibros). · Music (without podcasts or audiobooks). */
    public List<Track> tracks = Collections.emptyList();
    public List<Album> albums = Collections.emptyList();
    public List<Artist> artists = Collections.emptyList();
    /** Podcasts y audiolibros: carpetas Podcasts, Audiobooks y Audiolibros. · Podcasts and audiobooks: Podcasts, Audiobooks and Audiolibros folders. */
    public List<Album> spoken = Collections.emptyList();
    /** Géneros de la música, por nombre; «Sin género» al final. · Music genres, by name; «Sin género» last. */
    public List<Genre> genres = Collections.emptyList();
    public final HashMap<Long, Track> byId = new HashMap<>();
    public final HashMap<Long, Album> albumById = new HashMap<>();
    /** Ruta real en minúsculas → pista: para Carpetas y listas .m3u. · Real lowercase path → track: for Folders and .m3u playlists. */
    public final HashMap<String, Track> byPath = new HashMap<>();
    public volatile boolean loaded = false, loading = false;
    /** Títulos, artistas y álbumes: datos del usuario, nunca se traducen. · Titles, artists and albums: user data, never translated. */
    public static volatile java.util.Set<String> names = java.util.Collections.emptySet();
    /** Progreso del escaneo: archivos leídos / total. «fresh»: sin caché (primera vez). · Scan progress: files read / total. «fresh»: no cache (first time). */
    public volatile int scanDone, scanTotal;
    /** Archivos sin caché que hay que leer (nuevos o cambiados) y cuántos van. · Files not in the cache that must be read (new or changed) and how many are done. */
    public volatile int scanNew, newDone;
    public volatile boolean fresh;
    /** Portadas que va encontrando el escáner (hasta 8) y hora de la primera canción nueva. · Covers the scanner finds (up to 8) and time of the first new track. */
    public final java.util.concurrent.CopyOnWriteArrayList<String> scanCovers = new java.util.concurrent.CopyOnWriteArrayList<>();
    public volatile long firstNewAt;
    /** false si no hay almacenamiento (p. ej. la tarjeta está prestada al PC por USB). · false if there is no storage (e.g. the card is lent to the PC over USB). */
    public volatile boolean storage = true;

    private final List<Listener> listeners = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean again;

    public void addListener(Listener l) { listeners.add(l); }

    /** Se publicó la biblioteca de la caché en este arranque del proceso. · The cache library was published in this process start. */
    private boolean preloaded;

    public void load(final Context c) {
        if (loading) { again = true; return; }
        loading = true;
        scanDone = 0;
        scanTotal = 0;
        scanNew = 0;
        newDone = 0;
        scanCovers.clear();
        firstNewAt = 0;
        final boolean first = !preloaded;
        preloaded = true;
        final File cache = new File(c.getFilesDir(), "biblioteca.tsv");
        Thread th = new Thread(new Runnable() {
            @Override public void run() {
                // La biblioteca guardada sale al instante, aunque la tarjeta aún no esté
                // montada; después se revisa la tarjeta y solo se leen los cambios.
                //
                // The saved library is published instantly, even if the card is not mounted
                // yet; afterwards the card is checked and only changes are read.
                if (first) {
                    final Scan p = fromCache(cache);
                    if (p != null) main.post(new Runnable() {
                        @Override public void run() { publish(p, c, false); }
                    });
                }
                final Scan s = scan(cache);
                main.post(new Runnable() {
                    @Override public void run() {
                        // Al arrancar, sin la tarjeta montada todavía, se queda la de la caché. · At startup, with the card not mounted yet, the cached one stays.
                        if (s.held && loaded) {
                            loading = false;
                            if (again) { again = false; load(c); }
                            return;
                        }
                        publish(s, c, true);
                    }
                });
            }
        }, "biblioteca");
        th.setPriority(Thread.MIN_PRIORITY);   // que la rueda no lo note · so the wheel does not notice it
        th.start();
    }

    private void publish(Scan s, Context c, boolean done) {
        tracks = s.music; albums = s.albums; artists = s.artists; spoken = s.spoken; genres = s.genres;
        byId.clear(); byId.putAll(s.byId);
        albumById.clear(); albumById.putAll(s.albumById);
        byPath.clear();
        for (Track t : s.byId.values()) byPath.put(t.path.toLowerCase(Locale.ROOT), t);
        storage = s.storage;
        // Nombres de la música: el traductor de la interfaz no los toca. · Music names: the UI translator does not touch them.
        java.util.HashSet<String> n = new java.util.HashSet<>();
        for (Track t : s.byId.values()) { n.add(t.title); n.add(t.artist); n.add(t.album); }
        for (Album a : s.albums) n.add(a.title);
        names = n;
        app.liquidy1.ui.L.clear();
        loaded = true;
        if (done) loading = false;
        for (Listener l : new ArrayList<>(listeners)) l.onLibrary();
        if (done && again) { again = false; load(c); }
    }

    // --- Escaneo · Scan ----------------------------------------------------------------
    private static final String[] MUSIC_DIRS = {"Music", "Música", "Musica"};
    private static final String[] SPOKEN_DIRS = {"Podcasts", "Audiobooks", "Audiolibros"};
    /** Los primeros minutos tras encender: la tarjeta puede no estar montada aún. · The first minutes after boot: the card may not be mounted yet. */
    private static final long BOOT_MS = 3 * 60000L;

    private static final class Scan {
        List<Track> music = new ArrayList<>();
        List<Album> albums = new ArrayList<>(), spoken = new ArrayList<>();
        List<Artist> artists = new ArrayList<>();
        List<Genre> genres = new ArrayList<>();
        HashMap<Long, Track> byId = new HashMap<>();
        HashMap<Long, Album> albumById = new HashMap<>();
        boolean storage = true;
        /** Escaneo del arranque sin la tarjeta que tiene la música guardada: no se publica. · Startup scan without the card holding the saved music: not published. */
        boolean held;
    }

    /** Lo que se guarda por archivo en la caché. · What is stored per file in the cache. */
    private static final class Tags {
        long size, mtime;
        String title, artist, albumArtist, album;
        int number, year, durationMs;
        /** Portada de la carpeta: null = no se sabe (caché antigua), "" = no tiene. · Folder cover: null = unknown (old cache), "" = none. */
        String art;
        /** 1 = podcast o audiolibro, 0 = música, -1 = no se sabe (caché antigua). · 1 = podcast or audiobook, 0 = music, -1 = unknown (old cache). */
        int spoken = -1;
        /** Género: null = no se leyó (caché antigua), "" = el archivo no tiene. · Genre: null = not read (old cache), "" = the file has none. */
        String genre;
    }

    /** La biblioteca tal como quedó guardada, sin tocar la tarjeta. · The library as it was stored, without touching the card. */
    private Scan fromCache(File cacheFile) {
        long t0 = SystemClock.uptimeMillis();
        HashMap<String, Tags> cache = readCache(cacheFile);
        if (cache.isEmpty()) return null;
        List<String> paths = new ArrayList<>(cache.keySet());
        Collections.sort(paths);
        Scan s = build(paths, cache);
        android.util.Log.i("biblioteca", "precargada: " + s.byId.size() + " pistas, " + (SystemClock.uptimeMillis() - t0) + " ms");
        return s;
    }

    private Scan scan(File cacheFile) {
        final long t0 = SystemClock.uptimeMillis();
        // 1. Archivos de audio en las carpetas de música de cada almacenamiento. · 1. Audio files in each storage's music folders.
        List<File> files = new ArrayList<>();
        HashSet<File> spokenFiles = new HashSet<>();
        List<File> roots = roots();
        HashSet<String> seenDirs = new HashSet<>();
        for (File root : roots) {
            for (String d : MUSIC_DIRS) walk(new File(root, d), files, null, seenDirs);
            for (String d : SPOKEN_DIRS) walk(new File(root, d), files, spokenFiles, seenDirs);
        }
        scanTotal = files.size();
        fresh = !cacheFile.exists();
        boolean boot = SystemClock.elapsedRealtime() < BOOT_MS;
        // Sin tarjeta (arranque antes de montarla, o prestada al PC por USB) no se toca la
        // caché: antes se reescribía vacía y al montar había que releer todas las etiquetas.
        //
        // Without a card (boot before mounting, or lent to the PC over USB) the cache is
        // not touched: it used to be rewritten empty and on mount all tags had to be re-read.
        if (roots.isEmpty()) {
            Scan s = new Scan();
            s.storage = false;
            s.held = boot;
            android.util.Log.i("biblioteca", "sin almacenamiento: no se toca la caché");
            return s;
        }

        // 2. Etiquetas: de la caché si el archivo no cambió; si no, se leen. · 2. Tags: from the cache if the file did not change; otherwise they are read.
        HashMap<String, Tags> cache = readCache(cacheFile);
        int need = 0;
        for (File f : files) {
            Tags c0 = cache.get(f.getAbsolutePath());
            if (stale(c0, f)) {
                if (need < 3) android.util.Log.i("biblioteca", "releer " + f + (c0 == null ? " (no está en la caché)"
                        : " tam " + c0.size + "→" + f.length() + " fecha " + c0.mtime + "→" + f.lastModified()));
                need++;
            }
        }
        android.util.Log.i("biblioteca", "archivos " + files.size() + ", en caché " + cache.size() + ", a releer " + need
                + ", raíces " + roots + ", listar " + (SystemClock.uptimeMillis() - t0) + " ms");
        scanNew = need;
        HashMap<String, Tags> next = new HashMap<>();
        List<String> paths = new ArrayList<>();
        MediaMetadataRetriever mmr = null;
        HashMap<String, String> coverOfDir = new HashMap<>();
        long lastSave = SystemClock.uptimeMillis();
        int readNow = 0;
        boolean dirty = false;
        for (File f : files) {
            String path = f.getAbsolutePath();
            Tags tg = cache.get(path);
            if (stale(tg, f)) {
                if (mmr == null) mmr = new MediaMetadataRetriever();
                tg = read(mmr, f);
                readNow++;
                if (firstNewAt == 0) firstNewAt = android.os.SystemClock.uptimeMillis();
                newDone = readNow;
            }
            // Portada y tipo se guardan para poder precargar sin la tarjeta. · Cover and type are stored so the cache can preload without the card.
            String dir = f.getParent();
            if (!coverOfDir.containsKey(dir)) coverOfDir.put(dir, cover(f.getParentFile()));
            String art = coverOfDir.get(dir) == null ? "" : coverOfDir.get(dir);
            int sp = spokenFiles.contains(f) ? 1 : 0;
            if (!art.equals(tg.art) || tg.spoken != sp) { tg.art = art; tg.spoken = sp; dirty = true; }
            next.put(path, tg);
            paths.add(path);
            scanDone++;
            // Guardado parcial cada 15 s: si el proceso muere, no se empieza de cero. · Partial save every 15 s: if the process dies, it does not start from zero.
            // Se mezcla con la caché vieja: si no, lo que aún no se recorrió se perdía y al
            // reiniciar había que releerlo todo. · Merged with the old cache: otherwise what
            // was not visited yet was lost and a restart had to re-read everything.
            if (readNow > 0 && SystemClock.uptimeMillis() - lastSave > 15000) {
                HashMap<String, Tags> merged = new HashMap<>(cache);
                merged.putAll(next);
                writeCache(cacheFile, merged);
                lastSave = SystemClock.uptimeMillis();
            }
        }
        if (mmr != null) { try { mmr.release(); } catch (Exception ignored) {} }
        // Se conservan las entradas de almacenamientos que ahora no están montados. · Entries for storages not mounted now are kept.
        // En el arranque, una raíz «montada» sin ningún archivo de música (tarjeta a medio
        // montar) tampoco se poda: antes la caché se vaciaba y se releía todo.
        //
        // At boot, a «mounted» root with no music files at all (card half-mounted) is not
        // pruned either: the cache used to be emptied and everything re-read.
        HashSet<String> emptyRoots = new HashSet<>();
        if (boot) {
            for (File r : roots) {
                boolean any = false;
                for (String k : next.keySet()) if (k.startsWith(r.getAbsolutePath() + "/")) { any = true; break; }
                if (!any) emptyRoots.add(r.getAbsolutePath() + "/");
            }
        }
        int kept = 0;
        for (Map.Entry<String, Tags> e : cache.entrySet()) {
            if (next.containsKey(e.getKey())) continue;
            boolean inEmpty = false;
            for (String er : emptyRoots) if (e.getKey().startsWith(er)) { inEmpty = true; break; }
            if (inEmpty || !underAny(e.getKey(), roots)) { next.put(e.getKey(), e.getValue()); kept++; }
        }
        if (readNow > 0 || dirty || next.size() != cache.size()) writeCache(cacheFile, next);

        Scan s = build(paths, next);
        // Al arrancar, si falta la tarjeta con la música guardada, se espera a que se monte. · At startup, if the card with the saved music is missing, it waits for it to mount.
        s.held = boot && kept > 0;
        android.util.Log.i("biblioteca", "listo: " + s.byId.size() + " pistas, " + readNow + " leídas, "
                + kept + " de almacenamientos sin montar, " + (SystemClock.uptimeMillis() - t0) + " ms");
        return s;
    }

    /** Pistas, álbumes y artistas a partir de las rutas y sus etiquetas. · Tracks, albums and artists from paths and their tags. */
    private Scan build(List<String> paths, Map<String, Tags> tags) {
        Scan s = new Scan();
        LinkedHashMap<Long, Album> albums = new LinkedHashMap<>();
        for (String path : paths) {
            Tags tg = tags.get(path);
            File f = new File(path);
            boolean isSpoken = tg.spoken == 1;
            Track t = new Track();
            t.path = path;
            t.id = hash64(path.toLowerCase(Locale.ROOT));
            t.title = clean(tg.title, fileName(path));
            t.artist = clean(tg.artist, "Artista desconocido");
            String dir = f.getParent();
            t.album = clean(tg.album, f.getParentFile() != null ? f.getParentFile().getName() : "Álbum desconocido");
            t.number = tg.number;
            t.durationMs = tg.durationMs;
            t.year = tg.year;
            t.genre = tg.genre == null ? "" : tg.genre;
            t.letter = letterOf(t.title);
            // Un álbum = mismo nombre en la misma carpeta (así no se mezclan dos «Greatest Hits»). · An album = same name in the same folder (so two «Greatest Hits» do not mix).
            t.albumId = hash64((dir + "|" + t.album).toLowerCase(Locale.ROOT));
            s.byId.put(t.id, t);
            Album a = albums.get(t.albumId);
            if (a == null) {
                a = new Album();
                a.id = t.albumId;
                a.title = t.album;
                a.artist = clean(tg.albumArtist, t.artist);
                a.year = tg.year;
                a.letter = letterOf(a.title);
                a.artPath = tg.art == null || tg.art.isEmpty() ? null : tg.art;
                if (a.artPath != null && scanCovers.size() < 8 && !scanCovers.contains(a.artPath)) scanCovers.add(a.artPath);
                albums.put(a.id, a);
                (isSpoken ? s.spoken : s.albums).add(a);
            }
            a.tracks.add(t);
            if (!isSpoken) s.music.add(t);
        }

        // 3. Orden: álbumes por número de pista; listas por nombre, en español. · 3. Order: albums by track number; lists by name, in Spanish.
        final Collator col = Collator.getInstance(new Locale("es"));
        col.setStrength(Collator.PRIMARY);
        Comparator<Track> byNumber = new Comparator<Track>() {
            @Override public int compare(Track a, Track b) {
                return a.number != b.number ? a.number - b.number : col.compare(a.title, b.title);
            }
        };
        LinkedHashMap<String, Artist> artists = new LinkedHashMap<>();
        for (Album a : albums.values()) Collections.sort(a.tracks, byNumber);
        for (Album a : s.albums) {
            String key = a.artist.toLowerCase(Locale.ROOT);
            Artist ar = artists.get(key);
            if (ar == null) {
                ar = new Artist();
                ar.name = a.artist;
                ar.letter = letterOf(a.artist);
                artists.put(key, ar);
            }
            ar.albums.add(a);
        }
        s.albumById.putAll(albums);
        s.artists.addAll(artists.values());

        // Géneros: sin distinguir mayúsculas; un álbum entra en cada género de sus canciones. · Genres: case-insensitive; an album joins each of its tracks' genres.
        LinkedHashMap<String, Genre> genres = new LinkedHashMap<>();
        for (Album a : s.albums) {
            for (Track t : a.tracks) {
                String name = t.genre.isEmpty() ? "Sin género" : t.genre;
                String key = name.toLowerCase(Locale.ROOT);
                Genre g = genres.get(key);
                if (g == null) {
                    g = new Genre();
                    g.name = name;
                    g.letter = letterOf(name);
                    genres.put(key, g);
                }
                g.tracks.add(t);
                if (!g.albums.contains(a)) g.albums.add(a);
            }
        }
        s.genres.addAll(genres.values());
        Collections.sort(s.music, new Comparator<Track>() {
            @Override public int compare(Track a, Track b) { return col.compare(a.title, b.title); }
        });
        Comparator<Album> byTitle = new Comparator<Album>() {
            @Override public int compare(Album a, Album b) { return col.compare(a.title, b.title); }
        };
        Collections.sort(s.albums, byTitle);
        Collections.sort(s.spoken, byTitle);
        Collections.sort(s.genres, new Comparator<Genre>() {
            @Override public int compare(Genre a, Genre b) {
                boolean na = a.name.equals("Sin género"), nb = b.name.equals("Sin género");
                if (na != nb) return na ? 1 : -1;
                return col.compare(a.name, b.name);
            }
        });
        for (Genre g : s.genres) Collections.sort(g.albums, new Comparator<Album>() {
            @Override public int compare(Album a, Album b) { return col.compare(a.title, b.title); }
        });
        Collections.sort(s.artists, new Comparator<Artist>() {
            @Override public int compare(Artist a, Artist b) { return col.compare(a.name, b.name); }
        });
        for (Artist ar : s.artists) {
            Collections.sort(ar.albums, new Comparator<Album>() {
                @Override public int compare(Album a, Album b) {
                    return a.year != b.year ? a.year - b.year : col.compare(a.title, b.title);
                }
            });
        }
        return s;
    }

    /**
     * ¿Hay que releer las etiquetas? Sí si no está en la caché o cambió de tamaño. La fecha
     * solo cuenta si no es un desfase de zona horaria: FAT guarda la hora local y, al
     * arrancar, Android puede fijar la zona después de que Liquid lea la tarjeta, así que
     * todas las fechas se corren las mismas horas (múltiplo de 15 min, hasta 14 h). FAT,
     * además, guarda la hora con una precisión de 2 s.
     *
     * Should the tags be re-read? Yes if it is not in the cache or changed size. The date
     * only counts if it is not a timezone offset: FAT stores local time and, at boot,
     * Android may set the zone after Liquid reads the card, so all dates shift by the same
     * hours (multiple of 15 min, up to 14 h). FAT also stores time with 2 s precision.
     */
    private static boolean stale(Tags tg, File f) {
        if (tg == null || tg.size != f.length()) return true;
        if (tg.genre == null) return true;          // caché de antes de los géneros: se relee una vez · cache from before genres: re-read once
        long d = Math.abs(tg.mtime - f.lastModified());
        if (d <= 2000) return false;
        return d > 14 * 3600000L || d % (15 * 60000L) != 0;
    }

    private static boolean underAny(String path, List<File> roots) {
        for (File r : roots) if (path.startsWith(r.getAbsolutePath() + "/")) return true;
        return false;
    }

    private static void walk(File dir, List<File> out, HashSet<File> mark, HashSet<String> seen) {
        File[] list = dir.listFiles();
        if (list == null || !seen.add(canonical(dir))) return;
        for (File f : list) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) walk(f, out, mark, seen);
            else if (isAudio(f.getName())) {
                out.add(f);
                if (mark != null) mark.add(f);
            }
        }
    }

    private static Tags read(MediaMetadataRetriever mmr, File f) {
        Tags t = new Tags();
        t.size = f.length();
        t.mtime = f.lastModified();
        try {
            mmr.setDataSource(f.getAbsolutePath());
            t.title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            t.artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            t.albumArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
            t.album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
            t.number = leadingInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)) % 1000;
            t.year = leadingInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR));
            if (t.year == 0) t.year = leadingInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE));
            t.durationMs = leadingInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            t.genre = genre(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE));
        } catch (RuntimeException ignored) {
            // Archivo dañado o formato raro: queda con el nombre del archivo. · Damaged file or odd format: falls back to the file name.
        }
        if (t.number == 0) t.number = leadingInt(f.getName());   // «03 Canción.flac» · «03 Song.flac»
        return t;
    }

    /** Géneros de ID3v1 (y extensiones de Winamp): «(17)» o «17» en la etiqueta = «Rock». · ID3v1 genres (and Winamp extensions): «(17)» or «17» in the tag = «Rock». */
    private static final String[] ID3 = {"Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
            "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial",
            "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal",
            "Jazz+Funk", "Fusion", "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel",
            "Noise", "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop",
            "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance",
            "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
            "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal",
            "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock", "Folk", "Folk-Rock",
            "National Folk", "Swing", "Fast Fusion", "Bebop", "Latin", "Revival", "Celtic", "Bluegrass", "Avantgarde",
            "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock", "Big Band", "Chorus",
            "Easy Listening", "Acoustic", "Humour", "Speech", "Chanson", "Opera", "Chamber Music", "Sonata", "Symphony",
            "Booty Bass", "Primus", "Porn Groove", "Satire", "Slow Jam", "Club", "Tango", "Samba", "Folklore", "Ballad",
            "Power Ballad", "Rhythmic Soul", "Freestyle", "Duet", "Punk Rock", "Drum Solo", "A Cappella", "Euro-House",
            "Dance Hall", "Goa", "Drum & Bass", "Club-House", "Hardcore", "Terror", "Indie", "BritPop", "Negerpunk",
            "Polsk Punk", "Beat", "Christian Gangsta Rap", "Heavy Metal", "Black Metal", "Crossover",
            "Contemporary Christian", "Christian Rock", "Merengue", "Salsa", "Thrash Metal", "Anime", "JPop", "Synthpop"};

    /**
     * Género normalizado: el primero si hay varios («Rock; Alternative», «Rock/Pop»),
     * códigos de ID3v1 traducidos a su nombre y sin espacios sobrantes.
     *
     * Normalized genre: the first one if there are several («Rock; Alternative»,
     * «Rock/Pop»), ID3v1 codes translated to their name and no extra spaces.
     */
    static String genre(String raw) {
        if (raw == null) return "";
        String g = raw.replace("\u0000", ";").trim();
        // «(17)», «(17)Rock» o «17» · «(17)», «(17)Rock» or «17»
        if (g.startsWith("(")) {
            int close = g.indexOf(')');
            if (close > 1) {
                String num = g.substring(1, close), rest = g.substring(close + 1).trim();
                if (!rest.isEmpty()) g = rest;
                else g = id3(num, g);
            }
        } else {
            g = id3(g, g);
        }
        for (String sep : new String[]{";", "/", ",", "|"}) {
            int i = g.indexOf(sep);
            if (i > 0 && !g.equalsIgnoreCase("Pop/Funk")) g = g.substring(0, i);
        }
        g = g.trim();
        if (g.isEmpty()) return "";
        return Character.toUpperCase(g.charAt(0)) + g.substring(1);
    }

    private static String id3(String num, String def) {
        try {
            int n = Integer.parseInt(num.trim());
            return n >= 0 && n < ID3.length ? ID3[n] : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Portada de la carpeta del álbum (cover.jpg, folder.jpg…). · Album folder cover (cover.jpg, folder.jpg…). */
    private static String cover(File dir) {
        if (dir == null) return null;
        String[] names = dir.list();
        if (names == null) return null;
        for (String want : new String[]{"cover", "folder", "front", "album"}) {
            for (String n : names) {
                String l = n.toLowerCase(Locale.ROOT);
                if (l.startsWith(want) && (l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png"))) {
                    return new File(dir, n).getAbsolutePath();
                }
            }
        }
        return null;
    }

    /** Primer número del texto («2019-05-01» → 2019, «03/12» → 3). · First number in the text («2019-05-01» → 2019, «03/12» → 3). */
    private static int leadingInt(String v) {
        if (v == null) return 0;
        int i = 0, n = 0;
        while (i < v.length() && !Character.isDigit(v.charAt(i)) && i < 2) i++;
        while (i < v.length() && Character.isDigit(v.charAt(i)) && n < 100000000) n = n * 10 + (v.charAt(i++) - '0');
        return n;
    }

    /** FNV-1a de 64 bits: id estable por ruta (para la cola guardada y Me gusta). · 64-bit FNV-1a: stable id per path (for the saved queue and Me gusta). */
    static long hash64(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001b3L;
        }
        return h & Long.MAX_VALUE;
    }

    private static final char TAB = '\t';

    private static HashMap<String, Tags> readCache(File f) {
        HashMap<String, Tags> out = new HashMap<>();
        if (!f.exists()) {
            // Se murió justo entre los dos renombrados: queda la copia .bak. · Died right between the two renames: the .bak copy is left.
            File bak = new File(f.getPath() + ".bak");
            if (!bak.exists()) return out;
            f = bak;
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] c = line.split(String.valueOf(TAB), -1);
                if (c.length < 10) continue;
                Tags t = new Tags();
                try {
                    t.size = Long.parseLong(c[1]);
                    t.mtime = Long.parseLong(c[2]);
                    t.number = Integer.parseInt(c[7]);
                    t.year = Integer.parseInt(c[8]);
                    t.durationMs = Integer.parseInt(c[9]);
                } catch (NumberFormatException e) {
                    continue;
                }
                t.title = c[3]; t.artist = c[4]; t.albumArtist = c[5]; t.album = c[6];
                if (c.length >= 12) { t.art = c[10]; t.spoken = "1".equals(c[11]) ? 1 : 0; }
                if (c.length >= 13) t.genre = c[12];
                out.put(c[0], t);
            }
            r.close();
        } catch (IOException ignored) {}
        return out;
    }

    private static void writeCache(File f, HashMap<String, Tags> tags) {
        File tmp = new File(f.getPath() + ".tmp");
        try {
            FileOutputStream out = new FileOutputStream(tmp);
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(out, "UTF-8"));
            for (Map.Entry<String, Tags> e : tags.entrySet()) {
                Tags t = e.getValue();
                w.write(e.getKey() + TAB + t.size + TAB + t.mtime + TAB + cell(t.title) + TAB + cell(t.artist) + TAB
                        + cell(t.albumArtist) + TAB + cell(t.album) + TAB + t.number + TAB + t.year + TAB + t.durationMs
                        + TAB + cell(t.art) + TAB + (t.spoken == 1 ? "1" : "0") + TAB + cell(t.genre));
                w.newLine();
            }
            // A disco antes de renombrar: si el Y1 se apaga en crudo (`reboot -p`), la
            // caché no queda vacía ni a medias.
            //
            // To disk before renaming: if the Y1 is powered off hard (`reboot -p`), the
            // cache is neither empty nor half-written.
            w.flush();
            out.getFD().sync();
            w.close();
            // Se conserva la anterior como .bak hasta tener la nueva en su sitio. · The previous one is kept as .bak until the new one is in place.
            File bak = new File(f.getPath() + ".bak");
            if (!tmp.renameTo(f)) {
                bak.delete();
                if (f.exists()) f.renameTo(bak);
                if (!tmp.renameTo(f) && bak.exists()) bak.renameTo(f);
                bak.delete();
            }
        } catch (IOException ignored) {}
    }

    private static String cell(String v) {
        if (v == null) return "";
        return v.replace(TAB, ' ').replace('\n', ' ').replace('\r', ' ');
    }

    /** Borra la caché de etiquetas: la próxima carga lo relee todo. · Deletes the tag cache: the next load re-reads everything. */
    public static void forget(Context c) { new File(c.getFilesDir(), "biblioteca.tsv").delete(); }

    // --- Archivos · Files ---------------------------------------------------------------
    private static final String[] AUDIO = {".mp3", ".flac", ".ogg", ".m4a", ".aac", ".wav", ".opus", ".wma", ".ape", ".mp4"};

    public static boolean isAudio(String name) {
        String n = name.toLowerCase();
        for (String ext : AUDIO) if (n.endsWith(ext)) return true;
        return false;
    }

    /** Tarjeta y almacenamiento interno, los que estén montados. · Card and internal storage, whichever are mounted. */
    public static List<java.io.File> roots() {
        List<java.io.File> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (String p : storagePaths()) {
            java.io.File f = new java.io.File(p);
            String[] list = f.list();
            if (f.isDirectory() && list != null && list.length > 0 && seen.add(canonical(f))) out.add(f);
        }
        return out;
    }

    /** Rutas de almacenamiento posibles, estén montadas o no. · Possible storage paths, mounted or not. */
    private static java.util.LinkedHashSet<String> storagePaths() {
        java.util.LinkedHashSet<String> paths = new java.util.LinkedHashSet<>();
        paths.add(android.os.Environment.getExternalStorageDirectory().getAbsolutePath());
        String sec = System.getenv("SECONDARY_STORAGE");
        if (sec != null) for (String p : sec.split(":")) if (!p.isEmpty()) paths.add(p);
        return paths;
    }

    // --- Carpetas desde la biblioteca · Folders from the library --------------------------
    // Al encender, Liquid arranca ~5 s antes de que se monte la tarjeta. Mientras
    // tanto, Carpetas sale de la biblioteca precargada de la caché. Solo en el hilo de UI.
    //
    // On boot, Liquid starts ~5 s before the card is mounted. Meanwhile, Folders
    // comes from the library preloaded from the cache. UI thread only.

    /** Los almacenamientos con música en la biblioteca, aunque aún no estén montados. · Storages with music in the library, even if not mounted yet. */
    public List<java.io.File> cachedRoots() {
        List<java.io.File> out = new ArrayList<>();
        for (String p : storagePaths()) {
            String base = p + "/";
            for (Track t : byId.values()) {
                if (t.path.regionMatches(true, 0, base, 0, base.length())) { out.add(new java.io.File(p)); break; }
            }
        }
        return out;
    }

    /** Subcarpetas y canciones de una carpeta según la biblioteca, sin tocar la tarjeta. · Subfolders and songs of a folder according to the library, without touching the card. */
    public void cachedChildren(java.io.File dir, java.util.Collection<java.io.File> dirs,
                               java.util.Collection<java.io.File> audio) {
        String base = dir.getAbsolutePath() + "/";
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (Track t : byId.values()) {
            if (!t.path.regionMatches(true, 0, base, 0, base.length())) continue;
            String rest = t.path.substring(base.length());
            int slash = rest.indexOf('/');
            if (slash < 0) audio.add(new java.io.File(t.path));
            else if (seen.add(rest.substring(0, slash).toLowerCase(Locale.ROOT))) dirs.add(new java.io.File(dir, rest.substring(0, slash)));
        }
    }

    /** La pista de la biblioteca para ese archivo, o una provisional con el nombre del archivo. · The library track for that file, or a provisional one with the file name. */
    public Track trackFor(java.io.File f) {
        Track t = byPath.get(f.getAbsolutePath().toLowerCase());
        if (t != null) return t;
        // «../», enlaces como /sdcard → /storage/…: se busca por la ruta real. · «../», links like /sdcard → /storage/…: looked up by real path.
        t = byPath.get(canonical(f));
        if (t != null) return t;
        t = new Track();
        t.id = hash64(f.getAbsolutePath().toLowerCase(Locale.ROOT));
        t.path = f.getAbsolutePath();
        t.title = fileName(t.path);
        t.artist = "Artista desconocido";
        t.album = f.getParentFile() != null ? f.getParentFile().getName() : "";
        t.albumId = -1;
        t.letter = letterOf(t.title);
        return t;
    }

    static String canonical(java.io.File f) {
        try { return f.getCanonicalPath().toLowerCase(); } catch (java.io.IOException e) { return f.getAbsolutePath().toLowerCase(); }
    }

    /** Lee una lista .m3u / .m3u8: rutas absolutas, relativas o con barras de Windows. · Reads a .m3u / .m3u8 playlist: absolute, relative or Windows-style paths. */
    public List<Track> readPlaylist(java.io.File f) {
        List<Track> out = new ArrayList<>();
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.replace("\uFEFF", "").trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                line = line.replace('\\', '/');
                if (line.length() > 2 && line.charAt(1) == ':') line = line.substring(2);   // «D:/Music/…» · «D:/Music/…»
                java.io.File item = line.startsWith("/") ? new java.io.File(line) : new java.io.File(f.getParentFile(), line);
                if (!item.exists() && line.startsWith("/")) {
                    // Ruta de PC («/Music/x.mp3»): se busca en cada almacenamiento. · PC path («/Music/x.mp3»): looked up in each storage.
                    for (java.io.File root : roots()) {
                        java.io.File alt = new java.io.File(root, line);
                        if (alt.exists()) { item = alt; break; }
                    }
                }
                if (item.exists()) out.add(trackFor(item));
            }
            r.close();
        } catch (java.io.IOException ignored) {}
        return out;
    }

    /** Listas en las carpetas «Playlists» y «Music» de cada almacenamiento. · Playlists in each storage's «Playlists» and «Music» folders. */
    public static List<java.io.File> playlists() {
        List<java.io.File> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();   // FAT no distingue mayúsculas · FAT is case-insensitive
        for (java.io.File root : roots()) {
            for (String dir : new String[]{"Playlists", "playlists", "Music", "Listas"}) {
                java.io.File[] files = new java.io.File(root, dir).listFiles();
                if (files == null) continue;
                for (java.io.File f : files) {
                    String n = f.getName().toLowerCase();
                    if (f.isFile() && (n.endsWith(".m3u") || n.endsWith(".m3u8")) && seen.add(canonical(f))) out.add(f);
                }
            }
        }
        // En el orden de los archivos (01_…, 02_…), que es el que eligió quien las hizo. · In file order (01_…, 02_…), the one chosen by whoever made them.
        java.util.Collections.sort(out, new java.util.Comparator<java.io.File>() {
            @Override public int compare(java.io.File a, java.io.File b) { return a.getName().compareToIgnoreCase(b.getName()); }
        });
        return out;
    }

    /**
     * Nombre visible de una lista: sin extensión, sin el número de orden
     * («01_», «02 - ») y con espacios en vez de guiones bajos.
     * «01_Epic_Anthems.m3u8» → «Epic Anthems». El archivo no se toca.
     *
     * Visible name of a playlist: no extension, no order number («01_», «02 - »)
     * and spaces instead of underscores. «01_Epic_Anthems.m3u8» → «Epic Anthems».
     * The file is not touched.
     */
    public static String playlistName(java.io.File f) {
        String n = f.getName().replaceFirst("(?i)\\.m3u8?$", "");
        n = n.replaceFirst("^\\d{1,3}\\s*[_\\-.]+\\s*", "");
        n = n.replace('_', ' ').replaceAll("\\s+", " ").trim();
        return n.isEmpty() ? f.getName() : n;
    }

    private static String clean(String v, String def) {
        if (v == null) return def;
        v = v.replace("\u0000", "").trim();   // algunos MP3 traen relleno nulo · some MP3s carry null padding
        if (v.isEmpty() || "<unknown>".equals(v)) return def;
        return v;
    }

    private static String fileName(String path) {
        if (path == null) return "Sin título";
        String n = path.substring(path.lastIndexOf('/') + 1);
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    /** Letra índice: sin tildes, en mayúscula; lo que no es letra va a «#». · Index letter: no accents, uppercase; anything that is not a letter goes to «#». */
    public static String letterOf(String s) {
        if (s == null || s.isEmpty()) return "#";
        String n = Normalizer.normalize(s.substring(0, Math.min(2, s.length())), Normalizer.Form.NFD);
        char ch = Character.toUpperCase(n.charAt(0));
        return Character.isLetter(ch) ? String.valueOf(ch) : "#";
    }

    public static String fmt(int ms) {
        int s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }
}

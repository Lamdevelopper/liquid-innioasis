package app.liquidy1.ui;

import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.liquidy1.Prefs;

/**
 * Idioma de la interfaz (Ajustes → Pantalla → Idioma). El código escribe los
 * textos en español; en inglés se traducen al dibujarlos: primero el
 * diccionario exacto, luego unas reglas para los textos con números o nombres
 * («1 de 706», «Cola · 706»…). Los textos de varias líneas se traducen línea a
 * línea. El resultado se guarda en caché, así que dibujar no crea objetos.
 *
 * Los nombres de canciones, artistas y álbumes pasan por aquí, pero no
 * coinciden con ninguna clave (salvo un título idéntico a un texto de menú).
 *
 * UI language (Ajustes → Pantalla → Idioma). The code writes texts in Spanish;
 * in English they are translated as they are drawn: first the exact dictionary,
 * then rules for texts with numbers or names («1 de 706», «Cola · 706»…).
 * Multi-line texts are translated line by line. The result is cached, so drawing
 * creates no objects.
 *
 * Song, artist and album names pass through here, but they match no key (except
 * a title identical to a menu text).
 */
public final class L {
    private L() {}

    private static final String ENGLISH = "English";
    public static final String DEFAULT_LANGUAGE = ENGLISH;
    public static final String[] LANGS = {"Español", ENGLISH};

    public static boolean english() { return ENGLISH.equals(Prefs.str("idioma", DEFAULT_LANGUAGE)); }

    /** Para fechas: «Lunes 23» o «Monday 23». · For dates: «Lunes 23» or «Monday 23». */
    public static Locale locale() { return english() ? Locale.ENGLISH : new Locale("es"); }

    private static final HashMap<String, String> EN = new HashMap<>();
    private static final android.util.LruCache<String, String> cache = new android.util.LruCache<>(600);

    /** Al cambiar de idioma. · On language change. */
    public static void clear() { cache.evictAll(); }

    /** El texto en el idioma elegido. · The text in the chosen language. */
    public static String t(CharSequence cs) {
        if (cs == null) return null;
        String s = cs.toString();
        if (s.isEmpty() || app.liquidy1.library.Library.names.contains(s)) return s;
        if (!english()) return glyphs(s);
        String hit = cache.get(s);
        if (hit != null) return hit;
        String out;
        if (s.indexOf('\n') >= 0) {
            String[] lines = s.split("\n", -1);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) b.append('\n');
                b.append(one(lines[i]));
            }
            out = b.toString();
        } else {
            out = one(s);
        }
        out = glyphs(out);                 // después de traducir: el diccionario usa los símbolos originales · after translating: the dictionary uses the original symbols
        cache.put(s, out);
        return out;
    }

    /**
     * Inter no trae ⏭ ⏮ ⏯ y Android 4.2 no busca otra fuente: salían como
     * cuadros. Se dibujan con ▶ ◀ ‖, que sí están (en los dos idiomas).
     *
     * Inter does not have ⏭ ⏮ ⏯ and Android 4.2 does not look for another font:
     * they showed as boxes. They are drawn with ▶ ◀ ‖, which are present (in both
     * languages).
     */
    private static String glyphs(String s) {
        if (s.indexOf('⏭') < 0 && s.indexOf('⏮') < 0 && s.indexOf('⏯') < 0) return s;
        return s.replace("⏭", "▶▶").replace("⏮", "◀◀").replace("⏯", "▶‖");
    }

    private static String one(String s) {
        String e = EN.get(s);
        if (e != null) return e;
        String trimmed = s.trim();
        if (!trimmed.equals(s)) {
            e = EN.get(trimmed);
            if (e != null) return s.replace(trimmed, e);
        }
        for (Rule r : RULES) {
            Matcher m = r.p.matcher(s);
            if (m.matches()) return r.apply(m);
        }
        return s;
    }

    // --- Reglas para textos con partes variables · Rules for texts with variable parts --
    private static final class Rule {
        final Pattern p;
        final String tpl;            // $1, $2…; «@1» traduce el grupo 1 con el diccionario · $1, $2…; «@1» translates group 1 with the dictionary
        Rule(String re, String tpl) { p = Pattern.compile(re); this.tpl = tpl; }

        String apply(Matcher m) {
            String out = tpl;
            for (int g = m.groupCount(); g >= 1; g--) {
                String v = m.group(g) == null ? "" : m.group(g);
                out = out.replace("@" + g, one(v)).replace("$" + g, v);
            }
            return out;
        }
    }

    private static final Rule[] RULES = {
            new Rule("(\\d+) canciones listas", "$1 songs ready"),
            new Rule("(\\d+) resultados", "$1 results"),
            new Rule("Centro: ir a (\\S+) · ↩ salir", "Center: go to $1 · ↩ exit"),
            new Rule("(\\d+) canciones", "$1 songs"),
            new Rule("(\\d+) álbumes", "$1 albums"),
            new Rule("(\\d+) vídeos con emoji en el nombre: renómbralos", "$1 videos with emoji in the name: rename them"),
            new Rule("(\\d+) vídeos", "$1 videos"),
            new Rule("Seguir: (.+)", "Resume: $1"),
            new Rule("Sigue en (\\S+) de (\\S+)", "Resumes at $1 of $2"),
            new Rule("Sigue en (\\S+)", "Resumes at $1"),
            new Rule("(\\d+) de (\\d+) canciones nuevas · (.*)", "$1 of $2 new songs · @3"),
            new Rule("(\\d+) de (\\d+) canciones nuevas", "$1 of $2 new songs"),
            new Rule("unos (\\d+) (s|min)", "about $1 $2"),
            new Rule("(.*) · (\\d+) de (\\d+)", "$1 · $2 of $3"),
            new Rule("(\\d+) de (\\d+)", "$1 of $2"),
            new Rule("([\\d.,]+) de ([\\d.,]+) GB libres", "$1 of $2 GB free"),
            new Rule("Cola · (\\d+)", "Queue · $1"),
            new Rule("Aleatorio · toda la biblioteca", "Shuffle · whole library"),
            new Rule("Aleatorio · (.+)", "Shuffle · $1"),
            new Rule("Ecualizador: (.+)", "Equalizer: @1"),
            new Rule("Menos movimiento: (Sí|No)", "Reduce motion: @1"),
            new Rule("Mantén ↩ para ir al launcher de serie · (\\d+) s", "Hold ↩ to go to the stock launcher · $1 s"),
            new Rule("Se pausará en (\\d+) min, con fundido", "Pausing in $1 min, with a fade"),
            new Rule("Vuelta (\\d+)(.*)", "Lap $1$2"),
            new Rule("(.+) no está disponible en este firmware", "@1 isn't available on this firmware"),
            new Rule("Cambiar a (.+)", "Switch to $1"),
            new Rule("Olvidar (.+)", "Forget $1"),
            new Rule("El Y1 pasa a (.+?)\\. Tus temas, tu música y los ajustes de Liquid Y1 se quedan guardados\\.",
                    "The Y1 switches to $1. Your themes, music and Liquid Y1 settings stay saved."),
            new Rule("Versión (.+) · fase 1 \\(núcleo de uso\\)\\.", "Version $1 · phase 1 (core)."),
            new Rule("Repetir: (.+)", "Repeat: @1"),
            // Sonido: decimales con coma, valores compuestos y la salida del motor. · Sound: decimal commas, composite values and the engine output.
            new Rule("([+−]?\\d+),(\\d) dB", "$1.$2 dB"),
            new Rule("(\\d+),(\\d) kHz", "$1.$2 kHz"),
            new Rule("(\\d+),(\\d)", "$1.$2"),
            new Rule("Izq\\. (\\d+) %", "Left $1 %"),
            new Rule("Der\\. (\\d+) %", "Right $1 %"),
            new Rule("Restablecer \\((.+)\\)", "Reset (@1)"),
            new Rule("Banda (\\d+) · (.+)", "Band $1 · @2"),
            new Rule("Banda (\\d+)", "Band $1"),
            new Rule("Bit a bit · (.+)", "Bit-perfect · @1"),
            new Rule("64 → 16 bits · (.+)", "64 → 16 bits · @1"),
            new Rule("(.+ kHz) → (.+ kHz)", "@1 → @2"),
            new Rule("Android · (.+)", "Android · @1"),
            new Rule("(.+ dB) · (.+)", "@1 · @2"),
            new Rule("(.+ dB) / (.+ dB)", "@1 / @2"),
            new Rule("Y1 · (.+)", "Y1 · @1"),
            new Rule("Ahora: (.+?) · (.+)", "Now: @1 · @2"),
            new Rule("Auto · (.+)", "Auto · @1"),
            new Rule("(.+?) · (.+)", "@1 · @2"),       // listas cortas: «Crossfeed · Compresor» · short lists: «Crossfeed · Compresor»
    };

    private static void put(String es, String en) { EN.put(es, en); }

    static {
        // Home y Música · Home and Música
        put("Now Playing", "Now Playing");
        put("Reanudar", "Resume");
        put("Reanudar desde el principio", "Resume from the start");
        put("Música", "Music");
        put("Aleatorio", "Shuffle");
        put("Toda la biblioteca", "Whole library");
        put("Aleatorio de un álbum", "Shuffle an album");
        put("Podcasts y libros", "Podcasts & books");
        put("Libros", "Books");
        put("Leer libros", "Read books");
        put("Índice", "Contents");
        put("Ir a página", "Go to page");
        put("Páginas", "Pages");
        put("Letra más grande", "Larger text");
        put("Letra más pequeña", "Smaller text");
        put("Ver como texto", "View as text");
        put("Ver la página", "View page");
        put("Al principio", "Go to start");
        put("Abriendo…", "Opening…");
        put("Fin del libro", "End of book");
        put("Copia EPUB o PDF a la carpeta books/", "Copy EPUB or PDF files to books/");
        put("Radio FM", "FM Radio");
        put("Extras", "Extras");
        put("Apps", "Apps");
        put("Estadísticas", "Stats");
        put("Bloques", "Blocks");
        put("Calculadora gráfica", "Graphing calculator");
        put("Escribe y dibuja funciones", "Type and plot functions");
        put("Rueda mueve · ⏮ ⏭ giran", "Wheel moves · ⏮ ⏭ rotate");
        put("Guardada", "Hold");
        put("Siguen", "Next");
        put("Puntos", "Score");
        put("Nivel", "Level");
        put("Líneas", "Lines");
        put("Récord", "Best");
        put("Pausa", "Paused");
        put("Fin", "Game over");
        put("Centro: empezar", "Center: start");
        put("Centro: seguir", "Center: resume");
        put("Ajustes", "Settings");
        put("Brillo", "Brightness");
        put("Recientes", "Recent");
        put("Artistas", "Artists");
        put("Álbumes", "Albums");
        put("Canciones", "Songs");
        put("Listas", "Playlists");
        put("Cover Flow", "Cover Flow");
        put("Carpetas", "Folders");
        put("Nada sonando", "Nothing playing");
        put("Sin música", "No music");
        put("Leyendo la música…", "Reading your music…");
        put("Leyendo tu música…", "Reading your music…");
        put("No hay música en la tarjeta", "No music on the card");
        put("La tarjeta está conectada al ordenador. Desconecta el USB para escuchar.", "The card is connected to the computer. Unplug USB to listen.");
        put("Copia tu música a la carpeta Music de la tarjeta.", "Copy your music to the Music folder on the card.");
        put("Tarjeta no disponible (¿conectada al PC por USB?)", "Card unavailable (connected to a PC over USB?)");
        put("Nada por aquí", "Nothing here");
        put("Sin canciones", "No songs");
        put("Sin álbumes", "No albums");
        put("Sin artistas", "No artists");
        put("1 álbum", "1 album");
        put("Artista desconocido", "Unknown artist");
        put("Álbum desconocido", "Unknown album");
        put("Sin título", "Untitled");
        put("Más escuchadas", "Most played");
        put("Aún nada", "Nothing yet");
        put("Escucha algo entero y aparecerá aquí.", "Play something all the way through and it shows up here.");
        put("Horas de música", "Hours of music");
        put("Escuchas", "Plays");
        put("Aún no has escuchado nada", "You haven't played anything yet");
        put("Tu música", "Your music");
        put("Lo que más suena", "What you play most");
        put("Me gusta", "Liked");
        put("Auriculares", "Headphones");
        put("Altavoz", "Speaker");
        put("Abriendo el Bluetooth de Android", "Opening Android's Bluetooth");
        put("Emparejar y conectar", "Pair and connect");
        put("Desconectar", "Disconnect");
        put("Conectar", "Connect");
        put("Olvidar este dispositivo", "Forget this device");
        put("El Y1 deja de conectarse a este dispositivo.", "The Y1 stops connecting to this device.");
        put("Para volver a usarlo, ponlo en modo de emparejamiento y búscalo aquí.", "To use it again, put it in pairing mode and find it here.");
        put("Dispositivo olvidado", "Device forgotten");
        put("No se pudo olvidar", "Couldn't forget it");
        put("Batería, CPU, RAM", "Battery, CPU, RAM");
        put("Batería", "Battery");
        put("Temperatura de la batería", "Battery temperature");
        put("Voltaje", "Voltage");
        put("Salud de la batería", "Battery health");
        put("Frecuencia de la CPU", "CPU frequency");
        put("Temperatura de la CPU", "CPU temperature");
        put("Núcleos", "Cores");
        put("RAM en uso", "RAM in use");
        put("RAM de Liquid", "Liquid's RAM");
        put("Memoria interna libre", "Internal storage free");
        put("Tarjeta libre", "Card free");
        put("Encendido desde hace", "Uptime");
        put("cargando", "charging");
        put("llena", "full");
        put("con batería", "on battery");
        put("Buena", "Good");
        put("Caliente", "Overheating");
        put("Agotada", "Dead");
        put("Sobrevoltaje", "Over voltage");
        put("Fría", "Cold");
        put("Desconocida", "Unknown");
        put("Midiendo…", "Measuring…");
        put("En reposo", "Idle");
        put("Mis dispositivos", "My devices");
        put("Otros dispositivos", "Other devices");
        put("No conectado", "Not connected");
        put("Conectando…", "Connecting…");
        put("Desconectando…", "Disconnecting…");
        put("Emparejando…", "Pairing…");
        put("Encendiendo…", "Turning on…");
        put("Apagando…", "Turning off…");
        put("Buscando…", "Searching…");
        put("Buscar de nuevo", "Search again");
        put("No se pudo emparejar", "Couldn't pair");
        put("No se pudo conectar", "Couldn't connect");
        put("Bluetooth aún no está listo", "Bluetooth isn't ready yet");
        put("En Now Playing: centro → Me gusta", "In Now Playing: center → Like");
        put("Quitar de Me gusta", "Remove from Liked");
        put("Añadida a Me gusta", "Added to Liked");
        put("Quitada de Me gusta", "Removed from Liked");
        put("La lista no tiene canciones que existan en el Y1", "None of this playlist's songs are on the Y1");
        put("Lista vacía", "Empty playlist");
        put("Memoria interna", "Internal storage");
        put("Tarjeta", "Card");
        put("Sin almacenamiento: ¿está el Y1 conectado como disco USB?", "No storage: is the Y1 connected as a USB drive?");
        put("Reproducir la carpeta", "Play folder");
        put("Aleatorio en la carpeta", "Shuffle folder");
        put("Carpeta vacía", "Empty folder");
        put("Copia episodios a Podcasts/ o Audiobooks/", "Copy episodes to Podcasts/ or Audiobooks/");
        put("A continuación", "Play next");
        put("Al final", "Play last");
        put("Al final de la cola", "Added to the end of the queue");
        put("La cola está vacía", "The queue is empty");
        put("Reproducir", "Play");
        put("Ver la lista", "See tracks");

        // Buscar · Search
        put("Buscar", "Search");
        put("Gira y pulsa el centro para escribir", "Turn and press center to type");
        put("Busca artistas, álbumes y canciones", "Search artists, albums and songs");
        put("Centro: añadir · ↩ borrar · ⏭ resultados", "Center: add · ↩ delete · ⏭ results");
        put("Sin resultados", "No results");
        put("Centro: añadir · mantener: ver resultados · ↩ borrar", "Center: add · hold: see results · ↩ delete");
        put("Centro: ver todos", "Center: see all");
        put("Mantén el centro para ver todos", "Hold center to see all");
        put("Escribe algo primero", "Type something first");
        put("Ver resultados", "See results");
        put("Borrar todo", "Clear all");
        put("⏭ ver todos", "⏭ see all");
        put("1 resultado", "1 result");
        put("Artista", "Artist");
        put("Álbum", "Album");

        // Ecualizador · Equalizer
        put("Gira para oír · centro: usar · ↩ cancelar", "Turn to hear · center: use · ↩ cancel");

        // Letras · Lyrics
        put("Gira para leer · centro: listo", "Turn to read · center: done");
        put("Centro: desplazar la letra", "Center: scroll the lyrics");
        put("Centro: elegir una línea", "Center: pick a line");

        // Now Playing · Now Playing
        put("Ir al álbum", "Go to album");
        put("Ir al artista", "Go to artist");
        put("Letra", "Lyrics");
        put("Letras", "Lyrics");
        put("Ocultar letra", "Hide lyrics");
        put("Cola", "Queue");
        put("Quitar de la cola", "Remove from queue");
        put("Mover a continuación", "Play next");
        put("Quitada de la cola", "Removed from queue");
        put("Detener", "Stop");
        put("Repetir", "Repeat");
        put("Repetir todo", "Repeat all");
        put("Repetir una", "Repeat one");
        put("esta canción", "this song");
        put("Aleatorio activado", "Shuffle on");
        put("Aleatorio desactivado", "Shuffle off");
        put("Esta canción no tiene letra (.lrc)", "This song has no lyrics (.lrc)");
        put("⏯ reanuda lo último · Aleatorio en Home", "⏯ resumes the last song · Shuffle on Home");

        // Menú ⋯ común y avisos · Common ⋯ menu and notices
        put("Ir a lo que suena", "Go to Now Playing");
        put("Centro de control", "Control Center");
        put("Bloquear teclas", "Lock buttons");
        put("Inicio", "Home");
        put("Teclas bloqueadas · mantén ↩ para desbloquear", "Buttons locked · hold ↩ to unlock");
        put("Teclas desbloqueadas", "Buttons unlocked");
        put("Bloqueado · mantén ↩ para desbloquear", "Locked · hold ↩ to unlock");
        put("Sigue girando para el Centro de control", "Keep turning for Control Center");
        put("Una más", "One more");
        put("Suelta: menú · Mantén 2 s: apagar pantalla", "Release: menu · Hold 2 s: screen off");
        put("Mantén para apagar", "Keep holding to power off");
        put("1 canción", "1 song");
        put("No se pudo apagar (sin root)", "Could not power off (no root)");
        put("Gira tres muescas hacia arriba", "Turn three clicks up");
        put("Linterna · cualquier botón la apaga", "Flashlight · any button turns it off");
        put("No se pudo abrir ese launcher", "Couldn't open that launcher");
        put("La radio propia llega en la fase 3. No se encontró la app de radio del firmware de serie.", "Liquid's own radio arrives in phase 3. The stock firmware radio app wasn't found.");
        put("Mantén 2 s para confirmar", "Hold 2 s to confirm");
        put("Mantén el centro 2 s para confirmar · ↩ cancela", "Hold center 2 s to confirm · ↩ cancels");

        // Centro de control y brillo · Control Center and brightness
        put("Sonido", "Sound");
        put("Bluetooth", "Bluetooth");
        put("Apagado", "Off");
        put("Encendido", "On");
        put("Conectado", "Connected");
        put("No disponible", "Unavailable");
        put("Temporizador apagado", "Sleep timer off");
        put("Bluetooth apagado", "Bluetooth off");
        put("Bluetooth encendido · se conecta a lo último", "Bluetooth on · connects to the last device");
        put("Sin permiso para Bluetooth", "No permission for Bluetooth");
        put("Sin Bluetooth", "No Bluetooth");
        put("Apagando Bluetooth", "Turning Bluetooth off");
        put("Encendiendo · se conecta a lo último emparejado", "Turning on · connects to the last paired device");
        put("Centro: guardar · ↩ cancelar", "Center: save · ↩ cancel");

        // Carga · Loading
        put("Preparando tu música", "Getting your music ready");
        put("unos segundos", "a few seconds");
        put("Buscando canciones…", "Looking for songs…");
        put("La primera vez tarda un poco · ↩ para usar Liquid mientras tanto", "The first time takes a moment · ↩ to use Liquid meanwhile");
        put("Hay canciones nuevas en la tarjeta · ↩ para usar Liquid mientras tanto", "There are new songs on the card · ↩ to use Liquid meanwhile");

        // Extras · Extras
        put("Cronómetro", "Stopwatch");
        put("Vuelta", "Lap");
        put("Poner a cero", "Reset");
        put("Centro: parar · ⏭ vuelta", "Center: stop · ⏭ lap");
        put("Centro: seguir · ⏮ a cero", "Center: resume · ⏮ reset");
        put("Centro: empezar", "Center: start");
        put("Centro: ver", "Center: view");
        put("Se abre tal cual · ↩ vuelve", "Opens as is · ↩ returns");
        put("Del firmware de serie", "From the stock firmware");
        put("⏮ ⏭ 10 s · rueda: volumen", "⏮ ⏭ 10 s · wheel: volume");
        put("Copia MP4 a la carpeta Videos/", "Copy MP4 files to Videos/");
        put("1 vídeo", "1 video");
        put("1 vídeo con emoji en el nombre: renómbralo", "1 video with emoji in the name: rename it");
        put("Vídeos de la tarjeta", "Videos on the card");
        put("Fotos", "Photos");
        put("Vídeos", "Videos");
        put("E-book", "E-book");
        put("Calculadora", "Calculator");
        put("Calendario", "Calendar");

        // Prueba de botones · Button test
        put("Prueba de botones", "Button test");
        put("Pulsa y gira todo · mantén ↩ para salir · se guarda en /Liquid/keys.txt", "Press and turn everything · hold ↩ to exit · saved to /Liquid/keys.txt");
        put("Esperando una tecla…", "Waiting for a button…");
        put("Centro", "Center");
        put("Atrás", "Back");
        put("Anterior", "Previous");
        put("Siguiente", "Next");
        put("Rueda ↑", "Wheel ↑");
        put("Rueda ↓", "Wheel ↓");
        put("Volumen +", "Volume +");
        put("Volumen −", "Volume −");

        // Ajustes · Settings
        put("Restablecer este ajuste", "Reset this setting");
        put("Rueda y botones", "Wheel & buttons");
        put("Sonido de la rueda", "Wheel sound");
        put("Tipo", "Type");
        put("Volumen", "Volume");
        put("Tono por velocidad", "Pitch follows speed");
        put("Tope de lista", "End-of-list bump");
        put("Aceleración", "Acceleration");
        put("Invertir la rueda", "Reverse wheel");
        put("Vibración", "Vibration");
        put("Ecualizador", "Equalizer");
        put("Pantalla", "Display");
        put("Autoapagado", "Auto-off");
        put("Fondo", "Wallpaper");
        put("Iconos", "Icons");
        put("Idioma", "Language");
        put("Menos movimiento", "Reduce motion");
        put("Reloj de 24 horas", "24-hour clock");
        put("Porcentaje de batería", "Battery percentage");
        put("Reproducción", "Playback");
        put("Fundido al pausar", "Fade on pause");
        put("Sin silencios", "Gapless");
        put("Pausa sin auriculares", "Pause when unplugged");
        put("Apagado programado", "Sleep timer");
        put("Biblioteca", "Library");
        put("Almacenamiento", "Storage");
        put("Reconstruir biblioteca", "Rebuild library");
        put("Reconstruir la biblioteca", "Rebuild the library");
        put("Se vuelven a leer las etiquetas de toda la música (la primera vez tarda unos minutos).", "All your music's tags are read again (the first time takes a few minutes).");
        put("Tus Me gusta, la cola, las escuchas y los ajustes se conservan.", "Your Liked songs, queue, plays and settings are kept.");
        put("Sistema", "System");
        put("Ir a serie", "Go to stock");
        put("Ver el recorrido", "Show walkthrough");
        put("Otro launcher", "Other launcher");
        put("Firmware", "Firmware");
        put("Volver al firmware de fábrica", "Return to factory firmware");
        put("Solo si quieres quitarlo todo: para usar el launcher original o Rockbox basta con «Ir a serie» o ↩ 5 s.",
                "Only if you want to remove everything: to use the original launcher or Rockbox, «Go to stock» or ↩ 5 s is enough.");
        put("Se guarda un respaldo de ajustes, cola y Me gusta en /Liquid/Backup. Tu música y tus temas no se tocan.",
                "Settings, queue and Liked are backed up to /Liquid/Backup. Your music and themes aren't touched.");
        put("Listo", "Done");
        put("Respaldo guardado en /Liquid/Backup.", "Backup saved to /Liquid/Backup.");
        put("No se pudo escribir el respaldo en la tarjeta.", "Couldn't write the backup to the card.");
        put("1. Conecta el Y1 al ordenador.", "1. Connect the Y1 to the computer.");
        put("2. Abre Innioasis Updater e instala el firmware de serie (o Better-Y).", "2. Open Innioasis Updater and install the stock firmware (or Better-Y).");
        put("3. Si solo quieres quitar Liquid Y1: adb uninstall app.liquidy1.", "3. To remove only Liquid Y1: adb uninstall app.liquidy1.");
        put("Mientras tanto, ↩ mantenido 5 s cambia entre Liquid y el launcher de serie sin borrar nada.",
                "Meanwhile, holding ↩ for 5 s switches between Liquid and the stock launcher without deleting anything.");
        put("Ayuda", "Help");
        put("↩ vuelve; mantenido, va a Home; 5 s, cambia al launcher de serie (y allí, 5 s, vuelve a Liquid).",
                "↩ goes back; held, goes Home; 5 s, switches to the stock launcher (and there, 5 s, back to Liquid).");
        put("⏯ mantenido: ir a lo que suena y volver exactamente a donde estabas.",
                "⏯ held: go to Now Playing and come back exactly where you were.");
        put("⏮ ⏭ en listas: saltan de letra; mantenidos, avanzan o retroceden en la canción.",
                "⏮ ⏭ in lists: jump by letter; held, seek forward or back in the song.");
        put("Centro mantenido: menú de la fila; 2 s apaga la pantalla (los botones de música siguen funcionando). Lo que no se deshace se confirma manteniendo el centro 2 s.",
                "Center held: the row's menu; 2 s turns the screen off (music buttons keep working). Anything that can't be undone is confirmed by holding center 2 s.");
        put("Acerca de", "About");
        put("La personalización de Rockbox, con la navegación y la UX de Apple, y la confiabilidad del Innioasis original.",
                "Rockbox's customization, Apple's navigation and UX, and the original Innioasis's reliability.");
        put("Inter: SIL Open Font License.", "Inter: SIL Open Font License.");
        put("Sin permiso para cambiarlo", "No permission to change it");
        put("Sin tarjeta", "No card");
        put("En uso", "In use");
        put("Actual", "Current");
        put("Ya estás en Liquid Y1", "You're already in Liquid Y1");
        put("Instalado", "Installed");
        put("Para volver a Liquid Y1, mantén ↩ 5 s.", "To come back to Liquid Y1, hold ↩ 5 s.");
        put("Cambiar de launcher", "Change launcher");

        // Valores · Values
        put("Sí", "Yes");
        put("No", "No");
        put("no", "off");
        put("todo", "all");
        put("Todo", "All");
        put("Una", "One");
        put("Ninguno", "None");
        put("Clásico", "Classic");
        put("Suave", "Soft");
        put("Madera", "Wood");
        put("Bajo", "Low");
        put("Medio", "Medium");
        put("Alto", "High");
        put("Clásica", "Classical");
        put("Plana", "Flat");
        put("Prisma", "Prism");
        put("Órbita", "Orbit");
        put("Grafito", "Graphite");
        put("Marea", "Tide");
        put("Liquid claro", "Liquid light");
        put("Pulsa el centro para usarlo", "Press the center to use it");
        put("Nácar", "Pearl");
        put("Ónix", "Onyx");
        put("Predeterminada", "Default");
        put("Oscura", "Dark");
        put("Tintada", "Tinted");
        put("Transparente", "Clear");

        // Sonido (motor de audio) · Sound (audio engine)
        put("Motor de audio", "Audio engine");
        put("Liquid · alta fidelidad", "Liquid · high fidelity");
        put("Android · anterior", "Android · previous");
        put("Liquid procesa en 64 bits y no toca el audio si todo está en neutro. Android usa el reproductor del sistema.",
                "Liquid processes in 64 bits and leaves the audio untouched when everything is neutral. Android uses the system player.");
        put("Motor Liquid", "Liquid engine");
        put("Motor Liquid: alta fidelidad", "Liquid engine: high fidelity");
        put("Motor de Android (el anterior)", "Android engine (the previous one)");
        put("Motor de Android", "Android engine");
        put("Qué cambia", "What changes");
        put("Liquid decodifica y procesa el sonido él mismo, en 64 bits, con todos los ajustes de Rockbox. Si todo está en neutro, el audio de 16 bits sale bit a bit, sin tocar. Al procesar, vuelve a 16 bits con dither, nunca truncando.",
                "Liquid decodes and processes the sound itself, in 64 bits, with all of Rockbox's settings. When everything is neutral, 16-bit audio comes out bit-perfect, untouched. When processing, it goes back to 16 bits with dither, never truncating.");
        put("Android usa el reproductor del sistema y su ecualizador de preajustes. Queda por si un archivo no suena bien con Liquid.",
                "Android uses the system player and its preset equalizer. It's there in case a file doesn't play well with Liquid.");
        put("Solo con el motor Liquid (Sonido → Motor de audio)", "Liquid engine only (Sound → Audio engine)");
        put("Activado", "On");
        put("Neutro", "Neutral");
        put("Ecualizador activado", "Equalizer on");
        put("Ecualizador apagado", "Equalizer off");
        put("Rueda: ajustar · ◀ ▶: fino · Centro: listo", "Wheel: adjust · ◀ ▶: fine · Center: done");

        put("Precorte", "Precut");
        put("Baja la señal antes de todo: deja margen para no saturar al subir graves o bandas.",
                "Lowers the signal before everything else: leaves headroom so boosting bass or bands doesn't clip.");
        put("Margen automático", "Auto headroom");
        put("Calcula el precorte justo para que el ecualizador y los graves nunca saturen.",
                "Works out the exact precut so the equalizer and bass never clip.");
        put("Dither", "Dither");
        put("TPDF con modelado", "TPDF with noise shaping");
        put("TPDF modelado", "shaped TPDF");
        put("sin dither", "no dither");
        put("Al volver a 16 bits, convierte el error de redondeo en un ruido inaudible en vez de distorsión.",
                "When going back to 16 bits, turns rounding error into inaudible noise instead of distortion.");
        put("Salida", "Output");
        put("Ahora", "Now");
        put("Sin sonar", "Not playing");

        put("Graves y agudos", "Bass & treble");
        put("Planos", "Flat");
        put("Graves", "Bass");
        put("Sube o baja todo lo que está por debajo del corte de graves.", "Raises or lowers everything below the bass cutoff.");
        put("Agudos", "Treble");
        put("Sube o baja todo lo que está por encima del corte de agudos.", "Raises or lowers everything above the treble cutoff.");
        put("Corte de graves", "Bass cutoff");
        put("Frecuencia donde empiezan los graves.", "Frequency where the bass starts.");
        put("Corte de agudos", "Treble cutoff");
        put("Frecuencia donde empiezan los agudos.", "Frequency where the treble starts.");

        put("Balance", "Balance");
        put("Reparte el volumen entre el auricular izquierdo y el derecho.", "Splits the volume between the left and right earphone.");
        put("Canales", "Channels");
        put("Estéreo", "Stereo");
        put("Mono", "Mono");
        put("Personalizado", "Custom");
        put("Solo izquierdo", "Left only");
        put("Solo derecho", "Right only");
        put("Karaoke", "Karaoke");
        put("Personalizado usa el ancho estéreo. Karaoke resta el centro, donde suele ir la voz.",
                "Custom uses the stereo width. Karaoke removes the center, where vocals usually sit.");
        put("Ancho estéreo", "Stereo width");
        put("Con canales «Personalizado»: 0 % es mono, 100 % el original, más de 100 % ensancha.",
                "With “Custom” channels: 0 % is mono, 100 % the original, above 100 % widens.");

        put("Crossfeed", "Crossfeed");
        put("Meier", "Meier");
        put("Pasa un poco de cada canal al otro, como al oír altavoces: menos fatiga con discos de estéreo extremo.",
                "Feeds a little of each channel into the other, like listening to speakers: less fatigue with hard-panned records.");
        put("Ganancia directa", "Direct gain");
        put("Nivel de cada canal en su propio lado.", "Level of each channel on its own side.");
        put("Ganancia cruzada", "Cross gain");
        put("Nivel del canal que se cruza al otro lado.", "Level of the channel fed to the other side.");
        put("Atenuación de agudos", "Treble attenuation");
        put("Cuánto se apagan los agudos de la señal cruzada (la cabeza tapa los agudos).",
                "How much the treble of the crossfed signal is damped (your head blocks treble).");
        put("Desde qué frecuencia se apagan los agudos cruzados.", "Frequency above which the crossfed treble is damped.");

        put("Ecualizador paramétrico de 10 bandas: frecuencia, ganancia y Q en cada una.",
                "10-band parametric equalizer: frequency, gain and Q on each.");
        put("Precorte del ecualizador", "Equalizer precut");
        put("Baja la señal antes del ecualizador (con margen automático no hace falta).",
                "Lowers the signal before the equalizer (not needed with auto headroom).");
        put("Ganancia", "Gain");
        put("Cuánto sube o baja esta banda (estante de graves).", "How much this band is raised or lowered (low shelf).");
        put("Cuánto sube o baja esta banda (estante de agudos).", "How much this band is raised or lowered (high shelf).");
        put("Cuánto sube o baja esta banda (campana).", "How much this band is raised or lowered (peak).");
        put("Frecuencia", "Frequency");
        put("Por debajo de aquí actúa el estante.", "The shelf acts below this point.");
        put("Por encima de aquí actúa el estante.", "The shelf acts above this point.");
        put("Centro de la campana.", "Center of the peak.");
        put("Q", "Q");
        put("Ancho: Q bajo abarca mucho, Q alto es estrecho y preciso.", "Width: a low Q covers a lot, a high Q is narrow and precise.");
        put("Bandas a cero", "Bands to zero");
        put("Bandas a 0 dB", "Bands at 0 dB");

        put("Compresor", "Compressor");
        put("Umbral", "Threshold");
        put("Por encima de este nivel se reduce la ganancia: iguala lo fuerte y lo suave.",
                "Above this level the gain is reduced: evens out loud and quiet parts.");
        put("Ganancia de compensación", "Makeup gain");
        put("Automática", "Automatic");
        put("Recupera el volumen que quita el compresor.", "Restores the volume the compressor takes away.");
        put("Razón", "Ratio");
        put("Limitador", "Limiter");
        put("Cuánto se reduce lo que pasa del umbral.", "How much is reduced above the threshold.");
        put("Rodilla", "Knee");
        put("Dura", "Hard");
        put("Suave empieza a comprimir poco a poco antes del umbral.", "Soft starts compressing gradually before the threshold.");
        put("Ataque", "Attack");
        put("Lo que tarda en empezar a comprimir.", "How long it takes to start compressing.");
        put("Liberación", "Release");
        put("Lo que tarda en soltar cuando la señal baja.", "How long it takes to let go when the signal drops.");

        put("Surround Haas", "Haas surround");
        put("Retardo", "Delay");
        put("0 = apagado. Un eco muy corto en un lado que abre la imagen estéreo (efecto Haas).",
                "0 = off. A very short echo on one side that opens up the stereo image (Haas effect).");
        put("Balance del efecto", "Effect balance");
        put("Hacia qué lado va el eco.", "Which side the echo goes to.");
        put("Frecuencia baja", "Low frequency");
        put("Por debajo de aquí no se aplica (los graves quedan en el centro).", "Not applied below this (bass stays in the center).");
        put("Frecuencia alta", "High frequency");
        put("Por encima de aquí no se aplica.", "Not applied above this.");
        put("Solo laterales", "Sides only");
        put("Aplica el efecto solo a lo que no está en el centro.", "Applies the effect only to what isn't in the center.");
        put("Mezcla", "Mix");
        put("Cuánto efecto se mezcla con la señal original.", "How much effect is mixed with the original signal.");

        put("Graves perceptuales", "Perceptual bass");
        put("Añade armónicos de los graves: se oyen más en auriculares pequeños sin subir el nivel real.",
                "Adds bass harmonics: heard more on small earphones without raising the real level.");
        put("Precorte de graves perceptuales", "Perceptual bass precut");
        put("Margen para que los armónicos añadidos no saturen.", "Headroom so the added harmonics don't clip.");
        put("Menos fatiga auditiva", "Less listening fatigue");
        put("Débil", "Weak");
        put("Moderada", "Moderate");
        put("Fuerte", "Strong");
        put("Suaviza la zona de 3-4 kHz, donde el oído es más sensible: escuchas largas más cómodas.",
                "Softens the 3–4 kHz region, where hearing is most sensitive: more comfortable long sessions.");

        put("ReplayGain", "ReplayGain");
        put("Pista", "Track");
        put("Álbum", "Album");
        put("Pista en aleatorio", "Track when shuffling");
        put("Iguala el volumen entre canciones con las etiquetas ReplayGain del archivo.",
                "Evens out volume between songs using the file's ReplayGain tags.");
        put("Preamplificación", "Preamp");
        put("Ajuste sobre lo que dice ReplayGain.", "Adjustment on top of what ReplayGain says.");
        put("Evitar saturación", "Prevent clipping");
        put("Usa el pico del archivo para no saturar al subir.", "Uses the file's peak so boosting never clips.");

        put("Restablecer el sonido", "Reset sound");
        put("Todos los ajustes de sonido vuelven a neutro: ecualizador, graves y agudos, crossfeed, compresor, surround…",
                "All sound settings go back to neutral: equalizer, bass & treble, crossfeed, compressor, surround…");
        put("El motor elegido se conserva.", "The chosen engine is kept.");
        put("Sonido en neutro", "Sound reset to neutral");

        // Perfiles de sonido · Sound profiles
        put("Perfil", "Profile");
        put("Perfil de sonido", "Sound profile");
        put("Tus ajustes de Sonido, tal como los dejaste", "Your Sound settings, just as you left them");
        put("Referencia Harman", "Harman reference");
        put("Natural en auriculares", "Natural on headphones");
        put("Escucha larga", "Long listening");
        put("Voz clara", "Clear voice");
        put("Noche", "Night");
        put("Más graves", "More bass");
        put("Auriculares pequeños", "Small earphones");
        put("Más detalle", "More detail");
        put("Escenario amplio", "Wide stage");
        put("Tal cual se grabó · bit a bit", "Exactly as recorded · bit-perfect");
        put("La curva preferida en auriculares", "The curve most people prefer on headphones");
        put("Crossfeed Chu Moy: estéreo como en altavoces", "Chu Moy crossfeed: stereo like speakers");
        put("Crossfeed Meier y agudos suaves: sin fatiga", "Meier crossfeed and gentle treble: no fatigue");
        put("Podcasts y libros: voz al frente, nivel parejo", "Podcasts & books: voice up front, even level");
        put("Volumen bajo: graves y agudos según ISO 226", "Low volume: bass and treble per ISO 226");
        put("Graves profundos sin embarrar los medios", "Deep bass without muddying the mids");
        put("Armónicos de graves que sí se oyen en botones", "Bass harmonics you can actually hear on earbuds");
        put("Más aire y definición, sin estridencia", "More air and definition, without harshness");
        put("Imagen más ancha, como en directo", "A wider image, like a live show");
        put("El preajuste del Y1, en 64 bits y sin saturar", "The Y1 preset, in 64 bits and clip-free");
        put("Rock moderno con el equilibrio del clásico", "Modern rock with classic rock's balance");
        put("Enfoque: respeta la modulación y el estéreo", "Focus: keeps the modulation and stereo intact");
        put("Ancho", "Width");
        put("Cada canción con el perfil de su género", "Each song with its genre's profile");
        put("Elige el perfil de cada canción por su género", "Picks each song's profile from its genre");
        put("Géneros", "Genres");
        put("Bluetooth al máximo", "Bluetooth at max");
        put("Qué hace", "What it does");
        put("Volumen del Y1 al máximo: usa los botones de tus audífonos", "Y1 volume at max: use your headphones' buttons");
        put("Al conectar audífonos Bluetooth, el Y1 irá al máximo", "When Bluetooth headphones connect, the Y1 goes to max");
        put("Android 4.2 no comparte el volumen con los audífonos Bluetooth: sus botones solo suben el amplificador del audífono, y el Y1 seguía mandando la señal baja.",
                "Android 4.2 doesn't share volume with Bluetooth headphones: their buttons only raise the headphone's own amp, and the Y1 kept sending a low signal.");
        put("Con esto, al conectarlos el Y1 manda la señal entera y el volumen se maneja desde los audífonos. Además suena mejor: no se pierden bits antes del códec Bluetooth.",
                "With this, when they connect the Y1 sends the full signal and you control volume from the headphones. It also sounds better: no bits are lost before the Bluetooth codec.");
        put("Sin género", "No genre");
        put("Sin géneros en las etiquetas", "No genres in the tags");
        put("Reproducir el género", "Play genre");
        put("Aleatorio en el género", "Shuffle genre");
        put("sin género", "no genre");
        put("1 canción", "1 song");
        put("Surround", "Surround");
        put("Armónicos", "Harmonics");
        put("Menos fatiga", "Less fatigue");
        put("Heavy metal", "Heavy metal");
        put("Hip hop", "Hip hop");
    }
}

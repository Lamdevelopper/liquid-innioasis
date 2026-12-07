package app.liquidy1.media;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import app.liquidy1.Prefs;
import app.liquidy1.audio.Ajustes;
import app.liquidy1.audio.Deck;
import app.liquidy1.audio.DspDeck;
import app.liquidy1.audio.MediaDeck;
import app.liquidy1.audio.Motor;
import app.liquidy1.audio.Perfiles;
import app.liquidy1.library.Library;
import app.liquidy1.library.Library.Track;

/**
 * Reproductor de Liquid Y1 sobre un {@link Deck}: el motor Liquid o MediaPlayer. Cola, repetir, aleatorio,
 * Me gusta, fundido al pausar y posición persistente («Reanudar»).
 * Vive en el proceso del launcher; KeepAliveService lo mantiene en primer
 * plano mientras suena.
 *
 * Liquid Y1 player on top of a {@link Deck}: the Liquid engine or MediaPlayer.
 * Queue, repeat, shuffle, Me gusta, fade on pause and persistent position
 * («Reanudar»). It lives in the launcher process; KeepAliveService keeps it in
 * the foreground while playing.
 */
public final class Player implements AudioManager.OnAudioFocusChangeListener {

    public interface Listener { void onPlayer(); }

    private static Player instance;

    public static Player get(Context c) {
        if (instance == null) instance = new Player(c.getApplicationContext());
        return instance;
    }

    private final Context ctx;
    private final AudioManager am;
    private final SharedPreferences sp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();

    private Deck mp;
    private boolean prepared;
    /** Siguiente pista ya preparada y encadenada con setNextMediaPlayer (sin silencios). · Next track already prepared and chained with setNextMediaPlayer (no silence). */
    private Deck next;
    private int nextIndex = -1;
    private int pendingSeek = 0;
    private boolean playWhenReady;

    public List<Track> queue = new ArrayList<>();
    public int index = -1;
    public boolean playing;
    public int repeat;            // 0 no · 1 todo · 2 una · 0 off · 1 all · 2 one
    public boolean shuffle;
    private final Set<String> liked;
    private boolean pausedByFocus;
    private boolean noisyRegistered;

    private Player(Context c) {
        ctx = c;
        am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        Prefs.init(c);
        sp = c.getSharedPreferences("reproductor", Context.MODE_PRIVATE);
        repeat = sp.getInt("repeat", 0);
        shuffle = sp.getBoolean("shuffle", false);
        liked = new HashSet<>(sp.getStringSet("liked", Collections.<String>emptySet()));
        Motor.shuffle = shuffle;
        // Apagado del sistema (encendido mantenido, batería): callar ya, no al final. · System shutdown (long power press, battery): silence now, not at the end.
        c.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) { silence(); }
        }, new IntentFilter(Intent.ACTION_SHUTDOWN));
        // Audífonos Bluetooth: Android 4.2 no tiene volumen absoluto (AVRCP 1.4), así que sus
        // botones solo mueven el amplificador del audífono y el Y1 seguía mandando la señal
        // atenuada (pitido de tope con poco volumen). Al conectar, el volumen de Bluetooth del Y1
        // va al máximo y se maneja desde los audífonos: todo el rango y sin perder bits antes del códec.
        //
        // Bluetooth headphones: Android 4.2 has no absolute volume (AVRCP 1.4), so their buttons
        // only move the headphone amp and the Y1 kept sending an attenuated signal (max-volume
        // beep at low volume). On connect, the Y1's Bluetooth volume goes to max and is handled
        // from the headphones: full range and no lost bits before the codec.
        c.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                int st = i.getIntExtra(android.bluetooth.BluetoothProfile.EXTRA_STATE, -1);
                android.bluetooth.BluetoothDevice d = i.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE);
                if (st == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                    btDevice = d;
                    // Recién conectado, el nombre a veces aún no está: se vuelve a preguntar. · Just connected, the name is sometimes not there yet: ask again.
                    if (d == null || d.getName() == null) h.postDelayed(new Runnable() { @Override public void run() { refrescarBt(); } }, 1000);
                    if (d != null) h.postDelayed(new Runnable() { @Override public void run() { bateriaBt(d); } }, 2500);
                } else if (st == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                    btDevice = null;
                    if (d != null) { bateriaBt.remove(d.getAddress()); pararHfp(d.getAddress()); }
                }
                btConectando = st == android.bluetooth.BluetoothProfile.STATE_CONNECTING;
                if (st == android.bluetooth.BluetoothProfile.STATE_CONNECTED && Prefs.bool("btMax", true)) {
                    h.postDelayed(new Runnable() { @Override public void run() { bluetoothAlMaximo(); } }, 1500);
                }
            }
        }, new IntentFilter(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED));
        // Si ya estaba conectado al arrancar, el aviso no llega: se pregunta una vez. · If already connected at start, no broadcast arrives: ask once.
        refrescarBt();
    }

    /** Audífono Bluetooth conectado, o null. · Connected Bluetooth headphones, or null. */
    private volatile android.bluetooth.BluetoothDevice btDevice;
    private volatile boolean btPreguntando;
    /** Un audífono se está conectando (p. ej. al encenderlo). · Headphones are connecting (e.g. when switched on). */
    public volatile boolean btConectando;
    private volatile long btUltima = -10000;

    /** Pregunta al perfil A2DP qué dispositivo está conectado. · Asks the A2DP profile which device is connected. */
    private void refrescarBt() {
        final android.bluetooth.BluetoothAdapter ba = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        long ahora = android.os.SystemClock.uptimeMillis();
        if (ba == null || !ba.isEnabled() || btPreguntando || ahora - btUltima < 3000) return;
        btPreguntando = true;
        btUltima = ahora;
        boolean ok = ba.getProfileProxy(ctx, new android.bluetooth.BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, android.bluetooth.BluetoothProfile proxy) {
                List<android.bluetooth.BluetoothDevice> ds = proxy.getConnectedDevices();
                btDevice = ds.isEmpty() ? null : ds.get(0);
                final android.bluetooth.BluetoothDevice dev = btDevice;
                if (dev != null) h.post(new Runnable() { @Override public void run() { bateriaBt(dev); } });
                ba.closeProfileProxy(profile, proxy);
                btPreguntando = false;
            }
            @Override public void onServiceDisconnected(int profile) { btPreguntando = false; }
        }, android.bluetooth.BluetoothProfile.A2DP);
        if (!ok) btPreguntando = false;
    }

    // --- Batería de los audífonos · Headphone battery ------------------------------------
    // Por el canal de manos libres (HfpBateria): el audífono la manda al conectar y cuando cambia.
    // Over the hands-free channel: the headset sends it on connect and when it changes.
    private final java.util.Map<String, Integer> bateriaBt = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<String, app.liquidy1.media.HfpBateria> hfp = new java.util.HashMap<>();

    /** Batería del dispositivo (0–100), o −1 si no la ha dicho. · Device battery, or −1 if not reported. */
    public int bateria(android.bluetooth.BluetoothDevice d) {
        Integer b = d == null ? null : bateriaBt.get(d.getAddress());
        return b == null ? -1 : b;
    }

    private void bateriaBt(android.bluetooth.BluetoothDevice d) {
        if (hfp.containsKey(d.getAddress())) return;
        android.os.ParcelUuid[] u = d.getUuids();
        boolean manosLibres = false;
        if (u != null) for (android.os.ParcelUuid x : u) if (x.toString().startsWith("0000111e")) manosLibres = true;
        if (!manosLibres) return;   // sin manos libres no hay batería · no hands-free, no battery
        final String addr = d.getAddress();
        app.liquidy1.media.HfpBateria b = new app.liquidy1.media.HfpBateria(d, (dev, pct) -> h.post(() -> {
            bateriaBt.put(addr, pct);
            changed();
        }), () -> h.post(() -> hfp.remove(addr)));
        hfp.put(addr, b);
        b.arrancar();
    }

    private void pararHfp(String addr) {
        app.liquidy1.media.HfpBateria b = hfp.remove(addr);
        if (b != null) b.parar();
    }

    /** Nombre del audífono Bluetooth («AirPods de Ana», «Hesh ANC»), o null. · Bluetooth headphones name, or null. */
    public String btName() {
        android.bluetooth.BluetoothDevice d = btDevice;
        if (d == null) { refrescarBt(); return null; }   // Bluetooth encendido después de arrancar · Bluetooth turned on after start
        String n = d.getName();                          // se lee del servicio cada vez · read from the service each time
        if (n == null || n.isEmpty()) { refrescarBt(); return null; }
        return n;
    }

    /**
     * Salida actual para el icono:
     * - "earbuds": sin cable, por el nombre (AirPods, Buds, Pods, AirPro…).
     * - "headphones-bt": diadema Bluetooth (clase de audífono: Hesh ANC, WH-1000…).
     * - "bt": otros (bocina, auto); "headphones": con cable; "speaker": el altavoz del Y1.
     * Android 4.2 no tiene BLE, así que no se sabe cuál auricular está puesto ni su batería.
     *
     * Current output for the icon. Android 4.2 has no BLE, so which bud is worn and its
     * battery are unknown: earbuds always show the pair.
     */
    public String salida() {
        if (am.isBluetoothA2dpOn()) { btName(); return iconoBt(btDevice); }
        return am.isWiredHeadsetOn() ? "headphones" : "speaker";
    }

    /** Icono de un dispositivo Bluetooth: "earbuds", "headphones-bt" o "bt". · Icon for a Bluetooth device. */
    public static String iconoBt(android.bluetooth.BluetoothDevice d) {
        if (d == null) return "bt";
        String n = d.getName();
        n = n == null ? "" : n.toLowerCase(java.util.Locale.ROOT);
        if (n.matches(".*(pods|buds|air ?pro|tws|earbud|freebud).*")) return "earbuds";
        android.bluetooth.BluetoothClass k = d.getBluetoothClass();
        int dev = k != null ? k.getDeviceClass() : -1;
        if (dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
                || dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
                || dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE
                || n.matches(".*(hesh|crusher|headphone|wh-|qc ?[0-9]).*")) return "headphones-bt";
        if (dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER
                || dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_VIDEO_MONITOR
                || dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_SET_TOP_BOX
                || n.matches("(.*[^a-z])?tv([^a-z].*)?|.*(bravia|xbr|monitor|display|chromecast|fire ?tv|roku).*")) return "tv";
        if (dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER
                || dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO
                || dev == android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO
                || n.matches(".*(speaker|soundlink|boom|jbl|flip|charge|soundcore|echo|homepod|sonos|bocina).*")) return "speaker-bt";
        return "bt";
    }

    /** Texto de la salida: el nombre del dispositivo Bluetooth si se sabe. · Output label: the Bluetooth device name when known. */
    public String salidaNombre() {
        if (am.isBluetoothA2dpOn()) { String n = btName(); return n != null ? n : "Bluetooth"; }
        return am.isWiredHeadsetOn() ? "Auriculares" : "Altavoz";
    }

    /** Volumen de música del Y1 al máximo si sale por Bluetooth. · Y1 music volume at max if it goes out over Bluetooth. */
    public boolean bluetoothAlMaximo() {
        if (!am.isBluetoothA2dpOn()) return false;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        am.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0);
        android.util.Log.i("Player", "Bluetooth: volumen del Y1 al máximo (" + max + ")");
        return true;
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    private void changed() {
        for (Listener l : new ArrayList<>(listeners)) l.onPlayer();
    }

    public Track current() {
        return index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    public boolean hasSomething() { return current() != null; }

    // --- Control · Control ----------------------------------------------------------------
    public void play(List<Track> tracks, int i) {
        queue = new ArrayList<>(tracks);
        index = i;
        if (shuffle) shuffleRest();
        load(0, true);
    }

    /**
     * Reproduce un álbum desde la pista i: suena i..fin y luego las anteriores,
     * así que el álbum entero suena aunque se empiece a la mitad. Con aleatorio,
     * el resto se baraja (play() ya lo hace); con repetir, da la vuelta.
     *
     * Plays an album from track i: i..end plays, then the earlier ones, so the
     * whole album plays even if you start in the middle. With shuffle, the rest is
     * shuffled (play() already does it); with repeat, it wraps around.
     */
    public void playAlbumFrom(List<Track> tracks, int i) {
        if (tracks.isEmpty()) return;
        i = Math.max(0, Math.min(i, tracks.size() - 1));
        List<Track> q = new ArrayList<>(tracks.subList(i, tracks.size()));
        q.addAll(tracks.subList(0, i));
        play(q, 0);
    }

    /** Salta a la canción i de la cola actual (pantalla Cola). · Jumps to track i of the current queue (Queue screen). */
    public void jumpTo(int i) {
        if (i < 0 || i >= queue.size()) return;
        index = i;
        load(0, true);
    }

    public void shuffleAll() {
        List<Track> all = new ArrayList<>(Library.get().tracks);
        if (all.isEmpty()) return;
        Collections.shuffle(all, new Random());
        shuffle = true;
        Motor.shuffle = true;
        save();
        queue = all;
        index = 0;
        load(0, true);
    }

    public void toggle() {
        if (current() == null) {
            if (!restore()) { shuffleAll(); return; }
        }
        if (playing) pause(); else resume();
    }

    public void resume() {
        if (current() == null) return;
        if (mp == null || !prepared) { load(pendingSeek, true); return; }
        if (!requestFocus()) return;
        mp.setVolume(1f);
        mp.start();
        playing = true;
        started();
        changed();
    }

    public void pause() {
        if (mp == null || !playing) { playing = false; changed(); return; }
        playing = false;
        changed();
        if (Prefs.fadePause()) {
            // Fundido de 200 ms: sin chasquido al pausar. · 200 ms fade: no click on pause.
            final Deck m = mp;
            final long t0 = System.currentTimeMillis();
            h.post(new Runnable() {
                @Override public void run() {
                    if (m != mp || playing) { if (m == mp) m.setVolume(1f); return; }
                    float k = 1f - (System.currentTimeMillis() - t0) / 200f;
                    if (k <= 0) { m.pause(); m.setVolume(1f); stopped(); return; }
                    m.setVolume(k);
                    h.postDelayed(this, 20);
                }
            });
        } else {
            mp.pause();
            stopped();
        }
    }

    public void stop() {
        if (mp != null && prepared) { mp.pause(); mp.seekTo(0); }
        pendingSeek = 0;
        playing = false;
        stopped();
        changed();
    }

    public void skip(int dir) {
        if (queue.isEmpty()) return;
        if (dir < 0 && position() > 3000) { seekTo(0); return; }
        index = (index + dir + queue.size()) % queue.size();
        load(0, playing);
    }

    public void seekBy(int ms) {
        if (current() == null) return;
        seekTo(Math.max(0, Math.min(duration() - 1000, position() + ms)));
    }

    public void seekTo(int ms) {
        if (mp != null && prepared) mp.seekTo(ms); else pendingSeek = ms;
        changed();
    }

    public int position() {
        if (mp != null && prepared) {
            return mp.position();
        }
        return pendingSeek;
    }

    /** Posición para mostrar: la real si hay pista cargada; si no, la guardada. · Position to show: the real one if a track is loaded; otherwise the saved one. */
    public int shownPosition() {
        return current() != null ? position() : sp.getInt("pos", 0);
    }

    public int duration() {
        Track t = current();
        if (mp != null && prepared) {
            int d = mp.duration();
            if (d > 0) return d;
        }
        return t != null ? t.durationMs : 0;
    }

    public void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        sp.edit().putInt("repeat", repeat).apply();
        refreshNext();
        changed();
    }

    public void toggleShuffle() {
        shuffle = !shuffle;
        if (shuffle) shuffleRest();
        Motor.shuffle = shuffle;
        refreshNext();
        save();
        changed();
    }

    public boolean isLiked(Track t) { return t != null && liked.contains(t.path); }

    public boolean toggleLike(Track t) {
        if (t == null) return false;
        boolean now = !liked.remove(t.path);
        if (now) liked.add(t.path);
        sp.edit().putStringSet("liked", new HashSet<>(liked)).apply();
        changed();
        return now;
    }

    public void queueNext(List<Track> tracks) {
        if (queue.isEmpty()) { play(tracks, 0); return; }
        queue.addAll(index + 1, tracks);
        save();
        refreshNext();
    }

    /** Quita la canción i de la cola (la que suena no se quita). · Removes track i from the queue (the playing one cannot be removed). */
    public void removeAt(int i) {
        if (i < 0 || i >= queue.size() || i == index) return;
        queue.remove(i);
        if (i < index) index--;
        save();
        refreshNext();
        changed();
    }

    /** Pasa la canción i a justo después de la que suena. · Moves track i to right after the playing one. */
    public void moveNext(int i) {
        if (i < 0 || i >= queue.size() || i == index) return;
        Track t = queue.remove(i);
        if (i < index) index--;
        queue.add(index + 1, t);
        save();
        refreshNext();
        changed();
    }

    public void queueLast(List<Track> tracks) {
        if (queue.isEmpty()) { play(tracks, 0); return; }
        queue.addAll(tracks);
        save();
        refreshNext();
    }

    private void shuffleRest() {
        if (index < 0 || index >= queue.size()) return;
        List<Track> rest = new ArrayList<>(queue.subList(index + 1, queue.size()));
        Collections.shuffle(rest);
        queue = new ArrayList<>(queue.subList(0, index + 1));
        queue.addAll(rest);
    }

    // --- Motor · Engine ------------------------------------------------------------------
    /** Archivos que el motor Liquid no pudo abrir: suenan con el de Android. · Files the Liquid engine could not open: they play with Android's. */
    private final Set<String> androidOnly = new HashSet<>();

    private Deck newDeck(String path) {
        return Ajustes.liquid() && !androidOnly.contains(path) ? new DspDeck() : new MediaDeck();
    }

    /** Se cambió de motor: la canción sigue en el mismo punto con el nuevo. · Engine changed: the track continues at the same point with the new one. */
    public void reloadEngine() {
        if (current() == null || mp == null) return;
        int pos = position();
        boolean was = playing;
        release();
        prepared = false;
        load(pos, was);
    }

    /** Qué motor suena ahora (para Ajustes). · Which engine is playing now (for Settings). */
    public String engineNow() {
        if (mp == null) return Ajustes.liquid() ? "Liquid" : "Android";
        return mp instanceof DspDeck ? "Liquid" : "Android";
    }
    private void load(int seek, boolean autoplay) {
        Track t = current();
        if (t == null) return;
        release();
        prepared = false;
        // Podcasts y audiolibros siguen donde se dejaron. · Podcasts and audiobooks resume where they were left.
        if (seek == 0 && isSpoken(t)) seek = sp.getInt("ep:" + t.path, 0);
        pendingSeek = seek;
        playWhenReady = autoplay;
        playing = autoplay;
        noteRecent(t.albumId);
        Perfiles.alSonar(t);                 // con el perfil Auto, el de esta canción · with the Auto profile, this track's one
        final Deck m = newDeck(t.path);
        mp = m;
        final String path = t.path;
        m.open(path, new Deck.Callback() {
            @Override public void onCompletion(Deck d) { Player.this.onCompletion(d); }
            @Override public void onError(Deck d) {
                // El motor Liquid no pudo con este archivo: se prueba con el de Android. · The Liquid engine failed on this file: try Android's.
                if (d == mp && d instanceof DspDeck && androidOnly.add(path)) {
                    android.util.Log.w("Player", "motor Liquid sin soporte para " + path + "; uso el de Android");
                    load(pendingSeek, playWhenReady);
                    return;
                }
                Player.this.onError(d);
            }
            @Override public void onPrepared(Deck p) {
                if (p != mp) return;
                prepared = true;
                if (pendingSeek > 0) p.seekTo(pendingSeek);
                if (playWhenReady && requestFocus()) {
                    p.start();
                    playing = true;
                    started();
                } else {
                    playing = false;
                }
                changed();
                prepareNext();
            }
        });
        save();
        changed();
    }

    // --- Escuchas («Tu música») · Plays («Tu música») -------------------------------------
    private SharedPreferences plays;

    private void countPlay(Track t) {
        if (t == null) return;
        if (plays == null) plays = ctx.getSharedPreferences("escuchas", Context.MODE_PRIVATE);
        String k = String.valueOf(t.id);
        plays.edit().putInt(k, plays.getInt(k, 0) + 1).apply();
    }

    public int plays(Track t) {
        if (plays == null) plays = ctx.getSharedPreferences("escuchas", Context.MODE_PRIVATE);
        return t == null ? 0 : plays.getInt(String.valueOf(t.id), 0);
    }

    // --- Temporizador: a la hora, 10 s de fundido y pausa («Buenas noches») · Timer: at the set time, 10 s fade and pause («Buenas noches») ---
    public long sleepAt;      // uptimeMillis; 0 = apagado · uptimeMillis; 0 = off

    public void setSleepTimer(int minutes) {
        h.removeCallbacks(sleepFade);
        sleepAt = minutes > 0 ? android.os.SystemClock.uptimeMillis() + minutes * 60000L : 0;
        if (sleepAt > 0) h.postAtTime(sleepFade, sleepAt - 10000);
        changed();
    }

    public int sleepMinutesLeft() {
        if (sleepAt == 0) return 0;
        return (int) Math.max(1, (sleepAt - android.os.SystemClock.uptimeMillis() + 59999) / 60000);
    }

    private final Runnable sleepFade = new Runnable() {
        @Override public void run() {
            long left = sleepAt - android.os.SystemClock.uptimeMillis();
            if (sleepAt == 0) return;
            if (left <= 0 || mp == null || !playing) {
                if (playing) pause();
                if (mp != null) mp.setVolume(1f);
                sleepAt = 0;
                changed();
                return;
            }
            float k = left / 10000f;
            mp.setVolume(k);
            h.postDelayed(this, 100);
        }
    };

    /** Álbumes escuchados hace poco, el más reciente primero (máximo 12). · Recently played albums, most recent first (maximum 12). */
    public List<Long> recents() {
        List<Long> out = new ArrayList<>();
        for (String s : sp.getString("recents", "").split(",")) {
            try { if (!s.isEmpty()) out.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private void noteRecent(long albumId) {
        List<Long> r = recents();
        r.remove(Long.valueOf(albumId));
        r.add(0, albumId);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(12, r.size()); i++) { if (i > 0) b.append(','); b.append(r.get(i)); }
        sp.edit().putString("recents", b.toString()).apply();
    }

    public static boolean isSpoken(Track t) {
        if (t == null || t.path == null) return false;
        String p = t.path.toLowerCase();
        return p.contains("/podcasts/") || p.contains("/audiobooks/") || p.contains("/audiolibros/");
    }

    /** Prepara la siguiente pista y la encadena: el cambio no deja hueco. · Prepares the next track and chains it: the change leaves no gap. */
    private void prepareNext() {
        dropNext();
        if (mp == null || !prepared || !Prefs.bool("gapless", true)) return;
        if (repeat == 2 || queue.size() < 2 || (repeat == 0 && index >= queue.size() - 1)) return;
        final int ni = (index + 1) % queue.size();
        final String np = queue.get(ni).path;
        final Deck n = newDeck(np);
        next = n;
        n.open(np, new Deck.Callback() {
            @Override public void onCompletion(Deck d) { Player.this.onCompletion(d); }
            @Override public void onError(Deck x) {
                if (x == next) dropNext();        // la siguiente falla: se cargará al llegar · the next one fails: it will load on arrival
            }
            @Override public void onPrepared(Deck x) {
                if (x != next || mp == null) return;
                // Solo se encadena con el mismo motor; si no, se carga al llegar. · It only chains with the same engine; otherwise, it loads on arrival.
                if (x.getClass() != mp.getClass()) { dropNext(); return; }
                mp.setNext(x);
                nextIndex = ni;
            }
        });
    }

    private void dropNext() {
        if (next == null) return;
        if (mp != null && prepared) mp.setNext(null);
        next.release();
        next = null;
        nextIndex = -1;
    }

    /** La cola o el modo cambió: la pista encadenada puede no ser ya la siguiente. · The queue or mode changed: the chained track may no longer be the next one. */
    private void refreshNext() {
        if (prepared) prepareNext();
    }

    private void release() {
        dropNext();
        if (mp != null) {
            mp.release();
            mp = null;
        }
    }

    private void onCompletion(Deck p) {
        if (p != mp) return;
        Track done = current();
        if (isSpoken(done)) sp.edit().remove("ep:" + done.path).apply();
        if (next != null && nextIndex >= 0) {
            // El sistema ya pasó a la siguiente sin hueco: solo se actualiza el estado. · The system already moved to the next one without a gap: only the state is updated.
            Deck old = mp;
            mp = next;
            next = null;
            index = nextIndex;
            nextIndex = -1;
            prepared = true;
            pendingSeek = 0;
            countPlay(done);
            old.release();
            noteRecent(current().albumId);
            Perfiles.alSonar(current());
            save();
            changed();
            prepareNext();
            return;
        }
        countPlay(done);
        if (repeat == 2) { p.seekTo(0); p.start(); return; }
        if (repeat == 0 && index >= queue.size() - 1) {
            playing = false;
            pendingSeek = 0;
            p.seekTo(0);
            stopped();
            changed();
            return;
        }
        index = (index + 1) % queue.size();
        load(0, true);
    }

    private boolean onError(Deck p) {
        // Un archivo dañado no debe parar la música: se salta, salvo que sea el único. · A damaged file must not stop the music: it is skipped, unless it is the only one.
        release();
        prepared = false;
        if (queue.size() > 1 && playing) {
            queue.remove(index);
            if (index >= queue.size()) index = 0;
            load(0, true);
        } else {
            playing = false;
            changed();
        }
        return true;
    }

    // --- Entre launchers y al apagar · Between launchers and on shutdown ----------------
    /**
     * Deja el audio a otro launcher (serie, Rockbox): pausa sin fundido, guarda
     * la posición, suelta el foco de audio y los botones multimedia. Así ⏯ en el
     * launcher de serie no vuelve a encender Liquid por detrás.
     *
     * Hands audio to another launcher (stock, Rockbox): pauses without fade, saves
     * the position, releases audio focus and the media buttons. That way ⏯ on the
     * stock launcher does not turn Liquid back on in the background.
     */
    public void handOff() {
        h.removeCallbacks(sleepFade);
        sleepAt = 0;
        if (mp != null && prepared) {
            mp.pause();
            mp.setVolume(1f);
        }
        playing = false;
        pausedByFocus = false;
        stopped();
        am.abandonAudioFocus(this);
        am.unregisterMediaButtonEventReceiver(new ComponentName(ctx, MediaButtonReceiver.class));
        changed();
    }

    /** Liquid vuelve a mandar: ⏮ ⏭ ⏯ con la pantalla apagada son suyos otra vez. · Liquid is in charge again: ⏮ ⏭ ⏯ with the screen off are its own again. */
    public void takeButtons() {
        am.registerMediaButtonEventReceiver(new ComponentName(ctx, MediaButtonReceiver.class));
    }

    /** Apagado: silencio inmediato (altavoz y Bluetooth) y la posición guardada. · Shutdown: immediate silence (speaker and Bluetooth) and the saved position. */
    public void silence() {
        if (current() != null) save();
        h.removeCallbacks(sleepFade);
        h.removeCallbacks(saver);
        playing = false;
        release();
        prepared = false;
        if (noisyRegistered) {
            try { ctx.unregisterReceiver(noisy); } catch (IllegalArgumentException ignored) {}
            noisyRegistered = false;
        }
        am.abandonAudioFocus(this);
        KeepAliveService.update(ctx, false);
    }

    /** Paquetes que reproducen por su cuenta cuando mandan ellos. · Packages that play on their own when they are in charge. */
    private static final String[] OTHER_PLAYERS = {"com.innioasis.y1", "org.rockbox"};

    /**
     * Vuelta a Liquid desde otro launcher: si aquello sigue sonando, se le pide
     * el foco de audio (un reproductor educado se pausa) y, si a los 700 ms aún
     * suena, se detiene su paquete con root. Liquid no empieza a sonar solo.
     *
     * Back to Liquid from another launcher: if that is still playing, audio focus
     * is requested (a polite player pauses) and, if it still plays after 700 ms,
     * its package is stopped with root. Liquid does not start playing by itself.
     */
    public void claimAudioFrom(final String otherComponent) {
        if (playing || !am.isMusicActive()) return;
        am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (playing || !am.isMusicActive()) return;
                final StringBuilder cmd = new StringBuilder();
                ComponentName other = otherComponent == null ? null : ComponentName.unflattenFromString(otherComponent);
                String own = other == null ? null : other.getPackageName();
                for (String pkg : OTHER_PLAYERS) cmd.append("am force-stop ").append(pkg).append(";");
                if (own != null && !own.equals(ctx.getPackageName())) cmd.append("am force-stop ").append(own).append(";");
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            Runtime.getRuntime().exec(new String[]{"su", "-c", cmd.toString()}).waitFor();
                        } catch (Exception e) {
                            android.util.Log.w("Player", "no se pudo parar el otro reproductor: " + e);
                        }
                    }
                }, "callar otro").start();
            }
        }, 700);
    }

    // --- Sistema · System ----------------------------------------------------------------
    private boolean requestFocus() {
        return am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    @Override public void onAudioFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (playing) { pausedByFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT; pause(); }
        } else if (change == AudioManager.AUDIOFOCUS_GAIN && pausedByFocus) {
            pausedByFocus = false;
            resume();
        }
    }

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Prefs.pauseOnUnplug() && playing) pause();
        }
    };

    private final Runnable saver = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            save();
            h.postDelayed(this, 10000);
        }
    };

    private void started() {
        am.registerMediaButtonEventReceiver(new ComponentName(ctx, MediaButtonReceiver.class));
        if (!noisyRegistered) {
            ctx.registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyRegistered = true;
        }
        KeepAliveService.update(ctx, true);
        h.removeCallbacks(saver);
        h.postDelayed(saver, 10000);
    }

    private void stopped() {
        if (noisyRegistered) {
            try { ctx.unregisterReceiver(noisy); } catch (IllegalArgumentException ignored) {}
            noisyRegistered = false;
        }
        save();
        KeepAliveService.update(ctx, false);
    }

    /** Guarda la cola (por id de MediaStore), la pista y la posición. · Saves the queue (by MediaStore id), the track and the position. */
    public void save() {
        Track cur = current();
        if (isSpoken(cur) && position() > 5000) sp.edit().putInt("ep:" + cur.path, position()).apply();
        StringBuilder ids = new StringBuilder();
        for (Track t : queue) { if (ids.length() > 0) ids.append(','); ids.append(t.id); }
        sp.edit().putString("queue", ids.toString()).putInt("index", index)
                .putInt("pos", position()).putBoolean("shuffle", shuffle).apply();
    }

    /** Recupera lo último que sonó, en pausa y en su posición. · Restores the last thing played, paused and at its position. */
    public boolean restore() {
        Library lib = Library.get();
        if (!lib.loaded) return false;
        String ids = sp.getString("queue", "");
        if (ids.isEmpty()) return false;
        List<Track> q = new ArrayList<>();
        int idx = sp.getInt("index", 0), kept = 0;
        String[] parts = ids.split(",");
        for (int i = 0; i < parts.length; i++) {
            try {
                Track t = lib.byId.get(Long.parseLong(parts[i]));
                if (t != null) { q.add(t); if (i < idx) kept++; }
            } catch (NumberFormatException ignored) {}
        }
        if (q.isEmpty()) return false;
        queue = q;
        index = Math.min(kept, q.size() - 1);
        pendingSeek = sp.getInt("pos", 0);
        Perfiles.alSonar(current());
        playing = false;
        changed();
        return true;
    }

    /** Lo último guardado, sin cargarlo: para la fila «Reanudar» y su vista previa. · The last saved item, without loading it: for the «Reanudar» row and its preview. */
    public Track lastSaved() {
        if (current() != null) return current();
        Library lib = Library.get();
        String ids = sp.getString("queue", "");
        if (ids.isEmpty() || !lib.loaded) return null;
        String[] parts = ids.split(",");
        int idx = Math.min(sp.getInt("index", 0), parts.length - 1);
        try { return lib.byId.get(Long.parseLong(parts[Math.max(0, idx)])); } catch (NumberFormatException e) { return null; }
    }
}

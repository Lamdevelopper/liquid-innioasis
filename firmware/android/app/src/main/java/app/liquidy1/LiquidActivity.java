package app.liquidy1;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.List;

import app.liquidy1.input.KeyRouter;
import app.liquidy1.input.WheelClick;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Library;
import app.liquidy1.media.Player;
import app.liquidy1.nav.Nav;
import app.liquidy1.nav.Screen;
import app.liquidy1.screens.CargaScreen;
import app.liquidy1.screens.HomeScreen;
import app.liquidy1.screens.ListScreen;
import app.liquidy1.screens.NowPlayingScreen;
import app.liquidy1.screens.TextScreen;
import app.liquidy1.ui.ControlCenter;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Motion;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Overlay;

/**
 * Liquid Y1: una sola Activity con un FrameLayout de 480 × 360. Porta del
 * simulador el mapa de botones, la pila de pantallas y la ida y vuelta.
 */
public final class LiquidActivity extends Activity implements KeyRouter.Listener, Player.Listener, Library.Listener {

    public Nav nav;
    public Overlay overlay;
    public WheelClick click;
    public Player player;
    public KeyRouter keys;

    public ControlCenter cc;
    public app.liquidy1.ui.BrightnessSheet brightnessSheet;
    public app.liquidy1.ui.EqSheet eqSheet;
    private FrameLayout device;
    private boolean locked;
    private long lastHint;
    /** Tirón hacia el Centro de control: muescas hacia arriba en la primera fila de Home. */
    private int pullN;
    private long arrivedAt;
    private static final int PULL_STEPS = 3;
    private static final long PULL_GUARD = 350, PULL_TIMEOUT = 700;
    private boolean cargaShown;

    private final Handler h = new Handler();
    private boolean sleeping, sleptThisPress, centerConsumed;
    /** Centro aún mantenido tras apagar la pantalla: la barra de apagado está a la vista. */
    private boolean powerArming;
    private int seekDir;
    private FrameLayout screens;

    /**
     * El Centro de control abierto del todo es opaco: las pantallas de debajo
     * dejan de dibujarse (Now Playing seguía redibujando dos veces por segundo).
     */
    public void coverScreens(final boolean covered) {
        h.post(new Runnable() {
            @Override public void run() { screens.setVisibility(covered ? View.INVISIBLE : View.VISIBLE); }
        });
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Prefs.init(this);
        Look.init(this);
        app.liquidy1.library.Backdrop.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        // La pantalla del Y1 mide 480 × 360 a mdpi: se dibuja 1:1. En un emulador
        // más grande se amplía solo para poder verlo (en el Y1 la escala es 1).
        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(0xFF000000);
        device = new FrameLayout(this);
        screens = new FrameLayout(this);
        overlay = new Overlay(this);
        cc = new ControlCenter(this);
        device.addView(screens, new FrameLayout.LayoutParams(Look.W, Look.H));
        device.addView(cc, new FrameLayout.LayoutParams(Look.W, Look.H));
        brightnessSheet = new app.liquidy1.ui.BrightnessSheet(this);
        device.addView(brightnessSheet, new FrameLayout.LayoutParams(Look.W, Look.H));
        eqSheet = new app.liquidy1.ui.EqSheet(this);
        device.addView(eqSheet, new FrameLayout.LayoutParams(Look.W, Look.H));
        device.addView(overlay, new FrameLayout.LayoutParams(Look.W, Look.H));
        outer.addView(device, new FrameLayout.LayoutParams(Look.W, Look.H, Gravity.CENTER));
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float scale = Math.min(dm.widthPixels / (float) Look.W, dm.heightPixels / (float) Look.H);
        if (scale > 1.05f) {
            device.setScaleX(scale);
            device.setScaleY(scale);
        }
        setContentView(outer);

        click = new WheelClick(this);
        player = Player.get(this);
        player.addListener(this);
        keys = new KeyRouter(this);
        locked = Prefs.locked();                       // el bloqueo sobrevive a reinicios
        nav = new Nav(screens);
        nav.push(new HomeScreen(this), Nav.NONE);
        // Instalación limpia: la bienvenida una vez, encima de Home (al terminar queda Home).
        if (app.liquidy1.screens.BienvenidaScreen.pending()) nav.push(new app.liquidy1.screens.BienvenidaScreen(this), Nav.NONE);
        h.postDelayed(ccHintShow, 1200);   // pista del Centro de control (plan 007)
        if (state == null && !Prefs.reduced()) {
            // No es una espera: Home ya responde a la rueda desde el primer cuadro.
            final float base = device.getScaleX();
            device.setAlpha(0f);
            device.setScaleX(base * 0.96f);
            device.setScaleY(base * 0.96f);
            device.animate().alpha(1f).scaleX(base).scaleY(base).setDuration(Motion.INTRO).setInterpolator(Ease.DRAWER).start();
        }

        Library.get().addListener(this);
        // El motor de audio se crea en reposo, no al primer play: sus búferes no compiten con el sonido.
        h.postDelayed(() -> { if (app.liquidy1.audio.Ajustes.liquid()) app.liquidy1.audio.Motor.get(); }, 2000);
        if (hasStoragePermission()) Library.get().load(this);
        else if (Build.VERSION.SDK_INT >= 23) requestPermissions(storagePermissions(), 1);

        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        // Tarjeta montada, prestada al PC o retirada: la biblioteca se relee sola.
        IntentFilter media = new IntentFilter();
        media.addAction(Intent.ACTION_MEDIA_MOUNTED);
        media.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        media.addAction(Intent.ACTION_MEDIA_SHARED);
        media.addAction(Intent.ACTION_MEDIA_EJECT);
        media.addDataScheme("file");
        registerReceiver(mediaMounts, media);
        h.post(cargaCheck);
        // Solo en depuración: `am broadcast -a app.liquidy1.CAPTURA` guarda la pantalla en
        // files/captura.png. En el MT6572, screencap y fb0 no ven las capas de la app.
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            final android.view.View deviceView = device;
            registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(Look.W, Look.H, android.graphics.Bitmap.Config.ARGB_8888);
                    deviceView.draw(new android.graphics.Canvas(b));
                    try {
                        // En los datos de la app: la tarjeta puede estar prestada al PC por USB.
                        java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "captura.png"));
                        b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
                        o.close();
                    } catch (java.io.IOException ignored) {}
                }
            }, new IntentFilter("app.liquidy1.CAPTURA"));
            // Vuelca los preajustes del ecualizador de serie al registro (`logcat -s ecualizador`).
            h.postDelayed(() -> app.liquidy1.media.Sound.presets(), 3000);
            // `am broadcast -a app.liquidy1.SALTO --ei ms -5000`: salta (negativo: desde el final). Para probar el gapless.
            registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    int ms = i.getIntExtra("ms", 0);
                    player.seekTo(ms < 0 ? Math.max(0, player.duration() + ms) : ms);
                }
            }, new IntentFilter("app.liquidy1.SALTO"));
            // `am broadcast -a app.liquidy1.REPRODUCIR --es ruta /storage/sdcard0/Music/…/x.mp3`: abre esa canción. Para capturas.
            registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    // --es ruta <archivo>, o --es titulo <título> (la shell de 4.2 no admite paréntesis en rutas).
                    String ruta = i.getStringExtra("ruta"), titulo = i.getStringExtra("titulo");
                    app.liquidy1.library.Library lib = app.liquidy1.library.Library.get();
                    app.liquidy1.library.Library.Track t = null;
                    if (ruta != null) t = lib.trackFor(new java.io.File(ruta));
                    else if (titulo != null) for (app.liquidy1.library.Library.Track x : lib.tracks)
                        if (x.title != null && x.title.equalsIgnoreCase(titulo)) { t = x; break; }
                    if (t == null) return;
                    app.liquidy1.library.Library.Album a = lib.albumById.get(t.albumId);
                    java.util.List<app.liquidy1.library.Library.Track> q = new java.util.ArrayList<>();
                    int at = 0;
                    if (a != null) for (app.liquidy1.library.Library.Track x : a.tracks) {
                        if (x.path.equals(t.path)) at = q.size();
                        q.add(x);
                    }
                    if (q.isEmpty()) q.add(t);
                    playAndOpen(q, at);   // con su álbum como cola, como si se eligiera en la lista
                }
            }, new IntentFilter("app.liquidy1.REPRODUCIR"));
        }
        h.postDelayed(minute, 60000 - System.currentTimeMillis() % 60000);
    }

    @Override protected void onDestroy() {
        unregisterReceiver(battery);
        unregisterReceiver(mediaMounts);
        player.removeListener(this);
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Pulsar inicio con Liquid Y1 delante: vuelve a Home. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        h.removeCallbacks(ccHintShow);
        overlay.ccHint(false);
        if (sleeping) setSleep(false);
        overlay.closeMenu();
        nav.goHome();
    }

    // --- Permisos y biblioteca ----------------------------------------------------
    private String[] storagePermissions() {
        return Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.READ_MEDIA_AUDIO}
                : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE};
    }

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(storagePermissions()[0]) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        Library.get().load(this);
    }

    @Override public void onLibrary() {
        if (player.current() == null) player.restore();
        // Volumen parejo: se mide en segundo plano, primero la cola y luego la biblioteca.
        app.liquidy1.audio.Nivel.init(this);
        List<app.liquidy1.library.Library.Track> next = player.index >= 0 && player.index < player.queue.size()
                ? player.queue.subList(player.index, player.queue.size()) : null;
        app.liquidy1.audio.Nivel.programar(next == null ? null : new java.util.ArrayList<>(next), Library.get().tracks);
        Library lib = Library.get();
        final boolean announce = cargaShown;
        final int count = lib.tracks.size();
        cargaShown = false;
        if (nav.top() instanceof CargaScreen) {
            // Plan 008: la barra termina su recorrido, pausa de 250 ms y luego el fundido.
            final CargaScreen carga = (CargaScreen) nav.top();
            carga.finishThen(new Runnable() {
                @Override public void run() {
                    if (nav.top() == carga) {
                        List<Screen> rest = nav.snapshot();
                        rest.remove(rest.size() - 1);
                        nav.setStack(rest, Nav.FADE);
                    }
                    if (announce) toast(count + " canciones listas");
                }
            });
        } else if (announce) {
            toast(count + " canciones listas");
        }
        if (!lib.storage) toast("Tarjeta no disponible (¿conectada al PC por USB?)");
        refresh();
        h.post(cargaCheck);
    }

    /**
     * Mientras se lee la tarjeta: si hay más de 20 canciones nuevas, aparece
     * «Preparando tu música». Con la caché al día no aparece nada.
     */
    private final Runnable cargaCheck = new Runnable() {
        @Override public void run() {
            Library lib = Library.get();
            if (!lib.loading) return;
            if (!cargaShown && lib.scanNew > 20) {
                cargaShown = true;
                nav.push(new CargaScreen(LiquidActivity.this), Nav.FADE);
            }
            h.postDelayed(this, 250);
        }
    };

    private final BroadcastReceiver mediaMounts = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            ArtCache.clear();
            Library.get().load(LiquidActivity.this);
            h.removeCallbacks(cargaCheck);
            h.postDelayed(cargaCheck, 250);
        }
    };

    /** Relee todas las etiquetas (borra la caché). Muestra «Preparando tu música». */
    public void rebuildLibrary() {
        nav.pop();
        Library.forget(this);
        ArtCache.clear();
        Library.get().load(this);
        h.removeCallbacks(cargaCheck);
        h.postDelayed(cargaCheck, 250);
    }

    // --- Entrada --------------------------------------------------------------------
    // --- Registro de entrada (solo depuración): files/entrada.txt -------------------
    private java.io.Writer inputLog;

    private void logInput(String s) {
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        try {
            if (inputLog == null) {
                // Tope de 256 KB: al pasarlo, empieza de nuevo (crecía sin límite).
                java.io.File f = new java.io.File(getFilesDir(), "entrada.txt");
                inputLog = new java.io.FileWriter(f, f.length() < 256 * 1024);
            }
            inputLog.write(android.os.SystemClock.uptimeMillis() + " " + s + '\n');
            inputLog.flush();
        } catch (java.io.IOException ignored) {}
    }

    private static String dev(android.view.InputEvent e) {
        android.view.InputDevice d = e.getDevice();
        return d == null ? "?" : d.getName();
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        logInput("TOQUE " + "acción " + e.getActionMasked() + " x=" + e.getX() + " y=" + e.getY() + " · " + dev(e));
        return super.dispatchTouchEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent e) {
        logInput("MOVIMIENTO " + e + " · " + dev(e));
        return super.dispatchGenericMotionEvent(e);
    }

    @Override public boolean dispatchTrackballEvent(android.view.MotionEvent e) {
        logInput("TRACKBALL x=" + e.getX() + " y=" + e.getY() + " · " + dev(e));
        return super.dispatchTrackballEvent(e);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        logInput("TECLA " + (e.getAction() == KeyEvent.ACTION_DOWN ? "↓ " : "↑ ") + KeyEvent.keyCodeToString(e.getKeyCode())
                + " esc=" + e.getScanCode() + " rep=" + e.getRepeatCount() + " → " + KeyRouter.meaning(KeyRouter.classify(e)) + " · " + dev(e));
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            // Cualquier tecla: las animaciones saltan a su final.
            nav.finish();
            overlay.finishAnimations();
            cc.finishAnimations();
            brightnessSheet.finishAnimations();
            eqSheet.finishAnimations();
            device.animate().cancel();
            device.setAlpha(1f);
            // La pantalla de carga se cierra con cualquier botón, sin hacer nada más.
            if (overlay.chargeShowing() && KeyRouter.classify(e) != KeyRouter.NONE) {
                overlay.hideCharge();
                swallowUp = true;
                return true;
            }
            // La linterna se apaga con cualquier botón, sin hacer nada más.
            if (overlay.light && KeyRouter.classify(e) != KeyRouter.NONE) {
                setLight(false);
                return true;
            }
        }
        if (swallowUp && e.getAction() == KeyEvent.ACTION_UP && KeyRouter.classify(e) != KeyRouter.NONE) {
            swallowUp = false;
            return true;
        }
        if (overlay.light && e.getAction() == KeyEvent.ACTION_UP && KeyRouter.classify(e) != KeyRouter.NONE) return true;
        if (keys.dispatch(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    @Override public void onWheel(int dir, int speed) {
        if (sleeping) return;                          // la rueda no despierta la pantalla
        if (locked) { lockedHint(); return; }
        if (eqSheet.isOpen()) { eqSheet.onWheel(dir, speed); return; }
        if (brightnessSheet.isOpen()) { brightnessSheet.onWheel(dir, speed); return; }
        if (cc.isOpen()) { cc.onWheel(dir); return; }
        if (overlay.menu != null) {
            if (overlay.moveMenu(dir)) click.step(speed); else click.edge();
            return;
        }
        Screen s = nav.top();
        // Centro de control desde cualquier lista: tres muescas arriba en la primera fila.
        if (s instanceof ListScreen) {
            ListScreen home = (ListScreen) s;
            h.removeCallbacks(ccHintShow);
            overlay.ccHint(false);
            long now = android.os.SystemClock.uptimeMillis();
            if (dir < 0 && home.sel == 0) { pull(now); return; }
            resetPull();
            int before = home.sel;
            s.onWheel(dir, speed);
            if (before != 0 && home.sel == 0) arrivedAt = now;
            if (home.sel == 0 && s instanceof HomeScreen) h.postDelayed(ccHintShow, 1200);
            return;
        }
        if (s != null) s.onWheel(dir, speed);
    }

    /**
     * Centro de control: hacen falta tres muescas seguidas hacia arriba en la
     * primera fila; no cuenta el impulso con el que se llega a ella (350 ms) y
     * el tirón se suelta si la rueda para 700 ms. El asomo crece en cada muesca.
     */
    private void pull(long now) {
        if (now - arrivedAt < PULL_GUARD) { click.edge(); return; }
        pullN++;
        h.removeCallbacks(pullTimeout);
        if (pullN >= PULL_STEPS) {
            resetPull();
            cc.open();
            return;
        }
        click.edge();
        overlay.peek(pullN, pullN < PULL_STEPS - 1 ? "Sigue girando para el Centro de control" : "Una más");
        h.postDelayed(pullTimeout, PULL_TIMEOUT);
    }

    /** Pista de primer uso (plan 007): solo en Home, fila 0, hasta que se use el Centro de control. */
    private final Runnable ccHintShow = new Runnable() {
        @Override public void run() {
            Screen s = nav.top();
            if (!(s instanceof HomeScreen) || ((HomeScreen) s).sel != 0) return;
            if (Prefs.bool("ccUsed", false) || cc.isOpen()) return;
            int n = Prefs.integer("ccHintCount", 0);
            if (n >= 3) return;
            overlay.ccHint(true);
            Prefs.put("ccHintCount", n + 1);
        }
    };

    private final Runnable pullTimeout = new Runnable() {
        @Override public void run() { resetPull(); }
    };

    private void resetPull() {
        if (pullN == 0) return;
        pullN = 0;
        h.removeCallbacks(pullTimeout);
        overlay.peek(0, null);
    }

    @Override public void onPress(int btn) {
        h.removeCallbacks(ccHintShow);
        overlay.ccHint(false);
        // Antes de salir: si no, la pulsación que apagó deja esto en true y el
        // centro corto ya no despierta la pantalla.
        if (btn == KeyRouter.CENTER) sleptThisPress = false;
        if (btn == KeyRouter.CENTER && locked) centerConsumed = false;   // bloqueado: solo cuenta el umbral de apagar la pantalla
        if (sleeping || locked) return;
        if (btn == KeyRouter.CENTER) {
            boolean layer = cc.isOpen() || brightnessSheet.isOpen() || eqSheet.isOpen();
            centerConsumed = overlay.menu == null && !layer && nav.top().onCenterDown();
            if (!centerConsumed && overlay.menu == null && !layer) nav.top().setHolding(true);
        }
    }

    @Override public void onHold(int btn) {
        if (locked) {
            if (btn == KeyRouter.BACK) setLocked(false);
            return;
        }
        switch (btn) {
            case KeyRouter.CENTER:
                if (sleeping || centerConsumed || cc.isOpen() || brightnessSheet.isOpen() || eqSheet.isOpen()) return;
                click.edge();
                overlay.hold("Suelta: menú · Mantén 2 s: apagar pantalla");
                break;
            case KeyRouter.BACK:
                if (sleeping) return;
                overlay.closeMenu();
                brightnessSheet.close(false);
                eqSheet.close(false);
                cc.close();
                if (nav.depth() > 1) nav.goHome(); else click.edge();
                break;
            case KeyRouter.PREV:
            case KeyRouter.NEXT:
                if (!sleeping && nav.top().ownsPrevNext()) break;   // en un juego, girar no adelanta la canción
                seekDir = btn == KeyRouter.NEXT ? 1 : -1;
                h.post(seeker);
                break;
            case KeyRouter.PLAY:
                if (sleeping) return;
                overlay.closeMenu();
                brightnessSheet.close(false);
                eqSheet.close(false);
                cc.close();
                idaYVuelta(true);
                break;
        }
    }

    @Override public void onCenterLong3s() {
        if (sleeping || centerConsumed) return;
        sleptThisPress = true;
        nav.top().setHolding(false);
        setSleep(true);
        // Bloqueado (gym) se puede apagar la pantalla: la Activity sigue despierta
        // y ↩ mantenido desbloquea a ciegas. Apagar el aparato, no.
        if (locked) return;
        powerArming = true;                // la luz queda al mínimo (backlightOff), no a cero
        overlay.hold(null);
        overlay.power(true, KeyRouter.POWER_OFF_MS - KeyRouter.SCREEN_OFF_MS);
    }

    /**
     * Centro mantenido 5 s: apaga el Y1. Primero calla la música (altavoz y
     * Bluetooth) y guarda la posición; luego pide el apagado ordenado de
     * Android (ShutdownThread: avisa a las apps, cierra Bluetooth y desmonta la
     * tarjeta), que tarda segundos. «reboot -p» a secas apagaba en crudo y en el
     * Y1 podía tardar ~2 min con la música sonando; queda solo de respaldo si a
     * los 15 s seguimos vivos. Con root: el Y1 trae SuperSU.
     */
    @Override public void onCenterLong5s() {
        if (!powerArming) return;
        powerArming = false;
        player.silence();
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = su("am start -a android.intent.action.ACTION_REQUEST_SHUTDOWN"
                        + " --ez android.intent.extra.KEY_CONFIRM false -f 0x10000000");
                if (ok) {
                    try { Thread.sleep(15000); } catch (InterruptedException ignored) {}
                    ok = su("sync; reboot -p");          // el sistema no respondió: respaldo
                }
                if (!ok) h.post(new Runnable() {
                    @Override public void run() {
                        overlay.power(false, 0);
                        setSleep(false);
                        toast("No se pudo apagar (sin root)");
                    }
                });
            }
        }, "apagar").start();
    }

    private static boolean su(String cmd) {
        try {
            return Runtime.getRuntime().exec(new String[]{"su", "-c", cmd}).waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Soltar antes de los 5 s: la barra se vacía y luego la luz se apaga del todo. */
    private void cancelPowerOff() {
        if (!powerArming) return;
        powerArming = false;
        overlay.power(false, 0);
        h.removeCallbacks(backlightOff);
        h.postDelayed(backlightOff, Motion.POWER_BACK + 20);
    }

    /**
     * ↩ mantenido 5 s: al launcher de serie, y con ↩ 5 s allí se vuelve
     * (Atajo). Sirve también de salida si algo va mal en Liquid. Es
     * reversible, así que no pide confirmación.
     */
    @Override public void onBackStillHeld(int seconds) {
        if (locked) return;
        if (seconds >= KeyRouter.SWITCH_S) {
            overlay.hold(null);
            returnToStock();
        } else {
            if (sleeping) setSleep(false);
            overlay.hold("Mantén ↩ para ir al launcher de serie · " + (KeyRouter.SWITCH_S - seconds) + " s");
        }
    }

    @Override public void onVolume(int dir) {
        if (locked) { if (!sleeping) lockedHint(); return; }
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        int before = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        int after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (sleeping) return;
        overlay.volume(after, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (after == before) { overlay.volumeEdge(); click.edge(); }   // tope: se estira y suena
    }

    @Override public void onRelease(int btn, boolean wasHold, long heldMs) {
        overlay.hold(null);
        h.removeCallbacks(seeker);
        if (locked) {
            if (!wasHold && !sleeping) lockedHint();
            return;
        }
        if (btn == KeyRouter.CENTER) {
            nav.top().setHolding(false);
            cancelPowerOff();
            if (sleeping) {
                if (!sleptThisPress) setSleep(false);  // centro corto despierta
                return;
            }
            if (centerConsumed) { nav.top().onCenterUp(heldMs); return; }
            if (eqSheet.isOpen()) { if (!wasHold) eqSheet.onCenter(); return; }
            if (brightnessSheet.isOpen()) { if (!wasHold) brightnessSheet.onCenter(); return; }
            if (cc.isOpen()) { if (!wasHold) cc.onCenter(); return; }
            if (!wasHold) centerShort();
            else openMenu();
            return;
        }
        if (wasHold) return;
        // Con la pantalla apagada siguen funcionando los botones de música.
        switch (btn) {
            case KeyRouter.BACK:
                if (!sleeping) back();
                break;
            case KeyRouter.PREV:
            case KeyRouter.NEXT:
                int dir = btn == KeyRouter.NEXT ? 1 : -1;
                if (sleeping || overlay.menu != null || cc.isOpen() || !nav.top().onPrevNext(dir)) player.skip(dir);
                break;
            case KeyRouter.PLAY:
                if (!sleeping && overlay.menu == null && !cc.isOpen() && nav.top().onPlay()) break;
                player.toggle();
                break;
        }
    }

    private final Runnable seeker = new Runnable() {
        @Override public void run() {
            player.seekBy(seekDir * 5000);
            h.postDelayed(this, 200);
        }
    };

    private void centerShort() {
        if (overlay.menu != null) {
            Screen.MenuItem it = overlay.menu.get(overlay.menuSel);
            overlay.closeMenu();
            click.step(0);
            it.run.run();
            return;
        }
        nav.top().onCenter();
    }

    private void back() {
        if (overlay.menu != null) { overlay.closeMenu(); return; }
        if (eqSheet.isOpen()) { eqSheet.onBack(); return; }
        if (brightnessSheet.isOpen()) { brightnessSheet.onBack(); return; }
        if (cc.isOpen()) { cc.close(); return; }
        Screen s = nav.top();
        if (s.onBack()) return;
        if (s.isNowPlaying() && nav.ret != null) {
            nav.ret = null;                            // ↩ desde la ida: es una salida normal
        }
        if (!nav.pop()) click.edge();
    }

    private void openMenu() {
        Screen s = nav.top();
        List<Screen.MenuItem> own = s.menu();
        List<Screen.MenuItem> items = new java.util.ArrayList<>();
        if (own != null) items.addAll(own);
        if (!items.isEmpty()) items.add(new Screen.MenuItem(null, null, null));   // separador
        items.addAll(globalMenu(s));
        float y = s instanceof ListScreen ? ((ListScreen) s).selectedY() : 160;
        overlay.openMenu(items, y);
    }

    /** Acciones globales del menú ⋯, siempre en el mismo orden. */
    private List<Screen.MenuItem> globalMenu(Screen s) {
        List<Screen.MenuItem> g = new java.util.ArrayList<>();
        if (!s.isNowPlaying()) {
            if (player.current() != null) g.add(new Screen.MenuItem("Ir a lo que suena", "wave", this::idaYVuelta));
            else g.add(new Screen.MenuItem("Aleatorio", "shuffle", this::shuffleAll));
        }
        g.add(new Screen.MenuItem("Centro de control", "sliders", () -> cc.open()));
        g.add(new Screen.MenuItem("Bloquear teclas", "lock", () -> setLocked(true)));
        if (!(s instanceof HomeScreen)) g.add(new Screen.MenuItem("Inicio", "grid", () -> nav.goHome()));
        return g;
    }

    // --- Ida y vuelta, reproducción ----------------------------------------------
    /** ⏯ largo: ir a lo que suena y volver exactamente a donde estabas. */
    public void idaYVuelta() { idaYVuelta(false); }

    /** ⏯ largo o fila de Home: el origen sale de la pantalla actual. */
    public void idaYVuelta(boolean fromHold) { idaYVuelta(fromHold, Float.NaN, 0); }

    /** Igual, pero creciendo desde un punto dado (mini tarjeta del Centro de control). */
    public void idaYVueltaDesde(float x, float y) { idaYVuelta(false, x, y); }

    /** Origen de Now Playing según desde dónde se abre. */
    private void npOrigin(boolean fromHold) {
        Screen s = nav.top();
        if (s instanceof HomeScreen) { if (fromHold) nav.origin(172, 22); else nav.origin(348, 143); }
        else if (s instanceof ListScreen) { if (fromHold) nav.origin(438, 19); else nav.origin(348, 156); }
        else nav.origin(440, 18);
    }

    private void idaYVuelta(boolean fromHold, float ox, float oy) {
        Screen top = nav.top();
        if (top.isNowPlaying()) {
            if (nav.ret != null) {
                List<Screen> r = nav.ret;
                nav.ret = null;
                nav.setStack(r, Nav.NP_OUT);
            } else {
                nav.pop();
            }
            return;
        }
        if (player.current() == null && !player.restore()) {
            toast("Nada sonando");
            return;
        }
        nav.ret = nav.snapshot();
        if (Float.isNaN(ox)) npOrigin(fromHold); else nav.origin(ox, oy);
        nav.push(new NowPlayingScreen(this), Nav.NP_IN);
    }

    public void playAndOpen(List<Library.Track> queue, int i) {
        player.play(queue, i);
        openNowPlayingAfterPlay();
    }

    /** Pista de un álbum: suena el álbum entero desde esa pista. */
    public void playAlbumAndOpen(List<Library.Track> tracks, int i) {
        player.playAlbumFrom(tracks, i);
        openNowPlayingAfterPlay();
    }

    private void openNowPlayingAfterPlay() {
        if (!nav.top().isNowPlaying()) {
            npOrigin(false);
            nav.push(new NowPlayingScreen(this), Nav.NP_IN);
        }
    }

    public void shuffleAll() {
        if (Library.get().tracks.isEmpty()) {
            toast(Library.get().loaded ? "No hay música en la tarjeta" : "Leyendo la música…");
            return;
        }
        player.shuffleAll();
        toast("Aleatorio · toda la biblioteca");
        npOrigin(false);
        nav.push(new NowPlayingScreen(this), Nav.NP_IN);
    }

    /** La radio de serie, si el firmware la trae; si no, se explica. */
    /** Se abrió la radio de serie: al volver, que siga sonando. */
    private boolean fromRadio;

    public void openRadio() {
        fromRadio = true;
        final PackageManager pm = getPackageManager();
        player.pause();
        // Radios de Innioasis con lanzador propio (otros firmwares del Y1).
        for (String pkg : new String[]{"com.innioasis.fm", "com.innioasis.y1.fm"}) {
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i != null) { startActivity(i); return; }
        }
        // La de Better-Y, hecha para la rueda. No está exportada (exported=false): se abre
        // con root, como Fotos o E-book. Antes se caía a com.mediatek.FMRadio, la radio
        // genérica de MediaTek, que es táctil: en el Y1 no se podía manejar.
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok;
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                            "am start -n com.innioasis.y1/com.innioasis.fm.FMMainActivity"});
                    ok = p.waitFor() == 0;
                } catch (Exception e) {
                    ok = false;
                }
                if (ok) return;
                h.post(new Runnable() {
                    @Override public void run() {
                        // Sin root ni Better-Y: la de MediaTek, aunque sea táctil, mejor que nada.
                        for (String pkg : new String[]{"com.mediatek.FMRadio", "com.mediatek.fmradio", "com.android.fmradio"}) {
                            Intent i = pm.getLaunchIntentForPackage(pkg);
                            if (i != null) { startActivity(i); return; }
                        }
                        fromRadio = false;
                        toast("La radio no está disponible en este firmware");
                    }
                });
            }
        }).start();
    }

    /**
     * Pasa el Y1 a otro launcher sin tocar el selector de inicio: «Inicio» abre
     * ese launcher desde ahora, y Atajo escucha ↩ mantenido para volver.
     */
    public void switchLauncher(ComponentName cn) {
        player.handOff();                  // la música de Liquid no sigue por detrás
        Prefs.put(Inicio.KEY, cn.flattenToString());
        Atajo.start(this);
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            toast("No se pudo abrir ese launcher");
        }
        nav.goHome();
    }

    /** Launcher de serie (Better-Y y firmware original). */
    public static final ComponentName STOCK = new ComponentName("com.innioasis.y1", "com.innioasis.y1.activity.SplashActivity");

    public void returnToStock() {
        player.save();
        backup();
        switchLauncher(STOCK);
    }

    /**
     * Respaldo en /Liquid/respaldo: ajustes, cola, Me gusta (también como
     * lista .m3u8 legible por cualquier reproductor). La música no se toca.
     * Devuelve la carpeta, o null si la tarjeta no se puede escribir.
     */
    public java.io.File backup() {
        java.io.File dir = new java.io.File(Environment.getExternalStorageDirectory(), "Liquid/respaldo");
        if (!dir.exists() && !dir.mkdirs()) return null;
        java.io.File prefs = new java.io.File(getApplicationInfo().dataDir, "shared_prefs");
        java.io.File[] files = prefs.listFiles();
        try {
            if (files != null) for (java.io.File f : files) copy(f, new java.io.File(dir, f.getName()));
            java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(new java.io.File(dir, "Me gusta.m3u8")), "UTF-8");
            w.write("#EXTM3U\n");
            for (Library.Track t : Library.get().tracks) if (player.isLiked(t)) w.write(t.path + "\n");
            w.close();
            return dir;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private static void copy(java.io.File from, java.io.File to) throws java.io.IOException {
        java.io.InputStream in = new java.io.FileInputStream(from);
        java.io.OutputStream out = new java.io.FileOutputStream(to);
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
        in.close();
        out.close();
    }

    // --- Energía ----------------------------------------------------------------
    /**
     * «Apagar la pantalla» con el centro 2 s: retroiluminación a cero y la
     * Activity despierta, para que ⏮ ⏭ ⏯ sigan llegando. Si no suena nada
     * durante 5 min, se suelta y el sistema duerme de verdad. Por medir en el Y1.
     */
    private void setSleep(boolean on) {
        sleeping = on;
        if (!on) powerArming = false;
        overlay.closeMenu();
        if (on) { brightnessSheet.close(false); eqSheet.close(false); cc.close(); }   // al despertar, sin capas abiertas a ciegas
        overlay.setSleeping(on);
        if (!on) refresh();
        h.removeCallbacks(backlightOff);
        if (on) {
            h.postDelayed(backlightOff, 200);   // tras el fundido a negro de la capa de avisos
        } else {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getWindow().setAttributes(lp);
        }
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        h.removeCallbacks(idleSleep);
        if (on) h.postDelayed(idleSleep, 5 * 60000);
    }

    private final Runnable backlightOff = new Runnable() {
        @Override public void run() {
            if (!sleeping) return;
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            // Con la barra de apagado a la vista, la luz queda al mínimo para poder verla.
            lp.screenBrightness = powerArming ? 0.04f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF;
            getWindow().setAttributes(lp);
        }
    };

    private final Runnable idleSleep = new Runnable() {
        @Override public void run() {
            if (!sleeping) return;
            if (player.playing) { h.postDelayed(this, 5 * 60000); return; }
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    };

    /** Liquid delante: es el launcher activo y Atajo ya no hace falta. */
    @Override protected void onResume() {
        super.onResume();
        String from = Prefs.str(Inicio.KEY, "liquid");
        Prefs.put(Inicio.KEY, "liquid");
        // Liquid delante y suena otro reproductor (el de serie se quedó sonando, o se
        // llegó desde otro launcher): se calla. Salvo al volver de la radio, que sigue.
        if (!fromRadio) player.claimAudioFrom("liquid".equals(from) ? null : from);
        fromRadio = false;
        player.takeButtons();
        Atajo.stop(this);
        brightnessPct = -1;                // pudo cambiarse en el firmware de serie
    }

    @Override protected void onPause() {
        super.onPause();
        if (sleeping) setSleep(false);
        player.save();
    }

    /**
     * Otra app delante (radio, Fotos…): Atajo hace de guardián para que ↩ en
     * una pantalla de serie no deje el Y1 atrapado en el launcher de serie, y
     * ↩ mantenido 5 s también vuelve. Al volver, onResume lo detiene.
     */
    @Override protected void onStop() {
        super.onStop();
        if (!isFinishing()) Atajo.start(this);
    }

    // --- Varios -------------------------------------------------------------------
    public void toast(String s) { overlay.toast(s); }

    public boolean isLocked() { return locked; }

    /**
     * Bloqueo de teclas (como el interruptor del iPod): ninguna tecla hace nada,
     * tampoco con la pantalla apagada (MediaButtonReceiver lo lee de Prefs).
     * Solo ↩ mantenido lo quita, y entonces se enciende la pantalla. Se guarda
     * en Prefs y sobrevive a reinicios. Si el Y1 duerme de verdad no entrega
     * teclas a la app: encendido despierta y luego ↩ mantenido desbloquea.
     */
    public void setLocked(boolean on) {
        locked = on;
        Prefs.put("locked", on);
        if (!on && sleeping) setSleep(false);
        toast(on ? "Teclas bloqueadas · mantén ↩ para desbloquear" : "Teclas desbloqueadas");
        refresh();
    }

    private void lockedHint() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastHint < 1500) return;
        lastHint = now;
        click.edge();
        toast("Bloqueado · mantén ↩ para desbloquear");
    }

    /** Linterna: pantalla blanca al máximo; cualquier botón la apaga. */
    public void setLight(boolean on) {
        overlay.setLight(on);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = on ? 1f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
    }

    private int brightnessPct = -1;

    /**
     * Brillo del sistema en %, el mismo que ajusta el firmware de serie. En
     * caché: leerlo es una consulta al proveedor de ajustes, y se pedía en cada
     * cuadro del Centro de control. Se relee al volver a Liquid (onResume).
     */
    public int brightness() {
        if (brightnessPct >= 0) return brightnessPct;
        try {
            int v = android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS);
            brightnessPct = Math.round(v * 100f / 255f);
        } catch (android.provider.Settings.SettingNotFoundException e) {
            brightnessPct = Prefs.integer("brillo", 75);
        }
        return brightnessPct;
    }

    /** Vista previa: solo el brillo de la ventana, sin escribir el ajuste del sistema. */
    public void previewBrightness(int pct) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = pct / 100f;
        getWindow().setAttributes(lp);
    }

    public void setBrightness(int pct) {
        Prefs.put("brillo", pct);
        brightnessPct = pct;
        int v = Math.max(10, Math.round(pct * 255f / 100f));
        try {
            android.provider.Settings.System.putInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            android.provider.Settings.System.putInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, v);
        } catch (RuntimeException e) {
            // Android 6+: sin permiso para ajustes del sistema; vale para Liquid.
        }
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = pct / 100f;
        getWindow().setAttributes(lp);
        refresh();
    }

    /**
     * Abre una pantalla del firmware de serie (Fotos, Vídeos, E-book…). Casi
     * ninguna está exportada; en el Y1 hay root y se abren con «am start».
     */
    public void openStock(final String component, final String name) {
        Intent i = new Intent().setComponent(ComponentName.unflattenFromString(component)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            return;
        } catch (RuntimeException ignored) {}
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok;
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "am start -n " + component});
                    ok = p.waitFor() == 0;
                } catch (Exception e) {
                    ok = false;
                }
                if (!ok) {
                    h.post(new Runnable() {
                        @Override public void run() { toast(name + " no está disponible en este firmware"); }
                    });
                }
            }
        }).start();
    }

    /** Pantalla «apagada» (centro 2 s): nada debe redibujar debajo. */
    public boolean isSleeping() { return sleeping; }

    public void refresh() {
        Screen s = nav.top();
        if (s != null) s.invalidate();
        overlay.invalidate();
    }

    @Override public void onPlayer() {
        refresh();
        cc.invalidate();
    }

    public String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    /** −1 = aún no se sabe (el primer aviso de batería no es «conectar»). */
    private int pluggedBefore = -1;
    private boolean swallowUp;

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 70), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            Look.battery = Math.round(100f * level / Math.max(1, scale));
            int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
            boolean plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            Look.charging = plugged && st != BatteryManager.BATTERY_STATUS_DISCHARGING
                    && st != BatteryManager.BATTERY_STATUS_NOT_CHARGING;
            // Solo al conectar (no con el primer aviso, que es el estado de siempre).
            if (pluggedBefore == 0 && plugged && !sleeping && !locked) overlay.charge(Look.battery);
            if (!plugged) overlay.hideCharge();
            pluggedBefore = plugged ? 1 : 0;
            refresh();
        }
    };

    private final Runnable minute = new Runnable() {
        @Override public void run() {
            if (!sleeping) refresh();
            h.postDelayed(this, 60000 - System.currentTimeMillis() % 60000);
        }
    };
}

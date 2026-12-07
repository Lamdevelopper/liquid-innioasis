package app.liquidy1.video;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.File;
import java.io.FileInputStream;

import app.liquidy1.Prefs;
import app.liquidy1.input.KeyRouter;

/**
 * Reproductor de vídeo de Liquid Y1. Corre en su propio proceso («:video»):
 * si el decodificador de MediaTek se cuelga o revienta con un archivo raro,
 * cae este proceso y Liquid sigue en pie. No depende de la app de vídeo del
 * firmware de serie, así que funciona igual sobre el software original y sobre
 * Better-Y.
 *
 * Estabilidad:
 * - MediaPlayer + SurfaceView (lo más probado en Android 4.2), sin VideoView ni
 *   MediaController.
 * - El archivo se abre por descriptor (rutas con acentos o espacios).
 * - Si prepareAsync no responde en 12 s, se da por fallido (archivos dañados).
 * - Al perder la superficie (pantalla apagada, otra app) se libera el
 *   reproductor y se guarda la posición; al volver se reabre en pausa en el
 *   mismo punto. Nunca se cambia la superficie de un reproductor vivo.
 * - Cualquier error muestra un aviso y vuelve a la lista; nada lanza excepción.
 *
 * Botones: centro y ⏯ pausan o siguen; la rueda y el volumen lateral cambian
 * el volumen; ⏮ ⏭ saltan 10 s (mantenidos, avanzan rápido y saltan al soltar);
 * ↩ vuelve a la lista guardando la posición.
 *
 * Liquid Y1 video player. Runs in its own process («:video»): if the MediaTek
 * decoder hangs or crashes on an odd file, this process goes down and Liquid
 * stays up. It does not depend on the stock firmware's video app, so it works the
 * same on the original software and on Better-Y.
 *
 * Stability:
 * - MediaPlayer + SurfaceView (the most proven path on Android 4.2), no VideoView
 *   or MediaController.
 * - The file is opened by descriptor (paths with accents or spaces).
 * - If prepareAsync does not answer within 12 s, it counts as failed (broken files).
 * - When the surface goes away (screen off, another app) the player is released
 *   and the position saved; on return it reopens paused at the same point. A live
 *   player's surface is never swapped.
 * - Any error shows a notice and returns to the list; nothing throws.
 *
 * Buttons: center and ⏯ pause or resume; the wheel and side volume change the
 * volume; ⏮ ⏭ jump 10 s (held, they scrub and jump on release); ↩ returns to the
 * list saving the position.
 */
public final class VideoActivity extends Activity implements SurfaceHolder.Callback, KeyRouter.Listener,
        MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener,
        MediaPlayer.OnVideoSizeChangedListener, AudioManager.OnAudioFocusChangeListener {

    public static final String EXTRA_PATH = "path";

    private static final int JUMP_MS = 10000;
    private static final long PREPARE_TIMEOUT_MS = 12000;
    private static final long HUD_MS = 3000;
    private static final long ERROR_MS = 2500;

    private final Handler h = new Handler();
    private FrameLayout root;
    private SurfaceView surface;
    private Hud hud;
    private KeyRouter keys;
    private AudioManager am;

    private String path;
    private MediaPlayer mp;
    private boolean prepared, surfaceReady, wantPlay = true, failed, done;
    private int resumeAt, duration, videoW, videoH;

    /** ⏮ ⏭ mantenidos: destino pendiente (−1: no hay). · Held ⏮ ⏭: pending target (−1: none). */
    private int scrubTo = -1, scrubDir, scrubSteps;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        path = getIntent().getStringExtra(EXTRA_PATH);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        keys = new KeyRouter(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        root.addView(surface, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        hud = new Hud(this);
        root.addView(hud, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        if (path == null || !new File(path).canRead()) {
            fail(t("No se encuentra el vídeo", "Video not found"));
            return;
        }
        hud.title = Videos.title(path);
        resumeAt = Videos.position(this, path);
        duration = Videos.duration(this, path);
        hud.show();
    }

    // --- Superficie · Surface -----------------------------------------------------------------
    @Override public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        if (!failed && mp == null) open();
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int hgt) {}

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        release();
    }

    // --- Reproductor · Player ------------------------------------------------------------------
    private void open() {
        if (path == null || !surfaceReady) return;
        hud.loading = true;
        hud.invalidate();
        FileInputStream in = null;
        try {
            mp = new MediaPlayer();
            mp.setOnPreparedListener(this);
            mp.setOnCompletionListener(this);
            mp.setOnErrorListener(this);
            mp.setOnVideoSizeChangedListener(this);
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            in = new FileInputStream(path);
            mp.setDataSource(in.getFD());
            mp.setDisplay(surface.getHolder());
            mp.setScreenOnWhilePlaying(true);
            mp.prepareAsync();
            h.postDelayed(prepareTimeout, PREPARE_TIMEOUT_MS);
        } catch (Exception | LinkageError e) {
            android.util.Log.w("Video", "open " + path, e);
            fail(t("No se puede abrir este vídeo", "Can't open this video"));
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) {}
        }
    }

    private final Runnable prepareTimeout = new Runnable() {
        @Override public void run() {
            if (!prepared && mp != null) fail(t("El vídeo no responde", "The video isn't responding"));
        }
    };

    @Override public void onPrepared(MediaPlayer p) {
        if (p != mp) return;
        h.removeCallbacks(prepareTimeout);
        prepared = true;
        hud.loading = false;
        try {
            duration = Math.max(0, mp.getDuration());
            videoW = mp.getVideoWidth();
            videoH = mp.getVideoHeight();
            fit();
            if (resumeAt > 0 && (duration <= 0 || resumeAt < duration)) mp.seekTo(resumeAt);
            if (wantPlay) start(); else hud.show();
        } catch (Exception e) {
            fail(t("No se puede reproducir este vídeo", "Can't play this video"));
        }
    }

    @Override public void onVideoSizeChanged(MediaPlayer p, int w, int hgt) {
        if (p != mp || w <= 0 || hgt <= 0) return;
        videoW = w;
        videoH = hgt;
        fit();
    }

    /** Encaja el vídeo en la pantalla sin deformarlo (bandas negras). · Fits the video on screen without distortion (black bars). */
    private void fit() {
        int sw = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int sh = root.getHeight() > 0 ? root.getHeight() : getResources().getDisplayMetrics().heightPixels;
        if (videoW <= 0 || videoH <= 0 || sw <= 0 || sh <= 0) return;
        int w = sw, hgt = Math.round(sw * (float) videoH / videoW);
        if (hgt > sh) { hgt = sh; w = Math.round(sh * (float) videoW / videoH); }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surface.getLayoutParams();
        if (lp.width == w && lp.height == hgt) return;
        lp.width = w;
        lp.height = hgt;
        lp.gravity = Gravity.CENTER;
        surface.setLayoutParams(lp);
    }

    @Override public void onCompletion(MediaPlayer p) {
        if (p != mp) return;
        done = true;
        Videos.watched(this, path);
        resumeAt = 0;
        finish();
    }

    @Override public boolean onError(MediaPlayer p, int what, int extra) {
        android.util.Log.w("Video", "error " + what + "/" + extra + " " + path);
        if (p == mp) fail(what == MediaPlayer.MEDIA_ERROR_SERVER_DIED
                ? t("El reproductor se reinició", "The player restarted")
                : t("Formato no compatible", "Unsupported format"));
        return true;
    }

    private boolean playing() {
        try { return mp != null && prepared && mp.isPlaying(); } catch (Exception e) { return false; }
    }

    private int position() {
        try { return mp != null && prepared ? mp.getCurrentPosition() : resumeAt; } catch (Exception e) { return resumeAt; }
    }

    private void start() {
        wantPlay = true;
        if (mp == null || !prepared) return;
        am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        try { mp.start(); } catch (Exception e) { fail(t("No se puede reproducir este vídeo", "Can't play this video")); return; }
        hud.show();
    }

    private void pause() {
        wantPlay = false;
        if (playing()) {
            try { mp.pause(); } catch (Exception ignored) {}
        }
        save();
        hud.show();
    }

    private void toggle() {
        if (failed) { finish(); return; }
        if (playing()) pause(); else start();
    }

    private void seekTo(int ms) {
        if (mp == null || !prepared) return;
        int max = duration > 0 ? duration - 1000 : Integer.MAX_VALUE;
        int to = Math.max(0, Math.min(max, ms));
        try { mp.seekTo(to); } catch (Exception ignored) {}
        resumeAt = to;
        // El destino, no getCurrentPosition(): en MediaTek tarda en reflejar el salto. · The target, not getCurrentPosition(): on MediaTek it lags behind the seek.
        if (!failed && !done) Videos.save(this, path, to, duration);
        hud.show();
    }

    private void save() {
        if (path == null || failed || done) return;
        int pos = position();
        if (pos > 0) resumeAt = pos;
        Videos.save(this, path, resumeAt, duration);
    }

    /** Suelta el reproductor guardando dónde iba. Se puede llamar varias veces. · Releases the player saving where it was. Safe to call repeatedly. */
    private void release() {
        h.removeCallbacks(prepareTimeout);
        stopScrub();
        if (mp == null) return;
        boolean wasPrepared = prepared;
        if (wasPrepared) save();
        final MediaPlayer m = mp;
        mp = null;
        prepared = false;
        if (wasPrepared) {
            try { m.release(); } catch (Exception ignored) {}
        } else {
            // Un decodificador colgado en prepare puede bloquear release() (llamada síncrona a
            // mediaserver): se suelta en otro hilo para no congelar la pantalla. · A decoder stuck
            // in prepare can block release() (a synchronous mediaserver call): released on another
            // thread so the screen doesn't freeze.
            new Thread(new Runnable() {
                @Override public void run() { try { m.release(); } catch (Exception ignored) {} }
            }, "video-release").start();
        }
    }

    private void stopScrub() {
        h.removeCallbacks(scrub);
        scrubTo = -1;
        if (hud != null) hud.scrubTo = -1;
    }

    private void fail(String msg) {
        failed = true;
        release();
        hud.loading = false;
        hud.error = msg;
        hud.invalidate();
        h.postDelayed(new Runnable() { @Override public void run() { if (!isFinishing()) finish(); } }, ERROR_MS);
    }

    // --- Ciclo de vida · Lifecycle ----------------------------------------------------------------
    @Override protected void onPause() {
        super.onPause();
        // Al volver (pantalla encendida de nuevo), en pausa: nada suena por sorpresa. · On return (screen back on), paused: nothing plays by surprise.
        if (playing()) pause();
        else save();
        wantPlay = false;
        stopScrub();
        keys.reset();   // un botón mantenido al apagar la pantalla no llega a soltarse · a button held when the screen turns off never gets released
    }

    @Override protected void onStart() {
        super.onStart();
        // Si la superficie sobrevivió a onStop, no habrá surfaceCreated: se reabre aquí. · If the surface survived onStop, there will be no surfaceCreated: reopen here.
        if (surfaceReady && mp == null && !failed) open();
    }

    @Override protected void onStop() {
        super.onStop();
        release();
    }

    @Override protected void onDestroy() {
        release();
        am.abandonAudioFocus(this);
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
        // El proceso «:video» es solo nuestro: al salir se cierra, y con él cualquier decodificador
        // a medio liberar. El siguiente vídeo arranca limpio y lee los ajustes al día.
        // The «:video» process is ours alone: on exit it closes, and with it any half-released
        // decoder. The next video starts clean and reads up-to-date settings.
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }

    @Override public void onAudioFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (playing()) pause();
        }
    }

    // --- Botones · Buttons ------------------------------------------------------------------------
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (keys.dispatch(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    @Override public void onWheel(int dir, int speed) { volume(-dir); }

    @Override public void onVolume(int dir) { volume(dir); }

    private void volume(int dir) {
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        } catch (RuntimeException ignored) {}
        hud.volumeAt = SystemClock.uptimeMillis();
        hud.show();
    }

    @Override public void onPress(int btn) {}

    @Override public void onHold(int btn) {
        if ((btn == KeyRouter.PREV || btn == KeyRouter.NEXT) && prepared) {
            scrubDir = btn == KeyRouter.NEXT ? 1 : -1;
            scrubTo = position();
            scrubSteps = 0;
            h.post(scrub);
        }
    }

    /** Mientras ⏮ ⏭ siguen mantenidos: avanza el destino, cada vez más rápido; el salto real, al soltar. · While ⏮ ⏭ stay held: moves the target, faster and faster; the actual jump happens on release. */
    private final Runnable scrub = new Runnable() {
        @Override public void run() {
            if (scrubTo < 0) return;
            scrubSteps++;
            int step = scrubSteps < 8 ? 5000 : scrubSteps < 20 ? 15000 : 30000;
            int max = duration > 0 ? duration - 1000 : Integer.MAX_VALUE;
            scrubTo = Math.max(0, Math.min(max, scrubTo + scrubDir * step));
            hud.scrubTo = scrubTo;
            hud.show();
            h.postDelayed(this, 200);
        }
    };

    @Override public void onRelease(int btn, boolean wasHold, long heldMs) {
        switch (btn) {
            case KeyRouter.CENTER:
            case KeyRouter.PLAY:
                toggle();
                break;
            case KeyRouter.BACK:
                finish();
                break;
            case KeyRouter.PREV:
            case KeyRouter.NEXT:
                if (failed) { finish(); break; }
                if (scrubTo >= 0) {
                    int to = scrubTo;
                    scrubTo = -1;
                    hud.scrubTo = -1;
                    h.removeCallbacks(scrub);
                    seekTo(to);
                } else {
                    seekTo(position() + (btn == KeyRouter.NEXT ? JUMP_MS : -JUMP_MS));
                }
                break;
        }
    }

    @Override public void onCenterLong3s() {}

    @Override public void onCenterLong5s() {}

    @Override public void onBackStillHeld(int seconds) {}

    @Override public void finish() {
        save();
        super.finish();
    }

    private static String t(String es, String en) {
        return "English".equals(Prefs.str("idioma", "English")) ? en : es;
    }

    // --- Capa de controles · Controls layer -------------------------------------------------------
    /** Título arriba, tiempo y barra abajo; se oculta a los 3 s mientras reproduce. · Title on top, time and bar below; hides after 3 s while playing. */
    private final class Hud extends View {
        String title = "", error;
        boolean loading;
        long shownAt, volumeAt;
        int scrubTo = -1;

        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shade = new Paint();
        private final RectF r = new RectF();
        private final Path glyph = new Path();
        private LinearGradient top, bottom;

        Hud(Context c) {
            super(c);
            Typeface tf = Typeface.DEFAULT;
            try { tf = Typeface.createFromAsset(c.getAssets(), "fuentes/InterLG-Medium.ttf"); } catch (RuntimeException ignored) {}
            text.setTypeface(tf);
            text.setColor(Color.WHITE);
        }

        void show() {
            shownAt = SystemClock.uptimeMillis();
            invalidate();
        }

        private boolean visible(long now) {
            return error != null || loading || !playing() || scrubTo >= 0 || now - shownAt < HUD_MS;
        }

        @Override protected void onSizeChanged(int w, int hgt, int ow, int oh) {
            top = new LinearGradient(0, 0, 0, 64, 0xB0000000, 0x00000000, Shader.TileMode.CLAMP);
            bottom = new LinearGradient(0, hgt - 84, 0, hgt, 0x00000000, 0xC0000000, Shader.TileMode.CLAMP);
            fit();
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), hgt = getHeight();
            long now = SystemClock.uptimeMillis();
            if (error != null) {
                c.drawColor(0xE0000000);
                text.setTextAlign(Paint.Align.CENTER);
                text.setTextSize(20);
                text.setColor(Color.WHITE);
                c.drawText(error, w / 2f, hgt / 2f - 4, text);
                text.setTextSize(14);
                text.setColor(0x99FFFFFF);
                c.drawText(title, w / 2f, hgt / 2f + 22, text);
                return;
            }
            if (loading) {
                text.setTextAlign(Paint.Align.CENTER);
                text.setTextSize(16);
                text.setColor(0xCCFFFFFF);
                c.drawText(t("Cargando…", "Loading…"), w / 2f, hgt / 2f + 6, text);
            }
            if (!visible(now)) return;

            // Arriba: título. · Top: title.
            shade.setShader(top);
            c.drawRect(0, 0, w, 64, shade);
            text.setTextAlign(Paint.Align.LEFT);
            text.setTextSize(17);
            text.setColor(Color.WHITE);
            String tt = title;
            float max = w - 32;
            if (text.measureText(tt) > max) {
                while (tt.length() > 1 && text.measureText(tt + "…") > max) tt = tt.substring(0, tt.length() - 1);
                tt = tt + "…";
            }
            c.drawText(tt, 16, 30, text);

            // Abajo: ⏯, tiempo, barra, restante. · Bottom: ⏯, time, bar, remaining.
            shade.setShader(bottom);
            c.drawRect(0, hgt - 84, w, hgt, shade);
            int pos = scrubTo >= 0 ? scrubTo : position();
            float cy = hgt - 30;
            fill.setColor(Color.WHITE);
            drawGlyph(c, 28, cy, playing() && scrubTo < 0);
            text.setTextSize(14);
            text.setColor(0xE6FFFFFF);
            String a = Videos.clock(pos), b = duration > 0 ? "−" + Videos.clock(duration - pos) : "";
            c.drawText(a, 50, cy + 5, text);
            text.setTextAlign(Paint.Align.RIGHT);
            c.drawText(b, w - 16, cy + 5, text);
            float x0 = 50 + text.measureText("0:00:00") + 6, x1 = w - 16 - text.measureText("−0:00:00") - 6;
            r.set(x0, cy - 2, x1, cy + 2);
            fill.setColor(0x4DFFFFFF);
            c.drawRoundRect(r, 2, 2, fill);
            if (duration > 0) {
                float k = Math.max(0f, Math.min(1f, pos / (float) duration));
                r.set(x0, cy - 2, x0 + (x1 - x0) * k, cy + 2);
                fill.setColor(Color.WHITE);
                c.drawRoundRect(r, 2, 2, fill);
                c.drawCircle(x0 + (x1 - x0) * k, cy, scrubTo >= 0 ? 7 : 5, fill);
            }

            // Volumen, si acaba de cambiar. · Volume, if it just changed.
            if (now - volumeAt < HUD_MS) {
                int v = am.getStreamVolume(AudioManager.STREAM_MUSIC), vm = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                float vx = w - 24, vt = 80, vb = hgt - 100;
                r.set(vx - 3, vt, vx + 3, vb);
                fill.setColor(0x4DFFFFFF);
                c.drawRoundRect(r, 3, 3, fill);
                r.set(vx - 3, vb - (vb - vt) * v / vm, vx + 3, vb);
                fill.setColor(Color.WHITE);
                c.drawRoundRect(r, 3, 3, fill);
            }

            // Se vuelve a dibujar mientras está a la vista (tiempo que avanza, ocultarse). · Redraws while visible (advancing time, hiding).
            postInvalidateDelayed(playing() ? 500 : 1000);
        }

        private void drawGlyph(Canvas c, float cx, float cy, boolean isPlaying) {
            if (isPlaying) {
                r.set(cx - 7, cy - 9, cx - 2, cy + 9);
                c.drawRoundRect(r, 1.5f, 1.5f, fill);
                r.set(cx + 2, cy - 9, cx + 7, cy + 9);
                c.drawRoundRect(r, 1.5f, 1.5f, fill);
            } else {
                glyph.reset();
                glyph.moveTo(cx - 6, cy - 9);
                glyph.lineTo(cx + 9, cy);
                glyph.lineTo(cx - 6, cy + 9);
                glyph.close();
                c.drawPath(glyph, fill);
            }
        }
    }
}

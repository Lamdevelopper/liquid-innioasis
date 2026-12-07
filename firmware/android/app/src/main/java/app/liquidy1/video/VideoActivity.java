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
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.Look;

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
                    hud.jumped(btn == KeyRouter.NEXT ? 1 : -1);
                }
                break;
        }
    }

    @Override public void onCenterLong3s() {}

    @Override public void onCenterLong5s() {}

    @Override public void onBackStillHeld(int seconds) {}

    @Override public void finish() {
        save();
        // Si no hay nada de Liquid debajo (se abrió desde fuera), se vuelve a Liquid y no al
        // launcher de inicio que tenga el sistema. · If there is nothing of Liquid underneath
        // (opened from outside), go back to Liquid instead of whatever home the system has.
        if (isTaskRoot()) {
            try {
                startActivity(new android.content.Intent(this, app.liquidy1.LiquidActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {}
        }
        super.finish();
    }

    private static String t(String es, String en) {
        return "English".equals(Prefs.str("idioma", "English")) ? en : es;
    }

    // --- Capa de controles · Controls layer -------------------------------------------------------
    /**
     * Controles con el vidrio del launcher (Look): cápsula con el título arriba, panel flotante
     * abajo con ⏯, la barra y los tiempos, y la cápsula de volumen a la derecha. El vídeo va en
     * otra capa (SurfaceView) y no se puede muestrear, así que el vidrio es el ahumado oscuro del
     * launcher, que se lee sobre cualquier imagen. Entra en 150 ms y se va en 250 ms a los 3 s
     * de reproducción; en pausa se queda. Con «Menos movimiento», sin fundidos.
     *
     * Controls with the launcher's glass (Look): a capsule with the title on top, a floating
     * panel below with ⏯, the bar and times, and the volume capsule on the right. The video is on
     * another layer (SurfaceView) and cannot be sampled, so the glass is the launcher's dark
     * smoked one, readable over any image. It comes in over 150 ms and leaves over 250 ms after
     * 3 s of playback; while paused it stays. With «Menos movimiento», no fades.
     */
    private final class Hud extends View {
        String title = "", error;
        boolean loading;
        long shownAt, volumeAt, fadeInAt;
        int scrubTo = -1;

        private static final int M = 12;                              // margen · margin
        private static final int BAR_H = 72, BAR_R = 26;
        private static final int TOP_H = 34;
        private static final int VOL_W = 34, VOL_H = 168;
        private static final long FADE_IN = 150, FADE_OUT = 250;

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dim = new Paint();
        private final RectF r = new RectF();
        private final android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);

        Hud(Context c) {
            super(c);
            // Solo las fuentes: Look.init cargaría también el fondo, que aquí sobra. · Fonts only: Look.init would also load the wallpaper, not needed here.
            try {
                Look.medium = Typeface.createFromAsset(c.getAssets(), "fuentes/InterLG-Medium.ttf");
                Look.semibold = Typeface.createFromAsset(c.getAssets(), "fuentes/Inter-SemiBold.ttf");
            } catch (RuntimeException ignored) {}
            Look.iconPaint.setStrokeCap(Paint.Cap.ROUND);
            Look.iconPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        void show() {
            long now = SystemClock.uptimeMillis();
            if (!visibleAt(now - 1)) fadeInAt = now;
            shownAt = now;
            invalidate();
        }

        private boolean pinned() { return error != null || loading || !playing() || scrubTo >= 0; }

        private boolean visibleAt(long now) { return pinned() || now - shownAt < HUD_MS + FADE_OUT; }

        /** Opacidad de los controles (0…1). · Controls opacity (0…1). */
        private float alpha(long now) {
            if (pinned()) return Prefs.reduced() ? 1f : Math.min(1f, (now - fadeInAt) / (float) FADE_IN);
            long left = HUD_MS + FADE_OUT - (now - shownAt);
            if (left <= 0) return 0f;
            float out = Prefs.reduced() ? (left > FADE_OUT ? 1f : 0f) : Math.min(1f, left / (float) FADE_OUT);
            float in = Prefs.reduced() ? 1f : Math.min(1f, (now - fadeInAt) / (float) FADE_IN);
            return Math.min(in, out);
        }

        private android.text.TextPaint text(Typeface tf, float size, int color) {
            tp.setTypeface(tf);
            tp.setTextSize(size);
            tp.setColor(color);
            tp.setTextAlign(Paint.Align.LEFT);
            return tp;
        }

        private void drawText(Canvas c, String s, float x, float y, float maxW, boolean center) {
            CharSequence t = android.text.TextUtils.ellipsize(s, tp, maxW, android.text.TextUtils.TruncateAt.END);
            tp.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
            c.drawText(t, 0, t.length(), x, y, tp);
        }

        @Override protected void onSizeChanged(int w, int hgt, int ow, int oh) { fit(); }

        /** ⏮ ⏭ recién pulsados: el círculo de −10 / +10 se ilumina un momento. · ⏮ ⏭ just pressed: the −10 / +10 circle lights up briefly. */
        long jumpAt;
        int jumpDir;

        void jumped(int dir) {
            jumpDir = dir;
            jumpAt = SystemClock.uptimeMillis();
            show();
        }

        private final Path arrow = new Path();

        /** Botón redondo de vidrio ahumado, como los del launcher. · Round smoked-glass button, like the launcher's. */
        private void circle(Canvas c, float cx, float cy, int d, boolean lit) {
            Look.drawPanel(c, cx - d / 2f, cy - d / 2f, d, d, d / 2, 0.42f, false);
            if (lit) {
                fill.setColor(0x33FCF9F5);
                c.drawCircle(cx, cy, d / 2f - 1, fill);
            }
        }

        /** Flecha circular con «10» dentro (−10 s / +10 s). · Circular arrow with «10» inside (−10 s / +10 s). */
        private void tenIcon(Canvas c, float cx, float cy, float rad, int dir) {
            Paint p = Look.iconPaint;
            p.setColor(Look.CREAM);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f);
            r.set(cx - rad, cy - rad, cx + rad, cy + rad);
            // Arco de 300°, abierto arriba hacia el lado del giro. · 300° arc, open at the top toward the turning side.
            float start = dir > 0 ? -60 : -120;
            float sweep = dir > 0 ? -300 : 300;
            c.drawArc(r, start, sweep, false, p);
            // Punta de flecha en el extremo superior. · Arrowhead at the top end.
            double a = Math.toRadians(start);
            float ex = cx + (float) (rad * Math.cos(a)), ey = cy + (float) (rad * Math.sin(a));
            float sx = dir > 0 ? -1 : 1;
            arrow.reset();
            arrow.moveTo(ex + sx * 5.5f, ey - 4.5f);
            arrow.lineTo(ex, ey);
            arrow.lineTo(ex + sx * 5.5f, ey + 4.5f);
            c.drawPath(arrow, p);
            text(Look.semibold, rad * 0.95f, Look.CREAM);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText("10", cx, cy + rad * 0.34f, tp);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), hgt = getHeight();
            long now = SystemClock.uptimeMillis();

            // Aviso de error: panel centrado sobre el vídeo oscurecido. · Error notice: centered panel over the dimmed video.
            if (error != null) {
                c.drawColor(0x99000000);
                int pw = 340, ph = 104;
                float px = (w - pw) / 2f, py = (hgt - ph) / 2f;
                Look.drawPanel(c, px, py, pw, ph, BAR_R, 0.62f, false);
                Icons.draw(c, "info", w / 2f - 12, py + 14, 24, Look.CREAM);
                text(Look.semibold, 17, Look.CREAM);
                drawText(c, error, w / 2f, py + 64, pw - 32, true);
                text(Look.medium, 13, Look.CREAM_2);
                drawText(c, title, w / 2f, py + 86, pw - 32, true);
                return;
            }

            if (!visibleAt(now)) return;
            float a = alpha(now);
            // El vídeo se oscurece un poco bajo los controles, como en iOS. · The video dims a little under the controls, as on iOS.
            dim.setColor(Color.argb(Math.round(a * 72), 0, 0, 0));
            c.drawRect(0, 0, w, hgt, dim);
            int save = a < 1f ? c.saveLayerAlpha(0, 0, w, hgt, Math.round(a * 255), Canvas.ALL_SAVE_FLAG) : -1;

            // Arriba a la izquierda: ✕ (↩ cierra). · Top left: ✕ (↩ closes).
            int top = 36;
            circle(c, M + top / 2f, M + top / 2f, top, false);
            Paint ip = Look.iconPaint;
            ip.setColor(Look.CREAM);
            ip.setStyle(Paint.Style.STROKE);
            ip.setStrokeWidth(2.2f);
            float xc = M + top / 2f, yc = M + top / 2f, k = 6.5f;
            c.drawLine(xc - k, yc - k, xc + k, yc + k, ip);
            c.drawLine(xc - k, yc + k, xc + k, yc - k, ip);

            // Arriba a la derecha: volumen (la rueda lo cambia). · Top right: volume (the wheel changes it).
            int vw = 150;
            float vx = w - M - vw, vy = M;
            Look.drawPanel(c, vx, vy, vw, top, top / 2, 0.42f, false);
            int v = am.getStreamVolume(AudioManager.STREAM_MUSIC), vm = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            float tx0 = vx + 16, tx1 = vx + vw - 42, tyv = vy + top / 2f;
            boolean volLit = now - volumeAt < 600;
            r.set(tx0, tyv - (volLit ? 3 : 2.5f), tx1, tyv + (volLit ? 3 : 2.5f));
            fill.setColor(0x40FCF9F5);
            c.drawRoundRect(r, 3, 3, fill);
            r.right = tx0 + (tx1 - tx0) * v / vm;
            fill.setColor(Look.CREAM);
            c.drawRoundRect(r, 3, 3, fill);
            Icons.draw(c, "speaker", vx + vw - 32, tyv - 10, 20, Look.CREAM);

            // Centro: −10, ⏯, +10. · Center: −10, ⏯, +10.
            float cy = hgt / 2f - 8, cx = w / 2f;
            boolean lit = now - jumpAt < 220;
            circle(c, cx - 96, cy, 48, lit && jumpDir < 0);
            tenIcon(c, cx - 96, cy, 12, -1);
            circle(c, cx + 96, cy, 48, lit && jumpDir > 0);
            tenIcon(c, cx + 96, cy, 12, 1);
            if (loading) {
                circle(c, cx, cy, 68, false);
                text(Look.medium, 12, Look.CREAM_2);
                tp.setTextAlign(Paint.Align.CENTER);
                c.drawText(t("Cargando…", "Loading…"), cx, cy + 5, tp);
            } else {
                circle(c, cx, cy, 68, false);
                boolean isPlaying = playing() && scrubTo < 0;
                Icons.draw(c, isPlaying ? "pause" : "play", cx - 16, cy - 16, 32, Look.CREAM);
            }

            // Abajo: título con sombra y la cápsula de la barra. · Bottom: shadowed title and the bar capsule.
            int bh = 36;
            float by = hgt - M - bh;
            text(Look.semibold, 20, Look.CREAM);
            tp.setShadowLayer(6, 0, 1, 0x99000000);
            drawText(c, title, M + 10, by - 14, w - 2 * M - 20, false);
            tp.clearShadowLayer();

            Look.drawPanel(c, M, by, w - 2 * M, bh, bh / 2, 0.42f, false);
            int pos = scrubTo >= 0 ? scrubTo : position();
            text(scrubTo >= 0 ? Look.semibold : Look.medium, 12, scrubTo >= 0 ? Look.CREAM : Look.CREAM_2);
            String el = Videos.clock(pos), rem = duration > 0 ? "−" + Videos.clock(Math.max(0, duration - pos)) : "";
            float ty = by + bh / 2f;
            c.drawText(el, M + 16, ty + 4.5f, tp);
            float elw = tp.measureText(duration >= 3600000 ? "0:00:00" : "00:00");
            text(Look.medium, 12, Look.CREAM_2);
            tp.setTextAlign(Paint.Align.RIGHT);
            c.drawText(rem, w - M - 16, ty + 4.5f, tp);
            float remw = tp.measureText(duration >= 3600000 ? "−0:00:00" : "−00:00");
            float x0 = M + 16 + elw + 10, x1 = w - M - 16 - remw - 10;
            float th = scrubTo >= 0 ? 3.5f : 2.5f;
            r.set(x0, ty - th, x1, ty + th);
            fill.setColor(0x40FCF9F5);
            c.drawRoundRect(r, th, th, fill);
            if (duration > 0) {
                r.right = x0 + (x1 - x0) * Math.max(0f, Math.min(1f, pos / (float) duration));
                fill.setColor(Look.CREAM);
                c.drawRoundRect(r, th, th, fill);
            }

            if (save >= 0) c.restoreToCount(save);
            // Animando o con el tiempo corriendo: siguiente cuadro; quieto, cada poco. · Animating or with time running: next frame; still, every so often.
            boolean anim = (a > 0f && a < 1f) || lit || volLit || (!pinned() && now - shownAt >= HUD_MS);
            if (anim) postInvalidateOnAnimation();
            else postInvalidateDelayed(playing() ? 250 : 1000);
        }
    }
}

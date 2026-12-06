package app.liquidy1.screens;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.AudioManager;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.liquidy1.Prefs;
import app.liquidy1.LiquidActivity;
import app.liquidy1.library.Lyrics;
import app.liquidy1.library.ArtCache;
import app.liquidy1.library.Backdrop;
import app.liquidy1.library.Library;
import app.liquidy1.library.Library.Track;
import app.liquidy1.media.Player;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Anim;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Icons;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Motion;

/**
 * Now Playing: carátula plana, título, artista, álbum y posición en la cola,
 * barra de progreso y salida de audio. Como en el Innioasis, el centro abre
 * Me gusta, Aleatorio, Letras y Repetir; la rueda elige y ↩ cierra.
 * La rueda sola cambia el volumen. El cambio de canción funde en 180 ms.
 *
 * Now Playing: flat cover, title, artist, album and queue position, progress bar
 * and audio output. As in the Innioasis, center opens Me gusta, Aleatorio,
 * Letras and Repetir; the wheel chooses and ↩ closes. The wheel alone changes
 * the volume. Track change fades over 180 ms.
 */
public final class NowPlayingScreen extends Screen implements Player.Listener {
    private static final String[] ACTIONS = {"heart", "shuffle", "lyrics", "repeat"};

    private final AudioManager am;
    private int actionSel = -1;           // −1: acciones cerradas · −1: actions closed
    private final Anim actionsA = new Anim(0);   // fila de acciones: entra 160 ms, sale 200 ms · action row: in 160 ms, out 200 ms
    /** Centro x de la lente de acciones (muelle 0,72 / 0,26 s): se desliza de una a otra. · X center of the actions lens (spring 0.72 / 0.26 s): slides from one to another. */
    private final app.liquidy1.ui.Spring actX = new app.liquidy1.ui.Spring(70, 0.72f, 0.26f);
    private int shownSel;                 // selección que se dibuja (también mientras se desvanece) · selection being drawn (also while fading)
    private boolean lyricsFace;
    private long lastTrackId = -1;
    private long fadeStart;
    private int bgColor = Color.rgb(40, 46, 58);
    private long bgFor = -1;

    // Fondo: portada desenfocada (Backdrop) con fundido cruzado de 180 ms.
    // null = degradado de bgColor (álbum sin portada).
    //
    // Background: blurred cover (Backdrop) with a 180 ms crossfade.
    // null = bgColor gradient (album without cover).
    private Bitmap bgNow, bgPrev, artPrev, artShown;
    private boolean bgNowSet;
    private final Anim bgA = new Anim(1);
    private final Paint bgPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint gradPaint = new Paint();
    private final Paint artPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Shader bgShader;
    private int shaderColor;
    private final RectF barRect = new RectF();   // barra de progreso: sin objetos por cuadro · progress bar: no per-frame objects

    private List<long[]> lrcTimes;        // [ms] · [ms]
    private List<String> lrcLines;
    private long lrcFor = -1;

    public NowPlayingScreen(LiquidActivity app) {
        super(app, "Now Playing");
        am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
    }

    @Override public boolean isNowPlaying() { return true; }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!app.isSleeping()) invalidate();
            postDelayed(this, 500);
        }
    };

    private final Runnable closeActions = new Runnable() {
        @Override public void run() { actionSel = -1; actionsA.to(0, Motion.ACTIONS_OUT, Ease.OUT); invalidate(); }
    };

    @Override public void onShown() {
        app.player.addListener(this);
        removeCallbacks(tick);
        post(tick);
    }

    @Override public void onHidden() {
        app.player.removeListener(this);
        removeCallbacks(tick);
        removeCallbacks(closeActions);
        actionSel = -1;
        actionsA.snap(0);
    }

    @Override public void onPlayer() { invalidate(); }

    // --- Entrada · Input ----------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        if (actionSel >= 0) {
            int n = Math.max(0, Math.min(ACTIONS.length - 1, actionSel + dir));
            if (n == actionSel) { app.click.edge(); actX.kick(dir * 220f); }   // tope: rebota · end: bounces
            else { actionSel = n; shownSel = actionSel; actX.to(70 + 113 * n); app.click.step(0); }
            armActions();
            invalidate();
            return;
        }
        int before = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        int after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        app.overlay.volume(after, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (after == before) { app.overlay.volumeEdge(); app.click.edge(); }   // tope: se estira · end: stretches
        else app.click.step(0);
    }

    @Override public void onCenter() {
        if (app.player.current() == null) { app.click.edge(); return; }
        if (actionSel < 0) {
            actionSel = 0;
            shownSel = 0;
            actX.snap(70);
            actionsA.to(1, Motion.ACTIONS_IN, Ease.OUT);
            app.click.step(0);
            armActions();
            invalidate();
            return;
        }
        Player p = app.player;
        Track t = p.current();
        switch (ACTIONS[actionSel]) {
            case "heart":
                app.toast(p.toggleLike(t) ? "Añadida a Me gusta" : "Quitada de Me gusta");
                break;
            case "shuffle":
                p.toggleShuffle();
                app.toast(p.shuffle ? "Aleatorio activado" : "Aleatorio desactivado");
                break;
            case "lyrics":
                openLyrics(t);
                break;
            case "repeat":
                p.cycleRepeat();
                app.toast(new String[]{"Repetir: no", "Repetir: todo", "Repetir: esta canción"}[p.repeat]);
                break;
        }
        app.click.step(0);
        armActions();
        invalidate();
    }

    @Override public boolean onBack() {
        if (actionSel >= 0) { actionSel = -1; actionsA.to(0, Motion.ACTIONS_OUT, Ease.OUT); invalidate(); return true; }
        return false;
    }

    @Override public List<MenuItem> menu() {
        final Track t = app.player.current();
        List<MenuItem> m = new ArrayList<>();
        if (t == null) return null;
        final Library.Album a = Library.get().albumById.get(t.albumId);
        if (a != null) m.add(new MenuItem("Ir al álbum", "disc", () -> app.nav.push(Screens.album(app, a))));
        for (final Library.Artist ar : Library.get().artists) {
            if (ar.name.equals(t.artist)) {
                m.add(new MenuItem("Ir al artista", "person", () -> app.nav.push(Screens.artist(app, ar))));
                break;
            }
        }
        m.add(new MenuItem("Letra", "lyrics", () -> openLyrics(t)));
        m.add(new MenuItem("Cola", "queue", () -> app.nav.push(Screens.queue(app))));
        m.add(new MenuItem("Detener", "stop", app.player::stop));
        return m;
    }

    /** Pantalla de letras (LyricsScreen); sin .lrc/.txt, se avisa y no se abre. · Lyrics screen (LyricsScreen); without .lrc/.txt, it warns and does not open. */
    private void openLyrics(Track t) {
        if (Lyrics.get(t) == null) { app.toast("Esta canción no tiene letra (.lrc)"); return; }
        actionSel = -1;
        actionsA.snap(0);
        app.nav.push(new LyricsScreen(app));
    }

    private void armActions() {
        removeCallbacks(closeActions);
        postDelayed(closeActions, 4000);
    }

    // --- Dibujo · Drawing ----------------------------------------------------------------
    // Proporciones medidas sobre la referencia (iPod con Liquid Glass) a 480 × 360:
    // margen 28, portada de 188 px, título y artista casi del mismo tamaño y
    // centrados con la portada, barra a y 282 y la fila de abajo centrada en 330.
    // Como en la referencia: tiempos encima de la barra; abajo, la salida de audio a la
    // izquierda y Letra y Cola a la derecha; Me gusta y «•••» junto al pie de la portada.
    //
    // Proportions measured on the reference (iPod with Liquid Glass) at 480 × 360:
    // margin 28, 188 px cover, title and artist almost the same size and centered
    // with the cover, bar at y 282 and the bottom row centered at 330. As in the
    // reference: times above the bar; below, audio output on the left and Letra and
    // Cola on the right; Me gusta and «•••» next to the bottom of the cover.
    private static final int M = 28, ART = 188, ART_Y = 58, ART_R = 12;
    private static final int TEXT_X = M + ART + 20, TEXT_W = 480 - M - TEXT_X;
    private static final int BAR_Y = 286, ROW_Y = 332;
    @Override protected void onDraw(Canvas c) {
        Player p = app.player;
        Track t = p.current();
        if (t == null) {
            Look.drawWallpaper(c, 0.5f);
            Look.drawPanel(c, 90, 110, 300, 140, 28, 0.55f, false);
            Icons.draw(c, "wave", 222, 136, 36, Look.CREAM);
            Look.text(Look.semibold, 18, Look.CREAM);
            Look.drawTextCentered(c, "Nada sonando", 240, 205, 260);
            Look.text(Look.medium, 13, Look.CREAM_2);
            Look.drawTextCentered(c, "⏯ reanuda lo último · Aleatorio en Home", 240, 228, 270);
            return;
        }
        if (t.id != lastTrackId) {
            lastTrackId = t.id;
            fadeStart = SystemClock.uptimeMillis();
            artPrev = artShown;   // la portada nítida que se veía: se desvanece debajo · the sharp cover that was visible: fades below
            lyricsFace = lyricsFace && lyrics(t) != null;
        }
        Library.Album a = Library.get().albumById.get(t.albumId);
        Bitmap art = ArtCache.get(a, ART, ART_R, this);
        if (art != null && bgFor != t.albumId) { bgColor = ArtCache.average(art); bgFor = t.albumId; }
        if (art == null && bgFor != t.albumId) bgColor = Look.hsl(Look.hue(t.album), 0.3f, 0.3f);

        // Fondo: portada desenfocada; fundido cruzado de 180 ms al cambiar. · Background: blurred cover; 180 ms crossfade on change.
        Bitmap bd = Backdrop.get(a, this);
        if ((bd != null || Backdrop.isMissing(a)) && (bd != bgNow || !bgNowSet)) {
            if (bgNowSet) { bgPrev = bgNow; bgA.snap(0); bgA.to(1, Motion.TRACK_FADE, Ease.OUT); }
            else bgA.snap(1);
            bgNow = bd;
            bgNowSet = true;
        }
        boolean bgFading = bgA.running();
        if (bgFading) drawBackdrop(c, bgPrev, 255);
        drawBackdrop(c, bgNow, bgFading ? (int) (255 * bgA.get()) : 255);
        if (bgFading) postInvalidateOnAnimation();

        // Fundido de 180 ms al cambiar de canción. · 180 ms fade on track change.
        float f = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / 180f);
        if (f < 1f) postInvalidateOnAnimation();
        int alpha = (int) (255 * (0.2f + 0.8f * f));

        // Barra de estado. · Status bar.
        Look.text(Look.semibold, 17, Look.CREAM);
        c.drawText(Look.clock(), M, 30, Look.text);
        // A la izquierda de la batería (y de su %, si se muestra), con 8 px de aire. · To the left of the battery (and its %, if shown), with an 8 px gap.
        float gx = Look.drawBattery(c, 480 - M, 24, Look.CREAM) - 8 - 12;
        Icons.draw(c, p.playing ? "play" : "pause", gx, 18, 12, Look.CREAM);

        // Portada nítida fuera de la capa: la anterior se desvanece debajo de la nueva. · Sharp cover outside the layer: the previous one fades below the new one.
        if (lyricsFace) artShown = null;
        else drawArt(c, t, art, f);

        c.saveLayerAlpha(0, 40, 480, ART_Y + ART + 4, alpha, Canvas.ALL_SAVE_FLAG);
        if (lyricsFace) drawLyrics(c, t, p.position());
        else drawTrack(c, t, p);
        c.restore();

        if (!lyricsFace) drawMarks(c, t);

        // Progreso: tiempos encima, barra de 5 px. · Progress: times above, 5 px bar.
        int pos = p.position(), dur = Math.max(1, p.duration());
        Look.text(Look.medium, 12, Look.CREAM_2);
        c.drawText(Library.fmt(pos), M, BAR_Y - 8, Look.text);
        Look.text.setTextAlign(Paint.Align.RIGHT);
        c.drawText("−" + Library.fmt(dur - pos), 480 - M, BAR_Y - 8, Look.text);
        Look.text.setTextAlign(Paint.Align.LEFT);
        Paint pt = Look.fill;
        pt.setShader(null);
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0x40FFFFFF);
        float barW = 480 - 2 * M;
        barRect.set(M, BAR_Y, 480 - M, BAR_Y + 5);
        c.drawRoundRect(barRect, 2.5f, 2.5f, pt);
        pt.setColor(Look.CREAM);
        barRect.set(M, BAR_Y, M + barW * Math.min(1f, (float) pos / dur), BAR_Y + 5);
        c.drawRoundRect(barRect, 2.5f, 2.5f, pt);

        // Fundido cruzado entre el pie y la fila de acciones (la lógica no espera). · Crossfade between footer and action row (the logic does not wait).
        float ka = actionsA.get();
        if (ka < 1f) {
            int s1 = c.saveLayerAlpha(0, BAR_Y + 6, 480, 360, (int) ((1f - ka) * 255), Canvas.ALL_SAVE_FLAG);
            drawFooter(c, t);
            c.restoreToCount(s1);
        }
        if (ka > 0f) {
            int s2 = c.saveLayerAlpha(0, BAR_Y + 8, 480, 360, (int) (ka * 255), Canvas.ALL_SAVE_FLAG);
            if (!Prefs.reduced()) c.translate(0, (1f - ka) * 6f);
            drawActions(c, t);
            c.restoreToCount(s2);
        }
        if (actionsA.running()) postInvalidateOnAnimation();
    }

    /** Una capa de fondo: la portada desenfocada o, si es null, el degradado de color. · A background layer: the blurred cover or, if null, the color gradient. */
    private void drawBackdrop(Canvas c, Bitmap b, int alpha) {
        if (b != null) {
            bgPaint.setAlpha(alpha);
            c.drawBitmap(b, 0, 0, bgPaint);
        } else {
            drawBackground(c, alpha);
        }
    }

    /** Degradado del color medio (álbum sin portada); el shader se crea solo al cambiar de color. · Average-color gradient (album without cover); the shader is created only when the color changes. */
    private void drawBackground(Canvas c, int alpha) {
        if (bgShader == null || shaderColor != bgColor) {
            float[] hsv = new float[3];
            Color.colorToHSV(bgColor, hsv);
            int top = Color.HSVToColor(new float[]{hsv[0], Math.min(0.45f, hsv[1]), 0.30f});
            int bottom = Color.HSVToColor(new float[]{(hsv[0] + 20) % 360, Math.min(0.5f, hsv[1]), 0.10f});
            bgShader = new LinearGradient(0, 0, 300, 420, top, bottom, Shader.TileMode.CLAMP);
            shaderColor = bgColor;
            gradPaint.setShader(bgShader);
        }
        gradPaint.setAlpha(alpha);
        c.drawRect(0, 0, 480, 360, gradPaint);
    }

    /** Portada nítida (ART px en M, ART_Y) con fundido cruzado desde la anterior durante `f` < 1. · Sharp cover (ART px at M, ART_Y) with a crossfade from the previous one while `f` < 1. */
    private void drawArt(Canvas c, Track t, Bitmap art, float f) {
        int x = M, y = ART_Y, s = ART;
        boolean cross = f < 1f && artPrev != art;
        if (cross && artPrev != null) {
            artPaint.setAlpha((int) (255 * (1f - f)));
            c.drawBitmap(artPrev, x, y, artPaint);
        }
        int ia = cross ? (int) (255 * f) : 255;
        if (art != null) {
            artPaint.setAlpha(ia);
            c.drawBitmap(art, x, y, artPaint);
        } else if (ia >= 255) {
            ListScreen.drawArtPlaceholder(c, t.album, x, y, s, ART_R);
        } else {
            int sc = c.saveLayerAlpha(x, y, x + s, y + s, ia, Canvas.ALL_SAVE_FLAG);
            ListScreen.drawArtPlaceholder(c, t.album, x, y, s, ART_R);
            c.restoreToCount(sc);
        }
        artShown = art;
    }

    private void drawTrack(Canvas c, Track t, Player p) {
        float tx = TEXT_X, maxW = TEXT_W;
        Look.text(Look.semibold, 26, Look.CREAM);
        // Título en dos líneas como máximo; el bloque (título, artista y álbum)
        // queda centrado en vertical con la portada, como en la referencia.
        //
        // Title in at most two lines; the block (title, artist and album) is vertically
        // centered with the cover, as in the reference.
        String title = t.title;
        int cut = Look.text.breakText(title, true, maxW, null);
        boolean two = cut < title.length();
        // Jerarquía de la referencia: título, artista un paso abajo, y álbum y posición
        // en la cola en líneas propias, más tenues (antes el artista a 23 px se cortaba).
        //
        // Reference hierarchy: title, artist one step below, and album and queue position
        // on their own lines, dimmer (the artist at 23 px used to be cut off).
        float ty = ART_Y + ART / 2f - (two ? 42 : 27);
        if (two) {
            int sp = title.lastIndexOf(' ', cut);
            int br = sp > 0 ? sp : cut;
            c.drawText(title, 0, br, tx, ty, Look.text);
            Look.drawText(c, title.substring(br).trim(), tx, ty + 30, maxW);
            ty += 30;
        } else {
            c.drawText(title, tx, ty, Look.text);
        }
        Look.text(Look.medium, 19, Look.CREAM_2);
        Look.drawText(c, t.artist, tx, ty + 29, maxW);
        Look.text(Look.medium, 15, 0x8CFCF9F5);
        Look.drawText(c, t.album, tx, ty + 53, maxW);
        Look.text(Look.medium, 14, 0x66FCF9F5);
        Look.drawText(c, (p.index + 1) + " de " + p.queue.size(), tx, ty + 75, maxW);
    }

    /** Junto al pie de la portada, a la derecha: Me gusta y «•••» (el centro abre las acciones). · Next to the bottom of the cover, on the right: Me gusta and «•••» (center opens the actions). */
    private void drawMarks(Canvas c, Track t) {
        Player p = app.player;
        float y = ART_Y + ART - 20, x = 480 - M - 20;
        Paint pt = Look.fill;
        pt.setShader(null);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(1.6f);
        pt.setColor(Look.CREAM_2);
        c.drawCircle(x + 10, y + 10, 9.5f, pt);
        pt.setStyle(Paint.Style.FILL);
        for (int i = -1; i <= 1; i++) c.drawCircle(x + 10 + i * 4.5f, y + 10, 1.6f, pt);
        x -= 34;
        if (p.isLiked(t)) Icons.drawFilled(c, "heart", x, y, 20, Look.LIKE);
        else Icons.draw(c, "heart", x, y, 20, Look.CREAM_2);
    }

    private void drawFooter(Canvas c, Track t) {
        Player p = app.player;
        // Izquierda: la salida de audio, con su nombre. · Left: the audio output, with its name.
        boolean bt = am.isBluetoothA2dpOn(), wired = am.isWiredHeadsetOn();
        Icons.draw(c, bt ? "bt" : wired ? "headphones" : "speaker", M, ROW_Y - 8, 16, Look.CREAM_2);
        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.drawText(c, bt ? "Bluetooth" : "Auriculares", M + 24, ROW_Y + 5, 200);
        // Derecha: Letra y Cola; a su izquierda, aleatorio y repetir si están activos. · Right: Letra and Cola; to their left, shuffle and repeat if active.
        float x = 480 - M - 18;
        Icons.draw(c, "queue", x, ROW_Y - 9, 18, Look.CREAM_2);
        x -= 32;
        Icons.draw(c, "lyrics", x, ROW_Y - 9, 18, lyrics(t) != null ? Look.CREAM_2 : 0x40FCF9F5);
        x -= 14;
        if (p.repeat > 0) { x -= 18; Icons.draw(c, "repeat", x, ROW_Y - 8, 16, Look.CREAM); x -= 10; }
        if (p.shuffle) { x -= 18; Icons.draw(c, "shuffle", x, ROW_Y - 8, 16, Look.CREAM); }
    }

    /**
     * Fila de acciones como un dock de vidrio líquido: una cápsula que refracta
     * la portada desenfocada de detrás, y una lente que se desliza sobre un
     * muelle de una acción a otra (y rebota en los topes). Lo activo lleva un
     * disco claro; Me gusta, el corazón rojo.
     *
     * Action row like a liquid glass dock: a pill that refracts the blurred cover
     * behind, and a lens that slides on a spring from one action to another (and
     * bounces at the ends). The active one has a clear disc; Me gusta, the red heart.
     */
    private void drawActions(Canvas c, Track t) {
        Player p = app.player;
        String[] labels = {"Me gusta", "Aleatorio", "Letras", new String[]{"Repetir", "Repetir todo", "Repetir una"}[p.repeat]};
        boolean[] on = {p.isLiked(t), p.shuffle, lyricsFace, p.repeat > 0};
        Bitmap back = bgA.running() ? null : bgNow;         // durante el fundido de portada, sin refracción · during the cover fade, without refraction
        Look.drawLiquidLens(c, back, 0, 0, 16, ROW_Y - 40, 448, 66, 33, false, 0f, 0f, 0x1F);
        if (shownSel >= 0) {
            float lx = actX.get();
            Look.drawLiquidLens(c, back, 0, 0, lx - 50, ROW_Y - 36, 100, 58, 29, false, 0f, 0f, 0x38);
            if (actX.running()) postInvalidateOnAnimation();
        }
        for (int i = 0; i < 4; i++) {
            float cx = 70 + i * 113, cy = ROW_Y - 15;
            Paint pt = Look.fill;
            pt.setShader(null);
            pt.setStyle(Paint.Style.FILL);
            if (on[i]) { pt.setColor(0x40FFFFFF); c.drawCircle(cx, cy, 15, pt); }
            int col = i == 0 && on[0] ? Look.LIKE : Look.CREAM;
            if (i == 0 && on[0]) Icons.drawFilled(c, "heart", cx - 10, cy - 10, 20, col);
            else Icons.draw(c, ACTIONS[i], cx - 10, cy - 10, 20, col);
            if (i == 3 && p.repeat == 2) {
                Look.text(Look.semibold, 10, Look.CREAM);
                c.drawText("1", cx + 9, cy - 8, Look.text);
            }
            Look.text(i == shownSel ? Look.semibold : Look.medium, 11, i == shownSel ? Look.CREAM : Look.CREAM_2);
            Look.drawTextCentered(c, labels[i], cx, cy + 32, 100);
        }
    }

    // --- Letras (.lrc junto al archivo) · Lyrics (.lrc next to the file) -----------------
    private List<String> lyrics(Track t) {
        if (t == null) return null;
        if (lrcFor == t.id) return lrcLines;
        lrcFor = t.id;
        lrcLines = null;
        lrcTimes = null;
        int dot = t.path.lastIndexOf('.');
        File f = new File((dot > 0 ? t.path.substring(0, dot) : t.path) + ".lrc");
        if (!f.exists()) return null;
        List<String> lines = new ArrayList<>();
        List<long[]> times = new ArrayList<>();
        Pattern tag = Pattern.compile("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]");
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                Matcher m = tag.matcher(line);
                List<Long> stamps = new ArrayList<>();
                int end = 0;
                while (m.find()) {
                    long ms = Long.parseLong(m.group(1)) * 60000 + Long.parseLong(m.group(2)) * 1000;
                    if (m.group(3) != null) ms += Long.parseLong((m.group(3) + "00").substring(0, 3));
                    stamps.add(ms);
                    end = m.end();
                }
                String text = line.substring(end).trim();
                for (Long ms : stamps) { times.add(new long[]{ms}); lines.add(text); }
            }
            r.close();
        } catch (Exception e) {
            return null;
        }
        if (lines.isEmpty()) return null;
        // Orden por tiempo (inserción: las letras son cortas). · Sort by time (insertion: lyrics are short).
        for (int i = 1; i < times.size(); i++) {
            for (int j = i; j > 0 && times.get(j)[0] < times.get(j - 1)[0]; j--) {
                long[] tt = times.get(j); times.set(j, times.get(j - 1)); times.set(j - 1, tt);
                String ll = lines.get(j); lines.set(j, lines.get(j - 1)); lines.set(j - 1, ll);
            }
        }
        lrcTimes = times;
        lrcLines = lines;
        return lines;
    }

    private void drawLyrics(Canvas c, Track t, int pos) {
        List<String> lines = lyrics(t);
        if (lines == null) return;
        int n = 0;
        for (int i = 0; i < lrcTimes.size(); i++) if (lrcTimes.get(i)[0] <= pos) n = i;
        for (int k = -1; k <= 3; k++) {
            int i = n + k;
            if (i < 0 || i >= lines.size()) continue;
            boolean cur = k == 0;
            Look.text(cur ? Look.semibold : Look.medium, cur ? 22 : 17, cur ? Look.CREAM : Look.CREAM_2);
            Look.drawText(c, lines.get(i), 26, 120 + k * 36, 430);
        }
    }
}

package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.library.Backdrop;
import app.liquidy1.library.Library;
import app.liquidy1.library.Library.Track;
import app.liquidy1.library.Lyrics;
import app.liquidy1.media.Player;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Anim;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Motion;

/**
 * Letras a pantalla completa (Now Playing → centro → Letras), sobre la
 * portada desenfocada.
 *
 * Como en Now Playing, la rueda es el volumen y abajo está la barra de
 * reproducción. La letra sincronizada (.lrc con marcas) sigue la canción:
 * la línea que suena va en el centro.
 *
 * Elegir línea solo al pulsar el centro: aparece la lente sobre la línea que
 * suena y la rueda la mueve (con el minuto al que lleva en el pie); cada
 * centro salta ahí en la canción y se sigue eligiendo. Solo ↩ sale: entonces
 * la letra vuelve a seguir la canción y la rueda vuelve a ser el volumen. Sin marcas: el centro activa el desplazamiento libre
 * de la letra (sin salto); otro centro o ↩ lo deja.
 * ↩ (sin elegir) vuelve a Now Playing; ⏮ ⏭ cambian de canción como siempre.
 *
 * Full-screen lyrics (Now Playing → center → Letras), over the blurred cover.
 *
 * As in Now Playing, the wheel is the volume and the playback bar is below.
 * Synced lyrics (.lrc with marks) follow the song: the playing line is centered.
 *
 * Choosing a line only on center press: a lens appears over the playing line and
 * the wheel moves it (with the minute it leads to in the footer); each center
 * seeks there in the song and keeps choosing. Only ↩ exits: then the lyrics
 * follow the song again and the wheel is the volume again. Without marks: the
 * center enables free scrolling of the lyrics (no seek); another center or ↩
 * leaves it.
 * ↩ (without choosing) returns to Now Playing; ⏮ ⏭ change tracks as usual.
 */
public final class LyricsScreen extends Screen implements Player.Listener {
    private static final int SIZE = 20, ROW = 26, GAP = 12, WIDTH = 420, X = 30, CENTER_Y = 186;

    private long trackId = Long.MIN_VALUE;
    private Lyrics lyrics;
    private final List<String[]> rows = new ArrayList<>();   // filas de cada línea, ya partidas · rows of each line, already split
    private float[] tops = new float[0];                     // y de cada línea dentro del texto · y of each line inside the text
    private float[] heights = new float[0];

    private boolean browsing;
    private int sel;                       // línea elegida (o la primera visible, sin marcas) · chosen line (or the first visible, without marks)
    private final Anim scroll = new Anim(0);

    public LyricsScreen(LiquidActivity app) { super(app, "Letra"); }

    @Override public void onShown() { app.player.addListener(this); invalidate(); }
    @Override public void onHidden() { app.player.removeListener(this); }
    @Override public void onPlayer() { invalidate(); }


    /** Relee si cambió la canción; parte las líneas largas en filas de WIDTH px. · Re-reads if the track changed; splits long lines into WIDTH px rows. */
    private void load(Track t) {
        long id = t == null ? Long.MIN_VALUE : t.id;
        if (id == trackId) return;
        trackId = id;
        lyrics = Lyrics.get(t);
        browsing = false;
        sel = 0;
        rows.clear();
        if (lyrics == null) { tops = heights = new float[0]; return; }
        Look.text(Look.semibold, SIZE, Look.CREAM);
        int n = lyrics.lines.size();
        tops = new float[n];
        heights = new float[n];
        float y = 0;
        for (int i = 0; i < n; i++) {
            String s = lyrics.lines.get(i);
            List<String> parts = new ArrayList<>();
            if (s.isEmpty()) parts.add("");
            while (!s.isEmpty()) {
                int k = Look.text.breakText(s, true, WIDTH, null);
                if (k < s.length()) { int sp = s.lastIndexOf(' ', k); if (sp > 0) k = sp; }
                parts.add(s.substring(0, k).trim());
                s = s.substring(k).trim();
            }
            rows.add(parts.toArray(new String[0]));
            tops[i] = y;
            heights[i] = parts.size() * ROW;
            y += heights[i] + GAP;
        }
        scroll.snap(target(focus()));
    }

    /** La línea que suena ahora (0 antes de la primera). · The line playing now (0 before the first). */
    private int focus0() { return Math.max(0, lyrics.lineAt(app.player.position())); }

    /** Línea que va al centro: la elegida al explorar; si no, la que suena. · Line that goes to the center: the chosen one while browsing; otherwise the playing one. */
    private int focus() {
        if (lyrics == null) return 0;
        if (browsing || !lyrics.synced()) return sel;
        return Math.max(0, lyrics.lineAt(app.player.position()));
    }

    private float target(int i) {
        if (i < 0 || i >= tops.length) return 0;
        return tops[i] + heights[i] / 2f;
    }

    // --- Entrada · Input ------------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        if (lyrics == null || !browsing) { volume(dir); return; }
        int n = lyrics.lines.size();
        int step = speed >= 4 ? 3 : 1;
        int next = Math.max(0, Math.min(n - 1, sel + dir * step));
        if (next == sel) { app.click.edge(); return; }
        sel = next;
        app.click.step(speed);
        invalidate();
    }

    /** Volumen con la rueda, igual que en Now Playing (cápsula y estirón en el tope). · Volume with the wheel, same as Now Playing (pill and stretch at max). */
    private void volume(int dir) {
        android.media.AudioManager am = (android.media.AudioManager) getContext().getSystemService(android.content.Context.AUDIO_SERVICE);
        int s = android.media.AudioManager.STREAM_MUSIC;
        int before = am.getStreamVolume(s);
        am.adjustStreamVolume(s, dir > 0 ? android.media.AudioManager.ADJUST_RAISE : android.media.AudioManager.ADJUST_LOWER, 0);
        int after = am.getStreamVolume(s);
        app.overlay.volume(after, am.getStreamMaxVolume(s));
        if (after == before) { app.overlay.volumeEdge(); app.click.edge(); }
        else app.click.step(0);
    }

    @Override public void onCenter() {
        if (lyrics == null) { app.click.edge(); return; }
        if (!browsing) {                   // primer centro: elegir línea (o leer libre, sin marcas) · first center: choose line (or free read, without marks)
            browsing = true;
            if (lyrics.synced()) {
                sel = focus0();
            }
            app.click.step(0);
            invalidate();
            return;
        }
        if (!lyrics.synced()) { browsing = false; app.click.step(0); invalidate(); return; }
        app.player.seekTo((int) lyrics.times[sel]);
        if (!app.player.playing) app.player.resume();
        // Se queda eligiendo: la rueda sigue moviendo líneas hasta salir con ↩. · It keeps choosing: the wheel keeps moving lines until ↩ exits.
        app.click.step(0);
        invalidate();
    }

    @Override public boolean onBack() {
        if (browsing) { browsing = false; invalidate(); return true; }   // ↩: la rueda vuelve a ser el volumen · ↩: the wheel is the volume again
        return false;
    }

    // --- Dibujo · Drawing ------------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        Player p = app.player;
        Track t = p.current();
        load(t);

        Library.Album a = t == null ? null : Library.get().albumById.get(t.albumId);
        Bitmap bd = a == null ? null : Backdrop.get(a, this);
        if (bd != null) c.drawBitmap(bd, 0, 0, null); else Look.drawWallpaper(c, 0.4f);
        c.drawColor(0x66000000);           // más oscuro que Now Playing: aquí se lee · darker than Now Playing: here you read

        // Cabecera: hora, canción y artista. · Header: clock, track and artist.
        Look.text(Look.semibold, 15, Look.CREAM);
        c.drawText(Look.clock(), 28, 28, Look.text);
        Look.drawBattery(c, 452, 22, Look.CREAM);
        if (t != null) {
            Look.text(Look.semibold, 14, Look.CREAM);
            Look.drawTextCentered(c, t.title, 240, 26, 260);
            Look.text(Look.medium, 12, Look.CREAM_2);
            Look.drawTextCentered(c, t.artist, 240, 42, 260);
        }

        if (lyrics == null) {
            drawProgress(c, p);
            Look.text(Look.medium, 16, Look.CREAM_2);
            Look.drawTextCentered(c, t == null ? "Nada sonando" : "Esta canción no tiene letra (.lrc)", 240, 190, 420);
            return;
        }

        int f = focus();
        int playing = lyrics.synced() ? lyrics.lineAt(p.position()) : -1;
        float want = target(f);
        if (scroll.target() != want) {
            if (Prefs.reduced() || Math.abs(want - scroll.get()) > 400) scroll.snap(want);
            else scroll.to(want, browsing ? Motion.LENS : 320, Ease.OUT);
        }
        float off = CENTER_Y - scroll.get();

        c.save();
        c.clipRect(0, 54, 480, 314);
        // Lente de la línea elegida al explorar. · Lens over the chosen line while browsing.
        if (browsing && f < tops.length) {
            float ly = off + tops[f] - 7;
            Look.drawPanel(c, 14, ly, 452, (int) heights[f] + 14, 16, 0.35f, false);
        }
        for (int i = 0; i < rows.size(); i++) {
            float y0 = off + tops[i];
            if (y0 + heights[i] < 54 || y0 > 314) continue;
            boolean now = i == playing;
            boolean chosen = browsing && i == f;
            float d = Math.min(1f, Math.abs(y0 + heights[i] / 2f - CENTER_Y) / 150f);
            int alpha = now || chosen ? 255 : (int) (255 * (0.62f - 0.4f * d));
            if (!lyrics.synced()) alpha = (int) (255 * (0.95f - 0.45f * d));
            Look.text(now ? Look.semibold : Look.medium, SIZE, Look.CREAM);
            Look.text.setAlpha(Math.max(40, alpha));
            String[] r = rows.get(i);
            for (int k = 0; k < r.length; k++) c.drawText(r[k], X, y0 + (k + 1) * ROW - 6, Look.text);
        }
        Look.text.setAlpha(255);
        c.restore();

        drawProgress(c, p);
        // Pie: qué hace el centro ahora. · Footer: what the center does now.
        Look.text(Look.medium, 12, Look.CREAM_2);
        String hint;
        if (!lyrics.synced()) hint = browsing ? "Gira para leer · centro: listo" : "Centro: desplazar la letra";
        else if (browsing) hint = "Centro: ir a " + Library.fmt((int) lyrics.times[f]) + " · ↩ salir";
        else hint = "Centro: elegir una línea";
        Look.drawTextCentered(c, hint, 240, 344, 300);

        if (scroll.running()) postInvalidateOnAnimation();
        else if (p.playing && !app.isSleeping()) postInvalidateDelayed(250);   // línea que suena y barra · playing line and bar
    }

    private final android.graphics.RectF bar = new android.graphics.RectF();

    /** Barra de reproducción como la de Now Playing, con los tiempos a los lados. · Playback bar like Now Playing's, with times on the sides. */
    private void drawProgress(Canvas c, Player p) {
        if (p.current() == null) return;
        int pos = p.position(), dur = Math.max(1, p.duration());
        Paint pt = Look.fill;
        pt.setShader(null);
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0x40FFFFFF);
        bar.set(28, 322, 452, 326);
        c.drawRoundRect(bar, 2, 2, pt);
        pt.setColor(Look.CREAM);
        bar.set(28, 322, 28 + 424f * Math.min(1f, (float) pos / dur), 326);
        c.drawRoundRect(bar, 2, 2, pt);
        Look.text(Look.medium, 12, Look.CREAM_2);
        c.drawText(Library.fmt(pos), 28, 344, Look.text);
        Look.text.setTextAlign(Paint.Align.RIGHT);
        c.drawText("−" + Library.fmt(dur - pos), 452, 344, Look.text);
        Look.text.setTextAlign(Paint.Align.LEFT);
    }
}

package app.liquidy1.screens;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.input.KeyRouter;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.L;
import app.liquidy1.ui.Look;

/**
 * Bloques: piezas de cuatro que caen; las filas completas desaparecen.
 *
 *   Rueda: mover ← → · ⏭ / ⏮: girar a la derecha / a la izquierda
 *   Centro: caída rápida · centro mantenido: pausa · ⏯: guardar la pieza
 *   ↩: pausa (en pausa, ↩ sale)
 *
 * Bolsa de siete (cada pieza sale una vez por bolsa), pieza fantasma, tres
 * siguientes, retardo de fijado de 450 ms que se renueva al mover (hasta 12
 * veces) y caída que se acelera cada 10 líneas. El reloj no corre por cuadro:
 * se programa el próximo suceso (caída o fijado) y solo entonces se redibuja.
 *
 * Blocks: four-cell pieces fall; full rows disappear.
 *
 *   Wheel: move ← → · ⏭ / ⏮: rotate right / left
 *   Center: fast drop · held center: pause · ⏯: hold the piece
 *   ↩: pause (while paused, ↩ exits)
 *
 * Seven-bag (each piece appears once per bag), ghost piece, next three, 450 ms
 * lock delay renewed on move (up to 12 times) and fall that speeds up every
 * 10 lines. The clock does not run per frame: the next event (fall or lock) is
 * scheduled and only then is it redrawn.
 */
public final class BloquesScreen extends Screen {
    private static final int COLS = 10, ROWS = 20, CELL = 16, MINI = 11;
    private static final int BX = 160, BY = 20;
    private static final int[] COLORS = {0xFF5AD2FF, 0xFFFFD23C, 0xFFB07CFF, 0xFF5EE07A, 0xFFFF5A78, 0xFF4D7DFF, 0xFFFF9A3C};
    // Celdas de cada pieza en giro 0, dentro de su caja (n = lado): I O T S Z J L. · Cells of each piece at rotation 0, inside its box (n = side): I O T S Z J L.
    private static final int[][][] BASE = {
            {{0, 1}, {1, 1}, {2, 1}, {3, 1}},
            {{0, 0}, {1, 0}, {0, 1}, {1, 1}},
            {{1, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{1, 0}, {2, 0}, {0, 1}, {1, 1}},
            {{0, 0}, {1, 0}, {1, 1}, {2, 1}},
            {{0, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{2, 0}, {0, 1}, {1, 1}, {2, 1}},
    };
    private static final int[] BOX = {4, 2, 3, 3, 3, 3, 3};
    private static final int[][] KICKS = {{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {-2, 0}, {2, 0}, {1, -1}, {-1, -1}};
    private static final int[] LINE_SCORE = {0, 100, 300, 500, 800};
    private static final long LOCK_MS = 450, CLEAR_MS = 220;

    private enum State { READY, PLAY, PAUSED, CLEARING, OVER }

    private final int[][] board = new int[ROWS][COLS];   // 0 vacío; si no, color + 1 · 0 empty; otherwise color + 1
    private final List<Integer> queue = new ArrayList<>();
    private State state = State.READY;
    private int piece, rot, px, py, hold = -1;
    private boolean holdUsed;
    private int score, lines, level = 1, best;
    private long fallAt, lockAt, clearAt;
    private int lockResets;
    private final List<Integer> clearing = new ArrayList<>();

    private static Bitmap[] cells, minis;
    private static Bitmap ghost;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final android.graphics.Rect dst = new android.graphics.Rect();

    public BloquesScreen(LiquidActivity app) {
        super(app, "Bloques");
        best = Prefs.integer("bloquesRecord", 0);
        bake();
    }

    // --- Piezas · Pieces -------------------------------------------------------------------
    /** Celda k de la pieza t en el giro r: {x, y} dentro de su caja. · Cell k of piece t at rotation r: {x, y} inside its box. */
    private static int cx(int t, int r, int k) {
        int x = BASE[t][k][0], y = BASE[t][k][1], n = BOX[t];
        for (int i = 0; i < r; i++) { int nx = n - 1 - y; y = x; x = nx; }
        return x;
    }

    private static int cy(int t, int r, int k) {
        int x = BASE[t][k][0], y = BASE[t][k][1], n = BOX[t];
        for (int i = 0; i < r; i++) { int nx = n - 1 - y; y = x; x = nx; }
        return y;
    }

    private boolean fits(int t, int r, int x, int y) {
        for (int k = 0; k < 4; k++) {
            int bx = x + cx(t, r, k), by = y + cy(t, r, k);
            if (bx < 0 || bx >= COLS || by >= ROWS) return false;
            if (by >= 0 && board[by][bx] != 0) return false;
        }
        return true;
    }

    private void refill() {
        while (queue.size() < 7) {
            List<Integer> bag = new ArrayList<>();
            for (int i = 0; i < 7; i++) bag.add(i);
            Collections.shuffle(bag);
            queue.addAll(bag);
        }
    }

    private long gravity() { return Math.max(70, (long) (900 * Math.pow(0.82, level - 1))); }

    private void start() {
        for (int[] row : board) java.util.Arrays.fill(row, 0);
        queue.clear();
        refill();
        hold = -1;
        score = lines = 0;
        level = 1;
        state = State.PLAY;
        spawn(queue.remove(0));
    }

    private void spawn(int t) {
        refill();
        piece = t;
        rot = 0;
        px = t == 1 ? 4 : 3;
        py = t == 0 ? -1 : 0;
        holdUsed = false;
        lockAt = 0;
        lockResets = 0;
        long now = SystemClock.uptimeMillis();
        fallAt = now + gravity();
        if (!fits(piece, rot, px, py)) {
            state = State.OVER;
            if (score > best) { best = score; Prefs.put("bloquesRecord", best); }
            app.click.edge();
        }
        schedule();
        invalidate();
    }

    // --- Reloj · Clock ---------------------------------------------------------------------
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (state == State.CLEARING) { finishClear(); return; }
            if (state != State.PLAY) return;
            if (app.isSleeping()) { pause(); return; }
            long now = SystemClock.uptimeMillis();
            if (lockAt > 0 && now >= lockAt) { lock(); return; }
            if (now >= fallAt) {
                if (fits(piece, rot, px, py + 1)) {
                    py++;
                    fallAt = now + gravity();
                    if (!fits(piece, rot, px, py + 1) && lockAt == 0) lockAt = now + LOCK_MS;
                } else if (lockAt == 0) {
                    lockAt = now + LOCK_MS;
                }
            }
            schedule();
            invalidate();
        }
    };

    private void schedule() {
        removeCallbacks(tick);
        if (state == State.CLEARING) { postDelayed(tick, CLEAR_MS); return; }
        if (state != State.PLAY) return;
        long now = SystemClock.uptimeMillis();
        long next = lockAt > 0 ? Math.min(lockAt, fallAt) : fallAt;
        postDelayed(tick, Math.max(5, next - now));
    }

    /** Tras mover o girar: si ya puede caer, sin fijado; si sigue apoyada, se renueva (hasta 12). · After moving or rotating: if it can fall, no lock; if still resting, renew it (up to 12). */
    private void touched() {
        long now = SystemClock.uptimeMillis();
        if (fits(piece, rot, px, py + 1)) lockAt = 0;
        else if (lockAt > 0 && lockResets < 12) { lockAt = now + LOCK_MS; lockResets++; }
        schedule();
    }

    private void lock() {
        for (int k = 0; k < 4; k++) {
            int bx = px + cx(piece, rot, k), by = py + cy(piece, rot, k);
            if (by >= 0) board[by][bx] = piece + 1;
        }
        lockAt = 0;
        clearing.clear();
        for (int y = 0; y < ROWS; y++) {
            boolean full = true;
            for (int x = 0; x < COLS && full; x++) full = board[y][x] != 0;
            if (full) clearing.add(y);
        }
        app.click.step(0);
        if (!clearing.isEmpty()) {
            state = State.CLEARING;
            clearAt = SystemClock.uptimeMillis();
            schedule();
            invalidate();
            return;
        }
        spawn(queue.remove(0));
    }

    private void finishClear() {
        int n = clearing.size();
        for (int y : clearing) {
            for (int yy = y; yy > 0; yy--) System.arraycopy(board[yy - 1], 0, board[yy], 0, COLS);
            java.util.Arrays.fill(board[0], 0);
        }
        clearing.clear();
        score += LINE_SCORE[Math.min(4, n)] * level;
        lines += n;
        level = 1 + lines / 10;
        state = State.PLAY;
        spawn(queue.remove(0));
    }

    private void pause() {
        if (state != State.PLAY) return;
        state = State.PAUSED;
        removeCallbacks(tick);
        invalidate();
    }

    private void resume() {
        state = State.PLAY;
        fallAt = SystemClock.uptimeMillis() + gravity();
        if (lockAt > 0) lockAt = SystemClock.uptimeMillis() + LOCK_MS;
        schedule();
        invalidate();
    }

    // --- Entrada · Input ------------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        if (state != State.PLAY) { app.click.edge(); return; }
        if (fits(piece, rot, px + dir, py)) { px += dir; app.click.step(0); touched(); }
        else app.click.edge();
        invalidate();
    }

    // Centro: corto = caída rápida (o empezar / seguir); mantenido = pausa, en
    // cuanto se cumple el tiempo de pulsación larga, sin esperar a soltar.
    //
    // Center: short = fast drop (or start / continue); held = pause, as soon as the
    // long-press time is reached, without waiting for release.
    private boolean centerHeld;
    private final Runnable centerHold = new Runnable() {
        @Override public void run() {
            centerHeld = true;
            if (state == State.PLAY) { pause(); app.click.step(0); }
        }
    };

    @Override public boolean onCenterDown() {
        centerHeld = false;
        postDelayed(centerHold, KeyRouter.HOLD_MS);
        return true;
    }

    @Override public void onCenterUp(long heldMs) {
        removeCallbacks(centerHold);
        if (centerHeld) return;
        switch (state) {
            case READY:
            case OVER: start(); app.click.step(0); break;
            case PAUSED: resume(); app.click.step(0); break;
            case PLAY: drop(); break;
            default: break;
        }
    }

    private void drop() {
        int d = 0;
        while (fits(piece, rot, px, py + d + 1)) d++;
        py += d;
        score += 2 * d;
        lock();
        invalidate();
    }

    /** Gira: dir > 0 a la derecha, < 0 a la izquierda (con patadas contra paredes y suelo). · Rotates: dir > 0 right, < 0 left (with kicks against walls and floor). */
    private void rotate(int dir) {
        int nr = (rot + (dir > 0 ? 1 : 3)) % 4;
        for (int[] k : KICKS) {
            int kx = dir > 0 ? k[0] : -k[0];
            if (fits(piece, nr, px + kx, py + k[1])) {
                rot = nr;
                px += kx;
                py += k[1];
                app.click.step(0);
                touched();
                invalidate();
                return;
            }
        }
        app.click.edge();
    }

    /** ⏭ gira a la derecha; ⏮, a la izquierda. · ⏭ rotates right; ⏮, left. */
    @Override public boolean onPrevNext(int dir) {
        if (state != State.PLAY) { app.click.edge(); return true; }
        rotate(dir);
        return true;
    }

    /** ⏯ guarda la pieza (una vez por pieza); fuera de partida, empieza o sigue. · ⏯ holds the piece (once per piece); outside a game, starts or continues. */
    @Override public boolean onPlay() {
        if (state == State.PLAY) {
            if (holdUsed) { app.click.edge(); return true; }
            int was = hold;
            hold = piece;
            if (was < 0) spawn(queue.remove(0)); else spawn(was);
            holdUsed = true;
            app.click.step(0);
        } else if (state == State.PAUSED) {
            resume();
            app.click.step(0);
        } else if (state == State.READY || state == State.OVER) {
            start();
            app.click.step(0);
        }
        return true;
    }

    @Override public boolean onBack() {
        if (state == State.PLAY) { pause(); return true; }
        return false;                        // en pausa, al empezar o al terminar: salir · while paused, at start or at end: exit
    }

    @Override public void onHidden() { pause(); }

    /** ⏮ ⏭ son del juego: mantenerlos no adelanta la canción. · ⏮ ⏭ belong to the game: holding them does not seek the track. */
    @Override public boolean ownsPrevNext() { return true; }

    // --- Celdas de vidrio · Glass cells ---------------------------------------------------
    private static void bake() {
        if (cells != null) return;
        cells = new Bitmap[COLORS.length];
        minis = new Bitmap[COLORS.length];
        for (int i = 0; i < COLORS.length; i++) {
            cells[i] = gem(COLORS[i], CELL);
            minis[i] = gem(COLORS[i], MINI);
        }
        ghost = Bitmap.createBitmap(CELL, CELL, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(ghost);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setStyle(Paint.Style.STROKE);
        q.setStrokeWidth(1.5f);
        q.setColor(0x59FFFFFF);
        g.drawRoundRect(new RectF(1.75f, 1.75f, CELL - 1.75f, CELL - 1.75f), 3, 3, q);
    }

    /** Gema de vidrio: degradado de su color, canto claro arriba, contraluz abajo. · Glass gem: gradient of its color, light edge on top, backlight below. */
    private static Bitmap gem(int color, int s) {
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF rr = new RectF(1, 1, s - 1, s - 1);
        float rad = s * 0.22f;
        q.setShader(new LinearGradient(0, 1, 0, s - 1, mix(color, 0xFFFFFFFF, 0.38f), mix(color, 0xFF000000, 0.12f), Shader.TileMode.CLAMP));
        g.drawRoundRect(rr, rad, rad, q);
        q.setShader(null);
        // Barniz arriba. · Gloss on top.
        q.setColor(0x33FFFFFF);
        g.drawRoundRect(new RectF(2, 2, s - 2, s * 0.48f), rad * 0.8f, rad * 0.8f, q);
        // Canto: claro arriba, luz de su color abajo. · Edge: light on top, colored light below.
        q.setStyle(Paint.Style.STROKE);
        q.setStrokeWidth(1f);
        q.setShader(new LinearGradient(0, 1, 0, s - 1, new int[]{0xE6FFFFFF, 0x00FFFFFF, mix(color, 0xFFFFFFFF, 0.6f) & 0x99FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        g.drawRoundRect(new RectF(1.5f, 1.5f, s - 1.5f, s - 1.5f), rad, rad, q);
        return b;
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xff, ag = (a >> 8) & 0xff, ab = a & 0xff;
        int br = (b >> 16) & 0xff, bg = (b >> 8) & 0xff, bb = b & 0xff;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }

    // --- Dibujo · Drawing ------------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        c.drawBitmap(Look.blurredWallpaper(), 0, 0, null);
        c.drawColor(0x73000000);
        // Tablero. · Board.
        Look.drawPanel(c, BX - 6, BY - 6, COLS * CELL + 12, ROWS * CELL + 12, 14, 0.82f, false);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x0DFFFFFF);
        for (int x = 1; x < COLS; x++) c.drawRect(BX + x * CELL - 0.5f, BY, BX + x * CELL + 0.5f, BY + ROWS * CELL, p);
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                int v = board[y][x];
                if (v != 0) c.drawBitmap(cells[v - 1], BX + x * CELL, BY + y * CELL, null);
            }
        }
        if (state == State.PLAY || state == State.PAUSED) {
            int d = 0;
            while (fits(piece, rot, px, py + d + 1)) d++;
            for (int k = 0; k < 4; k++) {
                int bx = px + cx(piece, rot, k), by = py + cy(piece, rot, k);
                if (by + d >= 0 && d > 0) c.drawBitmap(ghost, BX + bx * CELL, BY + (by + d) * CELL, null);
            }
            for (int k = 0; k < 4; k++) {
                int bx = px + cx(piece, rot, k), by = py + cy(piece, rot, k);
                if (by >= 0) c.drawBitmap(cells[piece], BX + bx * CELL, BY + by * CELL, null);
            }
        }
        if (state == State.CLEARING) {
            float t = Math.min(1f, (SystemClock.uptimeMillis() - clearAt) / (float) CLEAR_MS);
            p.setColor(((int) (0xCC * (1 - t))) << 24 | 0xFFFFFF);
            for (int y : clearing) c.drawRect(BX, BY + y * CELL, BX + COLS * CELL, BY + (y + 1) * CELL, p);
            postInvalidateOnAnimation();
        }
        drawSide(c);
        if (state == State.READY) card(c, "Bloques", "Centro: empezar",
                "Rueda mueve · ⏮ ⏭ giran", "Centro cae · ⏯ guarda · mantén centro: pausa");
        else if (state == State.PAUSED) card(c, "Pausa", "Centro: seguir", "↩ sale", "La partida se pierde al salir");
        else if (state == State.OVER) card(c, "Fin", L.english() ? score + " points" : score + " puntos",
                score >= best && score > 0 ? "¡Récord!" : "Récord " + best, "Centro: otra vez");
    }

    private void drawSide(Canvas c) {
        // Izquierda: guardada y marcador. · Left: held piece and score.
        Look.drawPanel(c, 12, BY - 6, 134, 332, 18, 0.62f, false);
        label(c, "Guardada", 79, BY + 18);
        if (hold >= 0) mini(c, hold, 79, BY + 50);
        label(c, "Puntos", 79, BY + 112);
        big(c, String.valueOf(score), 79, BY + 140);
        label(c, "Nivel", 79, BY + 186);
        big(c, String.valueOf(level), 79, BY + 214);
        label(c, "Líneas", 79, BY + 260);
        big(c, String.valueOf(lines), 79, BY + 288);
        // Derecha: siguientes y récord. · Right: next pieces and best score.
        Look.drawPanel(c, 334, BY - 6, 134, 332, 18, 0.62f, false);
        label(c, "Siguen", 401, BY + 18);
        for (int i = 0; i < 3 && i < queue.size(); i++) mini(c, queue.get(i), 401, BY + 52 + i * 58);
        label(c, "Récord", 401, BY + 260);
        big(c, String.valueOf(Math.max(best, score)), 401, BY + 288);
    }

    private void label(Canvas c, String s, float cxp, float y) {
        Look.text(Look.medium, 12, Look.CREAM_2);
        Look.drawTextCentered(c, s, cxp, y, 120);
    }

    private void big(Canvas c, String s, float cxp, float y) {
        Look.text(Look.semibold, 22, Look.CREAM);
        Look.drawTextCentered(c, s, cxp, y, 120);
    }

    /** Pieza pequeña centrada en (cxp, cyp). · Small piece centered at (cxp, cyp). */
    private void mini(Canvas c, int t, float cxp, float cyp) {
        int minX = 9, maxX = -1, minY = 9, maxY = -1;
        for (int k = 0; k < 4; k++) {
            minX = Math.min(minX, cx(t, 0, k)); maxX = Math.max(maxX, cx(t, 0, k));
            minY = Math.min(minY, cy(t, 0, k)); maxY = Math.max(maxY, cy(t, 0, k));
        }
        float w = (maxX - minX + 1) * MINI, h = (maxY - minY + 1) * MINI;
        for (int k = 0; k < 4; k++) {
            float x = cxp - w / 2 + (cx(t, 0, k) - minX) * MINI, y = cyp - h / 2 + (cy(t, 0, k) - minY) * MINI;
            c.drawBitmap(minis[t], x, y, null);
        }
    }

    /** Tarjeta de vidrio sobre el tablero: título, acción y pista. · Glass card over the board: title, action and hint. */
    private void card(Canvas c, String title, String action, String hint, String hint2) {
        c.drawColor(0x59000000);
        Look.drawPanel(c, 116, 110, 248, 140, 26, 0.86f, false);
        Look.text(Look.semibold, 26, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 150, 220);
        Look.text(Look.semibold, 15, Look.CREAM);
        Look.drawTextCentered(c, action, 240, 180, 220);
        Look.text(Look.medium, 12, Look.CREAM_2);
        Look.drawTextCentered(c, hint, 240, 210, 232);
        Look.drawTextCentered(c, hint2, 240, 230, 232);
    }
}

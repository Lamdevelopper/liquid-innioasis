package app.liquidy1.screens;

import android.graphics.Canvas;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Look;

/**
 * Cronómetro: centro arranca y para; ⏭ marca vuelta mientras corre; ⏮
 * pone a cero cuando está parado. Sigue contando si se sale de la pantalla.
 *
 * Stopwatch: center starts and stops; ⏭ marks a lap while running; ⏮ resets
 * when stopped. It keeps counting if you leave the screen.
 */
public final class CronometroScreen extends Screen {
    private static long startedAt, accumulated;
    private static boolean running;
    private static final List<Long> laps = new ArrayList<>();

    public CronometroScreen(LiquidActivity app) { super(app, "Cronómetro"); }

    private long elapsed() { return accumulated + (running ? SystemClock.uptimeMillis() - startedAt : 0); }

    /** Para la tarjeta de Extras: el tiempo que se ve y si corre. · For the Extras card: the time shown and whether it is running. */
    static String shown() { return fmt(accumulated + (running ? SystemClock.uptimeMillis() - startedAt : 0)); }

    static boolean isRunning() { return running; }

    @Override public void onCenter() {
        if (running) { accumulated = elapsed(); running = false; }
        else { startedAt = SystemClock.uptimeMillis(); running = true; }
        app.click.step(0);
        invalidate();
    }

    /** Menú ⋯: lo mismo que ⏭ / ⏮, para quien no lo recuerde. · ⋯ menu: the same as ⏭ / ⏮, for those who do not remember it. */
    @Override public List<MenuItem> menu() {
        List<MenuItem> m = new ArrayList<>();
        if (running) m.add(new MenuItem("Vuelta", "timer", () -> onPrevNext(1)));
        else if (elapsed() > 0) m.add(new MenuItem("Poner a cero", "repeat", () -> onPrevNext(-1)));
        return m;
    }

    @Override public boolean onPrevNext(int dir) {
        if (dir > 0 && running) { laps.add(0, elapsed()); app.click.step(0); }
        else if (dir < 0 && !running) { accumulated = 0; laps.clear(); app.click.step(0); }
        else app.click.edge();
        invalidate();
        return true;
    }

    @Override public void onWheel(int dir, int speed) { app.click.edge(); }

    private static String fmt(long ms) {
        long cs = ms / 100, s = cs / 10, m = s / 60;
        return (m < 10 ? "0" : "") + m + ":" + (s % 60 < 10 ? "0" : "") + (s % 60) + "," + (cs % 10);
    }

    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.5f);
        Look.drawPanel(c, 3, 3, 474, 354, 26, 0.58f, false);
        Look.text(Look.semibold, 15, Look.CREAM);
        c.drawText(Look.clock(), 20, 27, Look.text);
        Look.text(Look.semibold, 16, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 27, 300);
        Look.drawBattery(c, 462, 22, Look.CREAM);
        Look.text(Look.semibold, 64, Look.CREAM);
        Look.drawTextCentered(c, fmt(elapsed()), 240, 150, 440);
        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.drawTextCentered(c, running ? "Centro: parar · ⏭ vuelta" : elapsed() > 0 ? "Centro: seguir · ⏮ a cero" : "Centro: empezar", 240, 182, 440);
        for (int i = 0; i < Math.min(4, laps.size()); i++) {
            Look.text(Look.medium, 15, i == 0 ? Look.CREAM : Look.CREAM_2);
            Look.drawTextCentered(c, "Vuelta " + (laps.size() - i) + "   " + fmt(laps.get(i)), 240, 230 + i * 26, 400);
        }
        if (running && !app.isSleeping()) postInvalidateDelayed(50);
    }
}

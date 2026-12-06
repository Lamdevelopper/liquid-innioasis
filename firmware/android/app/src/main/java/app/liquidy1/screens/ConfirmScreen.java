package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;

import app.liquidy1.ui.L;
import app.liquidy1.LiquidActivity;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Look;

/**
 * Lo que no se deshace se confirma manteniendo el centro 2 s; la barra se
 * llena mientras tanto. Soltar antes o ↩ cancela.
 *
 * What cannot be undone is confirmed by holding the center for 2 s; the bar
 * fills meanwhile. Releasing earlier or ↩ cancels.
 */
public final class ConfirmScreen extends Screen {
    public static final long CONFIRM_MS = 2000;

    private final String[] lines;
    private final Runnable action;
    private long holdStart = -1;
    private boolean done;
    private final RectF barRect = new RectF();

    public ConfirmScreen(LiquidActivity app, String title, String[] lines, Runnable action) {
        super(app, title);
        this.lines = lines;
        this.action = action;
    }

    @Override public boolean onCenterDown() {
        holdStart = SystemClock.uptimeMillis();
        done = false;
        invalidate();
        return true;
    }

    @Override public void onCenterUp(long heldMs) {
        if (!done) app.toast("Mantén 2 s para confirmar");
        holdStart = -1;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.55f);
        Look.drawPanel(c, 3, 3, 474, 354, 26, 0.62f, false);
        Look.text(Look.semibold, 15, Look.CREAM);
        c.drawText(Look.clock(), 20, 27, Look.text);
        Look.text(Look.semibold, 17, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 27, 300);
        float y = 84;
        for (String l : lines) {
            Look.text(Look.medium, 16, Look.CREAM);
            y = wrap(c, l, 30, y, 420) + 14;
        }
        float k = 0;
        if (holdStart >= 0) {
            k = Math.min(1f, (SystemClock.uptimeMillis() - holdStart) / (float) CONFIRM_MS);
            if (k >= 1f && !done) {
                done = true;
                app.click.edge();
                post(action);
            } else if (!done) {
                postInvalidateOnAnimation();
            }
        }
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        RectF bar = barRect;
        bar.set(30, 290, 450, 326);
        c.drawRoundRect(bar, 18, 18, p);
        if (k > 0) {
            p.setColor(0x66FFFFFF);
            bar.set(30, 290, 30 + 420 * k, 326);
            c.drawRoundRect(bar, 18, 18, p);
        }
        Look.text(Look.medium, 13, Look.CREAM);
        Look.drawTextCentered(c, "Mantén el centro 2 s para confirmar · ↩ cancela", 240, 313, 400);
    }

    /** Texto en varias líneas; devuelve la y siguiente. · Multi-line text; returns the next y. */
    private static float wrap(Canvas c, String s, float x, float y, float w) {
        s = L.t(s);
        while (!s.isEmpty()) {
            int n = Look.text.breakText(s, true, w, null);
            if (n < s.length()) {
                int sp = s.lastIndexOf(' ', n);
                if (sp > 0) n = sp;
            }
            c.drawText(s.substring(0, n).trim(), x, y, Look.text);
            s = s.substring(n).trim();
            y += 23;
        }
        return y;
    }
}

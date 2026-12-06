package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.Collections;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.audio.Ajustes;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.L;
import app.liquidy1.ui.Look;

/**
 * Ajustar un valor de sonido con la rueda, como el volumen del iPod: el número
 * grande, una barra con su posición y una línea que explica qué hace. El cambio
 * se oye al momento sobre lo que suena. ⏮ ⏭ dan pasos finos; centro o ↩ vuelven
 * (en la pantalla, ◀ ▶: Inter no tiene ⏮ ⏭).
 *
 * Adjust a sound value with the wheel, like the iPod volume: large number, a bar
 * with its position and a line explaining what it does. The change is heard
 * immediately on what is playing. ⏮ ⏭ give fine steps; center or ↩ returns (on
 * screen, ◀ ▶: Inter has no ⏮ ⏭).
 */
public final class ValueScreen extends Screen {
    private final Ajustes.Param p;
    private final RectF r = new RectF();

    public ValueScreen(LiquidActivity app, String title, Ajustes.Param p) {
        super(app, title);
        this.p = p;
    }

    private void change(int dir, boolean fine, int speed) {
        int v = p.get();
        int n = p.stepped(v, dir, fine);
        // Girando deprisa, pasos más largos (sin saltarse el cero). · Turning fast, longer steps (without skipping zero).
        if (!fine && speed >= 3 && p.choices == null) {
            for (int i = 0; i < 3; i++) {
                int m = p.stepped(n, dir, false);
                if ((n < 0 && m > 0) || (n > 0 && m < 0)) { m = 0; }
                n = m;
            }
        }
        if (n == v) { app.click.edge(); return; }
        p.set(n);
        app.click.step(speed);
        invalidate();
    }

    @Override public void onWheel(int dir, int speed) { change(dir, false, speed); }

    @Override public boolean onPrevNext(int dir) { change(dir, true, 0); return true; }

    @Override public void onCenter() { app.nav.pop(); }

    @Override public List<MenuItem> menu() {
        return Collections.singletonList(new MenuItem("Restablecer (" + p.format(p.def) + ")", "sync", () -> {
            p.set(p.def);
            invalidate();
        }));
    }

    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.55f);
        Look.drawPanel(c, 3, 3, 474, 354, 26, 0.62f, false);
        Look.text(Look.semibold, 15, Look.CREAM);
        c.drawText(Look.clock(), 20, 27, Look.text);
        Look.text(Look.semibold, 17, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 27, 300);

        int v = p.get();
        String s = p.format(v);
        Look.text(Look.semibold, s.length() > 14 ? 28 : 40, Look.CREAM);
        Look.drawTextCentered(c, s, 240, 118, 420);
        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.drawTextCentered(c, p.label, 240, 70, 420);

        // Barra: desde el cero (o el mínimo) hasta el valor; el cero se marca. · Bar: from zero (or the minimum) to the value; zero is marked.
        Paint f = Look.fill;
        f.setShader(null);
        f.setStyle(Paint.Style.FILL);
        float x0 = 50, x1 = 430, y = 168;
        f.setColor(0x33FFFFFF);
        r.set(x0, y - 4, x1, y + 4);
        c.drawRoundRect(r, 4, 4, f);
        float k = pos(v);
        float z = p.choices == null && p.min < 0 && p.max > 0 ? pos(0) : 0;
        float a = x0 + (x1 - x0) * Math.min(k, z), b = x0 + (x1 - x0) * Math.max(k, z);
        f.setColor(0xCCFCF9F5);
        r.set(a, y - 4, Math.max(a + 1, b), y + 4);
        c.drawRoundRect(r, 4, 4, f);
        if (z > 0) {
            f.setColor(0x88FCF9F5);
            float zx = x0 + (x1 - x0) * z;
            r.set(zx - 1, y - 10, zx + 1, y + 10);
            c.drawRect(r, f);
        }
        float kx = x0 + (x1 - x0) * k;
        f.setColor(0xFFFCF9F5);
        c.drawCircle(kx, y, 11, f);
        if (p.choices != null) {
            Look.text(Look.medium, 13, Look.CREAM_2);
            Look.drawTextCentered(c, (v + 1) + " de " + p.choices.length, 240, y + 30, 300);
        }

        Look.text(Look.medium, 16, Look.CREAM);
        wrap(c, L.t(p.help), 34, 228, 412);

        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.drawTextCentered(c, "Rueda: ajustar · ◀ ▶: fino · Centro: listo", 240, 338, 440);
    }

    private float pos(int v) {
        if (p.max == p.min) return 0;
        if (p.log) return (float) (Math.log(v / (double) p.min) / Math.log(p.max / (double) p.min));
        return (v - p.min) / (float) (p.max - p.min);
    }

    private static void wrap(Canvas c, String s, float x, float y, float w) {
        Paint t = Look.text;
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String test = line.length() == 0 ? word : line + " " + word;
            if (t.measureText(test) > w && line.length() > 0) {
                c.drawText(line.toString(), x, y, t);
                y += 22;
                line.setLength(0);
                line.append(word);
            } else {
                line.setLength(0);
                line.append(test);
            }
        }
        if (line.length() > 0) c.drawText(line.toString(), x, y, t);
    }
}

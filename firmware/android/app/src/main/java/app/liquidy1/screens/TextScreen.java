package app.liquidy1.screens;

import android.graphics.Canvas;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import app.liquidy1.ui.L;
import app.liquidy1.LiquidActivity;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Look;

/** Texto informativo en un panel de vidrio a lo ancho (Ayuda, Acerca de, lo que llega después). · Informational text in a full-width glass panel (Help, About, what comes next). */
public class TextScreen extends Screen {
    private final String body;
    private StaticLayout layout;

    public TextScreen(LiquidActivity app, String title, String body) {
        super(app, title);
        this.body = body;
    }

    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.45f);
        Look.drawPanel(c, 3, 3, 474, 354, 26, 0.6f, false);
        Look.text(Look.semibold, 15, Look.CREAM);
        c.drawText(Look.clock(), 20, 27, Look.text);
        Look.text(Look.semibold, 16, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 27, 300);
        Look.drawBattery(c, 462, 22, Look.CREAM);
        if (layout == null) {
            TextPaint p = new TextPaint(Look.text);
            p.setTypeface(Look.medium);
            p.setTextSize(17);
            p.setColor(Look.CREAM);
            layout = new StaticLayout(L.t(body), p, 420, Layout.Alignment.ALIGN_NORMAL, 1.25f, 0, false);
        }
        c.save();
        c.translate(30, 56);
        layout.draw(c);
        c.restore();
    }
}

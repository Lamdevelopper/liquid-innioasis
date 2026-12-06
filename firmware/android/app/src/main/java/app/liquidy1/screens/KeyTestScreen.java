package app.liquidy1.screens;

import android.graphics.Canvas;
import android.os.Environment;
import android.view.InputDevice;
import android.view.KeyEvent;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.input.KeyRouter;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Look;

/**
 * Fase 0 · Prueba de botones: muestra el código de tecla, el escáner y el
 * dispositivo de cada pulsación, y cómo la entiende Liquid Y1. Lo guarda en
 * /Liquid/keys.txt para revisarlo después. ↩ mantenido sale.
 *
 * Phase 0 · Button test: shows the key code, scancode and device of each press,
 * and how Liquid Y1 understands it. Saves it to /Liquid/keys.txt for later
 * review. Held ↩ exits.
 */
public final class KeyTestScreen extends Screen implements KeyRouter.RawSpy {
    private final List<String> log = new ArrayList<>();

    public KeyTestScreen(LiquidActivity app) {
        super(app, "Prueba de botones");
    }

    @Override public void onShown() { app.keys.setSpy(this); }

    @Override public void onHidden() { app.keys.setSpy(null); }

    @Override public boolean onBack() { return true; }        /** ↩ corto se registra, no sale · short ↩ is logged, it does not exit */

    @Override public boolean onPrevNext(int dir) { return true; }

    @Override public void onCenter() {}

    @Override public void onRaw(KeyEvent e, String meaning) {
        InputDevice d = e.getDevice();
        String line = KeyEvent.keyCodeToString(e.getKeyCode()).replace("KEYCODE_", "")
                + " · " + e.getKeyCode() + " · esc " + e.getScanCode() + " → " + meaning
                + (d != null ? " · " + d.getName() : "");
        log.add(0, line);
        while (log.size() > 9) log.remove(log.size() - 1);
        save(line);
        invalidate();
    }

    private void save(String line) {
        try {
            File dir = new File(Environment.getExternalStorageDirectory(), "Liquid");
            if (!dir.exists() && !dir.mkdirs()) return;
            FileWriter w = new FileWriter(new File(dir, "keys.txt"), true);
            w.write(System.currentTimeMillis() + " " + line + "\n");
            w.close();
        } catch (Exception ignored) {}
    }

    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.6f);
        Look.drawPanel(c, 3, 3, 474, 354, 26, 0.7f, false);
        Look.text(Look.semibold, 16, Look.CREAM);
        Look.drawTextCentered(c, title, 240, 27, 300);
        Look.text(Look.medium, 13, Look.CREAM_2);
        Look.drawTextCentered(c, "Pulsa y gira todo · mantén ↩ para salir · se guarda en /Liquid/keys.txt", 240, 50, 440);
        if (log.isEmpty()) {
            Look.text(Look.medium, 16, Look.CREAM);
            Look.drawTextCentered(c, "Esperando una tecla…", 240, 180, 400);
            return;
        }
        for (int i = 0; i < log.size(); i++) {
            Look.text(i == 0 ? Look.semibold : Look.medium, i == 0 ? 16 : 14, i == 0 ? Look.CREAM : Look.CREAM_2);
            Look.drawText(c, log.get(i), 22, 84 + i * 30, 436);
        }
    }
}

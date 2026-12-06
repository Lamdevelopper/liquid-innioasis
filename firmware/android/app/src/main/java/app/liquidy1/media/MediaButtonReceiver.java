package app.liquidy1.media;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

import app.liquidy1.Inicio;
import app.liquidy1.Prefs;
import app.liquidy1.input.KeyRouter;
import app.liquidy1.library.Library;

/**
 * ⏮ ⏭ ⏯ cuando el launcher no está delante (pantalla apagada, otra app).
 * Con el keylayout de Rockbox la rueda llega como MEDIA_PLAY/PAUSE: se
 * traduce por escáner para que girar la rueda no pause la música.
 *
 * ⏮ ⏭ ⏯ when the launcher is not in front (screen off, another app). With the
 * Rockbox keylayout the wheel arrives as MEDIA_PLAY/PAUSE: translated by
 * scancode so turning the wheel does not pause the music.
 */
public final class MediaButtonReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        KeyEvent e = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (e == null) return;
        Prefs.init(c);
        // Manda otro launcher (serie, Rockbox): sus botones son suyos. Si no,
        // ⏯ en el de serie también encendía la música de Liquid por detrás.
        //
        // Another launcher (stock, Rockbox) is in charge: its buttons are its own.
        // Otherwise, ⏯ on the stock launcher also turned Liquid's music on in the background.
        if (!"liquid".equals(Prefs.str(Inicio.KEY, "liquid"))) return;
        if (Prefs.locked()) {                     // bloqueo de teclas: tampoco con la pantalla apagada · key lock: not with the screen off either
            if (isOrderedBroadcast()) abortBroadcast();
            return;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0) return;
        Player p = Player.get(c);
        if (!Library.get().loaded) Library.get().load(c);
        int k = KeyRouter.fromKeypad(e) ? KeyRouter.classify(e) : -1;
        if (k == KeyRouter.WHEEL_UP || k == KeyRouter.WHEEL_DOWN) {
            if (isOrderedBroadcast()) abortBroadcast();
            return;
        }
        if (k == KeyRouter.PLAY) { p.toggle(); done(); return; }
        if (k == KeyRouter.PREV) { p.skip(-1); done(); return; }
        if (k == KeyRouter.NEXT) { p.skip(1); done(); return; }
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
                p.toggle(); break;
            case KeyEvent.KEYCODE_MEDIA_PLAY: p.resume(); break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: p.pause(); break;
            case KeyEvent.KEYCODE_MEDIA_NEXT: p.skip(1); break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: p.skip(-1); break;
            case KeyEvent.KEYCODE_MEDIA_STOP: p.stop(); break;
            default: return;
        }
        done();
    }

    private void done() {
        if (isOrderedBroadcast()) abortBroadcast();
    }
}

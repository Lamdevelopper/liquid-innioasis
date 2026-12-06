package app.liquidy1.nav;

import android.view.View;

import java.util.List;

import app.liquidy1.LiquidActivity;

/**
 * Una pantalla de Liquid Y1: una View propia (no Fragment) que se dibuja
 * entera en onDraw a 480 × 360. Recibe la entrada ya traducida por KeyRouter.
 *
 * A Liquid Y1 screen: its own View (not a Fragment) drawn entirely in onDraw at
 * 480 × 360. Receives input already translated by KeyRouter.
 */
public abstract class Screen extends View {
    protected final LiquidActivity app;
    public String title;

    protected Screen(LiquidActivity app, String title) {
        super(app);
        this.app = app;
        this.title = title;
        setWillNotDraw(false);
    }

    /** Un paso de la rueda: +1 abajo (horario), −1 arriba. · One wheel step: +1 down (clockwise), −1 up. */
    public void onWheel(int dir, int speed) {}

    /** Centro, pulsación corta. · Center, short press. */
    public void onCenter() {}

    /** Si devuelve true, la pantalla gestiona el centro mantenido (confirmaciones). · If it returns true, the screen handles the held center itself (confirmations). */
    public boolean onCenterDown() { return false; }

    public void onCenterUp(long heldMs) {}

    /** Menú ⋯ (centro mantenido). null: no hay menú. · ⋯ menu (held center). null: no menu. */
    public List<MenuItem> menu() { return null; }

    /** ↩ corto. false: la navegación hace pop. · Short ↩. false: navigation pops. */
    public boolean onBack() { return false; }

    /** ⏮ ⏭ cortos. false: saltan de canción. · Short ⏮ ⏭. false: they skip tracks. */
    public boolean onPrevNext(int dir) { return false; }

    /** true: ⏮ ⏭ mantenidos no adelantan ni retroceden la canción (juegos). · true: held ⏮ ⏭ do not seek the track (games). */
    public boolean ownsPrevNext() { return false; }

    /** ⏯ corto. false: pausa o reanuda la música (los juegos lo usan para pausar). · Short ⏯. false: pauses or resumes the music (games use it to pause). */
    public boolean onPlay() { return false; }

    /** Realce de la lente mientras se mantiene el centro. · Lens highlight while the center is held. */
    public void setHolding(boolean on) {}

    public void onShown() {}

    public void onHidden() {}

    public boolean isNowPlaying() { return false; }

    /** Pantalla raíz: no se sale de ella con ↩. · Root screen: ↩ does not leave it. */
    public boolean isHome() { return false; }

    public static final class MenuItem {
        public final String label, icon;
        public final Runnable run;

        public MenuItem(String label, String icon, Runnable run) {
            this.label = label;
            this.icon = icon;
            this.run = run;
        }
    }
}

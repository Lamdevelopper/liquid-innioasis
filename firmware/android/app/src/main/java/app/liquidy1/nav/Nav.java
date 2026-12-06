package app.liquidy1.nav;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

import app.liquidy1.Prefs;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.Motion;

/**
 * Pila de pantallas con ida y vuelta. Solo la pantalla de arriba está en la
 * jerarquía de vistas (más la que sale, mientras anima). Animaciones:
 * niveles 24 px en 140 ms (curva de salida), Now Playing 220 / 180 ms con
 * escala 0,96 desde el indicador (curva de cajón). Cualquier tecla llama a
 * finish(): la animación salta al estado final y nada bloquea la rueda.
 *
 * Screen stack with back and forth. Only the top screen is in the view hierarchy
 * (plus the one leaving, while it animates). Animations: levels 24 px in 140 ms
 * (exit curve), Now Playing 220 / 180 ms with 0.96 scale from the indicator
 * (drawer curve). Any key calls finish(): the animation jumps to its final state
 * and nothing blocks the wheel.
 */
public final class Nav {
    public static final int NONE = 0, PUSH = 1, POP = 2, NP_IN = 3, NP_OUT = 4, FADE = 5;

    private final FrameLayout root;
    private final ArrayList<Screen> stack = new ArrayList<>();
    /** Pila a la que vuelve la ida y vuelta (⏯ largo). · Stack the back-and-forth returns to (long ⏯). */
    public List<Screen> ret;
    private ValueAnimator anim;
    private float pivotX = 440, pivotY = 18;

    public Nav(FrameLayout root) { this.root = root; }

    /** Punto desde el que crece la siguiente transición de Now Playing (y al que vuelve). · Point from which the next Now Playing transition grows (and returns to). */
    public void origin(float x, float y) { pivotX = x; pivotY = y; }

    public Screen top() { return stack.isEmpty() ? null : stack.get(stack.size() - 1); }

    public int depth() { return stack.size(); }

    public List<Screen> snapshot() { return new ArrayList<>(stack); }

    public void push(Screen s, int how) {
        Screen old = top();
        stack.add(s);
        swap(old, s, how);
    }

    public void push(Screen s) { push(s, PUSH); }

    public boolean pop() {
        if (stack.size() <= 1) return false;
        Screen old = stack.remove(stack.size() - 1);
        // Now Playing vuelve por el mismo camino por el que entró (escala hacia su origen). · Now Playing returns the same way it came in (scales toward its origin).
        swap(old, top(), old.isNowPlaying() ? NP_OUT : POP);
        return true;
    }

    public void goHome() {
        if (stack.size() <= 1) return;
        Screen old = top();
        while (stack.size() > 1) stack.remove(stack.size() - 1);
        ret = null;
        swap(old, top(), POP);
    }

    /** Reemplaza toda la pila (vuelta de Now Playing, arranque). · Replaces the whole stack (return from Now Playing, startup). */
    public void setStack(List<Screen> screens, int how) {
        Screen old = top();
        stack.clear();
        stack.addAll(screens);
        swap(old, top(), how);
    }

    public void finish() {
        if (anim != null && anim.isRunning()) anim.end();
    }

    private void swap(final Screen old, final Screen now, int how) {
        finish();
        if (old == now) { now.invalidate(); return; }
        if (old != null) old.onHidden();
        if (now.getParent() == null) root.addView(now, 0, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        reset(now);
        now.onShown();
        if (old == null || how == NONE) {
            if (old != null) root.removeView(old);
            now.bringToFront();
            return;
        }
        // Las salidas animan la vista vieja por encima; las entradas, la nueva. · Exits animate the old view on top; entries animate the new one.
        final boolean leaving = how == POP || how == NP_OUT;
        final View moving = leaving ? old : now;
        moving.bringToFront();
        final boolean reduced = Prefs.reduced();
        final int type = reduced ? FADE : how;
        long ms = reduced ? Motion.REDUCED : how == NP_IN ? Motion.NP_IN : how == NP_OUT ? Motion.NP_OUT : how == FADE ? Motion.FADE : Motion.LEVEL;
        moving.setPivotX(pivotX);
        moving.setPivotY(pivotY);
        moving.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(ms);
        anim.setInterpolator(how == NP_IN || how == NP_OUT ? Ease.DRAWER : Ease.OUT);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float t = (Float) a.getAnimatedValue();
                float k = leaving ? 1f - t : t;                 // 1 = visible del todo · 1 = fully visible
                moving.setAlpha(k);
                if (type == PUSH || type == POP) moving.setTranslationX((1f - k) * 24f);
                if (type == NP_IN || type == NP_OUT) {
                    float sc = 0.96f + 0.04f * k;
                    moving.setScaleX(sc);
                    moving.setScaleY(sc);
                }
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                moving.setLayerType(View.LAYER_TYPE_NONE, null);
                if (old != top() && old.getParent() != null) root.removeView(old);
                reset(now);
                now.bringToFront();
            }
        });
        anim.start();
    }

    private static void reset(View v) {
        v.setAlpha(1f);
        v.setTranslationX(0);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }
}

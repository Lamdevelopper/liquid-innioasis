package app.liquidy1.screens;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.nav.Screen;
import app.liquidy1.ui.Anim;
import app.liquidy1.ui.Ease;
import app.liquidy1.ui.L;
import app.liquidy1.ui.Look;
import app.liquidy1.ui.Motion;

/**
 * Calculadora gráfica, a la manera de Desmos, con la rueda del Y1.
 *
 * Hasta cuatro funciones (cada una de un color). Cada una puede ser:
 *   · y = f(x)  (o solo f(x)): se dibuja columna a columna y admite traza;
 *   · una ecuación con x e y (x² + y² = 25, x = 3, xy = 4): curva implícita,
 *     trazada por «cuadrados que marchan» donde izquierda − derecha cambia de signo;
 *   · sin variables: se calcula (= 42).
 * Fracciones apiladas: «a/b» abre la fracción, «→» pasa al denominador y sale.
 *
 * Teclado por categorías como el de Desmos (123 · x y · f(x)); la rueda las
 * recorre de corrido y ⏭ / ⏮ saltan de una a otra.
 *
 *   Rueda: tecla · Centro: escribirla · Centro mantenido: menú según el contexto
 *   ↩: borrar (vacía: quita la función; la última vacía: salir)
 *   ⏯: traza en la función activa · en traza, ⏭ / ⏮: acercar / alejar
 *
 * Graphing calculator, in the manner of Desmos, with the Y1 wheel.
 *
 * Up to four functions (each a color). Each can be:
 *   · y = f(x)  (or just f(x)): drawn column by column and supports trace;
 *   · an equation with x and y (x² + y² = 25, x = 3, xy = 4): implicit curve,
 *     traced with «marching squares» where left − right changes sign;
 *   · no variables: it is computed (= 42).
 * Stacked fractions: «a/b» opens the fraction, «→» moves to the denominator and exits.
 *
 * Keyboard by categories like Desmos (123 · x y · f(x)); the wheel runs through
 * them in a row and ⏭ / ⏮ jump from one to another.
 *
 *   Wheel: key · Center: type it · Held center: context menu
 *   ↩: delete (empty: remove the function; last empty: exit)
 *   ⏯: trace on the active function · while tracing, ⏭ / ⏮: zoom in / out
 */
public final class GraficaScreen extends Screen {
    // --- Teclas · Keys ---------------------------------------------------------------------
    private static final String[] CATS = {"123", "x y", "f(x)"};
    /** {categoría, etiqueta en la tira, lo que se ve en la expresión, lo que lee el intérprete}. · {category, strip label, what is shown in the expression, what the parser reads}. */
    private static final String[][] KEYS = {
            {"0", "1", "1", "1"}, {"0", "2", "2", "2"}, {"0", "3", "3", "3"}, {"0", "4", "4", "4"},
            {"0", "5", "5", "5"}, {"0", "6", "6", "6"}, {"0", "7", "7", "7"}, {"0", "8", "8", "8"},
            {"0", "9", "9", "9"}, {"0", "0", "0", "0"}, {"0", ",", ",", "."}, {"0", "+", "+", "+"},
            {"0", "−", "−", "-"}, {"0", "×", "×", "*"}, {"0", "÷", "÷", "/"}, {"0", "(", "(", "("},
            {"0", ")", ")", ")"},
            {"1", "x", "x", "x"}, {"1", "y", "y", "y"}, {"1", "=", " = ", "="}, {"1", "a/b", "", "(("},
            {"1", "→", "", ")/("}, {"1", "x²", "²", "^2"}, {"1", "^", "^", "^"}, {"1", "√", "√(", "sqrt("},
            {"1", "|x|", "abs(", "abs("}, {"1", "π", "π", "pi"}, {"1", "e", "e", "e"},
            {"2", "sin", "sin(", "sin("}, {"2", "cos", "cos(", "cos("}, {"2", "tan", "tan(", "tan("},
            {"2", "asin", "asin(", "asin("}, {"2", "acos", "acos(", "acos("}, {"2", "atan", "atan(", "atan("},
            {"2", "log", "log(", "log("}, {"2", "ln", "ln(", "ln("},
    };
    private static final int K_X = 17, K_Y = 18, K_EQ = 19, K_FRAC = 20, K_NEXT = 21;
    /** Cierre de fracción: no está en la tira; «→» lo escribe cuando ya se está en el denominador. · Fraction close: not in the strip; «→» types it once in the denominator. */
    private static final int K_CLOSE = -2;

    private static final int CELL = 46, STRIP_Y = 306, STRIP_L = 88;
    private static final float STRIP_C = STRIP_L + (464 - STRIP_L) / 2f;
    private static final float GX = 12, GY = 72, GW = 456, GH = 216;
    private static final int[] COLORS = {0xFF5AD2FF, 0xFFFF6FD8, 0xFFB6F25A, 0xFFFFA24C};
    private static final int MAX_CELLS = 4;
    private static final int EMPTY = 0, VALUE = 1, EXPLICIT = 2, IMPLICIT = 3, ERROR = 4;

    /** Una función de la lista. · A function in the list. */
    private static final class Cell {
        final List<Integer> tokens = new ArrayList<>();
        int kind = EMPTY, color;
        Expr.Node node;              // EXPLICIT: f(x) · IMPLICIT: F(x, y) · VALUE: la cuenta · EXPLICIT: f(x) · IMPLICIT: F(x, y) · VALUE: the arithmetic
        String error;
        double value = Double.NaN;
        final Path path = new Path();
        final float[] ys = new float[(int) GW];
    }

    private final List<Cell> cells = new ArrayList<>();
    private int active;
    private int sel;
    private final Anim slide = new Anim(0);

    private double cx = 0, cy = 0, scale = 20.0 / GW;
    private boolean dirty = true, trace;
    private int traceX = (int) (GW / 2);

    // Rejilla de la curva implícita (cada 4 px), reutilizada. · Implicit-curve grid (every 4 px), reused.
    private static final int GRID = 4, NX = (int) (GW / GRID) + 1, NY = (int) (GH / GRID) + 1;
    private final float[] grid = new float[NX * NY];

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GraficaScreen(LiquidActivity app) {
        super(app, "Calculadora gráfica");
        String saved = Prefs.str("grafica2", null);
        if (saved == null) saved = key("sin") + "," + K_X + "," + key(")");     // la primera vez: sin(x) · the first time: sin(x)
        for (String part : saved.split(";", -1)) {
            Cell c = new Cell();
            for (String s : part.split(",")) {
                try {
                    int k = Integer.parseInt(s);
                    if ((k >= 0 && k < KEYS.length) || k == K_CLOSE) c.tokens.add(k);
                } catch (NumberFormatException ignored) {}
            }
            if (cells.size() < MAX_CELLS) cells.add(c);
        }
        if (cells.isEmpty()) cells.add(new Cell());
        for (int i = 0; i < cells.size(); i++) { cells.get(i).color = COLORS[i]; compile(cells.get(i)); }
        sel = K_X;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
    }

    private static int key(String label) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i][1].equals(label)) return i;
        return 0;
    }

    private Cell cur() { return cells.get(active); }

    // --- Expresión · Expression -----------------------------------------------------------
    private static String src(int k) { return k == K_CLOSE ? "))" : KEYS[k][3]; }

    /** Texto para el intérprete: los dígitos van juntos; lo demás, separado. · Text for the parser: digits stay together; the rest is separated. */
    private static String source(List<Integer> toks, int from, int to) {
        StringBuilder b = new StringBuilder();
        String prev = null;
        for (int i = from; i < to; i++) {
            String t = src(toks.get(i));
            boolean num = t.length() == 1 && (Character.isDigit(t.charAt(0)) || t.charAt(0) == '.');
            boolean prevNum = prev != null && prev.length() == 1 && (Character.isDigit(prev.charAt(0)) || prev.charAt(0) == '.');
            if (prev != null && !(num && prevNum)) b.append(' ');
            b.append(t);
            prev = t;
        }
        return b.toString();
    }

    private static boolean uses(List<Integer> toks, int from, int to, int k) {
        for (int i = from; i < to; i++) if (toks.get(i) == k) return true;
        return false;
    }

    /** Profundidad de fracción abierta al final: 0 fuera; 1 numerador; 2 denominador (de la más interna). · Depth of the fraction open at the end: 0 outside; 1 numerator; 2 denominator (of the innermost). */
    private static int fracState(List<Integer> toks) {
        List<Integer> stack = new ArrayList<>();
        for (int k : toks) {
            if (k == K_FRAC) stack.add(1);
            else if (k == K_NEXT && !stack.isEmpty()) stack.set(stack.size() - 1, 2);
            else if (k == K_CLOSE && !stack.isEmpty()) stack.remove(stack.size() - 1);
        }
        return stack.isEmpty() ? 0 : stack.get(stack.size() - 1);
    }

    private void compile(Cell c) {
        c.node = null;
        c.error = null;
        c.value = Double.NaN;
        dirty = true;
        List<Integer> t = c.tokens;
        if (t.isEmpty()) { c.kind = EMPTY; save(); return; }
        if (fracState(t) != 0) { c.kind = ERROR; c.error = "Completa la fracción (→)"; save(); return; }
        int eq = -1, eqs = 0;
        for (int i = 0; i < t.size(); i++) if (t.get(i) == K_EQ) { eq = i; eqs++; }
        try {
            if (eqs > 1) throw new Expr.Error("Solo un «=»");
            if (eq < 0) {
                if (uses(t, 0, t.size(), K_Y)) throw new Expr.Error("Con y, escribe una ecuación (=)");
                c.node = Expr.parse(source(t, 0, t.size()));
                c.kind = uses(t, 0, t.size(), K_X) ? EXPLICIT : VALUE;
                if (c.kind == VALUE) c.value = c.node.eval(0, 0);
            } else {
                if (eq == 0 || eq == t.size() - 1) throw new Expr.Error("Falta un lado del «=»");
                Expr.Node l = Expr.parse(source(t, 0, eq)), r = Expr.parse(source(t, eq + 1, t.size()));
                boolean ly = uses(t, 0, eq, K_Y), ry = uses(t, eq + 1, t.size(), K_Y);
                boolean lOnlyY = eq == 1 && t.get(0) == K_Y, rOnlyY = eq == t.size() - 2 && t.get(t.size() - 1) == K_Y;
                if (lOnlyY && !ry) { c.node = r; c.kind = EXPLICIT; }
                else if (rOnlyY && !ly) { c.node = l; c.kind = EXPLICIT; }
                else if (!ly && !ry && !uses(t, 0, t.size(), K_X)) throw new Expr.Error("Falta x o y");
                else { c.node = Expr.sub(l, r); c.kind = IMPLICIT; }
            }
        } catch (Expr.Error e) {
            c.kind = ERROR;
            c.error = e.getMessage();
        }
        if (c == cur() && c.kind != EXPLICIT) trace = false;
        save();
    }

    private void save() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) b.append(';');
            List<Integer> t = cells.get(i).tokens;
            for (int j = 0; j < t.size(); j++) { if (j > 0) b.append(','); b.append(t.get(j)); }
        }
        Prefs.put("grafica2", b.toString());
    }

    /** Número a la española: coma decimal, hasta 10 cifras, sin ceros de sobra. · Number in Spanish style: decimal comma, up to 10 digits, no trailing zeros. */
    static String fmt(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "—";
        if (Math.abs(v) >= 1e10 || (Math.abs(v) < 1e-6 && v != 0)) {
            return String.format(Locale.ROOT, "%.4e", v).replace('.', ',');
        }
        String s = String.format(Locale.ROOT, "%.10f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        if (s.equals("-0")) s = "0";
        return s.replace('.', ',');
    }

    private static double round4(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) || Math.abs(v) >= 1e10 ? v : Math.round(v * 1e4) / 1e4;
    }

    /** Texto plano de una función (para el menú): las fracciones, en línea. · Plain text of a function (for the menu): fractions inline. */
    private static String plain(List<Integer> toks) {
        StringBuilder b = new StringBuilder();
        for (int k : toks) b.append(k == K_FRAC ? "(" : k == K_NEXT ? ")/(" : k == K_CLOSE ? ")" : KEYS[k][2]);
        String s = b.toString().trim();
        return s.length() > 18 ? s.substring(0, 17) + "…" : s;
    }

    // --- Entrada · Input ------------------------------------------------------------------
    @Override public void onWheel(int dir, int speed) {
        if (trace) {
            int step = speed >= 3 ? 8 : 2;
            int n = traceX + dir * step;
            int lo = 40, hi = (int) GW - 40;        // cerca del borde, la vista sigue al cursor · near the edge, the view follows the cursor
            if (n < lo || n > hi) {
                int keep = Math.max(lo, Math.min(hi, n));
                cx += (n - keep) * scale;
                n = keep;
                dirty = true;
            }
            traceX = n;
            follow();
            app.click.step(speed);
            invalidate();
            return;
        }
        moveKey(dir, speed);
    }

    private void moveKey(int dir, int speed) {
        int n = KEYS.length;
        float from = slide.get();
        sel = (sel + dir + n) % n;
        if (speed >= 3 || Prefs.reduced()) slide.snap(0);
        else { slide.snap(from + dir); slide.to(0, Motion.LENS, Ease.OUT); }
        app.click.step(speed);
        invalidate();
    }

    @Override public void onCenter() {
        if (trace) { trace = false; app.click.step(0); invalidate(); return; }
        Cell c = cur();
        if (c.tokens.size() >= 80) { app.click.edge(); return; }
        int k = sel;
        if (k == K_NEXT) {                           // «→»: al denominador, o fuera de la fracción · «→»: to the denominator, or out of the fraction
            int st = fracState(c.tokens);
            if (st == 0) { app.click.edge(); app.toast("«→» sirve dentro de una fracción"); return; }
            k = st == 1 ? K_NEXT : K_CLOSE;
        }
        c.tokens.add(k);
        compile(c);
        app.click.step(0);
        invalidate();
    }

    @Override public boolean onBack() {
        if (trace) { trace = false; invalidate(); return true; }
        Cell c = cur();
        if (!c.tokens.isEmpty()) {
            c.tokens.remove(c.tokens.size() - 1);
            compile(c);
            app.click.step(0);
            invalidate();
            return true;
        }
        if (cells.size() > 1) { removeCell(); return true; }
        return false;
    }

    /** ⏭ / ⏮: escribiendo, saltan de categoría; en traza, acercan y alejan. · ⏭ / ⏮: while typing, jump category; while tracing, zoom in and out. */
    @Override public boolean onPrevNext(int dir) {
        if (trace) { zoom(dir > 0, cx + (traceX - GW / 2) * scale); return true; }
        int cat = Integer.parseInt(KEYS[sel][0]);
        int target = ((cat + dir) % CATS.length + CATS.length) % CATS.length;
        for (int i = 0; i < KEYS.length; i++) {
            if (Integer.parseInt(KEYS[i][0]) == target) { sel = i; break; }
        }
        slide.snap(0);
        app.click.step(0);
        invalidate();
        return true;
    }

    private void zoom(boolean in, double focus) {
        double k = in ? 1 / 1.5 : 1.5;
        if ((in && scale < 1e-5) || (!in && scale > 1e4)) { app.click.edge(); return; }
        cx = focus + (cx - focus) * k;
        scale *= k;
        dirty = true;
        app.click.step(0);
        app.toast(in ? "Más cerca" : "Más lejos");
        invalidate();
    }

    @Override public boolean onPlay() {
        if (cur().kind != EXPLICIT) return false;    // sin curva, ⏯ sigue siendo la música · with no curve, ⏯ is still the music
        trace = !trace;
        if (trace) { traceX = (int) (GW / 2); follow(); }
        app.click.step(0);
        invalidate();
        return true;
    }

    /** El punto de la traza siempre a la vista: la vista sube o baja lo justo. · The trace point always visible: the view moves up or down just enough. */
    private void follow() {
        Cell c = cur();
        if (c.kind != EXPLICIT) return;
        double x = cx + (traceX - GW / 2) * scale, y = c.node.eval(x, 0);
        if (Double.isNaN(y) || Double.isInfinite(y)) return;
        double py = GH / 2 - (y - cy) / scale;
        float top = 48, bottom = GH - 22;
        if (py < top) { cy = y - (GH / 2 - top) * scale; dirty = true; }
        else if (py > bottom) { cy = y - (GH / 2 - bottom) * scale; dirty = true; }
    }

    private void newCell() {
        Cell c = new Cell();
        cells.add(c);
        for (int i = 0; i < cells.size(); i++) cells.get(i).color = COLORS[i];
        active = cells.size() - 1;
        trace = false;
        compile(c);
        app.toast("Función " + (active + 1));
        invalidate();
    }

    private void removeCell() {
        cells.remove(active);
        for (int i = 0; i < cells.size(); i++) cells.get(i).color = COLORS[i];
        active = Math.max(0, active - 1);
        trace = false;
        dirty = true;
        save();
        app.click.step(0);
        app.toast("Función quitada");
        invalidate();
    }

    private boolean viewMoved() { return cx != 0 || cy != 0 || Math.abs(scale - 20.0 / GW) > 1e-12; }

    /** Menú del centro mantenido: solo lo que tiene sentido ahora. · Held-center menu: only what makes sense now. */
    @Override public List<MenuItem> menu() {
        List<MenuItem> m = new ArrayList<>();
        if (trace) {
            m.add(new MenuItem("Centrar en este punto", "flow", () -> {
                Cell c = cur();
                double x = cx + (traceX - GW / 2) * scale, y = c.node.eval(x, 0);
                cx = x;
                if (!Double.isNaN(y) && !Double.isInfinite(y)) cy = y;
                traceX = (int) (GW / 2);
                dirty = true;
                invalidate();
            }));
            m.add(new MenuItem("Acercar aquí", "search", () -> zoom(true, cx + (traceX - GW / 2) * scale)));
            m.add(new MenuItem("Alejar", "search", () -> zoom(false, cx + (traceX - GW / 2) * scale)));
            for (int i = 0; i < cells.size(); i++) {
                if (i == active || cells.get(i).kind != EXPLICIT) continue;
                final int to = i;
                m.add(new MenuItem("Seguir la función " + (i + 1) + " · " + plain(cells.get(i).tokens), "wave",
                        () -> { active = to; follow(); invalidate(); }));
            }
            m.add(new MenuItem("Salir de la traza", "stop", () -> { trace = false; invalidate(); }));
            return m;
        }
        if (!cur().tokens.isEmpty() && cells.size() < MAX_CELLS) m.add(new MenuItem("Nueva función", "up", this::newCell));
        for (int i = 0; i < cells.size(); i++) {
            if (i == active) continue;
            final int to = i;
            String what = cells.get(i).tokens.isEmpty() ? "vacía" : plain(cells.get(i).tokens);
            m.add(new MenuItem("Ir a la función " + (i + 1) + " · " + what, "list", () -> { active = to; invalidate(); }));
        }
        if (cur().kind == EXPLICIT) m.add(new MenuItem("Ver traza", "play", () -> { onPlay(); }));
        if (viewMoved()) m.add(new MenuItem("Centrar la vista", "flow", () -> {
            cx = cy = 0;
            scale = 20.0 / GW;
            dirty = true;
            invalidate();
        }));
        if (cells.size() > 1) m.add(new MenuItem("Borrar esta función", "stop", this::removeCell));
        boolean any = false;
        for (Cell c : cells) any |= !c.tokens.isEmpty();
        if (any) m.add(new MenuItem("Borrar todo", "sync", () -> {
            cells.clear();
            cells.add(new Cell());
            cells.get(0).color = COLORS[0];
            active = 0;
            trace = false;
            compile(cells.get(0));
            invalidate();
        }));
        return m;
    }

    // --- Curvas · Curves ------------------------------------------------------------------
    private void sample() {
        dirty = false;
        for (Cell c : cells) {
            c.path.reset();
            if (c.kind == EXPLICIT) sampleExplicit(c);
            else if (c.kind == IMPLICIT) sampleImplicit(c);
        }
    }

    private void sampleExplicit(Cell c) {
        boolean pen = false;
        float last = 0;
        for (int px = 0; px < GW; px++) {
            double x = cx + (px - GW / 2) * scale;
            double y = c.node.eval(x, 0);
            float py = (float) (GH / 2 - (y - cy) / scale);
            c.ys[px] = Double.isNaN(y) || Double.isInfinite(y) ? Float.NaN : py;
            if (Float.isNaN(c.ys[px]) || Math.abs(py) > 1e5) { pen = false; continue; }
            float cl = Math.max(-GH, Math.min(GH * 2, py));
            if (pen && Math.abs(cl - last) > GH * 1.5) pen = false;   // asíntota: se corta · asymptote: cut
            if (pen) c.path.lineTo(GX + px, GY + cl); else c.path.moveTo(GX + px, GY + cl);
            pen = true;
            last = cl;
        }
    }

    /** Cuadrados que marchan sobre una rejilla de 4 px: segmentos donde F cambia de signo. · Marching squares on a 4 px grid: segments where F changes sign. */
    private void sampleImplicit(Cell c) {
        for (int j = 0; j < NY; j++) {
            double y = cy + (GH / 2 - j * GRID) * scale;
            for (int i = 0; i < NX; i++) {
                double x = cx + (i * GRID - GW / 2) * scale;
                double v = c.node.eval(x, y);
                grid[j * NX + i] = Double.isNaN(v) || Double.isInfinite(v) ? Float.NaN : (float) v;
            }
        }
        for (int j = 0; j < NY - 1; j++) {
            for (int i = 0; i < NX - 1; i++) {
                float a = grid[j * NX + i], b = grid[j * NX + i + 1];
                float d = grid[(j + 1) * NX + i], e = grid[(j + 1) * NX + i + 1];
                if (Float.isNaN(a) || Float.isNaN(b) || Float.isNaN(d) || Float.isNaN(e)) continue;
                int code = (a > 0 ? 1 : 0) | (b > 0 ? 2 : 0) | (e > 0 ? 4 : 0) | (d > 0 ? 8 : 0);
                if (code == 0 || code == 15) continue;
                float x0 = GX + i * GRID, y0 = GY + j * GRID;
                // Puntos de corte en los cuatro lados (arriba, derecha, abajo, izquierda). · Intersection points on the four sides (top, right, bottom, left).
                float tx = x0 + GRID * frac(a, b), ty = y0;
                float rx = x0 + GRID, ry = y0 + GRID * frac(b, e);
                float bx = x0 + GRID * frac(d, e), by = y0 + GRID;
                float lx = x0, ly = y0 + GRID * frac(a, d);
                switch (code) {
                    case 1: case 14: seg(c, tx, ty, lx, ly); break;
                    case 2: case 13: seg(c, tx, ty, rx, ry); break;
                    case 3: case 12: seg(c, lx, ly, rx, ry); break;
                    case 4: case 11: seg(c, rx, ry, bx, by); break;
                    case 6: case 9: seg(c, tx, ty, bx, by); break;
                    case 7: case 8: seg(c, lx, ly, bx, by); break;
                    case 5: seg(c, tx, ty, lx, ly); seg(c, rx, ry, bx, by); break;
                    case 10: seg(c, tx, ty, rx, ry); seg(c, lx, ly, bx, by); break;
                    default: break;
                }
            }
        }
    }

    private static float frac(float p, float q) {
        float t = p / (p - q);
        return t < 0 ? 0 : t > 1 ? 1 : t;
    }

    private static void seg(Cell c, float x1, float y1, float x2, float y2) {
        c.path.moveTo(x1, y1);
        c.path.lineTo(x2, y2);
    }

    private double gridStep() {
        double raw = 34 * scale, p = Math.pow(10, Math.floor(Math.log10(raw)));
        for (double m : new double[]{1, 2, 5, 10}) if (m * p >= raw) return m * p;
        return 10 * p;
    }

    // --- Dibujo · Drawing ------------------------------------------------------------------
    @Override protected void onDraw(Canvas c) {
        Look.drawWallpaper(c, 0.55f);
        drawExpression(c);
        Look.drawPanel(c, GX, GY, (int) GW, (int) GH, 22, 0.78f, false);
        boolean anyCurve = false;
        for (Cell cell : cells) anyCurve |= cell.kind == EXPLICIT || cell.kind == IMPLICIT;
        if (anyCurve) drawGraph(c);
        else drawValue(c);
        drawStrip(c);
        if (slide.running()) postInvalidateOnAnimation();
    }

    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    /**
     * La función activa con fracciones apiladas (numerador arriba, raya,
     * denominador abajo). Si no cabe, se desplaza para que se vea el final.
     *
     * The active function with stacked fractions (numerator above, bar,
     * denominator below). If it does not fit, it shifts so the end is visible.
     */
    private void drawExpression(Canvas c) {
        Cell cell = cur();
        Look.drawPanel(c, GX, 10, (int) GW, 52, 22, 0.62f, false);
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(cell.color);
        c.drawCircle(GX + 18, 36, 5, p);
        boolean hasEq = uses(cell.tokens, 0, cell.tokens.size(), K_EQ);
        float x0 = GX + 30;
        if (!hasEq) {
            Look.text(Look.medium, 16, Look.CREAM_2);
            c.drawText("y =", x0, 42, Look.text);
            x0 += 34;
        }
        // Lado derecho: error, valor o «⏯ traza», y la posición en la lista. · Right side: error, value or «⏯ traza», and the position in the list.
        String side = cell.kind == ERROR ? cell.error : cell.kind == VALUE ? "= " + fmt(cell.value)
                : cell.kind == EXPLICIT ? L.t("⏯ traza") : cell.kind == IMPLICIT ? L.t("ecuación") : "";
        if (cells.size() > 1) side = side + (side.isEmpty() ? "" : "  ·  ") + (active + 1) + "/" + cells.size();
        Look.text(Look.medium, 13, cell.kind == ERROR ? 0xFFFF8A80 : Look.CREAM_2);
        float sideW = Look.text.measureText(side);
        Look.text.setTextAlign(Paint.Align.RIGHT);
        c.drawText(side, GX + GW - 16, 41, Look.text);
        Look.text.setTextAlign(Paint.Align.LEFT);
        float max = GX + GW - 24 - sideW - x0;
        float total = layout(null, cell.tokens, 0, 0);
        c.save();
        c.clipRect(x0, 12, x0 + max, 60);
        float shift = Math.max(0, total - max + 6);
        float end = layout(c, cell.tokens, x0 - shift, 0);
        // Cursor al final, a la altura de donde se escribe (numerador, denominador o línea). · Cursor at the end, at the height where you type (numerator, denominator or line).
        int st = fracState(cell.tokens);
        p.setColor(cell.color);
        if (st == 0) c.drawRect(end + 2, 24, end + 4, 48, p);
        else if (st == 1) c.drawRect(cursorX + 1, 16, cursorX + 3, 32, p);
        else c.drawRect(cursorX + 1, 38, cursorX + 3, 54, p);
        c.restore();
    }

    private float cursorX;

    /**
     * Mide (canvas null) o dibuja la expresión desde x; devuelve el x final.
     * Fracción de nivel 0: apilada con letra de 14; las anidadas, en línea.
     *
     * Measures (canvas null) or draws the expression from x; returns the final x.
     * Level-0 fraction: stacked with 14 pt text; nested ones inline.
     */
    private float layout(Canvas c, List<Integer> toks, float x, int ignored) {
        ink.setTypeface(Look.semibold);
        int i = 0, n = toks.size();
        while (i < n) {
            int k = toks.get(i);
            if (k == K_FRAC) {
                // Junta numerador y denominador (con anidadas en línea). · Joins numerator and denominator (with nested ones inline).
                StringBuilder num = new StringBuilder(), den = new StringBuilder();
                int depth = 0, part = 1;
                i++;
                for (; i < n; i++) {
                    int t = toks.get(i);
                    if (t == K_FRAC) { depth++; (part == 1 ? num : den).append('('); continue; }
                    if (t == K_NEXT && depth == 0) { part = 2; continue; }
                    if (t == K_NEXT) { (part == 1 ? num : den).append(")/("); continue; }
                    if (t == K_CLOSE && depth == 0) { i++; part = 3; break; }
                    if (t == K_CLOSE) { depth--; (part == 1 ? num : den).append(')'); continue; }
                    (part == 1 ? num : den).append(KEYS[t][2]);
                }
                ink.setTextSize(14);
                float nw = ink.measureText(num.toString()), dw = ink.measureText(den.toString());
                float w = Math.max(Math.max(nw, dw), 10) + 8;
                if (c != null) {
                    ink.setColor(Look.CREAM);
                    c.drawText(num.toString(), x + (w - nw) / 2, 30, ink);
                    c.drawText(den.toString(), x + (w - dw) / 2, 52, ink);
                    Look.fill.setColor(Look.CREAM_2);
                    c.drawRect(x + 2, 35, x + w - 2, 36.5f, Look.fill);
                }
                // Si la fracción sigue abierta, el cursor va tras su parte en curso. · If the fraction is still open, the cursor goes after its current part.
                if (part != 3) cursorX = part == 1 ? x + (w + nw) / 2 : x + (w + dw) / 2;
                x += w + 2;
                continue;
            }
            String s = k == K_CLOSE ? ")" : k == K_NEXT ? ")/(" : KEYS[k][2];
            ink.setTextSize(20);                 // «²» ya es un superíndice: mismo tamaño y línea · «²» is already a superscript: same size and line
            if (c != null) {
                ink.setColor(Look.CREAM);
                c.drawText(s, x, 43, ink);
            }
            x += ink.measureText(s);
            i++;
        }
        return x;
    }

    private void drawValue(Canvas c) {
        Cell cell = cur();
        Look.text(Look.semibold, 44, Look.CREAM);
        String big = cell.kind == VALUE ? "= " + fmt(cell.value) : cell.kind == ERROR ? "…" : "";
        Look.drawTextCentered(c, big, 240, GY + GH / 2 + 10, GW - 40);
        Look.text(Look.medium, 13, Look.CREAM_2);
        String hint = cell.kind == EMPTY ? "Escribe con la rueda y el centro · con x (o x e y) se dibuja"
                : cell.kind == ERROR ? "Revisa la expresión" : "Añade x para verla como gráfica";
        Look.drawTextCentered(c, hint, 240, GY + GH / 2 + 42, GW - 40);
    }

    private void drawGraph(Canvas c) {
        if (dirty) sample();
        c.save();
        c.clipRect(GX + 2, GY + 2, GX + GW - 2, GY + GH - 2);
        double step = gridStep();
        line.setStrokeWidth(1);
        line.setColor(0x14FFFFFF);
        double x0 = cx - GW / 2 * scale, y0 = cy - GH / 2 * scale;
        for (double gx = Math.ceil(x0 / step) * step; gx < x0 + GW * scale; gx += step) {
            float px = (float) (GX + (gx - x0) / scale);
            c.drawLine(px, GY, px, GY + GH, line);
        }
        for (double gy = Math.ceil(y0 / step) * step; gy < y0 + GH * scale; gy += step) {
            float py = (float) (GY + GH / 2 - (gy - cy) / scale);
            c.drawLine(GX, py, GX + GW, py, line);
        }
        line.setColor(0x59FFFFFF);
        float ax = (float) (GX + GW / 2 - cx / scale), ay = (float) (GY + GH / 2 + cy / scale);
        c.drawLine(GX, ay, GX + GW, ay, line);
        c.drawLine(ax, GY, ax, GY + GH, line);
        Look.text(Look.medium, 10, Look.CREAM_2);
        Look.text.setTextAlign(Paint.Align.CENTER);
        float ly = Math.max(GY + 12, Math.min(GY + GH - 4, ay + 13));
        for (double gx = Math.ceil(x0 / step) * step; gx < x0 + GW * scale; gx += step) {
            if (Math.abs(gx) < step / 2) continue;
            c.drawText(fmt(gx), (float) (GX + (gx - x0) / scale), ly, Look.text);
        }
        Look.text.setTextAlign(Paint.Align.LEFT);
        float lx = Math.max(GX + 6, Math.min(GX + GW - 44, ax + 5));
        for (double gy = Math.ceil(y0 / step) * step; gy < y0 + GH * scale; gy += step) {
            if (Math.abs(gy) < step / 2) continue;
            float py = (float) (GY + GH / 2 - (gy - cy) / scale);
            if (py < GY + 12 || py > GY + GH - 6) continue;
            c.drawText(fmt(gy), lx, py - 3, Look.text);
        }
        // Curvas: las otras, finas; la activa encima, con halo. · Curves: the others thin; the active one on top, with a halo.
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            if (i == active || (cell.kind != EXPLICIT && cell.kind != IMPLICIT)) continue;
            line.setStrokeWidth(2f);
            line.setColor(cell.color & 0xCCFFFFFF);
            c.drawPath(cell.path, line);
        }
        Cell a = cur();
        if (a.kind == EXPLICIT || a.kind == IMPLICIT) {
            line.setStrokeWidth(7);
            line.setColor(a.color & 0x40FFFFFF);
            c.drawPath(a.path, line);
            line.setStrokeWidth(2.5f);
            line.setColor(a.color);
            c.drawPath(a.path, line);
        }
        c.restore();
        if (trace && a.kind == EXPLICIT) drawTrace(c, a);
    }

    private void drawTrace(Canvas c, Cell cell) {
        float px = GX + traceX;
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        c.drawRect(px - 0.5f, GY + 4, px + 0.5f, GY + GH - 4, p);
        double x = cx + (traceX - GW / 2) * scale, y = cell.node.eval(x, 0);
        float py = cell.ys[traceX];
        if (!Float.isNaN(py) && py > 0 && py < GH) {
            p.setColor(cell.color & 0x66FFFFFF);
            c.drawCircle(px, GY + py, 9, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(px, GY + py, 4.5f, p);
        }
        String label = "x = " + fmt(round4(x)) + "    y = " + fmt(round4(y));
        Look.text(Look.semibold, 13, Look.CREAM);
        float w = Look.text.measureText(label) + 28;
        float lx = Math.max(GX + 8, Math.min(GX + GW - 8 - w, px - w / 2));
        Look.drawPanel(c, lx, GY + 8, (int) w, 26, 13, 0.75f, false);
        c.drawText(label, lx + 14, GY + 26, Look.text);
    }

    /**
     * Teclado por categorías: a la izquierda las pestañas (la actual,
     * resaltada); a la derecha la tira, con la tecla elegida bajo la lente.
     *
     * Category keyboard: tabs on the left (the current one highlighted); on the
     * right the strip, with the chosen key under the lens.
     */
    private void drawStrip(Canvas c) {
        Look.drawPanel(c, 8, STRIP_Y - 10, 464, 58, 26, 0.6f, false);
        int cat = Integer.parseInt(KEYS[sel][0]);
        for (int t = 0; t < CATS.length; t++) {
            boolean on = t == cat;
            Look.text(on ? Look.semibold : Look.medium, on ? 13 : 11, on ? Look.CREAM : 0x73FCF9F5);
            Look.drawTextCentered(c, CATS[t], 48, STRIP_Y + 8 + t * 15, 70);
        }
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x26FFFFFF);
        c.drawRect(STRIP_L - 4, STRIP_Y - 2, STRIP_L - 3, STRIP_Y + 40, p);
        Look.drawLens(c, STRIP_C - 26, STRIP_Y - 2, 52, false, false);
        int n = KEYS.length;
        float off = slide.get() * CELL;
        c.save();
        c.clipRect(STRIP_L, STRIP_Y - 10, 464, STRIP_Y + 48);
        for (int k = -5; k <= 5; k++) {
            int i = ((sel + k) % n + n) % n;
            float x = STRIP_C + k * CELL + off;
            float d = Math.abs(x - STRIP_C) / (CELL * 4.5f);
            int a = (int) (255 * Math.max(0.15f, 1f - d));
            String lbl = KEYS[i][1];
            boolean otherCat = !KEYS[i][0].equals(KEYS[sel][0]);
            if (otherCat) a = a * 2 / 5;                 // otra categoría: más tenue · another category: dimmer
            Look.text(k == 0 ? Look.semibold : Look.medium, lbl.length() > 2 ? 14 : 19, (a << 24) | 0xFCF9F5);
            Look.drawTextCentered(c, lbl, x, STRIP_Y + 27, CELL - 2);
        }
        c.restore();
    }
}

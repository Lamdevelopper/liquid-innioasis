package app.liquidy1.screens;

/**
 * Expresiones de la calculadora gráfica: se compilan una vez a un árbol y se
 * evalúan miles de veces (una por columna de la gráfica) sin crear objetos.
 *
 * Gramática (descendente recursiva, con multiplicación implícita: 2x, 3(x+1), 2sin(x)):
 *   suma    := prod (('+' | '-') prod)*
 *   prod    := unario (('*' | '/' | implícita) unario)*
 *   unario  := '-' unario | potencia
 *   potencia:= átomo ('^' unario)?          (a la derecha: 2^3^2 = 2^9)
 *   átomo   := número | x | y | pi | e | función '(' suma ')' | '(' suma ')'
 * Funciones: sin cos tan asin acos atan sqrt log (base 10) ln abs.
 * Con y se dibujan ecuaciones implícitas: x² + y² = 25 se evalúa como
 * F(x, y) = izquierda − derecha y se traza donde F cambia de signo.
 * Ángulos en radianes. Lo que no tiene sentido da NaN (se corta la curva).
 *
 * Graphing calculator expressions: compiled once into a tree and evaluated
 * thousands of times (once per graph column) without allocating.
 *
 * Grammar (recursive descent, with implicit multiplication: 2x, 3(x+1), 2sin(x)):
 *   sum     := product (('+' | '-') product)*
 *   product := unary (('*' | '/' | implicit) unary)*
 *   unary   := '-' unary | power
 *   power   := atom ('^' unary)?          (right-associative: 2^3^2 = 2^9)
 *   atom    := number | x | y | pi | e | function '(' sum ')' | '(' sum ')'
 * Functions: sin cos tan asin acos atan sqrt log (base 10) ln abs.
 * With y, implicit equations are drawn: x² + y² = 25 is evaluated as
 * F(x, y) = left − right and traced where F changes sign.
 * Angles in radians. Anything meaningless yields NaN (the curve is cut).
 */
public final class Expr {
    private Expr() {}

    /** Error de escritura, con el mensaje para la pantalla. · Typing error, with the message for the screen. */
    public static final class Error extends Exception {
        Error(String m) { super(m); }
    }

    public abstract static class Node {
        public abstract double eval(double x, double y);

        public final double eval(double x) { return eval(x, 0); }
    }

    /** a − b: el lado izquierdo menos el derecho de una ecuación. · a − b: the left side minus the right side of an equation. */
    public static Node sub(Node a, Node b) { return new Bin('-', a, b); }

    private static final class Num extends Node {
        final double v;
        Num(double v) { this.v = v; }
        @Override public double eval(double x, double y) { return v; }
    }

    private static final class VarX extends Node {
        @Override public double eval(double x, double y) { return x; }
    }

    private static final class VarY extends Node {
        @Override public double eval(double x, double y) { return y; }
    }

    private static final class Neg extends Node {
        final Node a;
        Neg(Node a) { this.a = a; }
        @Override public double eval(double x, double y) { return -a.eval(x, y); }
    }

    private static final class Bin extends Node {
        final char op;
        final Node a, b;
        Bin(char op, Node a, Node b) { this.op = op; this.a = a; this.b = b; }
        @Override public double eval(double x, double y) {
            double l = a.eval(x, y), r = b.eval(x, y);
            switch (op) {
                case '+': return l + r;
                case '-': return l - r;
                case '*': return l * r;
                case '/': return r == 0 ? Double.NaN : l / r;
                default: return Math.pow(l, r);
            }
        }
    }

    private static final class Fn extends Node {
        final int f;
        final Node a;
        Fn(int f, Node a) { this.f = f; this.a = a; }
        @Override public double eval(double x, double y) {
            double v = a.eval(x, y);
            switch (f) {
                case 0: return Math.sin(v);
                case 1: return Math.cos(v);
                case 2: return Math.tan(v);
                case 3: return Math.asin(v);
                case 4: return Math.acos(v);
                case 5: return Math.atan(v);
                case 6: return Math.sqrt(v);
                case 7: return Math.log10(v);
                case 8: return Math.log(v);
                default: return Math.abs(v);
            }
        }
    }

    private static final String[] FNS = {"sin", "cos", "tan", "asin", "acos", "atan", "sqrt", "log", "ln", "abs"};

    /** Compila; usa x como variable. · Compiles; uses x as the variable. */
    public static Node parse(String s) throws Error {
        P p = new P(s);
        Node n = p.sum();
        p.ws();
        if (p.i < p.s.length()) throw new Error(p.s.charAt(p.i) == ')' ? "Sobra un «)»" : "No se entiende");
        return n;
    }

    /** ¿Usa x? (para decidir si se dibuja o solo se calcula). · Does it use x? (to decide whether to draw it or only compute it). */
    public static boolean usesX(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) != 'x') continue;
            boolean letterBefore = i > 0 && Character.isLetter(s.charAt(i - 1));
            boolean letterAfter = i + 1 < s.length() && Character.isLetter(s.charAt(i + 1));
            if (!letterBefore && !letterAfter) return true;
        }
        return false;
    }

    private static final class P {
        final String s;
        int i;

        P(String s) { this.s = s; }

        void ws() { while (i < s.length() && s.charAt(i) == ' ') i++; }

        boolean eat(char c) {
            ws();
            if (i < s.length() && s.charAt(i) == c) { i++; return true; }
            return false;
        }

        Node sum() throws Error {
            Node n = prod();
            while (true) {
                if (eat('+')) n = new Bin('+', n, prod());
                else if (eat('-')) n = new Bin('-', n, prod());
                else return n;
            }
        }

        Node prod() throws Error {
            Node n = unary();
            while (true) {
                if (eat('*')) n = new Bin('*', n, unary());
                else if (eat('/')) n = new Bin('/', n, unary());
                else if (startsAtom()) n = new Bin('*', n, unary());   // 2x, 3(x+1), 2sin(x) · 2x, 3(x+1), 2sin(x)
                else return n;
            }
        }

        boolean startsAtom() {
            ws();
            if (i >= s.length()) return false;
            char c = s.charAt(i);
            return Character.isDigit(c) || c == '.' || c == '(' || Character.isLetter(c);
        }

        Node unary() throws Error {
            if (eat('-')) return new Neg(unary());
            if (eat('+')) return unary();
            Node base = atom();
            if (eat('^')) return new Bin('^', base, unary());
            return base;
        }

        Node atom() throws Error {
            ws();
            if (i >= s.length()) throw new Error("Falta un número");
            char c = s.charAt(i);
            if (Character.isDigit(c) || c == '.') {
                int j = i;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
                try { return new Num(Double.parseDouble(s.substring(j, i))); }
                catch (NumberFormatException e) { throw new Error("Número mal escrito"); }
            }
            if (c == '(') {
                i++;
                Node n = sum();
                if (!eat(')')) throw new Error("Falta un «)»");
                return n;
            }
            if (Character.isLetter(c)) {
                int j = i;
                while (i < s.length() && Character.isLetter(s.charAt(i))) i++;
                String w = s.substring(j, i);
                if (w.equals("x")) return new VarX();
                if (w.equals("y")) return new VarY();
                if (w.equals("pi")) return new Num(Math.PI);
                if (w.equals("e")) return new Num(Math.E);
                for (int f = 0; f < FNS.length; f++) {
                    if (FNS[f].equals(w)) {
                        if (!eat('(')) throw new Error("Falta «(» tras " + w);
                        Node a = sum();
                        if (!eat(')')) throw new Error("Falta un «)»");
                        return new Fn(f, a);
                    }
                }
                throw new Error("No conozco «" + w + "»");
            }
            throw new Error(c == ')' ? "Paréntesis vacío" : "Falta un número");
        }
    }
}

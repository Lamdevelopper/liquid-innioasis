package app.liquidy1.books;

import java.io.ByteArrayOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Inflater;

/**
 * PDF, solo el texto: Android 4.2 no trae PdfRenderer. Lee la tabla xref (o el
 * flujo xref de PDF 1.5, con flujos de objetos), recorre el árbol de páginas y,
 * de cada página, interpreta los operadores de texto (Tj, TJ, ', ", Td, Tm, T*)
 * con la codificación de cada fuente (ToUnicode, WinAnsi o Differences).
 * El texto se reflua: las líneas de un párrafo se unen y un salto mayor que el
 * interlineado abre párrafo nuevo. Las imágenes se omiten. Se lee del archivo
 * por partes (RandomAccessFile), nunca entero: los hay de cientos de MB.
 *
 * PDF, text only: Android 4.2 has no PdfRenderer. It reads the xref table (or the
 * PDF 1.5 xref stream, with object streams), walks the page tree and, for each
 * page, interprets the text operators (Tj, TJ, ', ", Td, Tm, T*) with each font's
 * encoding (ToUnicode, WinAnsi or Differences). The text is reflowed: lines in a
 * paragraph are joined and a gap larger than the line spacing opens a new
 * paragraph. Images are skipped. The file is read in parts (RandomAccessFile),
 * never whole: some are hundreds of MB.
 */
final class Pdf extends Book {
    private final RandomAccessFile f;
    private final long len;
    private final HashMap<Integer, Long> offsets = new HashMap<>();
    /** Objetos dentro de flujos de objetos: número → {flujo, índice}. · Objects inside object streams: number → {stream, index}. */
    private final HashMap<Integer, int[]> inStream = new HashMap<>();
    private final List<Map<String, Object>> pages = new ArrayList<>();
    private final List<Map<String, Object>> pageRes = new ArrayList<>();
    private final HashMap<Integer, Font> fonts = new HashMap<>();
    private Map<String, Object> trailer;

    Pdf(String path) throws Exception {
        super(path);
        f = new RandomAccessFile(path, "r");
        len = f.length();
        readXref();
        Object root = resolve(trailer.get("Root"));
        if (!(root instanceof Map)) throw new IllegalStateException("PDF sin catálogo");
        Object info = resolve(trailer.get("Info"));
        if (info instanceof Map) {
            Object t = resolve(((Map<?, ?>) info).get("Title"));
            if (t instanceof Str) {
                String s = ((Str) t).text().trim();
                if (s.length() > 2 && !s.toLowerCase().startsWith("microsoft")) title = s;
            }
        }
        walkPages(resolve(((Map<?, ?>) root).get("Pages")), null, 0);
        if (pages.isEmpty()) throw new IllegalStateException("PDF sin páginas");
    }

    @Override public int count() { return pages.size(); }

    @Override public String unitName() { return "Página"; }

    @Override public String label(int i) { return "Página " + (i + 1); }

    @Override public void close() { try { f.close(); } catch (Exception ignored) {} }

    // --- Estructura · Structure -----------------------------------------------------------
    private void readXref() throws Exception {
        int tail = (int) Math.min(len, 2048);
        byte[] b = readAt(len - tail, tail);
        String s = new String(b, "ISO-8859-1");
        int k = s.lastIndexOf("startxref");
        if (k < 0) throw new IllegalStateException("PDF sin startxref");
        Lexer lx = new Lexer(b, k + 9);
        long at = ((Number) lx.next()).longValue();
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        while (at > 0 && at < len && seen.add(at)) {
            Map<String, Object> tr = readXrefAt(at);
            if (trailer == null) trailer = tr;
            Object stm = tr.get("XRefStm");
            if (stm instanceof Number) readXrefAt(((Number) stm).longValue());
            Object prev = tr.get("Prev");
            at = prev instanceof Number ? ((Number) prev).longValue() : -1;
        }
        if (trailer == null) throw new IllegalStateException("PDF sin trailer");
    }

    /** Una sección xref (tabla clásica o flujo); lo ya visto (más nuevo) se conserva. · One xref section (classic table or stream); what was already seen (newer) is kept. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> readXrefAt(long at) throws Exception {
        byte[] head = readAt(at, (int) Math.min(len - at, 64));
        if (new String(head, "ISO-8859-1").startsWith("xref")) {
            int size = 1 << 16;
            while (true) {
                byte[] b = readAt(at, (int) Math.min(len - at, size));
                try {
                    Lexer lx = new Lexer(b, 4);
                    while (true) {
                        Object o = lx.next();
                        if (o instanceof Op && ((Op) o).name.equals("trailer")) return (Map<String, Object>) lx.next();
                        int start = ((Number) o).intValue();
                        int cnt = ((Number) lx.next()).intValue();
                        for (int i = 0; i < cnt; i++) {
                            long off = ((Number) lx.next()).longValue();
                            lx.next();                                   // generación · generation
                            Op type = (Op) lx.next();
                            int num = start + i;
                            if (type.name.equals("n") && !offsets.containsKey(num) && !inStream.containsKey(num)) offsets.put(num, off);
                        }
                    }
                } catch (Eof e) {
                    if (b.length >= len - at) throw new IllegalStateException("xref cortada");
                    size *= 4;
                }
            }
        }
        // Flujo xref (PDF 1.5). · Xref stream (PDF 1.5).
        Obj o = parseObjAt(at);
        Map<String, Object> d = (Map<String, Object>) o.value;
        byte[] data = streamData(o);
        List<Object> w = (List<Object>) d.get("W");
        int w0 = ((Number) w.get(0)).intValue(), w1 = ((Number) w.get(1)).intValue(), w2 = ((Number) w.get(2)).intValue();
        int row = w0 + w1 + w2;
        List<Object> index = (List<Object>) d.get("Index");
        if (index == null) { index = new ArrayList<>(); index.add(0.0); index.add(d.get("Size")); }
        int p = 0;
        for (int s = 0; s + 1 < index.size(); s += 2) {
            int start = ((Number) index.get(s)).intValue(), cnt = ((Number) index.get(s + 1)).intValue();
            for (int i = 0; i < cnt && p + row <= data.length; i++, p += row) {
                long type = w0 == 0 ? 1 : num(data, p, w0);
                long a = num(data, p + w0, w1), c = num(data, p + w0 + w1, w2);
                int n = start + i;
                if (offsets.containsKey(n) || inStream.containsKey(n)) continue;
                if (type == 1) offsets.put(n, a);
                else if (type == 2) inStream.put(n, new int[]{(int) a, (int) c});
            }
        }
        return d;
    }

    private static long num(byte[] b, int at, int w) {
        long v = 0;
        for (int i = 0; i < w; i++) v = v << 8 | (b[at + i] & 0xff);
        return v;
    }

    @SuppressWarnings("unchecked")
    private void walkPages(Object node, Object res, int depth) throws Exception {
        if (!(node instanceof Map) || depth > 32) return;
        Map<String, Object> d = (Map<String, Object>) node;
        Object r = d.get("Resources");
        if (r != null) res = r;
        Object kids = resolve(d.get("Kids"));
        if (kids instanceof List) {
            for (Object k : (List<Object>) kids) walkPages(resolve(k), res, depth + 1);
        } else {
            pages.add(d);
            pageRes.add(res instanceof Map || res instanceof Ref ? toMap(resolve(res)) : null);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Object o) { return o instanceof Map ? (Map<String, Object>) o : null; }

    // --- Objetos · Objects ------------------------------------------------------------------
    static final class Ref { final int num; Ref(int n) { num = n; } }
    static final class Op { final String name; Op(String n) { name = n; } }
    static final class Name { final String name; Name(String n) { name = n; } }
    static final class Str {
        final byte[] b;
        Str(byte[] b) { this.b = b; }
        String text() {
            if (b.length >= 2 && (b[0] & 0xff) == 0xFE && (b[1] & 0xff) == 0xFF) return new String(b, 2, b.length - 2, Charset.forName("UTF-16BE"));
            return new String(b, Charset.forName("ISO-8859-1"));
        }
    }
    static final class Obj { Object value; long streamAt = -1; byte[] inline; }
    static final class Eof extends RuntimeException {
        @Override public synchronized Throwable fillInStackTrace() { return this; }   // se lanza a menudo: sin pila · thrown often: no stack trace
    }

    private final HashMap<Integer, Object> cache = new HashMap<>();

    Object resolve(Object o) throws Exception {
        for (int i = 0; i < 8 && o instanceof Ref; i++) o = get(((Ref) o).num);
        return o;
    }

    private Object get(int num) throws Exception {
        if (cache.containsKey(num)) return cache.get(num);
        Obj o = obj(num);
        Object v = o == null ? null : o.value;
        // Los flujos no se guardan (pueden ser enormes); los diccionarios sí. · Streams are not cached (they can be huge); dictionaries are.
        if (o != null && o.streamAt < 0 && o.inline == null) { if (cache.size() > 4000) cache.clear(); cache.put(num, v); }
        return v;
    }

    private Obj obj(int num) throws Exception {
        Long off = offsets.get(num);
        if (off != null) return parseObjAt(off);
        int[] s = inStream.get(num);
        if (s == null) return null;
        Obj stm = obj(s[0]);
        if (stm == null) return null;
        Map<?, ?> d = (Map<?, ?>) stm.value;
        byte[] data = streamData(stm);
        int n = ((Number) d.get("N")).intValue(), first = ((Number) d.get("First")).intValue();
        Lexer lx = new Lexer(data, 0);
        int at = -1;
        for (int i = 0; i < n; i++) {
            int on = ((Number) lx.next()).intValue(), oo = ((Number) lx.next()).intValue();
            if (on == num) { at = first + oo; break; }
        }
        if (at < 0) return null;
        Obj o = new Obj();
        o.value = new Lexer(data, at).value();
        return o;
    }

    /** «n g obj … endobj» en el archivo; para un flujo, recuerda dónde empiezan sus datos. · «n g obj … endobj» in the file; for a stream, it remembers where its data starts. */
    private Obj parseObjAt(long at) throws Exception {
        int size = 4096;
        while (true) {
            byte[] b = readAt(at, (int) Math.min(len - at, size));
            try {
                Lexer lx = new Lexer(b, 0);
                lx.next(); lx.next();
                Object kw = lx.next();
                if (!(kw instanceof Op) || !((Op) kw).name.equals("obj")) throw new IllegalStateException("objeto roto en " + at);
                Obj o = new Obj();
                o.value = lx.value();
                int save = lx.i;
                Object nx = lx.next();
                if (nx instanceof Op && ((Op) nx).name.equals("stream")) {
                    int p = lx.i;
                    if (p < b.length && b[p] == '\r') p++;
                    if (p < b.length && b[p] == '\n') p++;
                    o.streamAt = at + p;
                } else {
                    lx.i = save;
                }
                return o;
            } catch (Eof e) {
                if (b.length >= len - at) throw new IllegalStateException("objeto cortado");
                size *= 8;
            }
        }
    }

    /** Datos de un flujo, ya descomprimidos (Flate, con predictor PNG). null si el filtro no se sabe. · Stream data, already decompressed (Flate, with PNG predictor). null if the filter is unknown. */
    @SuppressWarnings("unchecked")
    private byte[] streamData(Obj o) throws Exception {
        if (o.inline != null) return o.inline;
        Map<String, Object> d = (Map<String, Object>) o.value;
        Object l = resolve(d.get("Length"));
        int length = l instanceof Number ? ((Number) l).intValue() : 0;
        if (length <= 0 || o.streamAt + length > len) {
            // Longitud mal puesta: hasta «endstream». · Wrong length: read up to «endstream».
            length = findEndstream(o.streamAt);
        }
        byte[] raw = readAt(o.streamAt, length);
        Object filter = resolve(d.get("Filter"));
        Object parms = resolve(d.get("DecodeParms"));
        List<Object> filters = new ArrayList<>();
        if (filter instanceof List) filters.addAll((List<Object>) filter); else if (filter != null) filters.add(filter);
        for (int i = 0; i < filters.size(); i++) {
            String name = filters.get(i) instanceof Name ? ((Name) filters.get(i)).name : "";
            Object p = parms instanceof List ? resolve(((List<Object>) parms).get(i)) : parms;
            if (name.equals("FlateDecode") || name.equals("Fl")) raw = predictor(inflate(raw), toMap(p));
            else return null;
        }
        return raw;
    }

    private int findEndstream(long from) throws Exception {
        int size = 1 << 16;
        while (true) {
            byte[] b = readAt(from, (int) Math.min(len - from, size));
            String s = new String(b, "ISO-8859-1");
            int k = s.indexOf("endstream");
            if (k >= 0) return k;
            if (b.length >= len - from) return b.length;
            size *= 4;
        }
    }

    private static byte[] inflate(byte[] in) {
        Inflater inf = new Inflater();
        inf.setInput(in);
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length * 3);
        byte[] buf = new byte[16384];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0) { if (inf.needsInput() || inf.needsDictionary()) break; }
                out.write(buf, 0, n);
            }
        } catch (java.util.zip.DataFormatException ignored) {
            // Flujo dañado: lo que se pudo. · Damaged stream: whatever could be read.
        } finally {
            inf.end();
        }
        return out.toByteArray();
    }

    private static byte[] predictor(byte[] b, Map<String, Object> p) {
        if (p == null) return b;
        Object pr = p.get("Predictor");
        int pred = pr instanceof Number ? ((Number) pr).intValue() : 1;
        if (pred < 10) return b;
        Object c = p.get("Columns");
        int cols = c instanceof Number ? ((Number) c).intValue() : 1;
        Object co = p.get("Colors"), bp = p.get("BitsPerComponent");
        int bpp = Math.max(1, ((co instanceof Number ? ((Number) co).intValue() : 1) * (bp instanceof Number ? ((Number) bp).intValue() : 8) + 7) / 8);
        int row = (cols * (bpp * 8) + 7) / 8;
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length);
        byte[] prev = new byte[row], cur = new byte[row];
        for (int at = 0; at + row < b.length + 1 && at < b.length; at += row + 1) {
            int type = b[at] & 0xff;
            int n = Math.min(row, b.length - at - 1);
            for (int i = 0; i < n; i++) {
                int x = b[at + 1 + i] & 0xff, a = i >= bpp ? cur[i - bpp] & 0xff : 0, up = prev[i] & 0xff, ul = i >= bpp ? prev[i - bpp] & 0xff : 0;
                switch (type) {
                    case 1: x += a; break;
                    case 2: x += up; break;
                    case 3: x += (a + up) / 2; break;
                    case 4: { int pp = a + up - ul, pa = Math.abs(pp - a), pb = Math.abs(pp - up), pc = Math.abs(pp - ul);
                        x += pa <= pb && pa <= pc ? a : pb <= pc ? up : ul; break; }
                    default: break;
                }
                cur[i] = (byte) x;
            }
            out.write(cur, 0, n);
            byte[] t = prev; prev = cur; cur = t;
        }
        return out.toByteArray();
    }

    private byte[] readAt(long at, int n) throws Exception {
        byte[] b = new byte[Math.max(0, n)];
        f.seek(at);
        f.readFully(b);
        return b;
    }

    // --- Léxico · Lexer --------------------------------------------------------------------
    static final class Lexer {
        final byte[] b;
        int i;

        Lexer(byte[] b, int i) { this.b = b; this.i = i; }

        private int peek() { if (i >= b.length) throw new Eof(); return b[i] & 0xff; }

        boolean atEnd() { skipWs(); return i >= b.length; }

        private static boolean ws(int c) { return c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32; }

        private static boolean delim(int c) { return c == '(' || c == ')' || c == '<' || c == '>' || c == '[' || c == ']' || c == '{' || c == '}' || c == '/' || c == '%'; }

        void skipWs() {
            while (i < b.length) {
                int c = b[i] & 0xff;
                if (ws(c)) { i++; continue; }
                if (c == '%') { while (i < b.length && b[i] != '\n' && b[i] != '\r') i++; continue; }
                break;
            }
        }

        /** Un valor completo: con «n g R» como referencia. · A complete value: with «n g R» as a reference. */
        Object value() {
            Object o = next();
            if (o instanceof Number) {
                int save = i;
                try {
                    Object g = next();
                    if (g instanceof Number) {
                        Object r = next();
                        if (r instanceof Op && ((Op) r).name.equals("R")) return new Ref(((Number) o).intValue());
                    }
                } catch (Eof ignored) {}
                i = save;
            }
            return o;
        }

        /** Siguiente símbolo: número, nombre, cadena, lista, diccionario u operador. · Next token: number, name, string, list, dictionary or operator. */
        Object next() {
            skipWs();
            int c = peek();
            if (c == '/') {
                i++;
                StringBuilder s = new StringBuilder();
                while (i < b.length && !ws(b[i] & 0xff) && !delim(b[i] & 0xff)) {
                    int ch = b[i] & 0xff;
                    if (ch == '#' && i + 2 < b.length) { s.append((char) Integer.parseInt(new String(b, i + 1, 2, Charset.forName("ISO-8859-1")), 16)); i += 3; continue; }
                    s.append((char) ch);
                    i++;
                }
                return new Name(s.toString());
            }
            if (c == '(') return new Str(literal());
            if (c == '<') {
                if (i + 1 < b.length && b[i + 1] == '<') {
                    i += 2;
                    HashMap<String, Object> d = new HashMap<>();
                    while (true) {
                        skipWs();
                        if (peek() == '>') { i += 2; return d; }
                        Object k = next();
                        if (!(k instanceof Name)) continue;
                        d.put(((Name) k).name, value());
                    }
                }
                i++;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int hi = -1;
                while (peek() != '>') {
                    int h = Character.digit(b[i++] & 0xff, 16);
                    if (h < 0) continue;
                    if (hi < 0) hi = h; else { out.write(hi << 4 | h); hi = -1; }
                }
                i++;
                if (hi >= 0) out.write(hi << 4);
                return new Str(out.toByteArray());
            }
            if (c == '[') {
                i++;
                List<Object> l = new ArrayList<>();
                while (true) {
                    skipWs();
                    if (peek() == ']') { i++; return l; }
                    l.add(value());
                }
            }
            if (c == ']' || c == '>' || c == ')' || c == '{' || c == '}') { i++; return new Op(String.valueOf((char) c)); }
            if (c == '+' || c == '-' || c == '.' || (c >= '0' && c <= '9')) {
                int s = i;
                i++;
                while (i < b.length) {
                    int d = b[i] & 0xff;
                    if ((d >= '0' && d <= '9') || d == '.') i++; else break;
                }
                String t = new String(b, s, i - s, Charset.forName("ISO-8859-1"));
                try { return Double.parseDouble(t); } catch (NumberFormatException e) { return 0.0; }
            }
            int s = i;
            while (i < b.length && !ws(b[i] & 0xff) && !delim(b[i] & 0xff)) i++;
            if (i == s) { i++; return new Op(String.valueOf((char) c)); }
            String w = new String(b, s, i - s, Charset.forName("ISO-8859-1"));
            if (w.equals("true")) return Boolean.TRUE;
            if (w.equals("false")) return Boolean.FALSE;
            if (w.equals("null")) return null;
            return new Op(w);
        }

        private byte[] literal() {
            i++;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int depth = 1;
            while (true) {
                int c = peek();
                i++;
                if (c == '(') depth++;
                else if (c == ')') { if (--depth == 0) break; }
                else if (c == '\\') {
                    int e = peek();
                    i++;
                    switch (e) {
                        case 'n': out.write('\n'); continue;
                        case 'r': out.write('\r'); continue;
                        case 't': out.write('\t'); continue;
                        case 'b': out.write('\b'); continue;
                        case 'f': out.write('\f'); continue;
                        case '\r': if (i < b.length && b[i] == '\n') i++; continue;
                        case '\n': continue;
                        default:
                            if (e >= '0' && e <= '7') {
                                int v = e - '0';
                                for (int k = 0; k < 2 && i < b.length && b[i] >= '0' && b[i] <= '7'; k++) v = v * 8 + (b[i++] - '0');
                                out.write(v);
                            } else {
                                out.write(e);
                            }
                            continue;
                    }
                }
                out.write(c);
            }
            return out.toByteArray();
        }

        /** Tras «ID» de una imagen en línea: salta los datos hasta «EI». · After an inline image's «ID»: skips the data up to «EI». */
        void skipInlineImage() {
            i++;
            while (i + 2 < b.length) {
                if (b[i] == 'E' && b[i + 1] == 'I' && ws(b[i - 1] & 0xff) && (i + 2 >= b.length || ws(b[i + 2] & 0xff))) { i += 2; return; }
                i++;
            }
            i = b.length;
        }
    }

    // --- Fuentes · Fonts --------------------------------------------------------------------
    static final class Font {
        int bytes = 1;
        final HashMap<Integer, String> map = new HashMap<>();
        final HashMap<Integer, Double> widths = new HashMap<>();
        double dw = 500;          // ancho por omisión (milésimas del cuerpo) · default width (thousandths of the size)
        boolean noMap;            // Type0 sin ToUnicode: no se puede saber qué letras son · Type0 without ToUnicode: the letters cannot be known

        int code(byte[] s, int k) { return bytes == 2 ? (s[k] & 0xff) << 8 | (s[k + 1] & 0xff) : s[k] & 0xff; }

        String text(int code) {
            String u = map.get(code);
            if (u != null) return u;
            return !noMap && bytes == 1 ? String.valueOf(WIN.charAt(code & 0xff)) : "";
        }

        double width(int code) {
            Double w = widths.get(code);
            return w != null ? w : dw;
        }
    }

    /** WinAnsiEncoding (cp1252); lo que no hay, espacio. · WinAnsiEncoding (cp1252); missing characters become spaces. */
    private static final String WIN;
    static {
        StringBuilder s = new StringBuilder();
        for (int c = 0; c < 256; c++) s.append(c < 32 ? ' ' : (char) c);
        String hi = "€ ‚ƒ„…†‡ˆ‰Š‹Œ Ž  ‘’“”•–—˜™š›œ žŸ";
        for (int k = 0; k < 32; k++) s.setCharAt(0x80 + k, hi.charAt(k));
        WIN = s.toString();
    }

    private static final HashMap<String, String> GLYPHS = new HashMap<>();
    static {
        String[] g = {"space", " ", "quoteright", "’", "quoteleft", "‘", "quotedblleft", "“", "quotedblright", "”",
                "endash", "–", "emdash", "—", "bullet", "•", "fi", "fi", "fl", "fl", "ff", "ff", "ffi", "ffi", "ffl", "ffl",
                "hyphen", "-", "period", ".", "comma", ",", "colon", ":", "semicolon", ";", "exclam", "!", "question", "?",
                "parenleft", "(", "parenright", ")", "quotesingle", "'", "quotedbl", "\"", "ellipsis", "…", "degree", "°",
                "aacute", "á", "eacute", "é", "iacute", "í", "oacute", "ó", "uacute", "ú", "ntilde", "ñ", "Ntilde", "Ñ",
                "Aacute", "Á", "Eacute", "É", "Iacute", "Í", "Oacute", "Ó", "Uacute", "Ú", "udieresis", "ü", "exclamdown", "¡",
                "questiondown", "¿", "zero", "0", "one", "1", "two", "2", "three", "3", "four", "4", "five", "5", "six", "6",
                "seven", "7", "eight", "8", "nine", "9", "slash", "/", "ampersand", "&", "percent", "%", "plus", "+", "equal", "="};
        for (int k = 0; k + 1 < g.length; k += 2) GLYPHS.put(g[k], g[k + 1]);
    }

    @SuppressWarnings("unchecked")
    private Font font(Object ref) throws Exception {
        int key = ref instanceof Ref ? ((Ref) ref).num : System.identityHashCode(ref);
        Font cached = fonts.get(key);
        if (cached != null) return cached;
        Font ft = new Font();
        fonts.put(key, ft);
        Map<String, Object> d = toMap(resolve(ref));
        if (d == null) return ft;
        Object sub = d.get("Subtype");
        boolean type0 = sub instanceof Name && ((Name) sub).name.equals("Type0");
        if (type0) ft.bytes = 2;
        Object tu = resolve(d.get("ToUnicode"));
        if (tu != null && d.get("ToUnicode") instanceof Ref) {
            Obj o = obj(((Ref) d.get("ToUnicode")).num);
            byte[] data = o != null ? streamData(o) : null;
            if (data != null) readCMap(ft, data);
        } else if (type0) {
            ft.noMap = true;
        }
        if (type0) {
            ft.bytes = 2;                      // Identity-H: dos bytes por letra, diga lo que diga la CMap · Identity-H: two bytes per letter, whatever the CMap says
            ft.dw = 1000;
            Object desc = resolve(d.get("DescendantFonts"));
            Map<String, Object> cid = desc instanceof List && !((List<Object>) desc).isEmpty() ? toMap(resolve(((List<Object>) desc).get(0))) : null;
            if (cid != null) {
                Object dw = resolve(cid.get("DW"));
                if (dw instanceof Number) ft.dw = ((Number) dw).doubleValue();
                Object w = resolve(cid.get("W"));
                if (w instanceof List) {
                    List<Object> l = (List<Object>) w;
                    for (int k = 0; k < l.size(); ) {
                        Object a = resolve(l.get(k)), b = k + 1 < l.size() ? resolve(l.get(k + 1)) : null;
                        if (!(a instanceof Number)) { k++; continue; }
                        int c0 = ((Number) a).intValue();
                        if (b instanceof List) {
                            List<Object> ws = (List<Object>) b;
                            for (int j = 0; j < ws.size(); j++) if (ws.get(j) instanceof Number) ft.widths.put(c0 + j, ((Number) ws.get(j)).doubleValue());
                            k += 2;
                        } else if (b instanceof Number && k + 2 < l.size() && resolve(l.get(k + 2)) instanceof Number) {
                            int c1 = ((Number) b).intValue();
                            double wv = ((Number) resolve(l.get(k + 2))).doubleValue();
                            for (int c = c0; c <= c1 && c - c0 < 65536; c++) ft.widths.put(c, wv);
                            k += 3;
                        } else {
                            k++;
                        }
                    }
                }
            }
        } else {
            Object fc = resolve(d.get("FirstChar")), ws = resolve(d.get("Widths"));
            if (fc instanceof Number && ws instanceof List) {
                int c0 = ((Number) fc).intValue();
                List<Object> l = (List<Object>) ws;
                for (int j = 0; j < l.size(); j++) { Object x = resolve(l.get(j)); if (x instanceof Number) ft.widths.put(c0 + j, ((Number) x).doubleValue()); }
            }
            Object enc = resolve(d.get("Encoding"));
            if (enc instanceof Map) {
                Object diff = resolve(((Map<String, Object>) enc).get("Differences"));
                if (diff instanceof List) {
                    int code = 0;
                    for (Object x : (List<Object>) diff) {
                        if (x instanceof Number) code = ((Number) x).intValue();
                        else if (x instanceof Name) {
                            if (!ft.map.containsKey(code)) {
                                String u = glyph(((Name) x).name);
                                if (u != null) ft.map.put(code, u);
                            }
                            code++;
                        }
                    }
                }
            }
        }
        return ft;
    }

    private static String glyph(String n) {
        String u = GLYPHS.get(n);
        if (u != null) return u;
        if (n.length() == 1) return n;
        if (n.startsWith("uni") && n.length() >= 7) {
            try { return String.valueOf((char) Integer.parseInt(n.substring(3, 7), 16)); } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    private static void readCMap(Font ft, byte[] data) {
        Lexer lx = new Lexer(data, 0);
        List<Object> ops = new ArrayList<>();
        try {
            while (!lx.atEnd()) {
                Object o = lx.next();
                if (!(o instanceof Op)) { ops.add(o); continue; }
                String op = ((Op) o).name;
                if (op.equals("endcodespacerange") && ops.size() >= 1 && ops.get(0) instanceof Str) {
                    ft.bytes = Math.max(1, Math.min(2, ((Str) ops.get(0)).b.length));
                } else if (op.equals("endbfchar")) {
                    for (int k = 0; k + 1 < ops.size(); k += 2) {
                        if (ops.get(k) instanceof Str && ops.get(k + 1) instanceof Str) ft.map.put(code(((Str) ops.get(k)).b), utf16(((Str) ops.get(k + 1)).b));
                    }
                } else if (op.equals("endbfrange")) {
                    for (int k = 0; k + 2 < ops.size(); k += 3) {
                        if (!(ops.get(k) instanceof Str) || !(ops.get(k + 1) instanceof Str)) continue;
                        int lo = code(((Str) ops.get(k)).b), hi = code(((Str) ops.get(k + 1)).b);
                        Object dst = ops.get(k + 2);
                        if (hi - lo > 65535 || hi < lo) continue;
                        if (dst instanceof Str) {
                            byte[] base = ((Str) dst).b;
                            String u = utf16(base);
                            if (u.isEmpty()) continue;
                            char last = u.charAt(u.length() - 1);
                            String pre = u.substring(0, u.length() - 1);
                            for (int c = lo; c <= hi; c++) ft.map.put(c, pre + (char) (last + (c - lo)));
                        } else if (dst instanceof List) {
                            List<?> l = (List<?>) dst;
                            for (int c = lo; c <= hi && c - lo < l.size(); c++) if (l.get(c - lo) instanceof Str) ft.map.put(c, utf16(((Str) l.get(c - lo)).b));
                        }
                    }
                }
                if (op.startsWith("begin") || op.startsWith("end") || op.equals("def") || op.equals("findresource")
                        || op.equals("begincmap") || op.equals("usecmap")) ops.clear();
            }
        } catch (RuntimeException ignored) {
            // CMap rota: lo leído hasta ahí. · Broken CMap: whatever was read up to there.
        }
    }

    private static int code(byte[] b) {
        int v = 0;
        for (byte x : b) v = v << 8 | (x & 0xff);
        return v;
    }

    private static String utf16(byte[] b) {
        if (b.length == 1) return String.valueOf((char) (b[0] & 0xff));
        return new String(b, 0, b.length & ~1, Charset.forName("UTF-16BE"));
    }

    // --- Texto de una página · Text of a page ----------------------------------------------
    /** Matriz afín de PDF [a b c d e f]. · PDF affine matrix [a b c d e f]. */
    static final class M {
        double a = 1, b, c, d = 1, e, f;
        M() {}
        M(double a, double b, double c, double d, double e, double f) { this.a = a; this.b = b; this.c = c; this.d = d; this.e = e; this.f = f; }
        M copy() { return new M(a, b, c, d, e, f); }
        /** this × o (primero this, luego o). · this × o (first this, then o). */
        M times(M o) {
            return new M(a * o.a + b * o.c, a * o.b + b * o.d, c * o.a + d * o.c, c * o.b + d * o.d,
                    e * o.a + f * o.c + o.e, e * o.b + f * o.d + o.f);
        }
        double scale() { return Math.sqrt(Math.abs(a * d - b * c)); }
        double[] array() { return new double[]{a, b, c, d, e, f}; }
    }

    /**
     * Un trazado: segmentos {0, x, y} mover, {1, x, y} línea, {2, x1, y1, x2, y2, x3, y3}
     * curva y {3} cerrar, en el espacio de usuario (la matriz va aparte).
     *
     * A path: segments {0, x, y} move, {1, x, y} line, {2, x1, y1, x2, y2, x3, y3}
     * curve and {3} close, in user space (the matrix is separate).
     */
    static final class PPath {
        final ArrayList<double[]> seg = new ArrayList<>();
        double cx, cy;
        boolean isEmpty() { return seg.isEmpty(); }
    }

    /** Quien dibuja una página (en Android: un Canvas). m lleva del espacio de usuario a la página (y hacia arriba). · Whoever draws a page (in Android: a Canvas). m maps user space to the page (y up). */
    interface Painter {
        void fill(double[] m, PPath p, int argb, boolean evenOdd);
        void stroke(double[] m, PPath p, int argb, double width);
        /** Imagen ARGB de w × h; m lleva el cuadrado unidad a la página (como en PDF). · ARGB image of w × h; m maps the unit square to the page (as in PDF). */
        void image(double[] m, int[] argb, int w, int h);
        /** Recorte (con save y restore, como q y Q). · Clip (with save and restore, like q and Q). */
        void clip(double[] m, PPath p, boolean evenOdd);
        void save();
        void restore();
    }

    /** Origen, ancho y alto de la página (MediaBox). · Page origin, width and height (MediaBox). */
    double[] pageSize(int i) throws Exception {
        Object mb = null;
        Map<String, Object> d = pages.get(i);
        for (int k = 0; k < 32 && d != null && mb == null; k++) { mb = resolve(d.get("MediaBox")); d = toMap(resolve(d.get("Parent"))); }
        if (mb instanceof List && ((List<?>) mb).size() == 4) {
            List<?> l = (List<?>) mb;
            double x0 = ((Number) l.get(0)).doubleValue(), y0 = ((Number) l.get(1)).doubleValue();
            return new double[]{x0, y0, ((Number) l.get(2)).doubleValue() - x0, ((Number) l.get(3)).doubleValue() - y0};
        }
        return new double[]{0, 0, 612, 792};
    }

    /** Cuántas imágenes dibuja la página (para decidir entre texto e imagen). · How many images the page draws (to decide between text and image). */
    int imageCount(int i) throws Exception {
        byte[] content = contents(pages.get(i).get("Contents"));
        if (content == null) return 0;
        Walk w = new Walk(null, null, 1);
        run(content, pageRes.get(i), w, 0, new G());
        return w.images;
    }

    /** Dibuja rellenos e imágenes de la página; scale = píxeles por punto, para reducir las imágenes. · Draws the page's fills and images; scale = pixels per point, to downscale images. */
    void paint(int i, Painter p, double scale) throws Exception {
        byte[] content = contents(pages.get(i).get("Contents"));
        if (content == null) return;
        run(content, pageRes.get(i), new Walk(null, p, scale), 0, new G());
    }

    @Override public CharSequence load(int i) throws Exception {
        StringBuilder out = new StringBuilder();
        byte[] content = contents(pages.get(i).get("Contents"));
        if (content != null) run(content, pageRes.get(i), new Walk(out, null, 1), 0, new G());
        return clean(out.toString());
    }

    static String clean(String s) {
        s = s.replace("\uFB00", "ff").replace("\uFB01", "fi").replace("\uFB02", "fl").replace("\uFB03", "ffi")
                .replace("\uFB04", "ffl").replace("\uFB05", "st").replace("\uFB06", "st").replace("\u00AD", "");
        // Zona privada U+E000: en algunas fuentes es la ligadura «Th» (delante de minúscula); si no, un guion.
        // Ligaduras de fuentes de Adobe en la zona privada (sin ToUnicode útil): ft, tt, Th.
        //
        // Private-use area U+E000: in some fonts it is the «Th» ligature (before a lowercase letter); otherwise, a dash.
        // Adobe font ligatures in the private-use area (without useful ToUnicode): ft, tt, Th.
        s = s.replace("\uE001", "ft").replace("\uE002", "tt").replace("\uE003", "Th");
        s = s.replaceAll("\uE000(?=\\p{Ll})", "Th").replace("\uE000", "\u2014");
        return s.replaceAll("[ \\t\\x0B\\f\\r]+", " ").replaceAll(" *\n *", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    @SuppressWarnings("unchecked")
    private byte[] contents(Object c) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Object r = c instanceof Ref ? c : resolve(c);
        List<Object> list = new ArrayList<>();
        if (r instanceof List) list.addAll((List<Object>) r); else if (r != null) list.add(r);
        for (int k = 0; k < list.size() && k < 4096; k++) {
            Object x = list.get(k);
            if (!(x instanceof Ref)) continue;
            Obj o = obj(((Ref) x).num);
            if (o == null) continue;
            if (o.streamAt < 0) { if (o.value instanceof List) list.addAll((List<Object>) o.value); continue; }
            byte[] d = streamData(o);
            if (d != null) { out.write(d); out.write('\n'); }
        }
        return out.size() == 0 ? null : out.toByteArray();
    }

    /**
     * Un recorrido de la página. Con out, reflúe el texto: compara dónde empieza
     * cada trozo con dónde acabó el anterior, en el espacio de la página.
     * Con painter, dibuja rellenos e imágenes.
     *
     * One page walk. With out, it reflows text: compares where each chunk starts
     * with where the previous one ended, in page space. With painter, it draws
     * fills and images.
     */
    private static final class Walk {
        final StringBuilder out;
        final Painter painter;
        final double scale;
        int images;
        double lastX = Double.NaN, lastY, lastSize, gap;

        Walk(StringBuilder out, Painter painter, double scale) { this.out = out; this.painter = painter; this.scale = scale; }

        /** Antes de un trozo de texto que empieza en (x, y) de la página, con cuerpo size. · Before a text chunk starting at (x, y) on the page, with font size size. */
        void at(double x, double y, double size) {
            if (Double.isNaN(lastX)) return;
            double sz = Math.max(1, (size + lastSize) * 0.5);
            double dy = lastY - y;
            if (Math.abs(dy) < sz * 0.45) {
                if (x - lastX > sz * 0.25) space();
                else if (x < lastX - sz * 4) lineBreak();         // vuelve atrás a la misma altura: otra columna · jumps back at the same height: another column
            } else {
                double step = Math.abs(dy);
                if (dy > 0 && (gap == 0 || step < gap)) gap = step;
                if (dy < 0 || step > Math.max(gap * 1.5, sz * 1.8)) paragraph(); else lineBreak();
            }
        }

        void after(double x, double y, double size) { lastX = x; lastY = y; lastSize = size; }

        void space() {
            int n = out.length();
            if (n > 0 && out.charAt(n - 1) != ' ' && out.charAt(n - 1) != '\n') out.append(' ');
        }

        /** Fin de línea dentro de un párrafo: palabra cortada con guion se une. · End of line within a paragraph: a hyphenated word is joined. */
        void lineBreak() {
            int n = out.length();
            if (n > 1 && out.charAt(n - 1) == '-' && Character.isLetter(out.charAt(n - 2))) out.setLength(n - 1);
            else space();
        }

        void paragraph() {
            int n = out.length();
            while (n > 0 && out.charAt(n - 1) == ' ') n--;
            out.setLength(n);
            if (n > 0 && out.charAt(n - 1) != '\n') out.append("\n\n");
        }
    }

    /** Estado gráfico que importa aquí. · Graphics state that matters here. */
    private static final class G {
        M ctm = new M();
        int fill = 0xFF000000, stroke = 0xFF000000;
        double lineW = 1;
        double tc, tw, tz = 1, tl, size = 12;
        Font font = new Font();
        G copy() { G g = new G(); g.ctm = ctm.copy(); g.fill = fill; g.stroke = stroke; g.lineW = lineW; g.tc = tc; g.tw = tw; g.tz = tz; g.tl = tl; g.size = size; g.font = font; return g; }
    }

    @SuppressWarnings("unchecked")
    private void run(byte[] content, Map<String, Object> res, Walk w, int depth, G g) throws Exception {
        Map<String, Object> fontRes = res != null ? toMap(resolve(res.get("Font"))) : null;
        Map<String, Object> xobj = res != null ? toMap(resolve(res.get("XObject"))) : null;
        Lexer lx = new Lexer(content, 0);
        List<Object> st = new ArrayList<>();
        ArrayList<G> stack = new ArrayList<>();
        PPath path = new PPath();
        M tm = new M(), tlm = new M();
        boolean clipNext = false, clipEo = false;
        while (true) {
            Object o;
            try {
                if (lx.atEnd()) break;
                o = lx.value();
            } catch (Eof e) {
                break;
            }
            if (!(o instanceof Op)) { st.add(o); if (st.size() > 64) st.remove(0); continue; }
            String op = ((Op) o).name;
            switch (op) {
                case "q": stack.add(g.copy()); if (w.painter != null) w.painter.save(); break;
                case "Q": if (!stack.isEmpty()) { g = stack.remove(stack.size() - 1); if (w.painter != null) w.painter.restore(); } break;
                case "W": case "W*": clipNext = true; clipEo = op.equals("W*"); break;
                case "cm": if (st.size() >= 6) g.ctm = new M(n(st, 6), n(st, 5), n(st, 4), n(st, 3), n(st, 2), n(st, 1)).times(g.ctm); break;
                case "rg": g.fill = rgb(n(st, 3), n(st, 2), n(st, 1)); break;
                case "g": g.fill = rgb(n(st, 1), n(st, 1), n(st, 1)); break;
                case "k": g.fill = cmyk(n(st, 4), n(st, 3), n(st, 2), n(st, 1)); break;
                case "RG": g.stroke = rgb(n(st, 3), n(st, 2), n(st, 1)); break;
                case "G": g.stroke = rgb(n(st, 1), n(st, 1), n(st, 1)); break;
                case "K": g.stroke = cmyk(n(st, 4), n(st, 3), n(st, 2), n(st, 1)); break;
                case "sc": case "scn": g.fill = anyColor(st, g.fill); break;
                case "SC": case "SCN": g.stroke = anyColor(st, g.stroke); break;
                case "w": g.lineW = n(st, 1); break;
                case "m": path.seg.add(new double[]{0, path.cx = n(st, 2), path.cy = n(st, 1)}); break;
                case "l": path.seg.add(new double[]{1, path.cx = n(st, 2), path.cy = n(st, 1)}); break;
                case "c": path.seg.add(new double[]{2, n(st, 6), n(st, 5), n(st, 4), n(st, 3), path.cx = n(st, 2), path.cy = n(st, 1)}); break;
                case "v": { double x0 = path.cx, y0 = path.cy;
                    path.seg.add(new double[]{2, x0, y0, n(st, 4), n(st, 3), path.cx = n(st, 2), path.cy = n(st, 1)}); break; }
                case "y": path.seg.add(new double[]{2, n(st, 4), n(st, 3), n(st, 2), n(st, 1), path.cx = n(st, 2), path.cy = n(st, 1)}); break;
                case "h": path.seg.add(new double[]{3}); break;
                case "re": { double x = n(st, 4), y = n(st, 3), rw = n(st, 2), rh = n(st, 1);
                    path.seg.add(new double[]{0, x, y}); path.seg.add(new double[]{1, x + rw, y});
                    path.seg.add(new double[]{1, x + rw, y + rh}); path.seg.add(new double[]{1, x, y + rh}); path.seg.add(new double[]{3});
                    path.cx = x; path.cy = y; break; }
                case "f": case "F": case "f*": case "B": case "B*": case "b": case "b*": case "S": case "s": case "n":
                    if (w.painter != null && !path.isEmpty()) {
                        if (op.startsWith("b") || op.equals("s")) path.seg.add(new double[]{3});
                        double[] m = g.ctm.array();
                        boolean eo = op.endsWith("*");
                        if (op.startsWith("f") || op.startsWith("F") || op.startsWith("B") || op.startsWith("b")) w.painter.fill(m, path, g.fill, eo);
                        if (op.equals("S") || op.equals("s") || op.startsWith("B") || op.startsWith("b")) w.painter.stroke(m, path, g.stroke, g.lineW);
                        if (clipNext) w.painter.clip(m, path, clipEo);
                    }
                    clipNext = false;
                    path = new PPath();
                    break;
                case "BT": tm = new M(); tlm = new M(); break;
                case "Tf":
                    if (st.size() >= 2 && st.get(st.size() - 2) instanceof Name && fontRes != null) {
                        g.font = font(fontRes.get(((Name) st.get(st.size() - 2)).name));
                        g.size = n(st, 1);
                    }
                    break;
                case "Tc": g.tc = n(st, 1); break;
                case "Tw": g.tw = n(st, 1); break;
                case "Tz": g.tz = n(st, 1) / 100.0; break;
                case "TL": g.tl = n(st, 1); break;
                case "Td": tlm = new M(1, 0, 0, 1, n(st, 2), n(st, 1)).times(tlm); tm = tlm.copy(); break;
                case "TD": g.tl = -n(st, 1); tlm = new M(1, 0, 0, 1, n(st, 2), n(st, 1)).times(tlm); tm = tlm.copy(); break;
                case "Tm": tlm = new M(n(st, 6), n(st, 5), n(st, 4), n(st, 3), n(st, 2), n(st, 1)); tm = tlm.copy(); break;
                case "T*": tlm = new M(1, 0, 0, 1, 0, -g.tl).times(tlm); tm = tlm.copy(); break;
                case "Tj":
                    if (!st.isEmpty() && st.get(st.size() - 1) instanceof Str) show(((Str) st.get(st.size() - 1)).b, tm, g, w);
                    break;
                case "'": case "\"":
                    if (op.equals("\"") && st.size() >= 3) { g.tw = n(st, 3); g.tc = n(st, 2); }
                    tlm = new M(1, 0, 0, 1, 0, -g.tl).times(tlm); tm = tlm.copy();
                    if (!st.isEmpty() && st.get(st.size() - 1) instanceof Str) show(((Str) st.get(st.size() - 1)).b, tm, g, w);
                    break;
                case "TJ":
                    if (!st.isEmpty() && st.get(st.size() - 1) instanceof List) {
                        for (Object x : (List<Object>) st.get(st.size() - 1)) {
                            if (x instanceof Str) show(((Str) x).b, tm, g, w);
                            else if (x instanceof Number) {
                                double adv = -((Number) x).doubleValue() / 1000.0 * g.size * g.tz;
                                tm.e += adv * tm.a; tm.f += adv * tm.b;
                            }
                        }
                    }
                    break;
                case "ID": lx.skipInlineImage(); break;
                case "Do":
                    if (depth < 4 && xobj != null && !st.isEmpty() && st.get(st.size() - 1) instanceof Name) {
                        Object ref = xobj.get(((Name) st.get(st.size() - 1)).name);
                        if (ref instanceof Ref) doXObject(((Ref) ref).num, res, w, depth, g);
                    }
                    break;
                default: break;
            }
            st.clear();
        }
    }

    /** Un trozo de texto: lo escribe (si se reflúe) y avanza la matriz de texto. · A text chunk: writes it (if reflowing) and advances the text matrix. */
    private void show(byte[] s, M tm, G g, Walk w) {
        Font f = g.font;
        M dev = tm.times(g.ctm);
        double size = Math.abs(g.size) * dev.scale();
        if (w.out != null) w.at(dev.e, dev.f, size);
        for (int k = 0; k + f.bytes <= s.length; k += f.bytes) {
            int code = f.code(s, k);
            if (w.out != null) w.out.append(f.text(code));
            double adv = (f.width(code) / 1000.0 * g.size + g.tc + (f.bytes == 1 && code == 32 ? g.tw : 0)) * g.tz;
            tm.e += adv * tm.a;
            tm.f += adv * tm.b;
        }
        if (w.out != null) { M end = tm.times(g.ctm); w.after(end.e, end.f, size); }
    }

    @SuppressWarnings("unchecked")
    private void doXObject(int num, Map<String, Object> res, Walk w, int depth, G g) throws Exception {
        Obj fo = obj(num);
        Map<String, Object> fd = fo != null ? toMap(fo.value) : null;
        if (fd == null || fo.streamAt < 0) return;
        Object stp = fd.get("Subtype");
        String sub = stp instanceof Name ? ((Name) stp).name : "";
        if (sub.equals("Form")) {
            byte[] data = streamData(fo);
            if (data == null) return;
            Map<String, Object> fr = toMap(resolve(fd.get("Resources")));
            G inner = g.copy();
            Object mx = resolve(fd.get("Matrix"));
            if (mx instanceof List && ((List<?>) mx).size() == 6) {
                List<?> l = (List<?>) mx;
                inner.ctm = new M(((Number) l.get(0)).doubleValue(), ((Number) l.get(1)).doubleValue(), ((Number) l.get(2)).doubleValue(),
                        ((Number) l.get(3)).doubleValue(), ((Number) l.get(4)).doubleValue(), ((Number) l.get(5)).doubleValue()).times(g.ctm);
            }
            if (w.painter != null) w.painter.save();
            run(data, fr != null ? fr : res, w, depth + 1, inner);
            if (w.painter != null) w.painter.restore();
        } else if (sub.equals("Image")) {
            w.images++;
            if (w.painter == null) return;
            int[] wh = new int[2];
            int[] px = decodeImage(fo, fd, g.ctm, w.scale, wh);
            if (px != null) w.painter.image(g.ctm.array(), px, wh[0], wh[1]);
        }
    }

    private static int rgb(double r, double g, double b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int cmyk(double c, double m, double y, double k) {
        return rgb((1 - c) * (1 - k), (1 - m) * (1 - k), (1 - y) * (1 - k));
    }

    /** sc / scn: 1, 3 o 4 números (gris, RGB, CMYK); con patrones se queda el color de antes. · sc / scn: 1, 3 or 4 numbers (gray, RGB, CMYK); with patterns it keeps the previous color. */
    private static int anyColor(List<Object> st, int old) {
        int nums = 0;
        for (int i = st.size() - 1; i >= 0 && st.get(i) instanceof Number; i--) nums++;
        if (nums == 1) return rgb(n(st, 1), n(st, 1), n(st, 1));
        if (nums == 3) return rgb(n(st, 3), n(st, 2), n(st, 1));
        if (nums == 4) return cmyk(n(st, 4), n(st, 3), n(st, 2), n(st, 1));
        return old;
    }

    private static int clamp(double v) { return (int) Math.round(Math.max(0, Math.min(1, v)) * 255); }

    // --- Imágenes · Images ------------------------------------------------------------------
    /**
     * Imagen de 8 bits (RGB, gris, CMYK o indexada) con Flate, con su SMask como
     * alfa. Se reduce por un factor entero para no pasar del tamaño en pantalla:
     * una imagen de 904 × 1308 a un tercio de página no necesita más de 300 px.
     *
     * 8-bit image (RGB, gray, CMYK or indexed) with Flate, with its SMask as alpha.
     * Downscaled by an integer factor so it does not exceed its on-screen size: a
     * 904 × 1308 image at a third of a page needs no more than 300 px.
     */
    @SuppressWarnings("unchecked")
    private int[] decodeImage(Obj o, Map<String, Object> d, M ctm, double scale, int[] wh) throws Exception {
        int w = intOf(d.get("Width")), h = intOf(d.get("Height"));
        int bpc = d.get("BitsPerComponent") == null ? 8 : intOf(d.get("BitsPerComponent"));
        if (w <= 0 || h <= 0 || bpc != 8) return null;
        Object filter = resolve(d.get("Filter"));
        String fname = filter instanceof Name ? ((Name) filter).name
                : filter instanceof List && ((List<?>) filter).size() == 1 && ((List<?>) filter).get(0) instanceof Name ? ((Name) ((List<?>) filter).get(0)).name : "";
        if (filter != null && !fname.equals("FlateDecode")) return null;   // JPEG y otros: aún no · JPEG and others: not yet
        Object cs = resolve(d.get("ColorSpace"));
        byte[] palette = null;
        int palComps = 3;
        String csName = cs instanceof Name ? ((Name) cs).name : "";
        if (cs instanceof List && !((List<?>) cs).isEmpty() && ((List<?>) cs).get(0) instanceof Name) {
            List<Object> l = (List<Object>) cs;
            String kind = ((Name) l.get(0)).name;
            if (kind.equals("ICCBased")) {
                Obj icc = l.size() > 1 && l.get(1) instanceof Ref ? obj(((Ref) l.get(1)).num) : null;
                int nn = icc != null && icc.value instanceof Map ? intOf(((Map<String, Object>) icc.value).get("N")) : 3;
                csName = nn == 1 ? "DeviceGray" : nn == 4 ? "DeviceCMYK" : "DeviceRGB";
            } else if (kind.equals("Indexed") && l.size() >= 4) {
                Object base = resolve(l.get(1));
                String bn = base instanceof Name ? ((Name) base).name : "DeviceRGB";
                palComps = bn.equals("DeviceGray") ? 1 : bn.equals("DeviceCMYK") ? 4 : 3;
                Object lut = l.get(3);
                if (lut instanceof Ref) { Obj lo = obj(((Ref) lut).num); lut = lo != null && lo.streamAt >= 0 ? new Str(streamData(lo)) : lo != null ? lo.value : null; }
                if (lut instanceof Str) palette = ((Str) lut).b;
                csName = "Indexed";
            }
        }
        int comps;
        if (csName.equals("DeviceGray") || csName.equals("CalGray")) comps = 1;
        else if (csName.equals("DeviceCMYK")) comps = 4;
        else if (csName.equals("Indexed")) { comps = 1; if (palette == null) return null; }
        else comps = 3;

        // Factor de reducción: lo que ocupa en pantalla. · Downscale factor: its on-screen size.
        double devW = Math.hypot(ctm.a, ctm.b) * scale, devH = Math.hypot(ctm.c, ctm.d) * scale;
        int step = (int) Math.max(1, Math.min(w / Math.max(1, devW), h / Math.max(1, devH)));
        int ow = (w + step - 1) / step, oh = (h + step - 1) / step;

        byte[] data = streamData(o);
        if (data == null) return null;
        int[] out = new int[ow * oh];
        int row = w * comps;
        for (int y = 0, oy = 0; y < h && oy < oh; y += step, oy++) {
            int base = y * row;
            for (int x = 0, ox = 0; x < w && ox < ow; x += step, ox++) {
                int at = base + x * comps;
                if (at + comps > data.length) break;
                int r, gg, b;
                if (comps == 3) { r = data[at] & 0xff; gg = data[at + 1] & 0xff; b = data[at + 2] & 0xff; }
                else if (comps == 4) {
                    double k = (data[at + 3] & 0xff) / 255.0;
                    r = (int) ((255 - (data[at] & 0xff)) * (1 - k)); gg = (int) ((255 - (data[at + 1] & 0xff)) * (1 - k)); b = (int) ((255 - (data[at + 2] & 0xff)) * (1 - k));
                } else if (palette != null) {
                    int pi = (data[at] & 0xff) * palComps;
                    if (pi + palComps > palette.length) { r = gg = b = 0; }
                    else if (palComps == 1) { r = gg = b = palette[pi] & 0xff; }
                    else { r = palette[pi] & 0xff; gg = palette[pi + 1] & 0xff; b = palette[pi + 2] & 0xff; }
                } else { r = gg = b = data[at] & 0xff; }
                out[oy * ow + ox] = 0xFF000000 | r << 16 | gg << 8 | b;
            }
        }
        data = null;
        // SMask: canal alfa en gris (puede tener otro tamaño). · SMask: alpha channel in gray (may have a different size).
        Object sm = d.get("SMask");
        if (sm instanceof Ref) {
            Obj so = obj(((Ref) sm).num);
            Map<String, Object> sd = so != null ? toMap(so.value) : null;
            byte[] a = sd != null && so.streamAt >= 0 ? streamData(so) : null;
            if (a != null) {
                int sw = Math.max(1, intOf(sd.get("Width"))), sh = Math.max(1, intOf(sd.get("Height")));
                for (int oy = 0; oy < oh; oy++) {
                    int sy = Math.min(sh - 1, (int) ((long) oy * step * sh / h));
                    for (int ox = 0; ox < ow; ox++) {
                        int sx = Math.min(sw - 1, (int) ((long) ox * step * sw / w));
                        int at = sy * sw + sx;
                        int al = at < a.length ? a[at] & 0xff : 255;
                        out[oy * ow + ox] = (al << 24) | (out[oy * ow + ox] & 0xFFFFFF);
                    }
                }
            }
        }
        wh[0] = ow;
        wh[1] = oh;
        return out;
    }

    private int intOf(Object o) throws Exception {
        o = resolve(o);
        return o instanceof Number ? ((Number) o).intValue() : 0;
    }

    private static double n(List<Object> st, int fromEnd) {
        int k = st.size() - fromEnd;
        return k >= 0 && st.get(k) instanceof Number ? ((Number) st.get(k)).doubleValue() : 0;
    }
}

package app.liquidy1.books;

import android.text.Html;
import android.text.SpannableStringBuilder;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * EPUB 2 y 3: container.xml → OPF (manifiesto y orden de lectura) → un XHTML
 * por capítulo, pasado a texto con estilos por Html.fromHtml (negritas,
 * cursivas, títulos). Las imágenes se omiten. Los títulos del índice salen del
 * NCX (EPUB 2) o del nav (EPUB 3).
 *
 * EPUB 2 and 3: container.xml → OPF (manifest and reading order) → one XHTML per
 * chapter, turned into text with styles by Html.fromHtml (bold, italic,
 * headings). Images are skipped. Index titles come from the NCX (EPUB 2) or the
 * nav (EPUB 3).
 */
final class Epub extends Book {
    private final ZipFile zip;
    private final List<String> spine = new ArrayList<>();      // rutas dentro del zip · paths inside the zip
    private final HashMap<String, String> titles = new HashMap<>();

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;

    Epub(String path) throws Exception {
        super(path);
        zip = new ZipFile(path);
        String container = read("META-INF/container.xml");
        String opfPath = attr(first(container, "<rootfile\\b[^>]*>"), "full-path");
        if (opfPath == null) throw new IllegalStateException("EPUB sin OPF");
        String opf = read(opfPath);
        String base = opfPath.contains("/") ? opfPath.substring(0, opfPath.lastIndexOf('/') + 1) : "";

        Matcher t = Pattern.compile("<dc:title[^>]*>(.*?)</dc:title>", FLAGS).matcher(opf);
        if (t.find()) {
            String s = Html.fromHtml(t.group(1)).toString().trim();
            if (!s.isEmpty()) title = s;
        }

        HashMap<String, String> hrefById = new HashMap<>();
        String ncx = null, nav = null;
        Matcher m = Pattern.compile("<item\\b[^>]*>", FLAGS).matcher(opf);
        while (m.find()) {
            String tag = m.group();
            String id = attr(tag, "id"), href = attr(tag, "href"), type = attr(tag, "media-type"), props = attr(tag, "properties");
            if (id == null || href == null) continue;
            String full = resolve(base, href);
            hrefById.put(id, full);
            if ("application/x-dtbncx+xml".equals(type)) ncx = full;
            if (props != null && props.contains("nav")) nav = full;
        }
        m = Pattern.compile("<itemref\\b[^>]*>", FLAGS).matcher(opf);
        while (m.find()) {
            String tag = m.group();
            if ("no".equals(attr(tag, "linear")) && !spine.isEmpty()) continue;   // notas al margen fuera del flujo · side notes outside the flow
            String h = hrefById.get(attr(tag, "idref"));
            if (h != null && zip.getEntry(h) != null) spine.add(h);
        }
        if (spine.isEmpty()) throw new IllegalStateException("EPUB sin capítulos");

        try {
            if (ncx != null) readNcx(ncx);
            else if (nav != null) readNav(nav);
        } catch (Exception ignored) {}
    }

    private void readNcx(String ncxPath) throws Exception {
        String s = read(ncxPath);
        String base = dir(ncxPath);
        Matcher m = Pattern.compile("<navLabel>\\s*<text>(.*?)</text>\\s*</navLabel>\\s*<content\\b[^>]*src=\"([^\"]*)\"", FLAGS).matcher(s);
        while (m.find()) putTitle(resolve(base, m.group(2)), m.group(1));
    }

    private void readNav(String navPath) throws Exception {
        String s = read(navPath);
        String base = dir(navPath);
        Matcher m = Pattern.compile("<a\\b[^>]*href=\"([^\"]*)\"[^>]*>(.*?)</a>", FLAGS).matcher(s);
        while (m.find()) putTitle(resolve(base, m.group(1)), m.group(2));
    }

    private void putTitle(String target, String html) {
        int hash = target.indexOf('#');
        String file = hash >= 0 ? target.substring(0, hash) : target;
        String t = Html.fromHtml(html).toString().replaceAll("\\s+", " ").trim();
        if (!t.isEmpty() && !titles.containsKey(file)) titles.put(file, t);
    }

    @Override public int count() { return spine.size(); }

    @Override public String unitName() { return "Capítulo"; }

    @Override public String label(int i) {
        String t = titles.get(spine.get(i));
        return t != null ? t : "Sección " + (i + 1);
    }

    @Override public CharSequence load(int i) throws Exception {
        String html = read(spine.get(i));
        // Lo que Html.fromHtml dejaría como texto (CSS, scripts) y las imágenes (saldrían como cajas). · What Html.fromHtml would leave as text (CSS, scripts) and images (they would show as boxes).
        html = html.replaceAll("(?is)<head\\b.*?</head>", "")
                .replaceAll("(?is)<(style|script|svg)\\b.*?</\\1>", "")
                .replaceAll("(?is)<(img|image)\\b[^>]*>", "");
        html = fixText(html);
        SpannableStringBuilder b = new SpannableStringBuilder(Html.fromHtml(html));
        // Sin tres o más saltos seguidos ni espacios al principio. · No three or more consecutive line breaks, no leading spaces.
        for (int k = b.length() - 1; k >= 2; k--) {
            if (b.charAt(k) == '\n' && b.charAt(k - 1) == '\n' && b.charAt(k - 2) == '\n') b.delete(k, k + 1);
        }
        while (b.length() > 0 && Character.isWhitespace(b.charAt(0))) b.delete(0, 1);
        while (b.length() > 0 && Character.isWhitespace(b.charAt(b.length() - 1))) b.delete(b.length() - 1, b.length());
        for (int k = 0; k < b.length(); k++) if (b.charAt(k) == '\uFFFC') b.replace(k, k + 1, " ");
        return b;
    }

    @Override public void close() {
        try { zip.close(); } catch (Exception ignored) {}
    }

    private static final Pattern LOOSE_ACCENT = Pattern.compile("(´|&#180;|&acute;|`|&#96;|¨|&#168;|&uml;|˜|&#732;|~)\\s?([aeiouAEIOUnNı])");

    /**
     * Ligaduras (la fuente del Y1 no las trae: salían como cajas) y acentos sueltos
     * de los EPUB convertidos desde LaTeX o PDF («Introducci´on» → «Introducción»).
     *
     * Ligatures (the Y1 font lacks them: they showed as boxes) and loose accents
     * from EPUBs converted from LaTeX or PDF («Introducci´on» → «Introducción»).
     */
    static String fixText(String s) {
        s = s.replace("ﬀ", "ff").replace("ﬁ", "fi").replace("ﬂ", "fl").replace("ﬃ", "ffi")
                .replace("ﬄ", "ffl").replace("ﬅ", "st").replace("ﬆ", "st");
        Matcher m = LOOSE_ACCENT.matcher(s);
        if (!m.find()) return s;
        StringBuffer b = new StringBuffer();
        m.reset();
        while (m.find()) {
            String acc = m.group(1), ch = m.group(2);
            if (ch.equals("ı")) ch = "i";
            String mark = acc.startsWith("´") || acc.contains("180") || acc.contains("acute") ? "́"
                    : acc.startsWith("`") || acc.contains("96") ? "̀"
                    : acc.startsWith("¨") || acc.contains("168") || acc.contains("uml") ? "̈" : "̃";
            // La virgulilla solo sobre la n (en el resto puede ser texto de verdad). · The tilde only over n (elsewhere it may be real text).
            if (mark.equals("̃") && !ch.equalsIgnoreCase("n")) { m.appendReplacement(b, Matcher.quoteReplacement(m.group())); continue; }
            String composed = java.text.Normalizer.normalize(ch + mark, java.text.Normalizer.Form.NFC);
            m.appendReplacement(b, Matcher.quoteReplacement(composed));
        }
        m.appendTail(b);
        return b.toString();
    }

    // --- Utilidades · Utilities ---------------------------------------------------------
    private String read(String name) throws Exception {
        ZipEntry e = zip.getEntry(name);
        if (e == null) throw new IllegalStateException("falta " + name);
        InputStream in = zip.getInputStream(e);
        ByteArrayOutputStream out = new ByteArrayOutputStream(e.getSize() > 0 ? (int) e.getSize() : 16384);
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        byte[] b = out.toByteArray();
        String head = new String(b, 0, Math.min(200, b.length), "ISO-8859-1");
        Matcher enc = Pattern.compile("encoding=[\"']([A-Za-z0-9_-]+)[\"']").matcher(head);
        String cs = enc.find() ? enc.group(1) : "UTF-8";
        int skip = b.length >= 3 && (b[0] & 0xff) == 0xEF && (b[1] & 0xff) == 0xBB && (b[2] & 0xff) == 0xBF ? 3 : 0;
        try { return new String(b, skip, b.length - skip, cs); } catch (java.io.UnsupportedEncodingException x) { return new String(b, skip, b.length - skip, "UTF-8"); }
    }

    private static String first(String s, String regex) {
        Matcher m = Pattern.compile(regex, FLAGS).matcher(s);
        return m.find() ? m.group() : "";
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\s" + Pattern.quote(name) + "\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return null;
        return m.group(2) != null ? m.group(2) : m.group(3);
    }

    private static String dir(String p) { return p.contains("/") ? p.substring(0, p.lastIndexOf('/') + 1) : ""; }

    /** href relativo al OPF (con «../» y %20) a ruta dentro del zip. · OPF-relative href (with «../» and %20) to a path inside the zip. */
    private static String resolve(String base, String href) {
        try { href = URLDecoder.decode(href.replace("+", "%2B"), "UTF-8"); } catch (Exception ignored) {}
        int hash = href.indexOf('#');
        String frag = hash >= 0 ? href.substring(hash) : "";
        if (hash >= 0) href = href.substring(0, hash);
        String[] parts = (base + href).split("/");
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) { if (!out.isEmpty()) out.remove(out.size() - 1); continue; }
            out.add(p);
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < out.size(); i++) { if (i > 0) b.append('/'); b.append(out.get(i)); }
        return b + frag;
    }
}

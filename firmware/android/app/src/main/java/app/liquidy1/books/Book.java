package app.liquidy1.books;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import app.liquidy1.library.Library;

/**
 * Un libro de la carpeta books/: EPUB (por capítulos) o PDF (por páginas, solo
 * el texto). Se lee por unidades: el lector carga y maqueta una cada vez, así
 * un libro de 300 MB no ocupa memoria.
 *
 * A book in the books/ folder: EPUB (by chapters) or PDF (by pages, text only).
 * Read by units: the reader loads and lays out one at a time, so a 300 MB book
 * does not take up memory.
 */
public abstract class Book {
    public final String path;
    public String title;

    protected Book(String path) {
        this.path = path;
        this.title = fileTitle(path);
    }

    /** Capítulos o páginas. · Chapters or pages. */
    public abstract int count();

    /** Texto de la unidad i (con estilos si el formato los trae). Desde un hilo de fondo. · Text of unit i (with styles if the format has them). From a background thread. */
    public abstract CharSequence load(int i) throws Exception;

    /** Nombre de la unidad i para el índice. · Name of unit i for the index. */
    public abstract String label(int i);

    /** «Capítulo» o «Página». · «Chapter» or «Page». */
    public abstract String unitName();

    public void close() {}

    public static Book open(String path) throws Exception {
        String n = path.toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return new Pdf(path);
        return new Epub(path);
    }

    public static boolean isBook(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".epub") || n.endsWith(".pdf");
    }

    public static String fileTitle(String path) {
        String n = new File(path).getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        return n.replace('_', ' ').trim();
    }

    /** Los EPUB y PDF de books/ (o Books/) en la tarjeta y la memoria interna, por título. · The EPUB and PDF files in books/ (or Books/) on the card and internal storage, sorted by title. */
    public static List<File> all() {
        List<File> out = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        List<File> roots = new ArrayList<>(Library.roots());
        for (String p : new String[]{"/storage/sdcard0", "/storage/sdcard1"}) roots.add(new File(p));
        for (File root : roots) {
            String[] names = root.list();
            if (names == null) continue;
            for (String d : names) {
                if (!d.equalsIgnoreCase("books")) continue;
                File[] files = new File(root, d).listFiles();
                if (files == null) continue;
                for (File f : files) {
                    if (!f.isFile() || !isBook(f.getName())) continue;
                    String key;
                    try { key = f.getCanonicalPath().toLowerCase(Locale.ROOT); } catch (java.io.IOException e) { key = f.getAbsolutePath().toLowerCase(Locale.ROOT); }
                    if (seen.add(key)) out.add(f);
                }
            }
        }
        Collections.sort(out, (a, b) -> fileTitle(a.getPath()).compareToIgnoreCase(fileTitle(b.getPath())));
        return out;
    }
}

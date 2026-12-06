package app.liquidy1.library;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Letra de una canción: el `.lrc` (o `.txt`) junto al archivo, con el mismo
 * nombre. Con marcas «[mm:ss.xx]» es sincronizada (`times` != null, en ms y
 * ordenada); sin marcas, cada línea del archivo es una línea de la letra.
 * Se guarda la última leída: Now Playing y la pantalla de letras la comparten.
 *
 * A track's lyrics: the `.lrc` (or `.txt`) next to the file, with the same name.
 * With «[mm:ss.xx]» marks it is synced (`times` != null, in ms and sorted);
 * without marks, each file line is a lyric line. The last one read is cached:
 * Now Playing and the lyrics screen share it.
 */
public final class Lyrics {
    public final List<String> lines;
    /** Inicio de cada línea en ms; null si la letra no está sincronizada. · Start of each line in ms; null if the lyrics are not synced. */
    public final long[] times;

    private Lyrics(List<String> lines, long[] times) {
        this.lines = lines;
        this.times = times;
    }

    public boolean synced() { return times != null; }

    /** Línea que suena en `posMs` (la última que ya empezó); −1 antes de la primera. · Line playing at `posMs` (the last one that has started); −1 before the first. */
    public int lineAt(long posMs) {
        if (times == null) return -1;
        int n = -1;
        for (int i = 0; i < times.length; i++) {
            if (times[i] <= posMs) n = i; else break;
        }
        return n;
    }

    private static final Pattern TAG = Pattern.compile("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]");
    private static final Pattern META = Pattern.compile("^\\[[a-zA-Z]+:.*]$");   // [ar:…], [ti:…], [offset:…] · metadata tags
    private static long cachedId = Long.MIN_VALUE;
    private static Lyrics cached;

    /** La letra de `t`, o null si no tiene. · The lyrics of `t`, or null if it has none. */
    public static synchronized Lyrics get(Library.Track t) {
        if (t == null) return null;
        if (t.id == cachedId) return cached;
        cachedId = t.id;
        cached = read(t);
        return cached;
    }

    private static Lyrics read(Library.Track t) {
        int dot = t.path.lastIndexOf('.');
        String base = dot > 0 ? t.path.substring(0, dot) : t.path;
        File f = new File(base + ".lrc");
        if (!f.exists()) f = new File(base + ".txt");
        if (!f.exists()) return null;
        List<String> synced = new ArrayList<>(), plain = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.replace("﻿", "");
                if (META.matcher(line.trim()).matches() && !TAG.matcher(line).find()) continue;
                Matcher m = TAG.matcher(line);
                List<Long> stamps = new ArrayList<>();
                int end = 0;
                while (m.find() && m.start() == end) {
                    long ms = Long.parseLong(m.group(1)) * 60000 + Long.parseLong(m.group(2)) * 1000;
                    if (m.group(3) != null) ms += Long.parseLong((m.group(3) + "00").substring(0, 3));
                    stamps.add(ms);
                    end = m.end();
                }
                String text = line.substring(end).trim();
                if (stamps.isEmpty()) plain.add(text);
                for (Long ms : stamps) { times.add(ms); synced.add(text); }
            }
            r.close();
        } catch (Exception e) {
            return null;
        }
        if (!synced.isEmpty()) {
            // Orden por tiempo (inserción: las letras son cortas). · Sort by time (insertion: lyrics are short).
            for (int i = 1; i < times.size(); i++) {
                for (int j = i; j > 0 && times.get(j) < times.get(j - 1); j--) {
                    Long tt = times.get(j); times.set(j, times.get(j - 1)); times.set(j - 1, tt);
                    String ll = synced.get(j); synced.set(j, synced.get(j - 1)); synced.set(j - 1, ll);
                }
            }
            long[] arr = new long[times.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = times.get(i);
            return new Lyrics(synced, arr);
        }
        // Sin marcas: quita las líneas vacías del principio y del final. · Without marks: strips empty lines from the start and end.
        while (!plain.isEmpty() && plain.get(0).isEmpty()) plain.remove(0);
        while (!plain.isEmpty() && plain.get(plain.size() - 1).isEmpty()) plain.remove(plain.size() - 1);
        return plain.isEmpty() ? null : new Lyrics(plain, null);
    }
}

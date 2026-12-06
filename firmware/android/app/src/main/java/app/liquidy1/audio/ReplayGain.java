package app.liquidy1.audio;

import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.util.Locale;

/**
 * Lee las etiquetas ReplayGain de un archivo: comentarios Vorbis de FLAC y
 * marcos TXXX de ID3v2 (MP3). Devuelve {ganancia de pista, de álbum, pico de
 * pista, pico de álbum}; NaN donde no hay dato. MediaMetadataRetriever no las da.
 *
 * Reads a file's ReplayGain tags: Vorbis comments in FLAC and ID3v2 TXXX frames
 * (MP3). Returns {track gain, album gain, track peak, album peak}; NaN where a
 * value is missing. MediaMetadataRetriever does not provide them.
 */
final class ReplayGain {
    private ReplayGain() {}

    static double[] read(String path) {
        double[] rg = {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
        String l = path.toLowerCase(Locale.ROOT);
        try {
            if (l.endsWith(".flac")) flac(path, rg);
            else if (l.endsWith(".mp3")) id3(path, rg);
        } catch (IOException | RuntimeException ignored) {}
        return rg;
    }

    private static void put(double[] rg, String key, String value) {
        String k = key.trim().toUpperCase(Locale.ROOT);
        int idx = k.equals("REPLAYGAIN_TRACK_GAIN") ? 0 : k.equals("REPLAYGAIN_ALBUM_GAIN") ? 1
                : k.equals("REPLAYGAIN_TRACK_PEAK") ? 2 : k.equals("REPLAYGAIN_ALBUM_PEAK") ? 3 : -1;
        if (idx < 0) return;
        String v = value.trim().replace(',', '.');
        int sp = v.indexOf(' ');
        if (sp > 0) v = v.substring(0, sp);
        if (v.toLowerCase(Locale.ROOT).endsWith("db")) v = v.substring(0, v.length() - 2);
        try { rg[idx] = Double.parseDouble(v); } catch (NumberFormatException ignored) {}
    }

    private static void flac(String path, double[] rg) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(path), 8192));
        try {
            byte[] magic = new byte[4];
            in.readFully(magic);
            if (magic[0] != 'f' || magic[1] != 'L' || magic[2] != 'a' || magic[3] != 'C') return;
            boolean last = false;
            while (!last) {
                int h = in.readUnsignedByte();
                last = (h & 0x80) != 0;
                int type = h & 0x7F;
                int len = (in.readUnsignedByte() << 16) | (in.readUnsignedByte() << 8) | in.readUnsignedByte();
                if (type != 4) { skip(in, len); continue; }
                byte[] b = new byte[len];
                in.readFully(b);
                int p = 0;
                int vendor = le32(b, p); p += 4 + vendor;
                int count = le32(b, p); p += 4;
                for (int i = 0; i < count && p + 4 <= len; i++) {
                    int n = le32(b, p); p += 4;
                    if (n < 0 || p + n > len) break;
                    String s = new String(b, p, n, "UTF-8");
                    p += n;
                    int eq = s.indexOf('=');
                    if (eq > 0) put(rg, s.substring(0, eq), s.substring(eq + 1));
                }
                return;
            }
        } finally {
            in.close();
        }
    }

    private static void id3(String path, double[] rg) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(path), 8192));
        try {
            byte[] hd = new byte[10];
            in.readFully(hd);
            if (hd[0] != 'I' || hd[1] != 'D' || hd[2] != '3') return;
            int ver = hd[3];
            int size = syncsafe(hd, 6);
            if (size <= 0 || size > 16 * 1024 * 1024 || ver < 3) return;
            // Marco a marco, saltando lo que no es TXXX: la carátula incrustada puede
            // pesar varios MB y leerla retrasaba el arranque de la canción.
            //
            // Frame by frame, skipping anything that is not TXXX: embedded cover art can
            // weigh several MB and reading it delayed the start of the track.
            int p = 0;
            byte[] fh = new byte[10];
            if ((hd[5] & 0x40) != 0) {                                  // cabecera extendida · extended header
                byte[] x = new byte[4];
                in.readFully(x);
                int ext = ver == 4 ? syncsafe(x, 0) - 4 : be32(x, 0);
                skip(in, ext);
                p += 4 + ext;
            }
            while (p + 10 <= size) {
                in.readFully(fh);
                p += 10;
                if (fh[0] == 0) break;
                String id = new String(fh, 0, 4, "ISO-8859-1");
                int len = ver == 4 ? syncsafe(fh, 4) : be32(fh, 4);
                if (len <= 0 || p + len > size) break;
                if (id.equals("TXXX") && len > 1 && len < 4096) {
                    byte[] f = new byte[len];
                    in.readFully(f);
                    int enc = f[0];
                    String cs = enc == 1 ? "UTF-16" : enc == 2 ? "UTF-16BE" : enc == 3 ? "UTF-8" : "ISO-8859-1";
                    String s = new String(f, 1, len - 1, cs);
                    int z = s.indexOf('\u0000');
                    if (z > 0) {
                        String value = s.substring(z + 1).replace("\u0000", "").replace("﻿", "");
                        put(rg, s.substring(0, z).replace("﻿", ""), value);
                    }
                } else {
                    skip(in, len);
                }
                p += len;
            }
        } finally {
            in.close();
        }
    }

    private static void skip(InputStream in, long n) throws IOException {
        while (n > 0) { long s = in.skip(n); if (s <= 0) throw new IOException("fin"); n -= s; }
    }

    private static int le32(byte[] b, int p) {
        return (b[p] & 0xFF) | (b[p + 1] & 0xFF) << 8 | (b[p + 2] & 0xFF) << 16 | (b[p + 3] & 0xFF) << 24;
    }

    private static int be32(byte[] b, int p) {
        return (b[p] & 0xFF) << 24 | (b[p + 1] & 0xFF) << 16 | (b[p + 2] & 0xFF) << 8 | (b[p + 3] & 0xFF);
    }

    private static int syncsafe(byte[] b, int p) {
        return (b[p] & 0x7F) << 21 | (b[p + 1] & 0x7F) << 14 | (b[p + 2] & 0x7F) << 7 | (b[p + 3] & 0x7F);
    }
}

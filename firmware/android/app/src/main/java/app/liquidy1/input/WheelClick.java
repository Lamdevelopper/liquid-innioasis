package app.liquidy1.input;

import android.content.Context;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Vibrator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Random;

import app.liquidy1.Prefs;

/**
 * Clic de la rueda configurable, como en Rockbox: Clásico, Suave, Madera o
 * Ninguno. Los sonidos se sintetizan una vez a WAV y se cargan en SoundPool,
 * que es lo de menor latencia en API 17. El tono sube con la velocidad.
 *
 * Configurable wheel click, as in Rockbox: Clásico, Suave, Madera or Ninguno.
 * Sounds are synthesized once to WAV and loaded into SoundPool, the lowest-latency
 * option on API 17. Pitch rises with speed.
 */
public final class WheelClick {
    private final SoundPool pool = new SoundPool(4, AudioManager.STREAM_MUSIC, 0);
    private final int[] ids = new int[3];
    private final Vibrator vib;

    public WheelClick(Context c) {
        vib = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        File dir = c.getCacheDir();
        ids[0] = load(dir, "clic-clasico.wav", synth(0));
        ids[1] = load(dir, "clic-suave.wav", synth(1));
        ids[2] = load(dir, "clic-madera.wav", synth(2));
    }

    public void step(int speed) { play(false, speed); }

    public void edge() {
        play(true, 0);
        if (Prefs.vibration() && vib != null) vib.vibrate(12);
    }

    private void play(boolean edge, int speed) {
        String type = Prefs.clickType();
        if ("Ninguno".equals(type)) return;
        if (edge && !Prefs.edgeSound()) return;
        int idx = "Suave".equals(type) ? 1 : "Madera".equals(type) ? 2 : 0;
        String v = Prefs.clickVolume();
        float vol = "Bajo".equals(v) ? 0.25f : "Alto".equals(v) ? 0.9f : 0.5f;
        if (edge) vol = Math.min(1f, vol * 1.3f);
        float rate = (Prefs.clickPitch() ? 1f + Math.min(speed, 4) * 0.08f : 1f) * (edge ? 0.55f : 1f);
        pool.play(ids[idx], vol, vol, 1, 0, Math.max(0.5f, Math.min(2f, rate)));
    }

    private int load(File dir, String name, short[] pcm) {
        File f = new File(dir, name);
        try {
            writeWav(f, pcm);
            return pool.load(f.getAbsolutePath(), 1);
        } catch (IOException e) {
            return 0;
        }
    }

    private static final int RATE = 44100;

    private static short[] synth(int kind) {
        Random r = new Random(7);
        int n = (int) (RATE * (kind == 1 ? 0.03 : 0.014));
        short[] out = new short[n];
        double prev = 0, bp1 = 0, bp2 = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double env = Math.pow(1 - t, 3);
            double s;
            if (kind == 1) {                       // Suave: tono de 1,9 kHz · Suave: 1.9 kHz tone
                s = Math.sin(2 * Math.PI * 1900 * i / RATE) * Math.exp(-t * 5);
            } else {
                double noise = r.nextDouble() * 2 - 1;
                if (kind == 0) {                   // Clásico: ruido con paso alto · Clásico: noise with high-pass
                    s = (noise - prev) * 0.6;
                    prev = noise;
                } else {                           // Madera: resonador en 900 Hz · Madera: 900 Hz resonator
                    double w = 2 * Math.PI * 900 / RATE;
                    double y = noise * 0.2 + 2 * 0.97 * Math.cos(w) * bp1 - 0.97 * 0.97 * bp2;
                    bp2 = bp1;
                    bp1 = y;
                    s = y * 0.35;
                }
                s *= env;
            }
            out[i] = (short) Math.max(-32767, Math.min(32767, s * 30000));
        }
        return out;
    }

    private static void writeWav(File f, short[] pcm) throws IOException {
        int data = pcm.length * 2;
        byte[] b = new byte[44 + data];
        put(b, 0, "RIFF"); le32(b, 4, 36 + data); put(b, 8, "WAVEfmt ");
        le32(b, 16, 16); le16(b, 20, 1); le16(b, 22, 1); le32(b, 24, RATE); le32(b, 28, RATE * 2);
        le16(b, 32, 2); le16(b, 34, 16); put(b, 36, "data"); le32(b, 40, data);
        for (int i = 0; i < pcm.length; i++) le16(b, 44 + i * 2, pcm[i]);
        FileOutputStream o = new FileOutputStream(f);
        try { o.write(b); } finally { o.close(); }
    }

    private static void put(byte[] b, int o, String s) { for (int i = 0; i < 4; i++) b[o + i] = (byte) s.charAt(i); }
    private static void le16(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); }
    private static void le32(byte[] b, int o, int v) { le16(b, o, v); le16(b, o + 2, v >> 16); }
}

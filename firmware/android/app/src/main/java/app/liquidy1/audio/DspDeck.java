package app.liquidy1.audio;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.Looper;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * Una pista del motor Liquid: MediaExtractor + MediaCodec (o PCM directo, que
 * es lo que da el FLAC de Android 4.2) hasta muestras de 16 bits. El sonido lo
 * saca {@link Motor}; aquí solo se decodifica, siempre desde el hilo del motor
 * una vez preparada.
 *
 * A Liquid engine track: MediaExtractor + MediaCodec (or raw PCM, which is what
 * the Android 4.2 FLAC decoder gives) down to 16-bit samples. {@link Motor} plays
 * the sound; this class only decodes, always from the engine thread once prepared.
 */
public final class DspDeck implements Deck {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    Callback cb;
    String path;
    volatile boolean prepared, released, playing, failed;
    volatile DspDeck next;
    /** Posición pedida (ms) que el motor aún no aplicó; −1 = ninguna. · Requested position (ms) the engine has not applied yet; −1 = none. */
    volatile int seekReq = -1;
    float volume = 1;

    int rate, channels;
    long durationUs;
    /** ReplayGain: pista, álbum, pico de pista, pico de álbum (NaN si no hay). · ReplayGain: track, album, track peak, album peak (NaN if missing). */
    double[] rg;

    private MediaExtractor ex;
    private MediaCodec codec;
    private ByteBuffer[] inBufs, outBufs;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private boolean inputDone, outputDone;
    /** Tras un salto: se descarta lo anterior a este instante (salto exacto a la muestra). · After a seek: everything before this instant is discarded (exact sample seek). */
    private long discardUntilUs = -1;
    private ByteBuffer raw;

    @Override public void open(final String path, final Callback cb) {
        this.cb = cb;
        this.path = path;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    prepare();
                } catch (Throwable e) {
                    android.util.Log.w("motor", "no se pudo abrir " + path + ": " + e);
                    closeCodec();
                    failed = true;
                    post(new Runnable() { @Override public void run() { if (!released) cb.onError(DspDeck.this); } });
                    return;
                }
                if (released) { closeCodec(); failed = true; return; }
                prepared = true;
                post(new Runnable() { @Override public void run() { if (!released) cb.onPrepared(DspDeck.this); } });
            }
        }, "abrir pista");
        t.start();
    }

    /** Solo para medir el volumen (Nivel): sin registro ni etiquetas. · Only for volume measurement (Nivel): no log, no tags. */
    private boolean medir;

    boolean abrirParaMedir(String p) {
        path = p;
        medir = true;
        try { prepare(); return true; } catch (Exception e) { closeCodec(); return false; }
    }

    private void prepare() throws Exception {
        ex = new MediaExtractor();
        ex.setDataSource(path);
        int track = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) { track = i; fmt = f; break; }
        }
        if (track < 0) throw new IllegalStateException("sin pista de audio");
        ex.selectTrack(track);
        rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        durationUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
        String mime = fmt.getString(MediaFormat.KEY_MIME);
        if (!medir) android.util.Log.i("motor", "abrir " + mime + " " + rate + " Hz " + channels + " canales: " + path);
        if (!"audio/raw".equals(mime)) {
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(fmt, null, null, 0);
            codec.start();
            inBufs = codec.getInputBuffers();
            outBufs = codec.getOutputBuffers();
        } else {
            raw = ByteBuffer.allocateDirect(512 * 1024).order(ByteOrder.LITTLE_ENDIAN);
        }
        if (medir) return;
        long t0 = android.os.SystemClock.uptimeMillis();
        rg = ReplayGain.read(path);
        // Sin etiquetas: la sonoridad medida en el propio Y1 (Nivel), llevada a −18 LUFS. · Without tags: loudness measured on the Y1 itself (Nivel), mapped to −18 LUFS.
        if (Double.isNaN(rg[0])) {
            double[] m = Nivel.pista(path);
            if (!Double.isNaN(m[0])) { rg[0] = Nivel.REF - m[0]; rg[2] = m[1]; }
            app.liquidy1.library.Library lib = app.liquidy1.library.Library.get();
            app.liquidy1.library.Library.Track t = lib.byPath.get(path.toLowerCase(java.util.Locale.ROOT));
            if (t != null) {
                double[] a = Nivel.album(lib.albumById.get(t.albumId));
                if (!Double.isNaN(a[0])) { rg[1] = Nivel.REF - a[0]; rg[3] = a[1]; }
            }
        }
        android.util.Log.i("motor", "ReplayGain " + (Double.isNaN(rg[0]) ? "sin etiquetas" : rg[0] + " dB")
                + " en " + (android.os.SystemClock.uptimeMillis() - t0) + " ms");
    }

    private static void post(Runnable r) { MAIN.post(r); }

    void postCompletion() {
        post(new Runnable() { @Override public void run() { if (!released) cb.onCompletion(DspDeck.this); } });
    }

    void postError() {
        post(new Runnable() { @Override public void run() { if (!released) cb.onError(DspDeck.this); } });
    }

    // --- Desde el hilo del motor · From the engine thread ---------------------------------
    /** Aplica un salto pendiente. · Applies a pending seek. */
    void applySeek(int ms) {
        long us = ms * 1000L;
        ex.seekTo(us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        if (codec != null) codec.flush();
        inputDone = outputDone = false;
        discardUntilUs = us;
    }

    /**
 * Lee hasta max cuadros estéreo de 16 bits en out (intercalados). Devuelve los
 * cuadros leídos, 0 si aún no hay nada y −1 al terminar la pista. Mono se
 * duplica; más de dos canales se queda con los dos primeros.
 *
 * Reads up to max interleaved 16-bit stereo frames into out. Returns the frames
 * read, 0 if nothing is ready yet, and −1 at the end of the track. Mono is
 * duplicated; more than two channels keeps the first two.
 */
    int read(short[] out, int max) {
        if (codec == null) return readRaw(out, max);
        if (outputDone) return -1;
        // Se llenan todos los búferes de entrada libres (no uno por llamada): con MP3, uno
        // por llamada y 5 ms de espera daba solo ~3,7× tiempo real.
        //
        // All free input buffers are filled (not one per call): with MP3, one per call
        // and a 5 ms wait gave only ~3.7× real time.
        for (int k = 0; k < 8 && !inputDone; k++) {
            int ii = codec.dequeueInputBuffer(k == 0 ? 2000 : 0);
            if (ii < 0) break;
            ByteBuffer b = inBufs[ii];
            b.clear();
            int n = ex.readSampleData(b, 0);
            if (n < 0) {
                codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                inputDone = true;
            } else {
                codec.queueInputBuffer(ii, 0, n, ex.getSampleTime(), 0);
                ex.advance();
            }
        }
        int oi = codec.dequeueOutputBuffer(info, medir ? 2000 : 5000);
        if (oi == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) { outBufs = codec.getOutputBuffers(); return 0; }
        if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            MediaFormat f = codec.getOutputFormat();
            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            return 0;
        }
        if (oi < 0) return 0;
        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
        ByteBuffer b = outBufs[oi];
        b.position(info.offset);
        b.limit(info.offset + info.size);
        int got = copy(b.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(), info.presentationTimeUs, out, max);
        codec.releaseOutputBuffer(oi, false);
        if (got == 0 && outputDone) return -1;
        return got;
    }

    private int readRaw(short[] out, int max) {
        raw.clear();
        int n = ex.readSampleData(raw, 0);
        if (n < 0) return -1;
        long t = ex.getSampleTime();
        raw.position(0);
        raw.limit(n);
        ex.advance();
        return copy(raw.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(), t, out, max);
    }

    /** Pasa un bloque PCM a estéreo; descarta lo anterior a un salto. · Converts a PCM block to stereo; drops anything before a seek. */
    private int copy(ShortBuffer sb, long ptsUs, short[] out, int max) {
        int ch = Math.max(1, channels);
        int frames = sb.remaining() / ch;
        int skip = 0;
        if (discardUntilUs >= 0) {
            if (ptsUs + frames * 1000000L / rate <= discardUntilUs) return 0;
            skip = (int) Math.max(0, (discardUntilUs - ptsUs) * rate / 1000000L);
            discardUntilUs = -1;
        }
        frames = Math.min(frames - skip, max);
        if (frames <= 0) return 0;
        sb.position(skip * ch);
        if (ch == 2) {
            sb.get(out, 0, frames * 2);
        } else {
            for (int i = 0; i < frames; i++) {
                short l = sb.get(), r = ch == 1 ? l : sb.get();
                for (int k = 2; k < ch; k++) sb.get();
                out[2 * i] = l;
                out[2 * i + 1] = r;
            }
        }
        return frames;
    }

    void closeCodec() {
        try { if (codec != null) { codec.stop(); codec.release(); } } catch (RuntimeException ignored) {}
        try { if (ex != null) ex.release(); } catch (RuntimeException ignored) {}
        codec = null;
        ex = null;
    }

    // --- Deck · Deck --------------------------------------------------------------------
    @Override public void start() { Motor.get().play(this); }

    @Override public void pause() { Motor.get().pause(this); }

    @Override public boolean isPlaying() { return playing; }

    @Override public void seekTo(int ms) { Motor.get().seek(this, Math.max(0, ms)); }

    @Override public int position() { return Motor.get().position(this); }

    @Override public int duration() { return (int) (durationUs / 1000); }

    @Override public void setVolume(float v) { volume = v; Motor.get().volume(this); }

    @Override public void setNext(Deck n) {
        next = n instanceof DspDeck ? (DspDeck) n : null;
        Motor.get().nextChanged(this);
    }

    @Override public void release() {
        released = true;
        Motor.get().release(this);
    }
}

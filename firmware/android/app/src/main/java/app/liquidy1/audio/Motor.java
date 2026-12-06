package app.liquidy1.audio;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;

/**
 * Motor de audio Liquid. Dos hilos:
 * - **Decodificador:** lee y decodifica por delante de lo que suena, hasta ~3 s,
 *   en una cola de bloques PCM de 16 bits. Así un atasco de la tarjeta (FAT en
 *   SD se para a veces cientos de ms) no se oye. Al acabar una pista sigue con la
 *   siguiente si ya está preparada: sin huecos.
 * - **Salida:** toma bloques, los pasa por {@link Dsp} y los escribe en un
 *   AudioTrack de ~250 ms, así los ajustes se oyen enseguida. Solo escribe lo
 *   que cabe: nunca queda bloqueada en write().
 *
 * Calidad, por orden:
 * - Todo en neutro y fuente de 16 bits: las muestras salen tal cual (bit a bit).
 * - Si no, cálculo en doble precisión y, al volver a 16 bits, dither TPDF (con
 *   modelado de ruido opcional), nunca truncado.
 * - Fuentes de más de 48 kHz (el máximo de AudioTrack en Android 4.2): diezmado
 *   2:1 con FIR de fase lineal (Kaiser, ≈ 100 dB de rechazo), no el remuestreador
 *   del sistema.
 *
 * Liquid audio engine. Two threads:
 * - **Decoder:** reads and decodes ahead of what is playing, up to ~3 s, into a
 *   queue of 16-bit PCM blocks. That way a card stall (FAT on SD sometimes stops
 *   for hundreds of ms) is not heard. When a track ends it continues with the
 *   next one if it is already prepared: no gaps.
 * - **Output:** takes blocks, runs them through {@link Dsp} and writes them to a
 *   ~250 ms AudioTrack, so settings are heard right away. It only writes what
 *   fits: it never blocks in write().
 *
 * Quality, in order:
 * - Everything neutral and a 16-bit source: samples go out as-is (bit-exact).
 * - Otherwise, double-precision math and, on the way back to 16 bits, TPDF
 *   dither (with optional noise shaping), never truncation.
 * - Sources above 48 kHz (the AudioTrack maximum on Android 4.2): 2:1
 *   decimation with a linear-phase FIR (Kaiser, ≈ 100 dB rejection), not the
 *   system resampler.
 */
public final class Motor {
    private static Motor instance;

    public static synchronized Motor get() {
        if (instance == null) {
            instance = new Motor();
            Thread d = new Thread(new Runnable() { @Override public void run() { instance.decodeLoop(); } }, "decodificador");
            Thread o = new Thread(new Runnable() { @Override public void run() { instance.outputLoop(); } }, "motor de audio");
            d.start();
            o.start();
        }
        return instance;
    }

    /** Un ajuste de sonido cambió: se aplica al momento sobre lo que suena. · A sound setting changed: applied immediately to what is playing. */
    public static void settingsChanged() {
        Motor m = instance;
        if (m == null) return;
        m.cfg = Dsp.Config.read();
        m.cfgVer++;
        synchronized (m.lock) { m.lock.notifyAll(); }
    }

    /** Aleatorio activo: para ReplayGain «Pista en aleatorio». · Shuffle on: for ReplayGain «Pista en aleatorio». */
    public static volatile boolean shuffle;

    /** Qué hace ahora la salida, para Ajustes → Sonido (bit a bit, dither, diezmado). · What the output is doing now, for Ajustes → Sonido (bit-exact, dither, decimation). */
    public static volatile String status = "Sin sonar";
    private int statusKey = -1;

    private static String khz(int rate) {
        String s = String.format(java.util.Locale.ROOT, "%.1f", rate / 1000.0).replace('.', ',');
        return (s.endsWith(",0") ? s.substring(0, s.length() - 2) : s) + " kHz";
    }

    private void status(boolean bypass, int srcRate, int rate) {
        int key = (bypass ? 1 : 2) + srcRate * 4 + cfg.dither() * 2_000_000;
        if (key == statusKey) return;
        statusKey = key;
        // Corto: cabe en la vista previa de Ajustes. · Short: fits in the Settings preview.
        if (bypass) { status = "Bit a bit · " + khz(rate); return; }
        if (srcRate != rate) { status = khz(srcRate) + " → " + khz(rate); return; }
        status = "64 → 16 bits · " + new String[]{"TPDF", "TPDF modelado", "sin dither"}[cfg.dither()];
    }

    // --- Cola de bloques · Block queue -----------------------------------------------------
    private static final int BLOCK = 8192, POOL = 48, MAX_READ = 65536;
    /** Lo que se decodifica por delante: unos 3 s a 44,1 kHz. · What is decoded ahead: about 3 s at 44.1 kHz. */
    private static final int AHEAD = 132300;

    private static final class Block {
        DspDeck deck;
        /** Dónde empieza el bloque en {@link #ring} (en muestras). · Where the block starts in {@link #ring} (in samples). */
        int base;
        int frames;
        boolean eos;
    }

    private final short[] ring = new short[POOL * BLOCK * 2];
    private final Object lock = new Object();
    private final ArrayDeque<Block> queue = new ArrayDeque<>(), pool = new ArrayDeque<>();
    private int queued;
    private final ArrayList<DspDeck> toRelease = new ArrayList<>();

    // Bajo lock. · Under lock.
    private DspDeck cur;          // lo que suena (o sonará) · what is playing (or will play)
    private DspDeck dec;          // lo que se decodifica · what is being decoded
    private DspDeck lastEos;      // la última pista cuyo final ya está en la cola · the last track whose end is already in the queue
    private boolean decDone;      // dec llegó al final y no hay siguiente · dec reached the end and there is no next
    private int epoch;            // sube con cada vaciado (pista nueva, salto) · increments on every flush (new track, seek)
    private boolean flushOut;
    private int startMs;

    private volatile Dsp.Config cfg = Dsp.Config.read();
    private volatile int cfgVer;

    private Motor() {
        // Un solo arreglo para todos los bloques: 48 reservas de 32 KB disparaban
        // 48 GC seguidos de Dalvik y cortes en el primer segundo.
        //
        // One array for all blocks: 48 reservations of 32 KB triggered 48 back-to-back
        // Dalvik GCs and dropouts in the first second.
        for (int i = 0; i < POOL; i++) { Block b = new Block(); b.base = i * BLOCK * 2; pool.add(b); }
    }

    /** Vacía la cola y empieza de nuevo en d (bajo lock). · Empties the queue and starts over at d (under lock). */
    private void flushTo(DspDeck d) {
        epoch++;
        while (!queue.isEmpty()) recycle(queue.poll());
        queued = 0;
        dec = d;
        decDone = false;
        lastEos = null;
        flushOut = true;
        startMs = d != null && d.seekReq >= 0 ? d.seekReq : 0;
        pendingFlushMs = startMs;
        lock.notifyAll();
    }

    private void recycle(Block b) {
        b.deck = null;
        b.frames = 0;
        b.eos = false;
        pool.add(b);
    }

    // --- Desde el hilo principal · From the main thread ---------------------------------------
    void play(DspDeck d) {
        synchronized (lock) {
            if (cur != d) {
                if (cur != null) cur.playing = false;
                cur = d;
                flushTo(d);
            }
            d.playing = true;
            lock.notifyAll();
        }
    }

    void pause(DspDeck d) {
        synchronized (lock) {
            d.playing = false;
            lock.notifyAll();
        }
    }

    void seek(DspDeck d, int ms) {
        synchronized (lock) {
            d.seekReq = ms;
            if (d == cur) flushTo(d);
            lock.notifyAll();
        }
    }

    void volume(DspDeck d) {
        if (d == cur) dsp.setVolume(d.volume);
    }

    /** Player cambió la siguiente pista de d: si el decodificador ya acabó d, sigue con ella. · Player changed d's next track: if the decoder already finished d, it continues with it. */
    void nextChanged(DspDeck d) {
        synchronized (lock) {
            DspDeck n = d.next;
            if (n != null && n.prepared && !n.released && (dec == null || decDone) && lastEos == d) {
                dec = n;
                decDone = false;
            }
            lock.notifyAll();
        }
    }

    void release(DspDeck d) {
        synchronized (lock) {
            d.playing = false;
            if (cur == d) { cur = null; flushTo(null); }
            if (dec == d) {
                // Era la siguiente, ya decodificándose: fuera sus bloques. · It was the next one, already being decoded: drop its blocks.
                Iterator<Block> it = queue.iterator();
                while (it.hasNext()) {
                    Block b = it.next();
                    if (b.deck == d) { it.remove(); queued -= b.frames; recycle(b); }
                }
                dec = null;
                decDone = true;
            }
            toRelease.add(d);
            lock.notifyAll();
        }
    }

    int position(DspDeck d) {
        long head = headCache;
        int rate = outRate;
        if (d == doneDeck && doneAtFrame >= 0) {
            return prevStartMs + (int) ((Math.min(head, doneAtFrame) - prevStartFrame) * 1000 / rate);
        }
        if (d == cur) {
            if (pendingFlushMs >= 0) return pendingFlushMs;
            if (doneAtFrame >= 0) return 0;
            return curStartMs + (int) (Math.max(0, head - curStartFrame) * 1000 / rate);
        }
        return Math.max(0, d.seekReq);
    }

    // --- Hilo decodificador · Decoder thread -------------------------------------------------------
    private final short[] tmp = new short[MAX_READ * 2];

    private void decodeLoop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        while (true) {
            DspDeck d;
            int ep, sr;
            try {
                synchronized (lock) {
                    while (true) {
                        Iterator<DspDeck> it = toRelease.iterator();
                        while (it.hasNext()) {
                            DspDeck r = it.next();
                            if (r == dec) continue;
                            if (r.prepared || r.failed) { r.closeCodec(); it.remove(); }
                        }
                        if (dec != null && !decDone && queued < AHEAD && pool.size() > MAX_READ / BLOCK + 1) break;
                        lock.wait();
                    }
                    d = dec;
                    ep = epoch;
                    sr = d.seekReq;
                    d.seekReq = -1;
                }
            } catch (InterruptedException e) {
                return;
            }
            int n;
            try {
                if (sr >= 0) d.applySeek(sr);
                n = d.read(tmp, MAX_READ);
            } catch (Throwable e) {
                android.util.Log.e("motor", "no se pudo decodificar " + d.path, e);
                synchronized (lock) { if (dec == d) { dec = null; decDone = true; } }
                d.postError();
                continue;
            }
            synchronized (lock) {
                if (ep != epoch || dec != d) continue;      // se vació mientras tanto: fuera · it was flushed meanwhile: drop
                if (n < 0) {
                    Block e = pool.poll();
                    e.deck = d;
                    e.eos = true;
                    queue.add(e);
                    lastEos = d;
                    DspDeck nx = d.next;
                    if (nx != null && nx.prepared && !nx.released) dec = nx; else decDone = true;
                } else if (n > 0) {
                    int off = 0;
                    Block last = queue.peekLast();
                    while (off < n) {
                        Block b = last != null && last.deck == d && !last.eos && last.frames < BLOCK ? last : pool.poll();
                        if (b != last) { b.deck = d; queue.add(b); }
                        int k = Math.min(BLOCK - b.frames, n - off);
                        System.arraycopy(tmp, off * 2, ring, b.base + b.frames * 2, k * 2);
                        b.frames += k;
                        off += k;
                        queued += k;
                        last = b;
                    }
                }
                lock.notifyAll();
            }
        }
    }

    // --- Hilo de salida · Output thread -------------------------------------------------------------
    private final Dsp dsp = new Dsp();
    private int appliedVer = -1, appliedRate = -1;
    private AudioTrack track;
    private int trackRate, bufFrames;
    private long written;
    private volatile long headCache;
    private volatile long curStartFrame;
    private volatile int curStartMs;
    /** Tras un vaciado, la posición que se muestra hasta que la salida lo atienda. · After a flush, the position shown until the output catches up. */
    private volatile int pendingFlushMs = -1;
    private volatile DspDeck doneDeck;
    private volatile long doneAtFrame = -1, prevStartFrame;
    private volatile int prevStartMs;
    private volatile int outRate = 44100;
    private DspDeck rgFor, drainDeck;
    private boolean draining;
    private long drainTarget, lastHeadMove, lastHead;

    private final double[] work = new double[BLOCK * 2];
    private final short[] out = new short[BLOCK * 2];
    private int outOff, outLen, outRateStaged;
    private long procNanos, procFrames, statAt;

    private void outputLoop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
        while (true) {
            try {
                outputStep();
            } catch (InterruptedException e) {
                return;
            } catch (Throwable e) {
                android.util.Log.e("motor", "fallo en la salida", e);
                DspDeck c;
                synchronized (lock) { c = cur; if (cur != null) cur.playing = false; cur = null; flushTo(null); }
                if (c != null) c.postError();
            }
        }
    }

    private void outputStep() throws InterruptedException {
        DspDeck c;
        boolean flush;
        int start;
        synchronized (lock) {
            while (true) {
                c = cur;
                if (flushOut || doneAtFrame >= 0 || draining) break;
                if (c != null && c.playing) break;
                if (track != null && track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.pause();
                lock.wait();
            }
            flush = flushOut;
            flushOut = false;
            start = startMs;
        }

        if (flush) {
            // Pista nueva o salto: fuera lo que quedaba de antes. · New track or seek: drop what was left from before.
            finishPendingCompletion();
            destroyTrack();
            outOff = outLen = 0;
            draining = false;
            drainDeck = null;
            curStartFrame = 0;
            curStartMs = start;
            pendingFlushMs = -1;
            rgFor = null;
            if (block != null) { synchronized (lock) { recycle(block); lock.notifyAll(); } block = null; }
            if (c != null) dsp.setVolume(c.volume);
        }

        updateHead();
        if (doneAtFrame >= 0 && headCache >= doneAtFrame) finishPendingCompletion();

        if (c == null || !c.playing) {
            if (track != null && track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.pause();
            Thread.sleep(10);
            return;
        }

        if (draining) {
            ensurePlaying(true);
            if (outOff < outLen) { writeStaged(); return; }
            boolean stalled = SystemClock.uptimeMillis() - lastHeadMove > 1000;
            if (headCache >= drainTarget || stalled) {
                draining = false;
                endOfTrack(drainDeck);
            } else {
                Thread.sleep(10);
            }
            return;
        }

        // La salida sonando, con datos dentro y el cabezal quieto: el AudioTrack se
        // atascó (pasaba a veces al cambiar de canción: sonaba «en play» pero mudo,
        // y pausa/play no lo arreglaba, solo un salto). Se rehace como un salto.
        //
        // Output playing, with data inside and the head still: the AudioTrack got
        // stuck (it happened sometimes on track change: it looked «playing» but was
        // mute, and pause/play did not fix it, only a seek). It is rebuilt as a seek.
        if (track != null && track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING
                && written > headCache && SystemClock.uptimeMillis() - lastHeadMove > STALL_MS) {
            recover(c, "cabezal quieto");
            return;
        }

        if (outOff < outLen) {
            if (!ensureTrack(outRateStaged)) { recover(c, "no se pudo crear el AudioTrack"); return; }
            writeStaged();
            ensurePlaying(false);
            return;
        }

        // Se procesa en tramos de 1024 cuadros (23 ms): poca latencia entre escrituras. · Processed in 1024-frame chunks (23 ms): low latency between writes.
        if (block == null) {
            synchronized (lock) {
                block = queue.poll();
                if (block == null) { lock.wait(20); return; }
                queued -= block.frames;
                lock.notifyAll();
            }
            blockOff = 0;
        }
        Block b = block;
        boolean done = true;
        try {
            if (b.eos) { endOfStream(b.deck); return; }
            if (b.deck != c) return;
            int k = Math.min(CHUNK, b.frames - blockOff);
            prepare(c, ring, b.base / 2 + blockOff, k, effectiveRate(c.rate));
            blockOff += k;
            done = blockOff >= b.frames;
        } finally {
            if (done) { block = null; synchronized (lock) { recycle(b); lock.notifyAll(); } }
        }
    }

    private static final int CHUNK = 1024;
    private Block block;
    private int blockOff;

    /** Al empezar, el track espera a tener medio búfer: sin vacíos al arrancar. · On start, the track waits until it has half a buffer: no gaps at startup. */
    private void ensurePlaying(boolean force) {
        if (track == null || track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) return;
        if (force || written - headCache >= bufFrames / 2) {
            track.play();
            lastHeadMove = SystemClock.uptimeMillis();   // tras una pausa el cabezal arranca de nuevo · after a pause the head starts again
        }
    }

    /** Escribe lo preparado que quepa, sin bloquear. · Writes as much prepared data as fits, without blocking. */
    private void writeStaged() throws InterruptedException {
        if (!ensureTrack(outRateStaged)) { recover(cur, "no se pudo crear el AudioTrack"); return; }
        long free = bufFrames - (written - headCache);
        if (free < 256) { Thread.sleep(Math.max(2, (256 - free) * 1000 / trackRate)); return; }
        int n = (int) Math.min(free, outLen - outOff);
        int w = track.write(out, outOff * 2, n * 2);
        if (w > 0) { written += w / 2; outOff += w / 2; }
        else if (w < 0) recover(cur, "write() = " + w);
    }

    /** Sin avanzar este tiempo con la salida en marcha, se da por atascada. · If it does not advance this long with the output running, it is considered stuck. */
    private static final long STALL_MS = 700;
    private long lastRecover;

    /**
     * Rehace la salida en la posición que se oía, como un salto (que es lo que
     * arreglaba el silencio a mano): AudioTrack nuevo, cola nueva y el
     * decodificador recolocado.
     *
     * Rebuilds the output at the position that was heard, like a seek (which is
     * what fixed the silence by hand): new AudioTrack, new queue and the decoder
     * repositioned.
     */
    private void recover(DspDeck c, String why) throws InterruptedException {
        if (c == null) return;
        int pos = Math.max(0, curStartMs + (int) (Math.max(0, headCache - curStartFrame) * 1000 / Math.max(1, outRate)));
        android.util.Log.w("motor", "salida atascada (" + why + "): se rehace en " + pos + " ms");
        destroyTrack();
        // Si vuelve a fallar enseguida (el sistema no da AudioTrack), sin bucle a tope. · If it fails again soon (the system gives no AudioTrack), no tight loop.
        long now = SystemClock.uptimeMillis();
        if (now - lastRecover < 1000) Thread.sleep(250);
        lastRecover = now;
        synchronized (lock) {
            if (cur != c) return;
            c.seekReq = pos;
            flushTo(c);
        }
    }

    /** Fin de la pista d en la cola: la siguiente sigue sin hueco, o se espera a que se oiga todo. · End of track d in the queue: the next one continues without a gap, or it waits to hear everything. */
    private void endOfStream(DspDeck d) {
        DspDeck nx = d.next;
        boolean nextQueued;
        synchronized (lock) {
            Block f = queue.peekFirst();
            nextQueued = nx != null && nx.prepared && !nx.released && (dec == nx || (f != null && f.deck == nx));
        }
        if (nextQueued && track != null && effectiveRate(nx.rate) == trackRate) {
            prevStartFrame = curStartFrame;
            prevStartMs = curStartMs;
            doneDeck = d;
            doneAtFrame = written;
            synchronized (lock) {
                d.playing = false;
                nx.playing = true;
                cur = nx;
            }
            curStartFrame = written;
            curStartMs = 0;
            dsp.setVolume(nx.volume);
            return;
        }
        // Fin de verdad (u otra frecuencia): un poco de silencio empuja la cola y se espera a oírla. · Real end (or another sample rate): a little silence pushes the queue and waits to hear it.
        drainTarget = written;
        drainDeck = d;
        int pad = Math.min(BLOCK, Math.max(256, bufFrames / 2));
        java.util.Arrays.fill(out, 0, pad * 2, (short) 0);
        outOff = 0;
        outLen = pad;
        outRateStaged = track != null ? trackRate : effectiveRate(d.rate);
        draining = true;
        lastHeadMove = SystemClock.uptimeMillis();
    }

    /** La pista terminó y ya se oyó entera. · The track ended and was fully heard. */
    private void endOfTrack(DspDeck d) {
        if (d == null) return;
        DspDeck nx = d.next;
        synchronized (lock) {
            d.playing = false;
            Block f = queue.peekFirst();
            if (nx != null && nx.prepared && !nx.released && (dec == nx || (f != null && f.deck == nx))) {
                // La siguiente ya está en la cola (otra frecuencia de muestreo): sigue sola. · The next one is already in the queue (another sample rate): it continues on its own.
                nx.playing = true;
                cur = nx;
            }
        }
        destroyTrack();
        curStartFrame = 0;
        curStartMs = 0;
        d.postCompletion();
    }

    /** Pasa un bloque a out: tal cual o por la cadena DSP. · Moves a block to out: as-is or through the DSP chain. */
    private void prepare(DspDeck c, short[] pcm, int off, int n, int rate) {
        int ver = cfgVer;
        if (ver != appliedVer || rate != appliedRate) {
            dsp.configure(cfg, rate);
            appliedVer = ver;
            appliedRate = rate;
            rgFor = null;
        }
        if (rgFor != c) { dsp.setReplayGainDb(replayGainDb(c)); rgFor = c; }
        outRateStaged = rate;

        boolean decimate = c.rate > 48000;
        if (!decimate && dsp.neutral()) {
            status(true, c.rate, rate);
            System.arraycopy(pcm, off * 2, out, 0, n * 2);
            outOff = 0;
            outLen = n;
            return;
        }
        long t0 = System.nanoTime();
        for (int i = 0, j = off * 2; i < n * 2; i++, j++) work[i] = pcm[j] * (1.0 / 32768.0);
        int frames = n;
        if (decimate) {
            int r = c.rate;
            frames = decim.process(work, n);
            r /= 2;
            while (r > 48000) { frames = decim2.process(work, frames); r /= 2; }
        }
        dsp.process(work, frames);
        quantize(frames);
        status(false, c.rate, rate);
        outOff = 0;
        outLen = frames;
        procNanos += System.nanoTime() - t0;
        procFrames += frames;
        long now = SystemClock.uptimeMillis();
        if (statAt == 0) statAt = now;                    // la primera medida incluye el arranque del JIT · the first measurement includes JIT startup
        if (now - statAt > 30000 && procFrames > 0) {
            android.util.Log.i("motor", String.format(java.util.Locale.ROOT, "DSP: %.1f %% de un núcleo a %d Hz, limitador %d, recortes %d",
                    100.0 * procNanos / 1e9 / (procFrames / (double) rate), rate, dsp.limited, clips));
            procNanos = procFrames = 0;
            clips = 0;
            dsp.limited = 0;
            statAt = now;
        }
    }

    // --- Vuelta a 16 bits · Back to 16 bits --------------------------------------------------------
    private int seed = 0x2545F491;
    private double errL, errR;
    private int clips;

    /**
     * A 16 bits. TPDF: la diferencia de dos uniformes de 16 bits (de un solo número
     * aleatorio) da ruido triangular de ±1 LSB. Con modelado, el error de cada
     * muestra se resta de la siguiente: el ruido se va a los agudos, donde se oye menos.
     *
     * To 16 bits. TPDF: the difference of two 16-bit uniforms (from a single random
     * number) gives ±1 LSB triangular noise. With shaping, each sample's error is
     * subtracted from the next: the noise moves to the highs, where it is less audible.
     */
    private void quantize(int frames) {
        final int mode = cfg.dither();
        final double[] w = work;
        final short[] o = out;
        int sd = seed, cl = 0;
        double eL = errL, eR = errR;
        for (int i = 0, m = frames * 2; i < m; i++) {
            double x = w[i] * 32768.0;
            if (mode != 2) {
                sd ^= sd << 13; sd ^= sd >>> 17; sd ^= sd << 5;
                double t = ((sd & 0xFFFF) - (sd >>> 16 & 0xFFFF)) * (1.0 / 65536.0);
                if (mode == 1) {
                    if ((i & 1) == 0) { x -= eL; double v = x; x = v + t; int q = (int) (x + 32768.5) - 32768; eL = q - v; }
                    else { x -= eR; double v = x; x = v + t; int q = (int) (x + 32768.5) - 32768; eR = q - v; }
                } else {
                    x += t;
                }
            }
            int q;
            if (x >= 32767) { q = 32767; if (x > 32767.5) cl++; }
            else if (x <= -32768) { q = -32768; if (x < -32768.5) cl++; }
            else q = (int) (x + 32768.5) - 32768;
            o[i] = (short) q;
        }
        seed = sd;
        errL = eL;
        errR = eR;
        clips += cl;
    }

    // --- ReplayGain · ReplayGain -------------------------------------------------------------------
    private double replayGainDb(DspDeck c) {
        Dsp.Config k = cfg;
        // El del perfil manda (Voz clara, Noche); si no, el volumen parejo de Sonido. · The profile's value wins (Voz clara, Noche); otherwise, Sonido's even volume.
        int mode = k.rg > 0 ? k.rg : Nivel.modo();
        if (mode == 0 || c.rg == null) return 0;
        boolean album = mode == 2 || (mode == 3 && !shuffle);
        double g = album && !Double.isNaN(c.rg[1]) ? c.rg[1] : c.rg[0];
        double peak = album && !Double.isNaN(c.rg[3]) ? c.rg[3] : c.rg[2];
        if (Double.isNaN(g)) return 0;
        g += k.rgPreamp / 10.0;
        if (k.rgNoClip == 0 && !Double.isNaN(peak) && peak > 0) g = Math.min(g, -20 * Math.log10(peak));
        return g;
    }

    // --- AudioTrack · AudioTrack ------------------------------------------------------------------
    private static int effectiveRate(int r) {
        while (r > 48000) r /= 2;
        return r;
    }

    private final Decimator decim = new Decimator(), decim2 = new Decimator();

    /** false si el sistema no dio un AudioTrack utilizable. · false if the system gave no usable AudioTrack. */
    private boolean ensureTrack(int rate) {
        if (track != null && trackRate == rate) return true;
        destroyTrack();
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        int bytes = Math.max(min * 2, rate / 4 * 4);          // ≈ 250 ms: los ajustes se oyen enseguida · ≈ 250 ms: settings are heard right away
        AudioTrack t;
        try {
            t = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT, bytes, AudioTrack.MODE_STREAM);
        } catch (IllegalArgumentException e) {
            return false;
        }
        // Sin inicializar, write() devuelve error y play() no suena: era un silencio «en play». · Uninitialized, write() returns an error and play() is silent: that was a «playing» silence.
        if (t.getState() != AudioTrack.STATE_INITIALIZED) { t.release(); return false; }
        track = t;
        trackRate = rate;
        outRate = rate;
        bufFrames = bytes / 4;
        written = 0;
        headCache = 0;
        lastHead = 0;
        lastHeadMove = SystemClock.uptimeMillis();
        decim.reset();
        decim2.reset();
        android.util.Log.i("motor", "AudioTrack " + rate + " Hz, búfer " + bufFrames + " cuadros (nativo "
                + AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC) + " Hz)");
        return true;
    }

    private void destroyTrack() {
        if (track == null) return;
        try { track.pause(); track.flush(); } catch (IllegalStateException ignored) {}
        track.release();
        track = null;
        written = 0;
        headCache = 0;
    }

    private void updateHead() {
        if (track == null) return;
        long h = track.getPlaybackHeadPosition() & 0xFFFFFFFFL;
        if (h != lastHead) { lastHead = h; lastHeadMove = SystemClock.uptimeMillis(); }
        headCache = h;
    }

    private void finishPendingCompletion() {
        DspDeck d = doneDeck;
        if (d != null && doneAtFrame >= 0) d.postCompletion();
        doneDeck = null;
        doneAtFrame = -1;
    }

    /**
     * Diezmado 2:1 con FIR de fase lineal de 127 coeficientes (ventana de Kaiser,
     * β = 10): banda pasante hasta el 0,45 de la nueva frecuencia, ≈ 100 dB de rechazo.
     *
     * 2:1 decimation with a 127-tap linear-phase FIR (Kaiser window, β = 10):
     * passband up to 0.45 of the new rate, ≈ 100 dB rejection.
     */
    private static final class Decimator {
        private static final double[] H;
        private static final int N = 127;
        static {
            H = new double[N];
            int m = (N - 1) / 2;
            double fc = 0.2425, beta = 10, sum = 0;
            for (int k = 0; k < N; k++) {
                int t = k - m;
                double s = t == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * t) / (Math.PI * t);
                double r = 2.0 * k / (N - 1) - 1;
                H[k] = s * bessel0(beta * Math.sqrt(Math.max(0, 1 - r * r))) / bessel0(beta);
                sum += H[k];
            }
            for (int k = 0; k < N; k++) H[k] /= sum;
        }

        private static double bessel0(double x) {
            double s = 1, t = 1;
            for (int k = 1; k < 30; k++) { t *= (x / (2 * k)) * (x / (2 * k)); s += t; }
            return s;
        }

        private final double[] hl = new double[N * 2], hr = new double[N * 2];
        private int pos, phase;

        void reset() { java.util.Arrays.fill(hl, 0); java.util.Arrays.fill(hr, 0); pos = 0; phase = 0; }

        /** Diezma en el sitio; devuelve los cuadros nuevos. · Decimates in place; returns the new frames. */
        int process(double[] s, int n) {
            int o = 0;
            for (int i = 0; i < n; i++) {
                double l = s[2 * i], r = s[2 * i + 1];
                hl[pos] = hl[pos + N] = l;
                hr[pos] = hr[pos + N] = r;
                pos = (pos + 1) % N;
                phase ^= 1;
                if (phase == 0) {
                    double al = 0, ar = 0;
                    for (int k = 0; k < N; k++) { double h = H[k]; al += h * hl[pos + k]; ar += h * hr[pos + k]; }
                    s[2 * o] = al;
                    s[2 * o + 1] = ar;
                    o++;
                }
            }
            return o;
        }
    }
}

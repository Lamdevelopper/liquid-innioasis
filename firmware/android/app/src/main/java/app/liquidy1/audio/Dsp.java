package app.liquidy1.audio;

/**
 * Cadena de sonido del motor Liquid, en el orden de Rockbox:
 * precorte/ReplayGain → graves y agudos → ecualizador → menos fatiga → graves
 * perceptuales → canales y ancho → balance → crossfeed → surround Haas →
 * compresor → volumen → limitador de seguridad. Todo en doble precisión sobre
 * muestras estéreo intercaladas en [−1, 1].
 *
 * Se procesa por bloques y etapa por etapa, con los coeficientes en variables
 * locales: Dalvik no integra llamadas pequeñas, y así la cadena entera cabe en
 * el MT6572 sin cortes. Vive en el hilo de salida; la configuración llega como
 * una instantánea ({@link Config}).
 *
 * Liquid engine sound chain, in Rockbox order: precut/ReplayGain → bass and
 * treble → equalizer → less fatigue → perceptual bass → channels and width →
 * balance → crossfeed → Haas surround → compressor → volume → safety limiter.
 * All in double precision on interleaved stereo samples in [−1, 1].
 *
 * Processed in blocks and stage by stage, with coefficients in local variables:
 * Dalvik does not inline small calls, which keeps the whole chain within the
 * MT6572 without dropouts. Runs on the output thread; configuration arrives as a
 * snapshot ({@link Config}).
 */
final class Dsp {

    /** Instantánea de los ajustes: se lee en el hilo principal y se pasa entera. · Snapshot of the settings: read on the main thread and passed whole. */
    static final class Config {
        int precut, autoHeadroom, bass, treble, bassCut, trebleCut, balance, channels, width;
        int xf, xfDirect, xfCross, xfHfAtt, xfHfCut;
        int eq, eqPrecut;
        final int[] eqG = new int[Ajustes.BANDS], eqF = new int[Ajustes.BANDS], eqQ = new int[Ajustes.BANDS];
        int comp, compMakeup, compRatio, compKnee, compAttack, compRelease;
        int haas, haasBal, haasF1, haasF2, haasSide, haasMix;
        int pbe, pbePrecut, afr;
        int rg, rgPreamp, rgNoClip, ditherMode;

        /** 0 = TPDF, 1 = TPDF con modelado de ruido, 2 = sin dither. · 0 = TPDF, 1 = TPDF with noise shaping, 2 = no dither. */
        int dither() { return ditherMode; }

        static Config read() {
            Config c = new Config();
            c.precut = Ajustes.PRECUT.get(); c.autoHeadroom = Ajustes.AUTO_HEADROOM.get();
            c.bass = Ajustes.BASS.get(); c.treble = Ajustes.TREBLE.get();
            c.bassCut = Ajustes.BASS_CUT.get(); c.trebleCut = Ajustes.TREBLE_CUT.get();
            c.balance = Ajustes.BALANCE.get(); c.channels = Ajustes.CHANNELS.get(); c.width = Ajustes.WIDTH.get();
            c.xf = Ajustes.XF.get(); c.xfDirect = Ajustes.XF_DIRECT.get(); c.xfCross = Ajustes.XF_CROSS.get();
            c.xfHfAtt = Ajustes.XF_HF_ATT.get(); c.xfHfCut = Ajustes.XF_HF_CUT.get();
            c.eq = Ajustes.EQ.get(); c.eqPrecut = Ajustes.EQ_PRECUT.get();
            for (int b = 0; b < Ajustes.BANDS; b++) {
                c.eqG[b] = Ajustes.EQ_GAIN[b].get(); c.eqF[b] = Ajustes.EQ_FREQ[b].get(); c.eqQ[b] = Ajustes.EQ_Q[b].get();
            }
            c.comp = Ajustes.COMP.get(); c.compMakeup = Ajustes.COMP_MAKEUP.get(); c.compRatio = Ajustes.COMP_RATIO.get();
            c.compKnee = Ajustes.COMP_KNEE.get(); c.compAttack = Ajustes.COMP_ATTACK.get(); c.compRelease = Ajustes.COMP_RELEASE.get();
            c.haas = Ajustes.HAAS.get(); c.haasBal = Ajustes.HAAS_BAL.get(); c.haasF1 = Ajustes.HAAS_F1.get();
            c.haasF2 = Ajustes.HAAS_F2.get(); c.haasSide = Ajustes.HAAS_SIDE.get(); c.haasMix = Ajustes.HAAS_MIX.get();
            c.pbe = Ajustes.PBE.get(); c.pbePrecut = Ajustes.PBE_PRECUT.get(); c.afr = Ajustes.AFR.get();
            c.rg = Ajustes.RG.get(); c.rgPreamp = Ajustes.RG_PREAMP.get(); c.rgNoClip = Ajustes.RG_NOCLIP.get();
            c.ditherMode = Ajustes.DITHER.get();
            return c;
        }
    }

    private Config cfg;
    private int fs;

    // Filtros en serie (tono, ecualizador, menos fatiga): coeficientes y estado planos. · Serial filters (tone, equalizer, less fatigue): flat coefficient and state arrays.
    private static final int MAXST = 2 + Ajustes.BANDS + 2;
    private final double[] co = new double[MAXST * 5], st = new double[MAXST * 4];
    private int linCount;
    private final Biquad calc = new Biquad();
    private final Biquad[] curve = new Biquad[MAXST];
    private double preGain = 1, basePre = 1, rgGain = 1;

    // Graves perceptuales: tres filtros mono (paso bajo, paso alto, paso bajo). · Perceptual bass: three mono filters (low-pass, high-pass, low-pass).
    private final double[] pco = new double[15], pst = new double[6];
    private double pbeLevel;

    // Canales y balance. · Channels and balance.
    private double mLL = 1, mLR, mRL, mRR = 1, balL = 1, balR = 1;
    private boolean matrixOn;

    // Crossfeed. · Crossfeed.
    private boolean xfOn;
    private double xfDirect, xfCross;
    private final double[] xco = new double[5], xst = new double[4];
    private final double[] xfBufL = new double[64], xfBufR = new double[64];
    private int xfDelay, xfPos;

    // Surround Haas. · Haas surround.
    private boolean haasOn, haasSide;
    private final double[] hco = new double[10], hst = new double[4];
    private double[] haasBuf = new double[1];
    private int haasDelay, haasPos;
    private double haasGl, haasGr, haasMix;

    // Compresor: ganancia calculada cada 16 muestras e interpolada. · Compressor: gain computed every 16 samples and interpolated.
    private boolean compOn, compSoft;
    private double compThr, compRatio, compMakeup, compAtt16, compRel16, compEnv, compGain = 1;

    // Volumen de los fundidos, con rampa: sin chasquidos. · Fade volume, ramped: no clicks.
    private volatile double volumeTarget = 1;
    private double volume = 1;

    // Limitador de seguridad a −0,3 dBFS: nunca un recorte duro. · Safety limiter at −0.3 dBFS: never a hard clip.
    private static final double LIMIT = 0.9660509;
    private double limEnv = 1, limRel;
    int limited;

    Dsp() {
        for (int i = 0; i < MAXST; i++) curve[i] = new Biquad();
    }

    void setVolume(double v) { volumeTarget = v; }

    void setReplayGainDb(double db) { rgGain = Math.pow(10, db / 20); recomputePre(); }

    private void recomputePre() { preGain = basePre * rgGain; if (Math.abs(preGain - 1) < 1e-12) preGain = 1; }

    /** Nada que hacer: el audio sale tal cual (bit a bit si la fuente es de 16 bits). · Nothing to do: audio goes out as-is (bit-exact if the source is 16-bit). */
    boolean neutral() {
        return cfg != null && linCount == 0 && preGain == 1 && pbeLevel == 0 && !matrixOn
                && !xfOn && !haasOn && !compOn && volume == 1 && volumeTarget == 1;
    }

    private static void put(double[] dst, int at, Biquad b) {
        dst[at] = b.b0; dst[at + 1] = b.b1; dst[at + 2] = b.b2; dst[at + 3] = b.a1; dst[at + 4] = b.a2;
    }

    /** Nueva configuración o nueva frecuencia de muestreo: recalcula coeficientes. · New configuration or sample rate: recomputes coefficients. */
    void configure(Config c, int sampleRate) {
        boolean newRate = sampleRate != fs;
        cfg = c;
        fs = sampleRate;
        double f = fs;
        if (newRate) {
            java.util.Arrays.fill(st, 0); java.util.Arrays.fill(pst, 0);
            java.util.Arrays.fill(xst, 0); java.util.Arrays.fill(hst, 0);
        }

        // Tono, ecualizador y menos fatiga: solo las etapas que hacen algo. · Tone, equalizer and less fatigue: only the stages that do something.
        int n = 0;
        if (c.bass != 0) curve[n++].lowShelf(f, c.bassCut, 0.707, c.bass / 10.0);
        if (c.treble != 0) curve[n++].highShelf(f, c.trebleCut, 0.707, c.treble / 10.0);
        if (c.eq == 1) {
            for (int b = 0; b < Ajustes.BANDS; b++) {
                if (c.eqG[b] == 0) continue;
                double q = c.eqQ[b] / 10.0, g = c.eqG[b] / 10.0;
                if (b == 0) curve[n++].lowShelf(f, c.eqF[b], q, g);
                else if (b == Ajustes.BANDS - 1) curve[n++].highShelf(f, c.eqF[b], q, g);
                else curve[n++].peaking(f, c.eqF[b], q, g);
            }
        }
        if (c.afr > 0) {
            curve[n++].peaking(f, 3300, 1.4, -1.5 * c.afr);
            curve[n++].highShelf(f, 8000, 0.707, -1.0 * c.afr);
        }
        for (int i = 0; i < n; i++) {
            put(co, i * 5, curve[i]);
            if (i >= linCount) { st[i * 4] = st[i * 4 + 1] = st[i * 4 + 2] = st[i * 4 + 3] = 0; }
        }
        linCount = n;

        // Canales: matriz 2 × 2 (como en Rockbox) y balance. · Channels: 2 × 2 matrix (as in Rockbox) and balance.
        double w = c.width / 100.0;
        switch (c.channels) {
            case 1: mLL = mLR = mRL = mRR = 0.5; break;                                     // mono · mono
            case 2: mLL = mRR = (1 + w) / 2; mLR = mRL = (1 - w) / 2; break;              // personalizado · custom
            case 3: mLL = 1; mLR = 0; mRL = 1; mRR = 0; break;                              // solo izquierdo · left only
            case 4: mLL = 0; mLR = 1; mRL = 0; mRR = 1; break;                              // solo derecho · right only
            case 5: mLL = 0.5; mLR = -0.5; mRL = -0.5; mRR = 0.5; break;                    // karaoke · karaoke
            default: mLL = mRR = 1; mLR = mRL = 0;
        }
        balL = c.balance > 0 ? 1 - c.balance / 100.0 : 1;
        balR = c.balance < 0 ? 1 + c.balance / 100.0 : 1;
        matrixOn = !(mLL == 1 && mRR == 1 && mLR == 0 && mRL == 0 && balL == 1 && balR == 1);

        // Graves perceptuales: armónicos de lo que hay por debajo de 120 Hz. · Perceptual bass: harmonics of what is below 120 Hz.
        pbeLevel = c.pbe / 100.0;
        if (pbeLevel > 0) {
            calc.lowPass(f, 120, 0.707); put(pco, 0, calc);
            calc.highPass(f, 90, 0.707); put(pco, 5, calc);
            calc.lowPass(f, 600, 0.707); put(pco, 10, calc);
        }

        // Crossfeed: el otro canal, retrasado 0,3 ms y con los agudos apagados. · Crossfeed: the other channel, delayed 0.3 ms and with treble rolled off.
        xfOn = c.xf > 0;
        if (xfOn) {
            double direct = c.xfDirect / 10.0, cross = c.xfCross / 10.0, att = c.xfHfAtt / 10.0, cut = c.xfHfCut;
            // Meier: 650 Hz y 9,5 dB entre directo y cruzado; el directo baja 2,5 dB para que el centro conserve su nivel. · Meier: 650 Hz and 9.5 dB between direct and cross; direct drops 2.5 dB so the center keeps its level.
            if (c.xf == 1) { direct = -2.5; cross = -12.0; att = -15.0; cut = 650; }
            xfDirect = Math.pow(10, direct / 20);
            xfCross = Math.pow(10, cross / 20);
            calc.highShelf(f, cut, 0.5, att);
            put(xco, 0, calc);
            xfDelay = Math.max(1, Math.min(xfBufL.length - 1, (int) Math.round(fs * 0.0003)));
        }

        // Surround Haas: una banda (F1–F2) retrasada que se suma a un lado y se resta del otro. · Haas surround: a delayed band (F1–F2) added to one side and subtracted from the other.
        haasOn = c.haas > 0 && c.haasMix > 0;
        if (haasOn) {
            haasSide = c.haasSide == 1;
            calc.highPass(f, c.haasF1, 0.707); put(hco, 0, calc);
            calc.lowPass(f, Math.max(c.haasF1 + 10, c.haasF2), 0.707); put(hco, 5, calc);
            int d = (int) Math.round(fs * c.haas / 1000.0);
            if (haasBuf.length < d + 1) haasBuf = new double[d + 1];
            haasDelay = d;
            haasPos %= d + 1;
            haasMix = c.haasMix / 100.0;
            haasGl = c.haasBal > 0 ? 1 - c.haasBal / 100.0 : 1;
            haasGr = c.haasBal < 0 ? 1 + c.haasBal / 100.0 : 1;
        }

        // Compresor (detector de pico enlazado en estéreo, en dB). · Compressor (stereo-linked peak detector, in dB).
        compOn = c.comp > 0;
        if (compOn) {
            compThr = -(c.comp - 1) * 3.0;
            compRatio = new double[]{2, 4, 6, 10, 1000}[c.compRatio];
            compSoft = c.compKnee == 1;
            compAtt16 = c.compAttack <= 0 ? 0 : Math.exp(-16.0 / (fs * c.compAttack / 1000.0));
            compRel16 = Math.exp(-16.0 / (fs * c.compRelease / 1000.0));
            compMakeup = c.compMakeup == 1 ? Math.pow(10, -gainComputer(0) / 20) : 1;
        }

        limRel = 1 - Math.exp(-1.0 / (fs * 0.05));

        // Margen automático: el pico de la curva de filtros más lo que suman el ancho
        // estéreo, el crossfeed y el Haas. Así el limitador casi nunca actúa.
        //
        // Auto headroom: the peak of the filter curve plus what stereo width,
        // crossfeed and Haas add. That way the limiter almost never engages.
        double headroom = 0;
        if (c.autoHeadroom == 0) {
            if (n > 0) {
                for (int k = 0; k <= 96; k++) {
                    double fr = 20 * Math.pow(1000, k / 96.0);
                    if (fr >= fs / 2.0) break;
                    double g = 0;
                    for (int i = 0; i < n; i++) g += curve[i].gainDb(f, fr);
                    headroom = Math.max(headroom, g);
                }
            }
            if (c.channels == 2 && w > 1) headroom += 20 * Math.log10(w);
            if (xfOn) headroom += Math.max(0, 20 * Math.log10(xfDirect + xfCross));
            if (haasOn) headroom += 20 * Math.log10(1 + haasMix * Math.max(haasGl, haasGr));
        }
        double preDb = c.precut / 10.0 - headroom + (c.eq == 1 ? c.eqPrecut / 10.0 : 0) + (c.pbe > 0 ? c.pbePrecut / 10.0 : 0);
        basePre = Math.pow(10, preDb / 20);
        recomputePre();
    }

    /** Reducción (dB, ≤ 0) para un nivel de entrada en dB. · Reduction (dB, ≤ 0) for an input level in dB. */
    private double gainComputer(double inDb) {
        double over = inDb - compThr, knee = compSoft ? 6 : 0;
        if (knee > 0 && Math.abs(over) <= knee / 2) {
            double x = over + knee / 2;
            return (1 / compRatio - 1) * x * x / (2 * knee);
        }
        return over > 0 ? over * (1 / compRatio - 1) : 0;
    }

    /** Procesa n cuadros estéreo intercalados, en el sitio. · Processes n interleaved stereo frames in place. */
    void process(double[] s, int n) {
        final int m = n * 2;

        final double pre = preGain;
        if (pre != 1) for (int j = 0; j < m; j++) s[j] *= pre;

        // Filtros en serie, uno por pasada. · Serial filters, one pass each.
        for (int k = 0; k < linCount; k++) {
            final int c5 = k * 5, s4 = k * 4;
            final double b0 = co[c5], b1 = co[c5 + 1], b2 = co[c5 + 2], a1 = co[c5 + 3], a2 = co[c5 + 4];
            double l1 = st[s4], l2 = st[s4 + 1], r1 = st[s4 + 2], r2 = st[s4 + 3];
            for (int j = 0; j < m; j += 2) {
                double x = s[j], y = b0 * x + l1;
                l1 = b1 * x - a1 * y + l2;
                l2 = b2 * x - a2 * y;
                s[j] = y;
                x = s[j + 1];
                y = b0 * x + r1;
                r1 = b1 * x - a1 * y + r2;
                r2 = b2 * x - a2 * y;
                s[j + 1] = y;
            }
            st[s4] = l1; st[s4 + 1] = l2; st[s4 + 2] = r1; st[s4 + 3] = r2;
        }

        if (pbeLevel > 0) pbe(s, m);

        if (matrixOn) {
            final double ll = mLL * balL, lr = mLR * balL, rl = mRL * balR, rr = mRR * balR;
            for (int j = 0; j < m; j += 2) {
                double l = s[j], r = s[j + 1];
                s[j] = l * ll + r * lr;
                s[j + 1] = l * rl + r * rr;
            }
        }

        if (xfOn) crossfeed(s, m);
        if (haasOn) haas(s, m);
        if (compOn) compress(s, n);

        // Volumen (rampa de 5 ms) y limitador de seguridad. · Volume (5 ms ramp) and safety limiter.
        final double vt = volumeTarget, vk = 1 - Math.exp(-1.0 / (fs * 0.005)), rel = limRel;
        double vol = volume, env = limEnv;
        int lim = 0;
        for (int j = 0; j < m; j += 2) {
            if (vol != vt) { vol += (vt - vol) * vk; if (Math.abs(vt - vol) < 1e-6) vol = vt; }
            double l = s[j] * vol, r = s[j + 1] * vol;
            double p = Math.max(Math.abs(l), Math.abs(r));
            if (p * env > LIMIT) { env = LIMIT / p; lim++; }
            else if (env < 1) { env += (1 - env) * rel; if (env > 0.9999999) env = 1; }
            s[j] = l * env;
            s[j + 1] = r * env;
        }
        volume = vol;
        limEnv = env;
        limited += lim;
    }

    private void pbe(double[] s, int m) {
        final double[] c = pco;
        final double a0 = c[0], a1 = c[1], a2 = c[2], a3 = c[3], a4 = c[4];
        final double b0 = c[5], b1 = c[6], b2 = c[7], b3 = c[8], b4 = c[9];
        final double c0 = c[10], c1 = c[11], c2 = c[12], c3 = c[13], c4 = c[14];
        double x1 = pst[0], x2 = pst[1], y1 = pst[2], y2 = pst[3], z1 = pst[4], z2 = pst[5];
        final double lvl = 4 * pbeLevel;
        for (int j = 0; j < m; j += 2) {
            double x = (s[j] + s[j + 1]) * 0.5;
            double lo = a0 * x + x1; x1 = a1 * x - a3 * lo + x2; x2 = a2 * x - a4 * lo;
            // Saturación suave (aproximación racional de tanh) sin el fundamental: solo armónicos. · Soft saturation (rational tanh approximation) without the fundamental: harmonics only.
            double u = 3 * lo;
            if (u > 3) u = 3; else if (u < -3) u = -3;
            double h = u * (27 + u * u) / (27 + 9 * u * u) / 3 - lo;
            double hp = b0 * h + y1; y1 = b1 * h - b3 * hp + y2; y2 = b2 * h - b4 * hp;
            double o = c0 * hp + z1; z1 = c1 * hp - c3 * o + z2; z2 = c2 * hp - c4 * o;
            o *= lvl;
            s[j] += o;
            s[j + 1] += o;
        }
        pst[0] = x1; pst[1] = x2; pst[2] = y1; pst[3] = y2; pst[4] = z1; pst[5] = z2;
    }

    private void crossfeed(double[] s, int m) {
        final double b0 = xco[0], b1 = xco[1], b2 = xco[2], a1 = xco[3], a2 = xco[4];
        double l1 = xst[0], l2 = xst[1], r1 = xst[2], r2 = xst[3];
        final double dg = xfDirect, cg = xfCross;
        final double[] bl = xfBufL, br = xfBufR;
        final int len = bl.length, dly = xfDelay;
        int pos = xfPos;
        for (int j = 0; j < m; j += 2) {
            int rd = pos - dly;
            if (rd < 0) rd += len;
            double xr = br[rd], xl = bl[rd];
            double cl = b0 * xr + l1; l1 = b1 * xr - a1 * cl + l2; l2 = b2 * xr - a2 * cl;
            double cr = b0 * xl + r1; r1 = b1 * xl - a1 * cr + r2; r2 = b2 * xl - a2 * cr;
            double l = s[j], r = s[j + 1];
            bl[pos] = l;
            br[pos] = r;
            if (++pos == len) pos = 0;
            s[j] = l * dg + cl * cg;
            s[j + 1] = r * dg + cr * cg;
        }
        xfPos = pos;
        xst[0] = l1; xst[1] = l2; xst[2] = r1; xst[3] = r2;
    }

    private void haas(double[] s, int m) {
        final double a0 = hco[0], a1 = hco[1], a2 = hco[2], a3 = hco[3], a4 = hco[4];
        final double b0 = hco[5], b1 = hco[6], b2 = hco[7], b3 = hco[8], b4 = hco[9];
        double x1 = hst[0], x2 = hst[1], y1 = hst[2], y2 = hst[3];
        final double[] buf = haasBuf;
        final int len = haasDelay + 1;
        int pos = haasPos;
        final boolean side = haasSide;
        final double gl = haasMix * haasGl, gr = haasMix * haasGr;
        for (int j = 0; j < m; j += 2) {
            double l = s[j], r = s[j + 1];
            double x = side ? (l - r) * 0.5 : (l + r) * 0.5;
            double hp = a0 * x + x1; x1 = a1 * x - a3 * hp + x2; x2 = a2 * x - a4 * hp;
            double bp = b0 * hp + y1; y1 = b1 * hp - b3 * bp + y2; y2 = b2 * hp - b4 * bp;
            int rd = pos + 1;
            if (rd == len) rd = 0;
            double d = buf[rd];
            buf[pos] = bp;
            pos = rd;
            s[j] = l + gl * d;
            s[j + 1] = r - gr * d;
        }
        haasPos = pos;
        hst[0] = x1; hst[1] = x2; hst[2] = y1; hst[3] = y2;
    }

    private void compress(double[] s, int n) {
        double env = compEnv, g0 = compGain;
        final double att = compAtt16, rel = compRel16, mk = compMakeup;
        for (int i = 0; i < n; i += 16) {
            int end = Math.min(n, i + 16);
            double peak = 0;
            for (int j = i * 2; j < end * 2; j++) { double a = Math.abs(s[j]); if (a > peak) peak = a; }
            double inDb = peak > 1e-9 ? 20 * Math.log10(peak) : -180;
            double want = gainComputer(inDb);
            env = want < env ? att * env + (1 - att) * want : rel * env + (1 - rel) * want;
            double g1 = Math.pow(10, env / 20) * mk;
            // Rampa lineal de una ganancia a la otra dentro del tramo: sin escalones. · Linear ramp from one gain to the other within the chunk: no steps.
            double step = (g1 - g0) / (end - i), g = g0;
            for (int j = i * 2; j < end * 2; j += 2) {
                g += step;
                s[j] *= g;
                s[j + 1] *= g;
            }
            g0 = g1;
        }
        compEnv = env;
        compGain = g0;
    }
}

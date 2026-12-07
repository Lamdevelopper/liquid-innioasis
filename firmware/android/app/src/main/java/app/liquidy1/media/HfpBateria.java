package app.liquidy1.media;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/**
 * Batería de audífonos Bluetooth por el canal de manos libres (HFP), haciendo de
 * «teléfono»: el Y1 no trae el perfil, pero un socket RFCOMM al servicio Handsfree
 * (0x111E) del audífono es API pública desde Android 2.0. Tras el saludo (BRSF, CIND,
 * CMER, CHLD), el audífono manda su batería con AT+IPHONEACCEV (0–9, el de iPhone),
 * AT+BIEV=2,n (0–100, HFP 1.7) o AT+XEVENT=BATTERY. Es un solo nivel para el par.
 *
 * Bluetooth headphone battery over the hands-free channel (HFP), acting as the
 * «phone»: the Y1 lacks the profile, but an RFCOMM socket to the headset's Handsfree
 * service (0x111E) is public API. After the handshake, the headset reports battery
 * with AT+IPHONEACCEV (0–9), AT+BIEV=2,n (0–100) or AT+XEVENT=BATTERY. One level for the pair.
 */
public final class HfpBateria {
    private static final UUID HANDSFREE = UUID.fromString("0000111e-0000-1000-8000-00805f9b34fb");

    public interface Oyente { void onBateria(BluetoothDevice d, int porcentaje); }

    private final BluetoothDevice d;
    private final Oyente oyente;
    private final Runnable alTerminar;
    private volatile BluetoothSocket s;
    private volatile boolean vivo = true;

    public HfpBateria(BluetoothDevice d, Oyente oyente, Runnable alTerminar) { this.d = d; this.oyente = oyente; this.alTerminar = alTerminar; }

    public void arrancar() { new Thread(this::correr, "hfp-bateria").start(); }

    public void parar() {
        vivo = false;
        try { if (s != null) s.close(); } catch (Exception ignored) { }
    }

    private void correr() {
        try {
            s = d.createRfcommSocketToServiceRecord(HANDSFREE);
            s.connect();
            log("conectado a " + d.getName());
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            StringBuilder b = new StringBuilder();
            byte[] buf = new byte[256];
            while (vivo) {
                int n = in.read(buf);
                if (n < 0) break;
                for (int i = 0; i < n; i++) {
                    char ch = (char) buf[i];
                    if (ch == '\r' || ch == '\n') {
                        if (b.length() > 0) responder(b.toString().trim(), out);
                        b.setLength(0);
                    } else b.append(ch);
                }
            }
        } catch (Exception e) {
            log("fin: " + e);
        } finally {
            try { if (s != null) s.close(); } catch (Exception ignored) { }
            if (alTerminar != null) alTerminar.run();
        }
    }

    private void responder(String at, OutputStream out) throws java.io.IOException {
        log("← " + at);
        String u = at.toUpperCase(java.util.Locale.ROOT);
        String r;
        if (u.startsWith("AT+BRSF")) r = "+BRSF: 0";
        else if (u.equals("AT+CIND=?")) r = "+CIND: (\"service\",(0,1)),(\"call\",(0,1)),(\"callsetup\",(0-3)),(\"callheld\",(0-2)),(\"signal\",(0-5)),(\"roam\",(0,1)),(\"battchg\",(0-5))";
        else if (u.equals("AT+CIND?")) r = "+CIND: 1,0,0,0,5,0,5";
        else if (u.equals("AT+CHLD=?")) r = "+CHLD: (0,1,2,3)";
        else if (u.startsWith("AT+XAPL=")) r = "+XAPL=iPhone,2";   // bit 1: informa batería · bit 1: reports battery
        else if (u.equals("AT+BIND=?")) r = "+BIND: (1,2)";
        else if (u.equals("AT+BIND?")) r = "+BIND: 1,0\r\n+BIND: 2,1";
        else if (u.startsWith("AT+IPHONEACCEV=")) { bateriaIphone(at); r = null; }
        else if (u.startsWith("AT+BIEV=")) { bateriaBiev(at); r = null; }
        else if (u.startsWith("AT+XEVENT=BATTERY")) { bateriaXevent(at); r = null; }
        else if (u.startsWith("AT+CLCC")) r = null;   // sin llamadas · no calls
        else r = null;
        if (r != null) escribir(out, "\r\n" + r + "\r\n");
        escribir(out, "\r\nOK\r\n");
    }

    private void escribir(OutputStream out, String s) throws java.io.IOException {
        out.write(s.getBytes("US-ASCII"));
        out.flush();
    }

    /** AT+IPHONEACCEV=n,clave,valor,…; clave 1 = batería 0–9. · key 1 = battery 0–9. */
    private void bateriaIphone(String at) {
        String[] f = at.substring(at.indexOf('=') + 1).split(",");
        for (int i = 1; i + 1 < f.length; i += 2) {
            if ("1".equals(f[i].trim())) avisar((parse(f[i + 1]) + 1) * 10);
        }
    }

    /** AT+BIEV=2,n: indicador 2 = batería 0–100. · indicator 2 = battery 0–100. */
    private void bateriaBiev(String at) {
        String[] f = at.substring(at.indexOf('=') + 1).split(",");
        if (f.length >= 2 && "2".equals(f[0].trim())) avisar(parse(f[1]));
    }

    /** AT+XEVENT=BATTERY,nivel,máximo,… · level, max. */
    private void bateriaXevent(String at) {
        String[] f = at.substring(at.indexOf('=') + 1).split(",");
        if (f.length >= 3) {
            int lvl = parse(f[1]), max = parse(f[2]);
            if (max > 0) avisar(lvl * 100 / max);
        }
    }

    private void avisar(int pct) {
        pct = Math.max(0, Math.min(100, pct));
        log("batería " + pct + " %");
        if (oyente != null) oyente.onBateria(d, pct);
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return -1; }
    }

    private static void log(String m) { android.util.Log.i("HfpBateria", m); }
}

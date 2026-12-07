package app.liquidy1.screens;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.liquidy1.LiquidActivity;
import app.liquidy1.media.Player;
import app.liquidy1.nav.Screen.MenuItem;
import app.liquidy1.ui.Look;

/**
 * Ajustes → Bluetooth (y el Centro de control con el centro mantenido), como en iOS:
 * el interruptor arriba, «Mis dispositivos» (los emparejados, con el conectado
 * marcado) y «Otros dispositivos» (los que se encuentran al buscar). El centro
 * conecta, desconecta o empareja y conecta. Al abrir, busca durante unos 12 s.
 *
 * Android 4.2 no publica conectar ni emparejar (BluetoothA2dp.connect y
 * BluetoothDevice.createBond son @hide hasta 4.4): se llaman por reflexión, con
 * el permiso BLUETOOTH_ADMIN que ya tiene la app.
 *
 * Settings → Bluetooth (and the Control Center with a held center), like iOS: the
 * switch on top, «Mis dispositivos» (paired, the connected one marked) and «Otros
 * dispositivos» (found while scanning). The center connects, disconnects, or pairs
 * and connects. Android 4.2 hides connect and createBond: they are called by
 * reflection, with the BLUETOOTH_ADMIN permission the app already has.
 */
public final class BluetoothScreen extends ListScreen {
    private final BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
    private BluetoothA2dp a2dp;
    /** Encontrados al buscar, sin emparejar, por dirección. · Found while scanning, unpaired, by address. */
    private final Map<String, BluetoothDevice> found = new LinkedHashMap<>();
    /** Dirección en curso y qué se hace con ella. · Address in progress and what is being done. */
    private String busy, busyText;
    private boolean shown;

    public BluetoothScreen(LiquidActivity app) {
        super(app, "Bluetooth", null);
        empty = "Sin Bluetooth";
        rebuild();
    }

    // --- Ciclo de vida · Lifecycle --------------------------------------------------------
    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (BluetoothDevice.ACTION_FOUND.equals(a) && d != null && d.getBondState() != BluetoothDevice.BOND_BONDED) {
                found.put(d.getAddress(), d);
            } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)) {
                int st = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
                if (st == BluetoothAdapter.STATE_ON) { openProxy(); scan(); }
                if (st == BluetoothAdapter.STATE_OFF) { a2dp = null; found.clear(); busy = null; }
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a) && d != null) {
                int st = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
                if (st == BluetoothDevice.BOND_BONDED) {
                    found.remove(d.getAddress());
                    if (d.getAddress().equals(busy)) connect(d);   // emparejado: ahora a conectar · paired: now connect
                } else if (st == BluetoothDevice.BOND_NONE && d.getAddress().equals(busy)) {
                    busy = null;
                    app.toast("No se pudo emparejar");
                }
            } else if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(a) && d != null) {
                int st = i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
                if (d.getAddress().equals(busy) && (st == BluetoothProfile.STATE_CONNECTED || st == BluetoothProfile.STATE_DISCONNECTED)) {
                    if (st == BluetoothProfile.STATE_DISCONNECTED && "Conectando…".equals(busyText)) app.toast("No se pudo conectar");
                    busy = null;
                }
            }
            rebuild();
        }
    };

    @Override public void onShown() {
        super.onShown();
        if (ba == null || shown) return;
        shown = true;
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_NAME_CHANGED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        app.registerReceiver(rx, f);
        if (ba.isEnabled()) { openProxy(); scan(); }
        permisoSeguro(app);
        rebuild();
    }

    /**
     * Sin WRITE_SECURE_SETTINGS, BluetoothA2dp.connect falla antes de conectar (lo pide
     * setPriority). Con root se concede una vez con pm grant, en segundo plano.
     *
     * Without WRITE_SECURE_SETTINGS, BluetoothA2dp.connect fails before connecting
     * (setPriority needs it). With root it is granted once with pm grant, in the background.
     */
    static void permisoSeguro(final Context c) {
        final String perm = "android.permission.WRITE_SECURE_SETTINGS";
        if (c.checkCallingOrSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        new Thread(() -> {
            try {
                Runtime.getRuntime().exec(new String[]{"su", "-c", "pm grant " + c.getPackageName() + " " + perm}).waitFor();
            } catch (Exception e) {
                android.util.Log.w("Bluetooth", "pm grant: " + e);
            }
        }, "permiso-bt").start();
    }

    /** Si Liquid no puede conectar, los ajustes de Bluetooth de Android sí pueden. · If Liquid cannot connect, Android's Bluetooth settings can. */
    private void ajustesDeAndroid() {
        app.toast("Abriendo el Bluetooth de Android");
        try {
            app.startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            app.toast("No se pudo conectar");
        }
    }

    @Override public void onHidden() {
        super.onHidden();
        if (!shown) return;
        shown = false;
        try { app.unregisterReceiver(rx); } catch (IllegalArgumentException ignored) { }
        if (ba != null) {
            ba.cancelDiscovery();   // buscar gasta batería y frena el audio Bluetooth · scanning drains battery and stutters Bluetooth audio
            if (a2dp != null) ba.closeProfileProxy(BluetoothProfile.A2DP, a2dp);
        }
        a2dp = null;
    }

    private void openProxy() {
        if (a2dp != null) return;
        ba.getProfileProxy(app, new BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                if (!shown) { ba.closeProfileProxy(profile, proxy); return; }
                a2dp = (BluetoothA2dp) proxy;
                rebuild();
            }
            @Override public void onServiceDisconnected(int profile) { a2dp = null; }
        }, BluetoothProfile.A2DP);
    }

    private void scan() {
        if (ba.isDiscovering()) return;
        found.clear();
        ba.startDiscovery();
    }

    // --- Lista · List ----------------------------------------------------------------------
    private void rebuild() {
        String keep = selKey();
        items.clear();
        if (ba == null) { invalidate(); return; }
        final boolean on = ba.isEnabled();
        final int st = ba.getState();
        items.add(new Item("Bluetooth").icon("bt").value(() ->
                st == BluetoothAdapter.STATE_TURNING_ON ? "Encendiendo…"
                        : st == BluetoothAdapter.STATE_TURNING_OFF ? "Apagando…" : on ? "Encendido" : "Apagado")
                .onSelect(() -> {
                    app.click.step(0);
                    if (ba.isEnabled()) ba.disable(); else ba.enable();
                }));
        if (on) {
            List<BluetoothDevice> mine = new ArrayList<>(ba.getBondedDevices());
            if (!mine.isEmpty()) items.add(header("Mis dispositivos"));
            for (BluetoothDevice d : mine) items.add(device(d, true));
            items.add(header("Otros dispositivos"));
            for (BluetoothDevice d : found.values()) if (d.getName() != null) items.add(device(d, false));
            final boolean searching = ba.isDiscovering();
            items.add(new Item(searching ? "Buscando…" : "Buscar de nuevo").icon("sync").onSelect(() -> {
                if (ba.isDiscovering()) { app.click.edge(); return; }
                app.click.step(0);
                scan();
                rebuild();
            }));
        }
        for (int i = 0; i < items.size(); i++) if (keyOf(items.get(i)).equals(keep)) sel = i;
        sel = Math.max(0, Math.min(sel, items.size() - 1));
        if (sel < items.size() && items.get(sel) instanceof Header) sel = Math.min(sel + 1, items.size() - 1);
        top = Math.max(0, Math.min(top, Math.max(0, items.size() - Look.ROWS)));
        invalidate();
    }

    private Item header(String s) { return new Header(s); }

    /** Título de grupo: no se elige; la rueda lo salta. · Group title: not selectable; the wheel skips it. */
    private static final class Header extends Item { Header(String s) { super(s); } }

    @Override protected void move(int delta, int speed) {
        int to = sel + delta;
        while (to > 0 && to < items.size() - 1 && items.get(to) instanceof Header) to += delta > 0 ? 1 : -1;
        if (to >= 0 && to < items.size() && items.get(to) instanceof Header) to = sel;   // solo títulos más allá: tope · only titles beyond: edge
        super.move(to - sel, speed);
    }

    private Item device(final BluetoothDevice d, final boolean paired) {
        final String name = d.getName() != null ? d.getName() : d.getAddress();
        DevItem it = new DevItem(name, d.getAddress());
        it.icon(Player.iconoBt(d)).value(() -> {
            if (d.getAddress().equals(busy)) return busyText;
            if (!paired) return "";
            int s = state(d), b = app.player.bateria(d);
            if (s == BluetoothProfile.STATE_CONNECTED && b >= 0) return "Conectado · " + b + " %";
            return s == BluetoothProfile.STATE_CONNECTED ? "Conectado"
                    : s == BluetoothProfile.STATE_CONNECTING ? "Conectando…"
                    : s == BluetoothProfile.STATE_DISCONNECTING ? "Desconectando…" : "No conectado";
        }).onSelect(() -> {
            if (busy != null) { app.click.edge(); return; }
            app.click.step(0);
            if (!paired) pair(d);
            else if (state(d) == BluetoothProfile.STATE_CONNECTED) disconnect(d);
            else connect(d);
        });
        if (paired) it.ring(() -> state(d) == BluetoothProfile.STATE_CONNECTED ? app.player.bateria(d) : -1);
        // Centro mantenido: el menú ⋯ del dispositivo. · Held center: the device's ⋯ menu.
        it.menu(() -> {
            List<MenuItem> m = new ArrayList<>();
            if (!paired) {
                m.add(new MenuItem("Emparejar y conectar", "bt", () -> pair(d)));
                return m;
            }
            if (state(d) == BluetoothProfile.STATE_CONNECTED) m.add(new MenuItem("Desconectar", "bt", () -> disconnect(d)));
            else m.add(new MenuItem("Conectar", "bt", () -> connect(d)));
            m.add(new MenuItem("Olvidar este dispositivo", "stop", () -> app.nav.push(new ConfirmScreen(app,
                    "Olvidar " + name,
                    new String[]{"El Y1 deja de conectarse a este dispositivo.",
                            "Para volver a usarlo, ponlo en modo de emparejamiento y búscalo aquí."},
                    () -> forget(d)))));
            return m;
        });
        return it;
    }

    /** Olvida un dispositivo emparejado (removeBond, oculto en 4.2) y vuelve a la lista. · Forgets a paired device and returns to the list. */
    private void forget(BluetoothDevice d) {
        if (a2dp != null && state(d) == BluetoothProfile.STATE_CONNECTED) call(a2dp, "disconnect", d);
        boolean ok = call(d, "removeBond");
        app.nav.pop();
        app.toast(ok ? "Dispositivo olvidado" : "No se pudo olvidar");
        rebuild();
    }

    private String selKey() {
        Item it = selected();
        return it == null ? "" : keyOf(it);
    }

    private static String keyOf(Item it) { return it instanceof DevItem ? ((DevItem) it).key : it.label.get(); }

    /** Fila de dispositivo, con su dirección para conservar la selección al rehacer. · Device row, with its address to keep the selection on rebuild. */
    private static final class DevItem extends Item {
        final String key;
        DevItem(String label, String key) { super(label); this.key = key; }
    }

    private int state(BluetoothDevice d) {
        return a2dp == null ? BluetoothProfile.STATE_DISCONNECTED : a2dp.getConnectionState(d);
    }

    // --- Acciones · Actions -----------------------------------------------------------------
    private void pair(BluetoothDevice d) {
        ba.cancelDiscovery();   // emparejar mientras se busca suele fallar · pairing while scanning tends to fail
        busy = d.getAddress();
        busyText = "Emparejando…";
        if (!call(d, "createBond")) { busy = null; app.toast("No se pudo emparejar"); }
        rebuild();
    }

    private void connect(BluetoothDevice d) {
        if (a2dp == null) { openProxy(); app.toast("Bluetooth aún no está listo"); return; }
        ba.cancelDiscovery();
        // El Y1 manda audio a un solo dispositivo: suelta el que está. · The Y1 sends audio to one device: release the current one.
        for (BluetoothDevice o : a2dp.getConnectedDevices()) if (!o.equals(d)) call(a2dp, "disconnect", o);
        busy = d.getAddress();
        busyText = "Conectando…";
        if (!call(a2dp, "connect", d)) { busy = null; ajustesDeAndroid(); }
        rebuild();
    }

    private void disconnect(BluetoothDevice d) {
        if (a2dp == null) return;
        busy = d.getAddress();
        busyText = "Desconectando…";
        if (!call(a2dp, "disconnect", d)) busy = null;
        rebuild();
    }

    /** Llama a un método oculto de Android 4.2; true si devolvió true. · Calls a hidden Android 4.2 method; true if it returned true. */
    private static boolean call(Object target, String method, BluetoothDevice... arg) {
        try {
            Object r = arg.length == 0
                    ? target.getClass().getMethod(method).invoke(target)
                    : target.getClass().getMethod(method, BluetoothDevice.class).invoke(target, arg[0]);
            return !(r instanceof Boolean) || (Boolean) r;
        } catch (Exception e) {
            android.util.Log.w("Bluetooth", method + ": " + e);
            return false;
        }
    }
}

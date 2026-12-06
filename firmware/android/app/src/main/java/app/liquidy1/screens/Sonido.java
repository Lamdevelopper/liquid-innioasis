package app.liquidy1.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import app.liquidy1.LiquidActivity;
import app.liquidy1.Prefs;
import app.liquidy1.audio.Ajustes;
import app.liquidy1.audio.Ajustes.Param;
import app.liquidy1.audio.Motor;
import app.liquidy1.audio.Nivel;
import app.liquidy1.audio.Perfiles;
import app.liquidy1.media.Sound;
import app.liquidy1.nav.Screen.MenuItem;
import app.liquidy1.screens.ListScreen.Item;

/**
 * Ajustes → Sonido: los ajustes de sonido de Rockbox con el motor Liquid, y el
 * selector de motor. Lo frecuente arriba (ecualizador, graves y agudos,
 * balance) y lo técnico (salida, dither) al final.
 *
 * Ajustes → Sonido: Rockbox sound settings with the Liquid engine, and the engine
 * selector. Common items on top (equalizer, bass and treble, balance) and
 * technical ones (output, dither) at the end.
 */
public final class Sonido {
    private Sonido() {}

    public static ListScreen screen(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(new Item("Motor de audio").icon("wave").value(() -> Ajustes.liquid() ? "Liquid" : "Android")
                .onSelect(() -> {
                    Ajustes.MOTOR.set(Ajustes.liquid() ? 1 : 0);
                    app.player.reloadEngine();
                    app.click.step(0);
                    app.toast(Ajustes.liquid() ? "Motor Liquid: alta fidelidad" : "Motor de Android (el anterior)");
                    app.refresh();
                })
                .menu(() -> Collections.singletonList(new MenuItem("Qué cambia", "info", () -> app.nav.push(new TextScreen(app, "Motor de audio",
                        "Liquid decodifica y procesa el sonido él mismo, en 64 bits, con todos los ajustes de Rockbox. "
                                + "Si todo está en neutro, el audio de 16 bits sale bit a bit, sin tocar. Al procesar, vuelve a 16 bits con dither, nunca truncando.\n\n"
                                + "Android usa el reproductor del sistema y su ecualizador de preajustes. Queda por si un archivo no suena bien con Liquid."))))));
        it.add(new Item("Perfil").icon("wave").chev()
                .value(() -> Ajustes.liquid() ? Perfiles.nombreActual() : Sound.presetName())
                .onSelect(() -> app.eqSheet.openFrom(110, 108)));   // la misma hoja del Centro de control · the same sheet as Control Center
        it.add(new Item("Ecualizador").icon("sliders").chev()
                .value(() -> Ajustes.liquid() ? (Ajustes.EQ.get() == 1 ? "Activado" : "No") : Sound.presetName())
                .onSelect(() -> {
                    if (Ajustes.liquid()) app.nav.push(ecualizador(app));
                    else app.eqSheet.openFrom(110, 108);
                }));
        it.add(sub(app, "Graves y agudos", "sliders", () -> Arrays.asList(
                num(app, Ajustes.BASS, "speaker"), num(app, Ajustes.TREBLE, "speaker"),
                num(app, Ajustes.BASS_CUT, "sliders"), num(app, Ajustes.TREBLE_CUT, "sliders")),
                () -> Ajustes.BASS.get() == 0 && Ajustes.TREBLE.get() == 0 ? "Planos"
                        : Ajustes.BASS.value() + " / " + Ajustes.TREBLE.value()));
        it.add(new Item("Volumen parejo").icon("speaker").value(() -> {
                    String m = new String[]{"No", "Pista", "Álbum", "Automático"}[Nivel.modo()];
                    return Nivel.hechas < Nivel.total ? m + " · " + Nivel.hechas + " de " + Nivel.total : m;
                })
                .onSelect(() -> {
                    Prefs.put("volumenParejo", (Nivel.modo() + 1) % 4);
                    Motor.settingsChanged();
                    app.click.step(0);
                    app.refresh();
                })
                .menu(() -> Collections.singletonList(new MenuItem("Qué hace", "info", () -> app.nav.push(new TextScreen(app, "Volumen parejo",
                        "Todas las canciones suenan al mismo volumen (−18 LUFS, como ReplayGain 2.0), sin tocar su dinámica. Si el archivo tiene etiquetas ReplayGain se usan; si no, el Y1 mide cada canción en segundo plano.\n\n"
                                + "Pista: cada canción por separado. Álbum: el álbum entero con el mismo ajuste, respetando sus partes suaves. Automático: álbum al escuchar en orden y pista en aleatorio.\n\n"
                                + "Para escuchar bit a bit, ponlo en No."))))));
        it.add(new Item("Bluetooth al máximo").icon("bt").value(() -> Prefs.bool("btMax", true) ? "Sí" : "No")
                .onSelect(() -> {
                    boolean on = Prefs.toggle("btMax", true);
                    app.click.step(0);
                    if (on) app.toast(app.player.bluetoothAlMaximo() ? "Volumen del Y1 al máximo: usa los botones de tus audífonos"
                            : "Al conectar audífonos Bluetooth, el Y1 irá al máximo");
                    app.refresh();
                })
                .menu(() -> Collections.singletonList(new MenuItem("Qué hace", "info", () -> app.nav.push(new TextScreen(app, "Bluetooth al máximo",
                        "Android 4.2 no comparte el volumen con los audífonos Bluetooth: sus botones solo suben el amplificador del audífono, y el Y1 seguía mandando la señal baja.\n\n"
                                + "Con esto, al conectarlos el Y1 manda la señal entera y el volumen se maneja desde los audífonos. Además suena mejor: no se pierden bits antes del códec Bluetooth."))))));
        it.add(num(app, Ajustes.BALANCE, "headphones"));
        it.add(num(app, Ajustes.CHANNELS, "headphones"));
        it.add(num(app, Ajustes.WIDTH, "headphones"));
        it.add(sub(app, "Crossfeed", "headphones", () -> Arrays.asList(
                num(app, Ajustes.XF, "headphones"), num(app, Ajustes.XF_DIRECT, "sliders"), num(app, Ajustes.XF_CROSS, "sliders"),
                num(app, Ajustes.XF_HF_ATT, "sliders"), num(app, Ajustes.XF_HF_CUT, "sliders")),
                Ajustes.XF::value));
        it.add(sub(app, "ReplayGain", "speaker", () -> Arrays.asList(
                num(app, Ajustes.RG, "speaker"), num(app, Ajustes.RG_PREAMP, "sliders"), num(app, Ajustes.RG_NOCLIP, "sliders")),
                Ajustes.RG::value));
        it.add(sub(app, "Compresor", "sliders", () -> Arrays.asList(
                num(app, Ajustes.COMP, "sliders"), num(app, Ajustes.COMP_MAKEUP, "speaker"), num(app, Ajustes.COMP_RATIO, "sliders"),
                num(app, Ajustes.COMP_KNEE, "sliders"), num(app, Ajustes.COMP_ATTACK, "timer"), num(app, Ajustes.COMP_RELEASE, "timer")),
                () -> Ajustes.COMP.get() == 0 ? "No" : Ajustes.COMP.value() + " · " + Ajustes.COMP_RATIO.value()));
        it.add(sub(app, "Surround Haas", "headphones", () -> Arrays.asList(
                num(app, Ajustes.HAAS, "timer"), num(app, Ajustes.HAAS_BAL, "headphones"), num(app, Ajustes.HAAS_F1, "sliders"),
                num(app, Ajustes.HAAS_F2, "sliders"), num(app, Ajustes.HAAS_SIDE, "headphones"), num(app, Ajustes.HAAS_MIX, "sliders")),
                () -> Ajustes.HAAS.get() == 0 ? "No" : Ajustes.HAAS.value()));
        it.add(sub(app, "Graves perceptuales", "speaker", () -> Arrays.asList(
                num(app, Ajustes.PBE, "speaker"), num(app, Ajustes.PBE_PRECUT, "sliders")),
                () -> Ajustes.PBE.get() == 0 ? "No" : Ajustes.PBE.value()));
        it.add(num(app, Ajustes.AFR, "headphones"));
        it.add(sub(app, "Salida", "info", () -> Arrays.asList(
                new Item("Ahora").icon("wave").value(() -> Ajustes.liquid() ? Motor.status : "Motor de Android"),
                num(app, Ajustes.AUTO_HEADROOM, "sliders"), num(app, Ajustes.PRECUT, "sliders"), num(app, Ajustes.DITHER, "wave")),
                () -> Ajustes.liquid() ? Motor.status : "Android"));
        it.add(new Item("Restablecer el sonido").icon("sync").chev().onSelect(() -> app.nav.push(new ConfirmScreen(app,
                "Restablecer el sonido",
                new String[]{"Todos los ajustes de sonido vuelven a neutro: ecualizador, graves y agudos, crossfeed, compresor, surround…",
                        "El motor elegido se conserva."},
                () -> { Ajustes.resetAll(); app.nav.pop(); app.toast("Sonido en neutro"); }))));
        return new ListScreen(app, "Sonido", it);
    }

    private static ListScreen ecualizador(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(num(app, Ajustes.EQ, "sliders"));
        it.add(num(app, Ajustes.EQ_PRECUT, "sliders"));
        for (int b = 0; b < Ajustes.BANDS; b++) {
            final int band = b;
            it.add(new Item(() -> "Banda " + (band + 1) + " · " + Ajustes.bandName(band)).icon("sliders").chev()
                    .value(() -> Ajustes.EQ_GAIN[band].value())
                    .onSelect(() -> app.nav.push(new ListScreen(app, "Banda " + (band + 1), Arrays.asList(
                            num(app, Ajustes.EQ_GAIN[band], "speaker"),
                            num(app, Ajustes.EQ_FREQ[band], "sliders"),
                            num(app, Ajustes.EQ_Q[band], "sliders"))))));
        }
        it.add(new Item("Bandas a cero").icon("sync").onSelect(() -> {
            for (int b = 0; b < Ajustes.BANDS; b++) Ajustes.EQ_GAIN[b].set(0);
            app.click.step(0);
            app.toast("Bandas a 0 dB");
            app.refresh();
        }));
        return new ListScreen(app, "Ecualizador", it);
    }

    interface Items { List<Item> get(); }

    /** Submenú; se construye al entrar, así los valores están al día. · Submenu; built on entry, so the values are up to date. */
    private static Item sub(final LiquidActivity app, final String label, String icon, final Items items, ListScreen.Text value) {
        return new Item(label).icon(icon).chev().value(value).onSelect(() -> {
            if (!liquidOnly(app)) return;
            app.nav.push(new ListScreen(app, label, items.get()));
        });
    }

    /**
     * Un ajuste: Sí/No y listas de tres se cambian con el centro, como el resto de
     * Ajustes; lo demás abre la pantalla de ajuste con la rueda.
     *
     * A setting: Yes/No and three-item lists are changed with the center, like the
     * rest of Settings; the others open the wheel adjustment screen.
     */
    private static Item num(final LiquidActivity app, final Param p, String icon) {
        return new Item(p.label).icon(icon).value(p::value).onSelect(() -> {
            if (!liquidOnly(app)) return;
            if (p.choices != null && p.choices.length <= 3) {
                p.set((p.get() + 1) % p.choices.length);
                app.click.step(0);
                app.refresh();
            } else {
                app.nav.push(new ValueScreen(app, p.label, p));
            }
        }).menu(() -> Collections.singletonList(new MenuItem("Restablecer (" + p.format(p.def) + ")", "sync", () -> {
            p.set(p.def);
            app.refresh();
        })));
    }

    private static boolean liquidOnly(LiquidActivity app) {
        if (Ajustes.liquid()) return true;
        app.toast("Solo con el motor Liquid (Sonido → Motor de audio)");
        return false;
    }
}

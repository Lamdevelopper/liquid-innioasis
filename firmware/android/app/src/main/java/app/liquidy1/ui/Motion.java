package app.liquidy1.ui;

/** Duraciones de la interfaz (ms). Entrar es más rápido que salir. Curvas: Ease. · UI durations (ms). Entering is faster than leaving. Curves: Ease. */
public final class Motion {
    private Motion() {}
    public static final long REDUCED = 120;      // tope con «Menos movimiento» · cap under «Reduce Motion»
    public static final long LEVEL = 140;        // entrar/salir de un nivel de lista · enter/leave a list level
    public static final long NP_IN = 220, NP_OUT = 180;
    public static final long FADE = 180;         // fundido genérico de pantalla · generic screen fade
    public static final long TRACK_FADE = 180;   // cambio de canción · track change
    public static final long INTRO = 320;        // Home al arrancar · Home on startup
    public static final long MENU_IN = 160, MENU_OUT = 120;
    public static final long TOAST_IN = 180, TOAST_OUT = 220;
    public static final long LETTER_IN = 100, LETTER_OUT = 300;
    public static final long VOLUME_IN = 160, VOLUME_OUT = 250;   // el código ya usaba 160 al entrar · the code already used 160 on entry
    public static final long LABEL = 150;        // rótulo de pulsación mantenida · long-press label
    public static final long SLEEP_FADE = 200;
    public static final long LIGHT_IN = 180;
    public static final long PEEK = 140;
    public static final long CC_IN = 280, CC_OUT = 200;
    public static final long ACTIONS_IN = 160, ACTIONS_OUT = 200;   // fila de acciones de Now Playing · Now Playing action row
    public static final long VOL_FILL = 80;      // relleno del volumen al cambiar · volume fill while changing
    public static final long VOL_EDGE_IN = 90, VOL_EDGE_OUT = 160;   // borde del volumen al tope · volume edge at max
    public static final long HINT_IN = 200, HINT_OUT = 220;   // pista de Overlay · Overlay track
    public static final long LENS = 110;         // la lente se desliza a la fila nueva (se estira y se asienta) · the lens slides to the new row (stretches and settles)
    public static final long EDGE_IN = 80, EDGE_OUT = 180;   // la lente se estira contra el tope de la lista · the lens stretches against the list edge
    public static final long LETTER_SLIDE = 140; // la letra cambia dentro de la burbuja · the letter changes inside the bubble
    public static final long SHEET_POP_IN = 240, SHEET_POP_OUT = 180;   // hoja que brota de su botón · sheet growing out of its button
    public static final long KNOB_LIFT = 120, KNOB_DROP = 200, KNOB_REST = 400;   // mando que se levanta al girar · knob that lifts when turned
    public static final long BAR = 300;
    public static final long CHARGE_IN = 220, CHARGE_OUT = 320, CHARGE_ARC = 900;   // pantalla de carga · loading screen
    public static final long POWER_BACK = 250;  // la barra de apagado se vacía al soltar · the power-off bar empties on release
}

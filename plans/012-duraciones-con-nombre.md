# 012 — Duraciones con nombre en una clase `Motion`

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: LOW
- **Category**: Cohesion & tokens
- **Estimated scope**: 1 archivo nuevo + 7 modificados, sustituciones mecánicas
- **Ejecutar el último**: toca líneas que también cambian los planes 001–011 y 013–016.

## Problem

Las curvas ya están centralizadas (`firmware/android/app/src/main/java/app/liquidy1/ui/Ease.java`: `OUT` = 0.23, 1, 0.32, 1 y `DRAWER` = 0.32, 0.72, 0, 1), pero las duraciones son números sueltos repartidos por el código. Cambiar el ritmo de la interfaz obliga a buscar literales y es fácil desincronizar entradas y salidas. Sitios actuales:

| Archivo | Literal | Qué es |
| --- | --- | --- |
| `nav/Nav.java:92` | 120, 220, 180, 180, 140 | reducido, Now Playing entra/sale, fundido, niveles |
| `LiquidActivity.java:109` | 320 | intro de Home |
| `ui/Overlay.java` | 220, 300, 250, 180, 100, 150, 120, 160, 120, 200, 180, 140 | aviso sale/entra, letra sale/entra, volumen sale/entra, rótulo de pulsación, menú entra/sale, apagado, linterna, asomo |
| `ui/ControlCenter.java:50,58` | 280, 200 | Centro de control abre/cierra |
| `screens/NowPlayingScreen.java:191` | 180 | cambio de canción |
| `screens/CargaScreen.java:61` | 300 | barra (si el plan 008 no lo ha quitado ya) |
| `ui/Anim.java` | 120 | tope con «Menos movimiento» |

## Target

Una clase `app.liquidy1.ui.Motion` con constantes `public static final long` y nombres por propósito, con exactamente los valores de hoy:

```java
package app.liquidy1.ui;

/** Duraciones de la interfaz (ms). Entrar es más rápido que salir. Curvas: Ease. */
public final class Motion {
    private Motion() {}
    public static final long REDUCED = 120;      // tope con «Menos movimiento»
    public static final long LEVEL = 140;        // entrar/salir de un nivel de lista
    public static final long NP_IN = 220, NP_OUT = 180;
    public static final long FADE = 180;         // fundido genérico de pantalla
    public static final long TRACK_FADE = 180;   // cambio de canción
    public static final long INTRO = 320;        // Home al arrancar
    public static final long MENU_IN = 160, MENU_OUT = 120;
    public static final long TOAST_IN = 180, TOAST_OUT = 220;
    public static final long LETTER_IN = 100, LETTER_OUT = 300;
    public static final long VOLUME_IN = 120, VOLUME_OUT = 250;
    public static final long LABEL = 150;        // rótulo de pulsación mantenida
    public static final long SLEEP_FADE = 200;
    public static final long LIGHT_IN = 180;
    public static final long PEEK = 140;
    public static final long CC_IN = 280, CC_OUT = 200;
}
```

Añade también las constantes que hayan introducido los planes ya ejecutados (p. ej. `ACTIONS_IN = 160`, `ACTIONS_OUT = 200` del 004; `HINT_IN = 200`, `HINT_OUT = 220` del 007; `COVER_IN = 240`, `COVER_STAGGER = 60` del 008; las del 013–016).

## Repo conventions to follow

- Mismo paquete y estilo que `ui/Ease.java` (clase `final`, constructor privado, comentario en español).

## Steps

1. Crea `ui/Motion.java` con el contenido del Target (más las constantes de planes ya hechos).
2. Sustituye cada literal de la tabla por su constante (`Motion.LEVEL`, etc.). Importa `app.liquidy1.ui.Motion` donde haga falta (en archivos del paquete `ui` no hace falta).
3. En `Anim.java`, `Math.min(ms, 120)` → `Math.min(ms, Motion.REDUCED)`.
4. Busca literales restantes: `Select-String -Path firmware\android\app\src\main\java -Recurse -Pattern "\.to\(.*, \d{2,3}" ` y `setDuration\(\d`; sustituye los que sean duraciones de interfaz.

## Boundaries

- **Ningún valor cambia**: es solo renombrar. Si un número no está en la tabla ni viene de un plan, déjalo y menciónalo.
- No toques los tiempos de lógica (400 ms de pulsación larga, 3 s, 5 s, 4000 ms de cierre de acciones, 700/350 ms del tirón del Centro de control): no son duraciones de animación.
- Sin dependencias nuevas.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- La búsqueda del paso 4 solo devuelve usos de `Motion.*` o tiempos de lógica.
- **Feel check**: en el Y1 nada se siente distinto (mismos valores).
- **Done when**: todas las duraciones de animación salen de `Motion`.

## Estado 23-11-2026

- Hecho: `ui/Motion.java`, `nav/Nav.java`, `ui/ControlCenter.java`, `screens/NowPlayingScreen.java`, `screens/CargaScreen.java`, `ui/Anim.java`, `ui/Overlay.java`, `LiquidActivity.java`, `ui/BrightnessSheet.java`. Compila (`compileDebugJavaWithJavac`).
- Constantes añadidas al Target: `ACTIONS_IN`/`ACTIONS_OUT` (004), `HINT_IN`/`HINT_OUT` (007), `BAR` = 300 (carga), `VOL_FILL` = 80, `VOL_EDGE_IN` = 90, `VOL_EDGE_OUT` = 160 (volumen y hoja de brillo).
- `VOLUME_IN` queda en 160, no 120: es lo que ya usaba `Overlay`; ningún valor cambió.
- `BrightnessSheet` reutiliza `CC_IN`/`CC_OUT` y las de volumen (mismos números).
- Búsqueda del paso 4: sin literales de animación; quedan solo tiempos de lógica (`postDelayed`). No hay constantes `COVER_*` (008) en el código.
- Falta: `assembleDebug lintDebug` y probar en el Y1.

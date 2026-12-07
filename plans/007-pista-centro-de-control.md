# 007 — Pista de primer uso para el Centro de control

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Missed opportunities (UX, mock 98)
- **Estimated scope**: 3 archivos, ~60 líneas

## Problem

El Centro de control se abre con un gesto invisible: tres muescas de rueda hacia arriba en la primera fila de Home (`LiquidActivity.pull`, `PULL_STEPS = 3`). Nada en pantalla dice que existe. El mock `fotos/firmware/mockups-demo/98-primera-vez.png` propone una píldora arriba a la derecha de Home: «↑ Gira tres muescas hacia arriba».

## Target

- **Cuándo aparece**: en Home, cuando la selección queda en la primera fila (índice 0) y la rueda está quieta **1200 ms**; solo si el usuario **nunca** ha abierto el Centro de control (`Prefs` `"ccUsed"` = false) y se ha mostrado **menos de 3 veces** (`"ccHintCount"`).
- **Dónde y cómo**: píldora de vidrio oscuro en (x de 300 a 466, y de 12 a 40), radio 14, flecha ↑ de 14 px y texto «Gira tres muescas hacia arriba» Inter LG Medium 12 px crema. Entra con fundido **200 ms** `Ease.OUT` (cubic-bezier 0.23, 1, 0.32, 1) bajando 4 px; sale con fundido **220 ms** a los **3000 ms**, o al instante (`snap`) en cuanto se gira la rueda, se pulsa algo o se sale de Home.
- **Se retira para siempre** la primera vez que se abre el Centro de control (`"ccUsed"` = true).
- «Menos movimiento»: sin los 4 px.

## Repo conventions to follow

- Capa de avisos: `firmware/android/app/src/main/java/app/liquidy1/ui/Overlay.java` (cada elemento es un `Anim` + un método `draw…`; mira `toast`/`hideToast` y `drawPill`).
- Iconos de trazo: `ui/Icons.java` (`SRC.put("nombre", "ruta SVG en 24 unidades")`).
- Ajustes persistentes: `app.liquidy1.Prefs` (`bool`, `integer`, `put`).

## Steps

1. `Icons.java`: añade `SRC.put("up", "M12 19V5M5 12l7-7 7 7");`.
2. `Overlay.java`: añade `private final Anim hintA = new Anim(0);`, `public void ccHint(boolean on)` (`on` → `hintA.to(1, 200, Ease.OUT)` y `postDelayed(hideHint, 3000)`; `off` → `hintA.snap(0)` y `removeCallbacks(hideHint)`), un `Runnable hideHint` que hace `hintA.to(0, 220)`, y en `onDraw` dibuja la píldora con `saveLayerAlpha` en su región, `translate(0, (a − 1) · 4)` si no está reducido, `Look.drawPanel(c, 300, 12, 166, 28, 14, 0.7f, false)`, `Icons.draw(c, "up", 312, 19, 14, Look.CREAM)` y el texto con línea base y = 31 a partir de x = 332. Añade `hintA.running()` a la condición de redibujo.
3. `LiquidActivity.java`:
   - `Runnable ccHintShow`: si `nav.top()` es `HomeScreen`, `sel == 0`, `!Prefs.bool("ccUsed", false)` y `Prefs.integer("ccHintCount", 0) < 3` → `overlay.ccHint(true)` y suma 1 a `"ccHintCount"`.
   - En `onWheel`, rama de `HomeScreen`: al principio `h.removeCallbacks(ccHintShow); overlay.ccHint(false);`; después de mover, si `home.sel == 0` → `h.postDelayed(ccHintShow, 1200)`.
   - En `onPress` y en `onNewIntent`: `h.removeCallbacks(ccHintShow); overlay.ccHint(false);`.
   - Al arrancar con Home en la fila 0, programa también `h.postDelayed(ccHintShow, 1200)`.
4. `ui/ControlCenter.java`, en `open()`: `Prefs.put("ccUsed", true);` y oculta la pista (`app.overlay.ccHint(false)`).

## Boundaries

- No cambies el gesto (3 muescas, 350 ms de guarda, 700 ms de espera) ni el asomo «Sigue girando…».
- No muestres la pista fuera de Home.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- Para probar desde cero: `adb shell am force-stop app.liquidy1`, y borra las dos claves editando con root `/data/data/app.liquidy1/shared_prefs/liquid.xml` (o desinstala y reinstala).
- **Feel check** en el Y1:
  - En Home, deja la selección en la primera fila sin tocar nada: a ~1,2 s aparece la píldora arriba a la derecha y se va sola a los 3 s.
  - Gira la rueda mientras está: desaparece al instante.
  - Abre el Centro de control una vez: la pista no vuelve a salir nunca.
  - Sin abrirlo, la pista sale como mucho tres veces.
- **Done when**: un usuario nuevo descubre el gesto sin leer la ayuda, y quien ya lo usó no vuelve a ver la pista.

## Estado 23-11-2026

Hecho (sin probar en el Y1), compila con `assembleDebug`:
- `Icons.java`: icono `up`.
- `Overlay.java`: `hintA`, `ccHint(boolean)`, `hideHint` (fundido de 220 ms a los 3000 ms) y `drawCcHint` (píldora 300–466 × 12–40, flecha, texto en y = 31 desde x = 332, bajada de 4 px salvo con «Menos movimiento»); `hintA.running()` entra en el redibujo.
- `LiquidActivity.java`: `ccHintShow` (Home, fila 0, `ccUsed` = false, `ccHintCount` < 3, suma 1); se cancela y se oculta al girar en Home, en `onPress` y en `onNewIntent`; se programa a 1200 ms tras mover a la fila 0 y al arrancar.
- `ControlCenter.open()`: `ccUsed` = true y oculta la pista.

Pendiente de verificar en el Y1: aparición a ~1,2 s y salida a los 3 s, ocultación instantánea al girar, que no vuelve tras abrir el Centro de control, máximo tres veces, y `lintDebug` sin `NewApi`.

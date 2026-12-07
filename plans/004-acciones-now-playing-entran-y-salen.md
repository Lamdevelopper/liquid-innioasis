# 004 — La fila de acciones de Now Playing entra y sale con fundido

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Purpose & frequency / Missed opportunities
- **Estimated scope**: 1 archivo, ~40 líneas

## Problem

En Now Playing, el centro abre la fila Me gusta · Aleatorio · Letras · Repetir. Aparece y desaparece **en el mismo cuadro**, y se cierra sola a los 4 s: un cambio que el usuario no ha provocado y que, al ser instantáneo, se lee como un fallo.

```java
// firmware/android/app/src/main/java/app/liquidy1/screens/NowPlayingScreen.java:68-70 — actual
    private final Runnable closeActions = new Runnable() {
        @Override public void run() { actionSel = -1; invalidate(); }
    };
```
```java
// NowPlayingScreen.java:103-108 — actual (abrir)
        if (actionSel < 0) {
            actionSel = 0;
            app.click.step(0);
            armActions();
            invalidate();
            return;
        }
```
```java
// NowPlayingScreen.java:135 — actual (↩ cierra)
        if (actionSel >= 0) { actionSel = -1; invalidate(); return true; }
```
```java
// NowPlayingScreen.java:223-224 — actual (dibujo: o una cosa o la otra)
        if (actionSel >= 0) drawActions(c, t);
        else drawFooter(c, t);
```

## Target

- **Entrada** (centro): la fila funde de 0 a 1 y sube **6 px** en **160 ms** con `Ease.OUT` (cubic-bezier 0.23, 1, 0.32, 1). El pie hace lo contrario a la vez (fundido cruzado).
- **Salida** (↩ o cierre automático a los 4 s): fundido a 0 en **200 ms** con `Ease.OUT`, sin desplazamiento; el pie vuelve con fundido.
- La entrada es más rápida que la salida a propósito.
- La **lógica** cambia al instante: en cuanto se cierra, `actionSel = -1` y la rueda vuelve a ser volumen, aunque la fila siga desvaneciéndose. Mientras se desvanece se dibuja con la última selección.
- Interrumpible: `Anim.to` parte del valor visible.
- «Menos movimiento»: `Anim` ya acorta a 120 ms; además, sin los 6 px de subida (`Prefs.reduced()`).

## Repo conventions to follow

- `app.liquidy1.ui.Anim`: `new Anim(0)`, `to(1, 160, Ease.OUT)`, `get()`, `running()`, `snap(v)`.
- Ejemplo de fundido con capa en `ui/Overlay.java` (`drawVolume`: `saveLayerAlpha` sobre una región acotada y `restoreToCount`).

## Steps

1. Campos en `NowPlayingScreen`: `private final Anim actionsA = new Anim(0); private int shownSel;`
2. Abrir (bloque de las líneas 103-108): después de `actionSel = 0;` añade `shownSel = 0; actionsA.to(1, 160, Ease.OUT);`.
3. Cada vez que cambia `actionSel` con la rueda (línea 91) actualiza también `shownSel = actionSel;`.
4. Cerrar: en `closeActions.run()` y en `onBack()` (línea 135) sustituye el cuerpo por `actionSel = -1; actionsA.to(0, 200, Ease.OUT); invalidate();` (en `onBack`, deja el `return true;`).
5. `onHidden()`: añade `actionsA.snap(0);`.
6. Dibujo (líneas 223-224), sustitúyelas por:
   ```java
        float ka = actionsA.get();
        if (ka < 1f) {
            int s1 = c.saveLayerAlpha(0, 270, 480, 360, (int) ((1f - ka) * 255), Canvas.ALL_SAVE_FLAG);
            drawFooter(c, t);
            c.restoreToCount(s1);
        }
        if (ka > 0f) {
            int s2 = c.saveLayerAlpha(0, 262, 480, 360, (int) (ka * 255), Canvas.ALL_SAVE_FLAG);
            if (!Prefs.reduced()) c.translate(0, (1f - ka) * 6f);
            drawActions(c, t);
            c.restoreToCount(s2);
        }
        if (actionsA.running()) postInvalidateOnAnimation();
   ```
7. En `drawActions`, usa `shownSel` en lugar de `actionSel` para pintar el anillo de selección (`if (i == shownSel)`) y el color de la etiqueta.

## Boundaries

- No cambies qué hace cada acción, el tiempo de cierre automático (4000 ms) ni la geometría de la fila o del pie.
- Si el plan 003 ya cambió `drawFooter`, conserva su contenido; aquí solo se envuelve en el fundido.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Feel check** en el Y1 (`adb install -r app\build\outputs\apk\debug\app-debug.apk`), reproduciendo algo:
  - Centro: la fila sube suave y el pie se desvanece a la vez (~160 ms).
  - Espera 4 s sin tocar nada: la fila se desvanece en ~200 ms; no desaparece de golpe.
  - Centro y, enseguida, ↩: la salida parte de donde estaba la entrada, sin salto.
  - Tras cerrar, gira la rueda al momento: cambia el volumen (la lógica no espera al fundido).
  - Con «Menos movimiento»: solo fundidos cortos, sin subida.
- **Done when**: abrir o cerrar la fila nunca cambia la pantalla en un único cuadro.

## Estado 23-11-2026

- Hecho en `NowPlayingScreen`: `Anim actionsA` y `shownSel`; abrir con el centro → `to(1, 160, Ease.OUT)`; ↩ y el cierre automático de 4 s → `actionSel = -1` al instante y `to(0, 200, Ease.OUT)`; `onHidden` → `snap(0)`; la rueda actualiza `shownSel`. Dibujo con el fundido cruzado del paso 6 (pie en capa 270–360, fila en capa 262–360 con 6 px de subida salvo «Menos movimiento»). `drawActions` pinta anillo y etiqueta con `shownSel`. Se envolvió el pie nuevo del plan 003 sin cambiar su contenido. Compila (`assembleDebug`).
- Pendiente en el Y1: las comprobaciones de «Feel check» (entrada suave, cierre a los 4 s con fundido, centro + ↩ enseguida sin salto, rueda = volumen al cerrar, «Menos movimiento») y `lintDebug` sin `NewApi`.

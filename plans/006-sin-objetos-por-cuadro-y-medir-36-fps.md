# 006 — Quitar objetos creados en cada cuadro y medir los 36 fps

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Performance
- **Estimated scope**: 3 archivos, ~40 líneas + una medición

## Problem

En Android 4.2 (Dalvik) cada objeto creado en `onDraw` acaba en una recolección de basura que para el hilo de interfaz unos milisegundos: a 36 fps (27,7 ms por cuadro) eso son cuadros perdidos justo durante la marquesina, Cover Flow y las transiciones. El informe de lint lo marca (`DrawAllocation`). Sitios confirmados que se ejecutan en cada cuadro:

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/Look.java:224 y 229 — actual (batería: en TODAS las pantallas)
        c.drawRoundRect(new RectF(x, y, x + w, y + h), 3, 3, p);
        ...
        c.drawRoundRect(new RectF(x + 2, y + 2, x + 2 + inner, y + h - 2), 1, 1, p);
```
```java
// firmware/android/app/src/main/java/app/liquidy1/screens/ListScreen.java:280-282 — actual (carátula que falta)
        p.setShader(new android.graphics.LinearGradient(x, y, x + size, y + size,
                Look.hsl(hue, 0.35f, 0.34f), Look.hsl((hue + 30) % 360, 0.4f, 0.16f), android.graphics.Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(x, y, x + size, y + size), r, r, p);
```
```java
// ListScreen.java:322 y 326 — actual (barra de desplazamiento)
        c.drawRoundRect(new RectF(467, y0, 470, y1), 1.5f, 1.5f, p);
        ...
        c.drawRoundRect(new RectF(467, ty, 470, ty + th), 1.5f, 1.5f, p);
```
```java
// firmware/android/app/src/main/java/app/liquidy1/screens/NowPlayingScreen.java:214 y 216 — actual (barra de progreso)
        c.drawRoundRect(new RectF(22, 242, 458, 246), 2, 2, pt);
        ...
        c.drawRoundRect(new RectF(22, 242, 22 + 436f * Math.min(1f, (float) pos / dur), 246), 2, 2, pt);
```

(Las `new RectF`/`new LinearGradient` de `Look.java:122-170` se ejecutan una sola vez al crear los bitmaps de vidrio: **no** son parte de este plan. El fondo de Now Playing, `NowPlayingScreen.drawBackground`, lo rehace el plan 003.)

Además, `PLAN-FIRMWARE.md` pone como criterio de la fase 2 «36 fps medidos con `dumpsys gfxinfo`» y nunca se ha medido.

## Target

- Cero objetos nuevos en `drawBattery`, `drawArtPlaceholder`, `drawScroll` y la barra de progreso: `RectF` reutilizados como campos (`private final RectF … = new RectF();` y `.set(...)`), y el degradado de la carátula que falta cacheado por (tono, tamaño) con una `Matrix` reutilizada para colocarlo.
- Medición antes y después con el perfil de GPU de Android 4.2, recogida en `APRENDIZAJES.md`.

## Repo conventions to follow

- Ejemplo de `RectF` reutilizado: `ui/Look.java` (`private static final RectF glowRect = new RectF();` y `drawLensGlow`), y `screens/CargaScreen.java` (`private final RectF r = new RectF();`).

## Steps

1. **Medir antes** (el Y1 conectado por USB, con root):
   ```powershell
   adb shell setprop debug.hwui.profile true
   adb shell am force-stop app.liquidy1
   adb shell am start -n app.liquidy1/.LiquidActivity
   ```
   Entra en Canciones y gira la rueda 10 s seguidos (a mano). Luego:
   ```powershell
   adb shell dumpsys gfxinfo app.liquidy1 > gfx-antes.txt
   adb logcat -d | Select-String "GC_FOR_ALLOC" | Measure-Object
   ```
   Anota: la suma Draw+Process+Execute por cuadro (columnas de «Profile data in ms»; cuenta cuántos superan 27,7 ms) y el número de `GC_FOR_ALLOC`. Repite girando en Cover Flow.
2. `Look.java`: añade `private static final RectF battRect = new RectF();` y usa `battRect.set(...)` en las dos llamadas de `drawBattery` (líneas 224 y 229).
3. `ListScreen.java`:
   - Campos estáticos: `private static final RectF phRect = new RectF(); private static final android.graphics.Matrix phMatrix = new android.graphics.Matrix(); private static final java.util.HashMap<Integer, android.graphics.Shader> phShaders = new java.util.HashMap<>();`
   - En `drawArtPlaceholder`, clave `int key = hue * 1000 + size;`; si no está, crea `new LinearGradient(0, 0, size, size, …mismos colores…, CLAMP)` y guárdalo. Antes de dibujar: `phMatrix.setTranslate(x, y); shader.setLocalMatrix(phMatrix); p.setShader(shader); phRect.set(x, y, x + size, y + size); c.drawRoundRect(phRect, r, r, p);`.
   - Campo de instancia `private final RectF scrollRect = new RectF();` y úsalo en las líneas 322 y 326.
4. `NowPlayingScreen.java`: campo `private final RectF barRect = new RectF();` y úsalo en las líneas 214 y 216.
5. **Medir después** con el mismo procedimiento del paso 1 y apunta ambos resultados en `APRENDIZAJES.md`, sección «Hardware y sistema», con una línea por pantalla: cuadros > 27,7 ms y `GC_FOR_ALLOC` en 10 s, antes → después. Al terminar: `adb shell setprop debug.hwui.profile false`.

## Boundaries

- No cambies colores, tamaños ni posiciones: el dibujo debe quedar idéntico píxel a píxel.
- No toques `Look.drawPanel`/`drawLens` (sus asignaciones son de una sola vez) ni `NowPlayingScreen.drawBackground` (plan 003).
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug`. En `app\build\reports\lint-results-debug.txt` ya no aparece `DrawAllocation` en `Look.java:224/229`, `ListScreen.java` ni la barra de progreso; sin `id="NewApi"`.
- **Feel check**: compara capturas antes y después (`adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`): Home, Canciones, Now Playing y un álbum sin portada deben verse iguales. Girar la rueda en Canciones se siente igual o más fluido.
- **Done when**: menos `GC_FOR_ALLOC` al girar (idealmente 0 en 10 s) y la medición queda escrita en `APRENDIZAJES.md`.

## Estado 23-11-2026

- Hecho (pasos 2–4):
  - `Look.drawBattery`: `battRect` estático reutilizado en los dos `drawRoundRect`.
  - `ListScreen.drawArtPlaceholder`: `phRect`, `phMatrix` y `phShaders` (clave `hue * 1000 + size`); el `LinearGradient` se crea en (0, 0)–(size, size) una vez y se coloca con `setTranslate(x, y)`. `drawScroll`: `scrollRect` de instancia.
  - `NowPlayingScreen`: `barRect` para la barra de progreso. `drawBackground` lo rehízo el plan 003 (shader cacheado por color).
  - `assembleDebug lintDebug` compila; lint ya no marca `DrawAllocation` en estos sitios (solo quedan dos en `ConfirmScreen.java:70/74`, fuera de este plan) y no hay `NewApi`.
- **Falta medir (pasos 1 y 5)**: no se pudo usar el Y1. No hace falta más código: la medición es con `debug.hwui.profile`, `dumpsys gfxinfo` y `GC_FOR_ALLOC` en logcat, tal como está en el paso 1. Como el código ya está cambiado, la medición «antes» habría que hacerla con un APK anterior (o anotar solo el «después»). Después, apuntar los resultados en `APRENDIZAJES.md` («Hardware y sistema») y volver a `debug.hwui.profile false`.
- Pendiente también en el Y1: comparar capturas (Home, Canciones, Now Playing y un álbum sin portada) para confirmar que se ven igual.

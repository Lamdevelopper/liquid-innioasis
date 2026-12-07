# 001 — Corregir el resorte de Cover Flow (amortiguación real 0,85)

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: HIGH
- **Category**: Physicality & origin / Interruptibility
- **Estimated scope**: 1 archivo, ~25 líneas

## Problem

Cover Flow (Música → Cover Flow) mueve la fila de carátulas con un resorte propio. `PLAN-FIRMWARE.md` pide «resorte propio (amortiguación 0.85)», es decir, **razón de amortiguación 0,85** (casi crítico, sin rebote visible). El código usa 0,85 como *velocidad que se conserva por cuadro*, que es otra cosa:

```java
// firmware/android/app/src/main/java/app/liquidy1/screens/CoverFlowScreen.java:143-155 — actual
    /** Avanza el resorte; devuelve true si sigue en movimiento. */
    private boolean step() {
        long now = SystemClock.uptimeMillis();
        float frames = Math.min(4f, Math.max(1f, (now - lastFrame) / 16.7f));
        lastFrame = now;
        for (int i = 0; i < Math.round(frames); i++) {
            vel += (sel - pos) * 0.12f;
            vel *= 0.85f;
            pos += vel;
        }
        if (Math.abs(sel - pos) < 0.004f && Math.abs(vel) < 0.004f) { pos = sel; vel = 0; return false; }
        return true;
    }
```

Con rigidez 0,12/cuadro² y retención 0,85/cuadro, la razón de amortiguación equivalente es ≈ 0,24: **cada muesca pasa ~47 % de una carátula de largo y oscila** al parar. Además `Math.round(frames)` a 36 fps (el Y1) alterna 1 y 2 pasos por cuadro y mete tirones.

## Target

Resorte en tiempo real con los dos parámetros de Apple:

- **Razón de amortiguación ζ = 0,85** (sobrepaso ≈ 0,6 %, imperceptible).
- **Respuesta = 0,30 s** (no es una duración: es el período natural).
- Derivados: ω = 2π / 0,30 = **20,944 rad/s**; rigidez k = ω² = **438,65 s⁻²**; amortiguación c = 2·ζ·ω = **35,605 s⁻¹**.
- Euler semi-implícito con subpasos fijos de **1/240 s** sobre el tiempo real transcurrido (como mucho 0,05 s por cuadro).
- Unidades: `pos` en carátulas, `vel` en carátulas/s.
- Reposo cuando `|sel − pos| < 0,002` y `|vel| < 0,01`.
- Al re-apuntar (otra muesca) **no** se pone `vel` a cero: la velocidad se hereda (ya es así en `moveTo`).

## Repo conventions to follow

- Comentarios en español; constantes `private static final` al principio de la clase.
- `Prefs.reduced()` («Menos movimiento») ya salta el resorte en `moveTo` (`CoverFlowScreen.java:83`): no tocarlo.

## Steps

1. En `CoverFlowScreen.java`, debajo de `private static final int TRACK_ROWS = 5;` (línea 48), añade:
   ```java
       // Resorte (Apple): razón de amortiguación 0,85 y respuesta 0,30 s.
       private static final float OMEGA = (float) (2 * Math.PI / 0.30);   // 20,944 rad/s
       private static final float STIFF = OMEGA * OMEGA;                    // 438,65 s⁻²
       private static final float DAMP = 2 * 0.85f * OMEGA;                 // 35,605 s⁻¹
       private static final float SUBSTEP = 1f / 240f;
       private float stepDebt;   // tiempo aún sin integrar, en s
   ```
2. Sustituye el cuerpo de `step()` (líneas 144-155) por:
   ```java
    private boolean step() {
        long now = SystemClock.uptimeMillis();
        stepDebt += Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        while (stepDebt >= SUBSTEP) {
            float acc = STIFF * (sel - pos) - DAMP * vel;
            vel += acc * SUBSTEP;
            pos += vel * SUBSTEP;
            stepDebt -= SUBSTEP;
        }
        if (Math.abs(sel - pos) < 0.002f && Math.abs(vel) < 0.01f) { pos = sel; vel = 0; stepDebt = 0; return false; }
        return true;
    }
   ```
3. En `onHidden()` (línea 135) añade `stepDebt = 0;` junto a `pos = sel; vel = 0;`.
4. Actualiza el comentario de la clase para que diga «resorte con razón de amortiguación 0,85 y respuesta 0,3 s».

## Boundaries

- No cambies `drawCover`, el dibujo ni la geometría (`SIZE`, ángulos, separación).
- No cambies `moveTo`, `onPrevNext` ni la aceleración de la rueda.
- Sin dependencias nuevas.
- Si el código de las líneas citadas no coincide, PARA e informa.

## Verification

- **Mechanical** (PowerShell, en `firmware/android`):
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug
  ```
  Compila y `app\build\reports\lint-results-debug.xml` no contiene `id="NewApi"`.
- **Instalar**: `adb install -r app\build\outputs\apk\debug\app-debug.apk`. Para inyectar una muesca de rueda (el Y1 tiene root): `adb shell "sendevent /dev/input/event0 1 108 1; sendevent /dev/input/event0 0 0 0; sendevent /dev/input/event0 1 108 0; sendevent /dev/input/event0 0 0 0"` (108 rueda abajo, 103 arriba, 232 centro, 158 ↩).
- **Feel check** (a mano, en el Y1):
  - Gira **una** muesca y para: la carátula llega y se queda; no pasa de largo ni vuelve.
  - Gira 10 muescas deprisa y para: frena con suavidad, sin «gelatina».
  - Gira una muesca y, a mitad de camino, otra: sigue sin frenazo (velocidad heredada).
  - Con «Menos movimiento» = Sí, la fila salta sin animar.
- **Done when**: una muesca no muestra sobrepaso visible y no hay tirones a 36 fps.

## Estado 23-11-2026

- Hecho: constantes `OMEGA`, `STIFF`, `DAMP`, `SUBSTEP` y `stepDebt` en `CoverFlowScreen.java`; `step()` integra en tiempo real con subpasos de 1/240 s (máx. 0,05 s por cuadro) y reposo en 0,002 / 0,01; `onHidden()` pone `stepDebt = 0`; comentario de la clase actualizado. `moveTo` y el dibujo, sin cambios.
- Compila (`assembleDebug`).
- Pendiente en el Y1: una muesca sin sobrepaso visible, 10 muescas rápidas sin «gelatina», velocidad heredada al encadenar muescas, sin tirones a 36 fps y salto directo con «Menos movimiento».

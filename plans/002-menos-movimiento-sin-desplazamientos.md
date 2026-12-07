# 002 — «Menos movimiento»: solo opacidad en Centro de control, avisos y menú

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Accessibility
- **Estimated scope**: 2 archivos, ~10 líneas

## Problem

Con Ajustes → Pantalla → «Menos movimiento» = Sí, la clase `Anim` (`firmware/android/app/src/main/java/app/liquidy1/ui/Anim.java`) solo acorta la duración a 120 ms; **los desplazamientos y escalados siguen ocurriendo**. Menos movimiento significa quitar el movimiento y conservar la opacidad, no hacerlo más rápido:

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/ControlCenter.java:125-127 — actual
        c.drawColor(((int) (k * 0.6f * 255)) << 24);
        c.save();
        c.translate(0, -(1f - k) * 360f);          // el panel entero baja 360 px
```

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/Overlay.java:184-190 — actual
        float ta = toastA.get();
        if (ta > 0 && toast != null) {
            c.save();
            c.translate(0, (ta - 1f) * 6f);            // el aviso baja 6 px
            drawPill(c, toast, 28, 13, ta);
            c.restore();
        }
```

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/Overlay.java:252-255 — actual
        // Crece desde la altura de la fila que lo abrió, no desde el centro.
        float s = 0.96f + 0.04f * t;
        int save = c.saveLayerAlpha(x - 14, y - 14, x + w + 14, y + h + 14, (int) (t * 255), Canvas.ALL_SAVE_FLAG);
        c.scale(s, s, 240, Math.max(y, Math.min(y + h, menuY)));
```

La navegación (`nav/Nav.java:90-92`), Cover Flow, la marquesina, la pantalla de carga y la intro ya respetan «Menos movimiento»: son el ejemplo a seguir.

## Target

Con `Prefs.reduced()`:
- Centro de control: sin `translate`; solo el fundido (la atenuación del fondo y la opacidad del panel, 120 ms, que ya da `Anim`). El panel se dibuja en su sitio y aparece con opacidad `k`.
- Aviso: sin desplazamiento vertical (`translate` 0); conserva el fundido.
- Menú ⋯: escala fija 1; conserva el fundido.

Sin «Menos movimiento», todo queda exactamente igual que hoy.

## Repo conventions to follow

- `app.liquidy1.Prefs.reduced()` es la única fuente de verdad. Ejemplo correcto: `nav/Nav.java:90` (`final boolean reduced = Prefs.reduced();`).

## Steps

1. `ControlCenter.java`, en `onDraw`: sustituye las líneas 125-127 por:
   ```java
        boolean reduced = Prefs.reduced();
        c.drawColor(((int) (k * 0.6f * 255)) << 24);
        int layer = reduced ? c.saveLayerAlpha(0, 0, 480, 360, (int) (k * 255), Canvas.ALL_SAVE_FLAG) : c.save();
        if (!reduced) c.translate(0, -(1f - k) * 360f);
   ```
   y al final de `onDraw` cambia el `c.restore();` final por `c.restoreToCount(layer);`. Asegúrate de que `app.liquidy1.Prefs` esté importado (ya lo está si existe `import app.liquidy1.Prefs;`; si no, añádelo).
2. `Overlay.java`, línea 187: cambia `c.translate(0, (ta - 1f) * 6f);` por:
   ```java
            if (!app.liquidy1.Prefs.reduced()) c.translate(0, (ta - 1f) * 6f);
   ```
   (Mejor: añade `import app.liquidy1.Prefs;` arriba y escribe `if (!Prefs.reduced())`.)
3. `Overlay.java`, línea 253: cambia `float s = 0.96f + 0.04f * t;` por:
   ```java
        float s = Prefs.reduced() ? 1f : 0.96f + 0.04f * t;
   ```

## Boundaries

- Solo movimiento: no cambies duraciones, curvas ni colores.
- No toques `Anim.java`, `Nav.java`, `CoverFlowScreen.java`.
- Ojo: dentro de las clases de `app.liquidy1.*` una variable llamada `app` tapa el paquete; usa `import app.liquidy1.Prefs;` en vez del nombre completo si el compilador falla con «cannot find symbol liquidy1».
- Si el código no coincide, PARA e informa.

## Verification

- **Mechanical** (PowerShell, en `firmware/android`): `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"` en el informe de lint.
- **Feel check** en el Y1 (`adb install -r app\build\outputs\apk\debug\app-debug.apk`):
  - Activa «Menos movimiento». En Home, primera fila, gira tres muescas hacia arriba: el Centro de control **aparece en su sitio con un fundido**, sin bajar desde arriba. ↩ lo cierra con fundido.
  - Mantén el centro sobre un álbum: el menú ⋯ aparece con fundido, sin crecer.
  - Provoca un aviso (Ajustes → Bluetooth): aparece con fundido, sin bajar.
  - Desactiva «Menos movimiento»: todo vuelve a moverse como antes.
- **Done when**: con «Menos movimiento» ningún elemento cambia de posición o tamaño al aparecer.

## Estado 23-11-2026

- Hecho: `ControlCenter.onDraw` con «Menos movimiento» dibuja el panel en su sitio dentro de una capa `saveLayerAlpha` con opacidad `k` (sin `translate`) y cierra con `restoreToCount(layer)`. `Overlay.java`: import de `Prefs`; el aviso no baja 6 px y el menú ⋯ queda a escala 1 con «Menos movimiento». Sin cambios de duraciones ni curvas.
- Compila (`assembleDebug`).
- Pendiente en el Y1: Centro de control con fundido en su sitio (abrir y cerrar), menú ⋯ sin crecer, aviso sin bajar, y que todo vuelva a moverse al desactivar la opción. Vigilar el coste del `saveLayerAlpha` a pantalla completa en el Mali-400 (solo con la opción activa).

# 009 — Que el fundido al apagar la pantalla se vea

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: LOW
- **Category**: Purpose & frequency
- **Estimated scope**: 1 archivo, ~10 líneas

## Problem

Mantener el centro 3 s «apaga» la pantalla: la capa de avisos funde a negro en 200 ms…

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/Overlay.java:111-115 — actual
    public void setSleeping(boolean on) {
        sleeping = on;
        if (on) sleepA.to(1, 200); else sleepA.snap(0);   // despertar no espera
        invalidate();
    }
```

…pero en el mismo cuadro se apaga la retroiluminación, así que el fundido nunca se ve:

```java
// firmware/android/app/src/main/java/app/liquidy1/LiquidActivity.java:597-604 — actual
    private void setSleep(boolean on) {
        sleeping = on;
        overlay.closeMenu();
        overlay.setSleeping(on);
        if (!on) refresh();
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = on ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
```

## Target

- Al apagar: la imagen funde a negro en **200 ms** y la retroiluminación se apaga **cuando termina el fundido** (a los 200 ms). Así el apagado se siente físico y confirma la acción.
- Al despertar: sin cambios (instantáneo: brillo y capa a la vez).
- Si se despierta antes de 200 ms, se cancela el apagado pendiente.
- `FLAG_KEEP_SCREEN_ON` se sigue poniendo al instante.

## Repo conventions to follow

- `LiquidActivity` usa un `Handler h` para lo diferido (ejemplo: `idleSleep` y `h.postDelayed(idleSleep, 5 * 60000)`).

## Steps

1. Añade en `LiquidActivity`:
   ```java
    private final Runnable backlightOff = new Runnable() {
        @Override public void run() {
            if (!sleeping) return;
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF;
            getWindow().setAttributes(lp);
        }
    };
   ```
2. En `setSleep`, sustituye las tres líneas del brillo por:
   ```java
        h.removeCallbacks(backlightOff);
        if (on) {
            h.postDelayed(backlightOff, 200);   // tras el fundido a negro de la capa de avisos
        } else {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getWindow().setAttributes(lp);
        }
   ```
3. En `onDestroy` añade `h.removeCallbacks(backlightOff);` (ya hay `h.removeCallbacksAndMessages(null)`; si existe, no hace falta).

## Boundaries

- No cambies los umbrales (3 s), el despertar instantáneo ni `idleSleep`.
- No toques `Overlay.java`.
- Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Feel check** en el Y1, a mano:
  - Mantén el centro 3 s: la imagen se oscurece suavemente y luego se apaga la luz.
  - Pulsa el centro: la pantalla vuelve al instante.
  - Mantén 3 s y pulsa el centro enseguida (< 0,2 s tras apagarse): vuelve bien, sin quedarse a oscuras.
  - ⏮ ⏭ ⏯ siguen funcionando con la pantalla apagada.
- **Done when**: el fundido a negro es visible antes de que se apague la retroiluminación.

## Estado 23-11-2026

- Hecho: `LiquidActivity` tiene el `Runnable backlightOff`; `setSleep(true)` lo programa a 200 ms (tras el fundido de la capa de avisos) y `setSleep(false)` lo cancela y restaura el brillo al instante. `FLAG_KEEP_SCREEN_ON` sigue al instante. `onDestroy` ya limpiaba con `h.removeCallbacksAndMessages(null)`, así que no hizo falta más. Compila (`assembleDebug`).
- Pendiente en el Y1: las cuatro comprobaciones de «Feel check» (fundido visible, despertar instantáneo, despertar antes de 0,2 s, ⏮ ⏭ ⏯ con la pantalla apagada) y `lintDebug` sin `NewApi`.

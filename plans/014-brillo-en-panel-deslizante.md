# 014 — Brillo: panel deslizante con regulador (mock 05)

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Purpose / Physicality (petición del usuario: «al brillo abrir un menú deslizante»)
- **Estimated scope**: 1 archivo nuevo + 3 modificados, ~150 líneas

## Problem

Hoy el brillo salta entre 25, 50, 75 y 100 % con cada pulsación, sin ver un regulador ni poder afinar:

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/ControlCenter.java (onCenter, caso BRIGHT) — actual
            case BRIGHT: {
                int cur = app.brightness(), next = BRIGHTS[0];
                for (int b : BRIGHTS) if (b > cur) { next = b; break; }
                app.setBrightness(next);
                break;
            }
```
```java
// firmware/android/app/src/main/java/app/liquidy1/screens/Screens.java (Ajustes → Pantalla → Brillo) — actual
                new Item("Brillo").icon("sun").value(() -> app.brightness() + " %").onSelect(() -> {
                    int cur = app.brightness(), next = 25;
                    for (int b : new int[]{25, 50, 75, 100}) if (b > cur) { next = b; break; }
                    app.setBrightness(next);
                    app.click.step(0);
                }),
```

El mock `fotos/firmware/mockups-demo/05-brillo.png` propone: título «Brillo», reloj y batería; sol; **«75 %» grande**; regulador ancho con mando de vidrio; «Centro: guardar · Atrás: cancelar».

## Target

Un **panel que sube desde abajo** (hoja), por encima de lo que hubiera (Centro de control o Ajustes), con:
- Atenuación del fondo al **40 %** (negro), que funde con el panel.
- Panel de vidrio (`Look.drawPanel`) de **x 8 a 472, y 96 a 352** (464 × 256), radio **28**, tinte 0,62.
- Contenido (coordenadas absolutas): rótulo «Brillo» Inter SemiBold 16 en (28, 128); icono `sun` de 34 px centrado en x = 240, y = 152; valor «75 %» Inter SemiBold **56 px** centrado, línea base 238 (cifras tabulares: Inter LG ya las trae); regulador de **x 40 a 440, y 262 a 282** (20 px de alto, radio 10): pista blanco 25 %, relleno crema, **mando** circular de 26 px de diámetro de vidrio claro (`Look.drawLens`-like: blanco 85 %, filo especular arriba, sombra 0 1 3 negro 15 %) centrado en el extremo del relleno; pie «Centro: guardar · ↩ cancelar» Inter LG Medium 13, crema 66 %, centrado, línea base 330.
- **Rueda**: 1 % por muesca; si la rueda va rápida (`speed ≥ 4` pasos en 260 ms) **5 %** por muesca. Límites 5 % y 100 %. En los límites, «rubber band»: el mando se pasa **4 px** y vuelve (90 + 160 ms) y suena el clic de tope.
- **Vista previa en vivo**: cada muesca aplica el brillo a la ventana al momento (`WindowManager.LayoutParams.screenBrightness`), para ver el efecto real.
- **Centro** guarda (escribe el ajuste del sistema con `app.setBrightness(pct)`) y cierra. **↩** cancela: restaura el brillo anterior y cierra. Ningún cambio se guarda hasta pulsar el centro.
- Movimiento: **entra** subiendo desde abajo (`translationY` de 256 → 0) en **280 ms** con `Ease.DRAWER` (cubic-bezier 0.32, 0.72, 0, 1); **sale** bajando por el mismo camino en **200 ms** `Ease.DRAWER`. El valor grande y el mando se mueven al instante con cada muesca (respuesta inmediata); el relleno del regulador sigue al mando en **80 ms** `Ease.OUT`. Interrumpible desde el valor visible. «Menos movimiento»: fundido de 120 ms, sin subir.
- Se abre desde: el botón de brillo del **Centro de control** y la fila **Ajustes → Pantalla → Brillo**.

## Repo conventions to follow

- Capas por encima de las pantallas: `ui/ControlCenter.java` es el ejemplo (vista propia en el `FrameLayout` del aparato, `Anim` para abrir y cerrar, `onWheel`/`onCenter` llamados desde `LiquidActivity`, y `finishAnimations()` cuando se pulsa cualquier tecla).
- Brillo: `LiquidActivity.brightness()` (lee el ajuste del sistema en %) y `setBrightness(int)` (escribe sistema + ventana).

## Steps

1. Crea `firmware/android/app/src/main/java/app/liquidy1/ui/BrightnessSheet.java` (extiende `View`), con `open()`, `close(boolean save)`, `isOpen()`, `onWheel(int dir, int speed)`, `onCenter()`, `onBack()`, `finishAnimations()`, y el dibujo del Target. Al abrir guarda `original = app.brightness()` y `value = original`.
2. `LiquidActivity`:
   - Crea `public BrightnessSheet brightnessSheet;` y añádelo al `FrameLayout device` **entre** `cc` y `overlay` (para que quede por encima del Centro de control y por debajo de los avisos).
   - Método `public void previewBrightness(int pct)`: solo cambia `screenBrightness` de la ventana (sin escribir el sistema).
   - Enruta la entrada como con `cc`: en `onWheel`, si `brightnessSheet.isOpen()` → `brightnessSheet.onWheel(dir, speed); return;` (antes que `cc`); centro corto y ↩ corto, igual; en `dispatchKeyEvent` (ACTION_DOWN) añade `brightnessSheet.finishAnimations()`.
3. `ControlCenter.onCenter`, caso `BRIGHT`: sustitúyelo por `app.brightnessSheet.open(); break;` (el Centro de control queda debajo, abierto).
4. `Screens.java`, fila «Brillo»: `onSelect(() -> app.brightnessSheet.open())`.

## Boundaries

- No cambies cómo se escribe el ajuste del sistema (`setBrightness`).
- No toques el resto del Centro de control.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Captura** con el panel abierto: `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`; compárala con `fotos/firmware/mockups-demo/05-brillo.png`.
- **Feel check** en el Y1:
  - Centro de control → brillo: el panel sube desde abajo; el Centro de control se ve atenuado detrás.
  - Gira despacio: 1 % por muesca y la pantalla cambia de brillo en vivo. Rápido: 5 % por muesca.
  - En 100 % o 5 %, otra muesca: el mando se pasa un poco y vuelve, con clic de tope.
  - ↩: el brillo vuelve al de antes y el panel baja. Centro: se queda el nuevo y el panel baja.
  - Lo mismo desde Ajustes → Pantalla → Brillo.
  - «Menos movimiento»: fundido sin subir.
- **Done when**: el brillo se ajusta con precisión y vista previa, con guardar y cancelar, como en el mock.

## Estado 23-11-2026

- Hecho:
  - Nuevo `ui/BrightnessSheet.java`: atenuación 40 %, panel 8…472 × 96…352 (radio 28, tinte 0,62), «Brillo», sol de 34 px, valor SemiBold 56 en la línea base 238, regulador 40…440 × 262…282 con relleno que sigue al mando en 80 ms `Ease.OUT`, mando de vidrio de 26 px horneado una vez, pie «Centro: guardar · ↩ cancelar» crema 66 %. Rueda 1 % por muesca, 5 % con `speed ≥ 4`; límites 5 y 100 con rebote de 4 px (90 + 160 ms) y clic de tope. Vista previa en vivo con `previewBrightness`. Entra 280 ms y sale 200 ms con `Ease.DRAWER`; «Menos movimiento»: fundido sin subir.
  - `LiquidActivity`: campo `brightnessSheet` entre `cc` y `overlay`; `previewBrightness(int)` (solo la ventana); rueda, centro corto y ↩ corto van a la hoja antes que al Centro de control; `finishAnimations()` en cada tecla; la hoja también bloquea el centro mantenido de la pantalla de debajo, y ↩ mantenido / ⏯ mantenido la cierran cancelando.
  - `ControlCenter` (caso `BRIGHT`) y Ajustes → Pantalla → Brillo abren la hoja. `BRIGHTS` queda sin uso en `ControlCenter` (no se tocó el resto).
- Compila (`assembleDebug lintDebug`), sin `NewApi`.
- Pendiente en el Y1: captura frente al mock 05, que el brillo cambie en vivo, 1 % / 5 % según la velocidad, rebote en los límites, ↩ restaura y centro guarda, desde el Centro de control y desde Ajustes, y «Menos movimiento».

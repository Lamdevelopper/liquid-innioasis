# 005 — Now Playing crece desde lo que lo abrió

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Physicality & origin
- **Estimated scope**: 2 archivos, ~35 líneas

## Problem

Now Playing entra escalando de 0,96 a 1 (220 ms, curva de cajón) y sale a la inversa (180 ms). El punto de crecimiento está fijo en la esquina superior derecha:

```java
// firmware/android/app/src/main/java/app/liquidy1/nav/Nav.java:93-94 — actual
        moving.setPivotX(440);
        moving.setPivotY(18);
```

Eso coincide con el indicador ▶ de la barra de estado de las listas, pero **no** con el camino más usado: desde Home se abre con la fila «Now Playing» y la portada grande de la derecha, y la pantalla crece desde una esquina ajena a lo que se pulsó. «Si algo aparece, que salga de donde vino» (y vuelva al mismo sitio).

Llamadas actuales (todas en `firmware/android/app/src/main/java/app/liquidy1/LiquidActivity.java`):
- `idaYVuelta()` → `nav.push(new NowPlayingScreen(this), Nav.NP_IN);` (línea ~495). Se usa desde la fila de Home, desde ⏯ mantenido y desde la mini tarjeta del Centro de control.
- `playAndOpen()` → igual (línea ~500), al elegir una canción en una lista.
- `shuffleAll()` → igual (línea ~510), fila Aleatorio de Home.

## Target

Un punto de origen por camino (coordenadas de pantalla, 480 × 360):

| Camino | Origen (x, y) | Por qué |
| --- | --- | --- |
| Home, fila Now Playing / Reanudar / Aleatorio | (348, 143) | centro de la portada grande de Home (210 px en (243, 38)) |
| Canción elegida en una lista | (348, 156) | centro de la portada de la vista previa (200 px en (248, 56)) |
| ⏯ mantenido en una lista | (438, 19) | el ▶ de la barra de estado |
| ⏯ mantenido en Home | (172, 22) | el ▶ de la barra de estado del panel |
| Mini tarjeta del Centro de control | (69, 288) | su portada (64 px en (37, 256)) |
| Por defecto | (440, 18) | el actual |

La salida (`NP_OUT`) usa **el mismo origen** que la entrada correspondiente, para que vuelva por el mismo camino. Duraciones y curva sin cambios (220/180 ms, `Ease.DRAWER` = cubic-bezier 0.32, 0.72, 0, 1).

## Repo conventions to follow

- `Nav` ya expone `push(Screen, int how)` y `setStack(List<Screen>, int how)`.
- `HomeScreen` es la raíz (`isHome()`); `ListScreen` es el resto de listas.

## Steps

1. `Nav.java`: añade campos `private float pivotX = 440, pivotY = 18;` y un método:
   ```java
    /** Punto desde el que crece la siguiente transición de Now Playing (y al que vuelve). */
    public void origin(float x, float y) { pivotX = x; pivotY = y; }
   ```
   y en `swap` sustituye las líneas 93-94 por `moving.setPivotX(pivotX); moving.setPivotY(pivotY);`. No lo reinicies tras usarlo: así la vuelta (`NP_OUT`) usa el mismo origen.
2. `LiquidActivity.java`: añade un método privado
   ```java
    /** Origen de Now Playing según desde dónde se abre. */
    private void npOrigin(boolean fromHold) {
        Screen s = nav.top();
        if (s instanceof HomeScreen) { if (fromHold) nav.origin(172, 22); else nav.origin(348, 143); }
        else if (s instanceof ListScreen) { if (fromHold) nav.origin(438, 19); else nav.origin(348, 156); }
        else nav.origin(440, 18);
    }
   ```
3. `playAndOpen()` y `shuffleAll()`: llama `npOrigin(false);` justo antes de `nav.push(... NP_IN)`.
4. `idaYVuelta()`: añade un parámetro de origen. Crea `public void idaYVuelta() { idaYVuelta(false); }` y renombra el actual a `public void idaYVuelta(boolean fromHold)`; justo antes de `nav.push(new NowPlayingScreen(this), Nav.NP_IN);` llama `npOrigin(fromHold);`. En `onHold`, caso `KeyRouter.PLAY`, llama `idaYVuelta(true)`.
5. `ui/ControlCenter.java`, caso `MINI` de `onCenter()`: antes de `app.idaYVuelta();` llama `app.nav.origin(69, 288);` y usa una variante que no sobrescriba el origen: añade en `LiquidActivity` `public void idaYVueltaDesde(float x, float y)` que hace `nav.origin(x, y)` y luego el mismo cuerpo de `idaYVuelta` **sin** llamar a `npOrigin`.

## Boundaries

- No cambies duraciones, escala (0,96 → 1), curvas ni la animación de niveles (PUSH/POP).
- No cambies la lógica de ida y vuelta (`nav.ret`).
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Feel check** en el Y1. Para verlo lento, activa en Android Ajustes → Opciones de desarrollo → «Escala de duración de animación» 5× (o `adb shell settings put global animator_duration_scale 5`, y vuelve a 1 al terminar):
  - Home → centro en la fila Now Playing: la pantalla crece desde la portada grande de la derecha.
  - En Canciones, elige una: crece desde la portada de la vista previa.
  - ⏯ mantenido en una lista: crece desde el ▶ de arriba a la derecha; ⏯ mantenido otra vez: vuelve encogiéndose hacia el mismo punto.
  - Centro de control → mini tarjeta: crece desde su portada.
- **Done when**: en cada camino, el crecimiento empieza en el elemento pulsado y la vuelta termina en él.

## Estado 23-11-2026

Hecho según los pasos (sin probar en el Y1). `Nav.origin(x, y)` fija el pivote y no se reinicia, así que `NP_OUT` vuelve al mismo punto. En `LiquidActivity`: `npOrigin(fromHold)`, `idaYVuelta(boolean)`, `idaYVueltaDesde(x, y)` (usada por la mini tarjeta del Centro de control) y un núcleo privado común. `playAndOpen` y `shuffleAll` llaman a `npOrigin(false)`; ⏯ mantenido llama a `idaYVuelta(true)`. Compila sin errores en estos archivos. Falta el feel check en el aparato con la escala de animación a 5×.

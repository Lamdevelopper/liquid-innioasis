# 013 — Volumen en cápsula de Liquid Glass, arriba a la derecha (mock 58)

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Physicality & origin / Craft (petición del usuario: «volumen más liquid glass»)
- **Estimated scope**: 2 archivos, ~90 líneas

## Problem

El indicador de volumen es una píldora oscura genérica abajo en el centro, con una barra fina y un número:

```java
// firmware/android/app/src/main/java/app/liquidy1/ui/Overlay.java:203-220 — actual
    private void drawVolume(Canvas c, float a) {
        int save = c.saveLayerAlpha(110, 290, 370, 350, (int) (a * 255), Canvas.ALL_SAVE_FLAG);
        Look.drawPanel(c, 120, 300, 240, 40, 20, 0.7f, false);
        Icons.draw(c, "speaker", 134, 311, 18, Look.CREAM);
        Paint p = Look.fill;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x40FFFFFF);
        r.set(162, 318, 318, 322);
        c.drawRoundRect(r, 2, 2, p);
        p.setColor(Look.CREAM);
        r.set(162, 318, 162 + 156f * volume / volumeMax, 322);
        c.drawRoundRect(r, 2, 2, p);
        Look.text(Look.medium, 13, Look.CREAM).setTextAlign(Paint.Align.RIGHT);
        c.drawText(String.valueOf(volume), 346, 325, Look.text);
        c.restoreToCount(save);
    }
```

Entra en 120 ms y sale en 250 ms (`Overlay.java:77-84`, `hideVolume`). El mock `fotos/firmware/mockups-demo/58-volumen.png` lo propone como **cápsula de vidrio claro arriba a la derecha**, junto al indicador ▶ de la barra de estado (su origen natural), con altavoz con ondas, barra gruesa y «9/16».

## Target

Geometría (480 × 360): cápsula de **x 288 a 466, y 40 a 84** (178 × 44), radio **22**.

Material de vidrio claro, horneado una vez en un bitmap cacheado (como `Look.drawPanel` / `Look.drawLens`):
- cuerpo blanco al **16 %** sobre lo que haya debajo, con degradado vertical (arriba blanco 22 %, abajo blanco 10 %);
- filo especular de 1 px arriba, blanco 75 %, que se apaga hacia los lados; contraluz de 1 px abajo, blanco 25 %;
- sombra suave debajo, negro 28 %, desenfoque 8 px, desplazada 2 px;
- con «Vidrio» sobre fondos muy claros (`Look.lightGlass()`), cuerpo blanco al 70 % y texto `Look.INK`.

Contenido:
- Icono de altavoz de **20 px** en (300, 52) con **0, 1 o 2 ondas** según el nivel (0 → altavoz tachado `speaker-off`; 1–50 % → 1 onda; > 50 % → 2 ondas). Iconos nuevos en `Icons`: `speaker-1` = altavoz + `M16 9.5a3.5 3.5 0 0 1 0 5`, `speaker-2` = + `M19 7a7 7 0 0 1 0 10`, `speaker-off` = altavoz + `M17 9l4 6M21 9l-4 6`.
- Pista de **6 px** de alto y radio 3 de x 330 a 420, y centrada en 62: fondo blanco 25 %, relleno crema `#FCF9F5`.
- Texto «9/16» Inter LG Medium 14 px, alineado a la derecha en x = 456, línea base 67.

Movimiento:
- **Entrada**: fundido + escala **0,94 → 1** desde la esquina superior derecha de la cápsula (pivote 466, 40, donde está el indicador de estado) en **160 ms** `Ease.OUT` (cubic-bezier 0.23, 1, 0.32, 1). **Salida**: fundido **250 ms** sin escala, a los **1200 ms** del último cambio.
- **Cada paso**: el relleno de la pista se anima al nuevo valor en **80 ms** `Ease.OUT` desde el valor visible (interrumpible).
- **En el tope** (al subir estando en el máximo o bajar estando en 0): «rubber band», la pista se estira **3 px** hacia fuera en 90 ms y vuelve en 160 ms, con el clic de tope que ya existe (`app.click.edge()`), en lugar de no hacer nada.
- «Menos movimiento»: sin escala ni estiramiento; solo fundido.

## Repo conventions to follow

- Vidrio horneado y cacheado por clave en `firmware/android/app/src/main/java/app/liquidy1/ui/Look.java` (`drawPanel`, `drawLens`, `HashMap<String, Bitmap> glass`). Añade ahí `drawCapsuleGlass(Canvas, x, y, w, h, light)` siguiendo el mismo patrón.
- Animación: `ui/Anim.java`. Iconos: `ui/Icons.java` (`SRC.put`).
- `overlay.volume(v, max)` lo llaman `LiquidActivity.onVolume` y `NowPlayingScreen.onWheel`; el tope se detecta allí comparando el volumen antes y después de `adjustStreamVolume`.

## Steps

1. `Icons.java`: añade `speaker-1`, `speaker-2`, `speaker-off` (rutas del Target, sobre la base de `speaker` `M4 9h4l5-4v14l-5-4H4z`).
2. `Look.java`: añade `drawCapsuleGlass` con el material del Target, cacheado por `w`, `h` y `light`.
3. `Overlay.java`:
   - Campos: `private final Anim volFill = new Anim(0), volEdge = new Anim(0);`.
   - `volume(int v, int max)` → además de lo actual, `volFill.to(v / (float) max, 80, Ease.OUT)`; entrada `volumeA.to(1, 160, Ease.OUT)`.
   - Nuevo `public void volumeEdge()`: `volEdge.snap(0); volEdge.to(1, 90, Ease.OUT)` y, al terminar, `to(0, 160)` (programa con `postDelayed(…, 90)`); además mantiene visible la cápsula (reinicia `hideVolume`).
   - Reescribe `drawVolume` con la geometría, material, icono por nivel, pista animada (`volFill.get()`), estiramiento (`volEdge.get() * 3` px añadidos al lado del tope) y pivote de escala (466, 40) durante la entrada (solo si `volumeA` va hacia 1 y no está reducido).
4. `LiquidActivity.onVolume` y `NowPlayingScreen.onWheel` (rama de volumen): si el volumen no cambió tras `adjustStreamVolume` → `app.overlay.volumeEdge(); app.click.edge();` en vez de `click.step`.

## Boundaries

- No cambies los botones de volumen, `adjustStreamVolume`, ni los tiempos de permanencia (1200 ms).
- No muevas otros elementos de la capa de avisos.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Captura** con la cápsula visible: gira la rueda en Now Playing e inmediatamente `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`. Compárala con `fotos/firmware/mockups-demo/58-volumen.png`.
- **Feel check** en el Y1:
  - Volumen con la rueda en Now Playing o con los botones laterales: la cápsula brota desde arriba a la derecha y la pista sigue cada paso con suavidad.
  - En el máximo, otro paso: la pista se estira un poco y vuelve, con el clic de tope.
  - A 0: icono de altavoz tachado.
  - Sobre el fondo claro de Home se lee bien; sobre Now Playing oscuro, también.
  - «Menos movimiento»: solo fundido.
- **Done when**: el volumen parece una pieza de vidrio de la interfaz, aparece desde su origen y el tope se siente, no se ignora.

## Estado 23-11-2026

- Hecho:
  - `Icons`: `speaker-1`, `speaker-2`, `speaker-off`.
  - `Look.drawCapsuleGlass(c, x, y, w, h, light)`: cuerpo blanco 22 → 10 % (70 % con `light`), filo especular arriba al 75 % que se apaga hacia los lados, contraluz abajo al 25 %, sombra 0 2 8 negro 28 %; cacheado por `w`, `h`, `light`.
  - `Overlay`: cápsula 288…466 × 40…84, icono por nivel en (300, 52), pista 330…420 × 59…65 animada con `volFill` (80 ms `Ease.OUT`), «v/max» Medium 14 a la derecha en 456 / 67. Entrada 160 ms `Ease.OUT` con escala 0,94 → 1 desde (466, 40); salida 250 ms sin escala a los 1200 ms. `volumeEdge()` estira la pista 3 px hacia el lado del tope (90 ms + 160 ms). «Menos movimiento»: sin escala ni estiramiento.
  - `LiquidActivity.onVolume` y `NowPlayingScreen.onWheel`: si el volumen no cambió → `volumeEdge()` + `click.edge()` (en `onVolume` no había clic de paso y no se añadió).
- Decisiones propias: si la cápsula estaba oculta, la pista aparece ya en su valor (no anima desde 0). Con vidrio claro, la pista usa tinta (`Look.INK`) para relleno y fondo al 25 %, porque el crema no se lee sobre blanco al 70 %.
- Compila (`assembleDebug`).
- Pendiente en el Y1: captura frente al mock 58, legibilidad sobre Home claro y Now Playing oscuro, sensación del estiramiento en el tope e icono tachado a 0.

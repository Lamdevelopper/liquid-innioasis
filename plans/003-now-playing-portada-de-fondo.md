# 003 — Now Playing con la portada de fondo y fundido cruzado al cambiar de canción

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: Missed opportunities / Cohesion (petición explícita del usuario)
- **Estimated scope**: 1 archivo nuevo + 1 modificado, ~150 líneas

## Problem

El usuario pidió: «Así se debe ver al reproducir: portada de fondo». Su referencia (una captura de un reproductor con rueda) muestra:
- de fondo, **la portada de la canción, desenfocada y oscurecida**, ocupando toda la pantalla;
- encima, la portada nítida a la izquierda, título (seminegrita) y artista (más tenue) a la derecha;
- barra de progreso a lo ancho;
- abajo, un ▶ a la izquierda y «•••» (opciones) en el centro.

Hoy el fondo es un degradado del color medio de la portada, y además **salta de golpe** al cambiar de canción (y otra vez cuando termina de cargar la portada) mientras el resto funde en 180 ms:

```java
// firmware/android/app/src/main/java/app/liquidy1/screens/NowPlayingScreen.java:184-193 — actual
        Library.Album a = Library.get().albumById.get(t.albumId);
        Bitmap art = ArtCache.get(a, 150, 10, this);
        if (art != null && bgFor != t.albumId) { bgColor = ArtCache.average(art); bgFor = t.albumId; }
        if (art == null && bgFor != t.albumId) bgColor = Look.hsl(Look.hue(t.album), 0.3f, 0.3f);
        drawBackground(c);

        // Fundido de 180 ms al cambiar de canción.
        float f = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / 180f);
        if (f < 1f) postInvalidateOnAnimation();
        int alpha = (int) (255 * (0.2f + 0.8f * f));
```

```java
// NowPlayingScreen.java:227-237 — actual (además crea un LinearGradient en cada cuadro)
    private void drawBackground(Canvas c) {
        float[] hsv = new float[3];
        Color.colorToHSV(bgColor, hsv);
        int top = Color.HSVToColor(new float[]{hsv[0], Math.min(0.45f, hsv[1]), 0.30f});
        int bottom = Color.HSVToColor(new float[]{(hsv[0] + 20) % 360, Math.min(0.5f, hsv[1]), 0.10f});
        Paint p = Look.fill;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, 300, 420, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 480, 360, p);
        p.setShader(null);
    }
```

Pie actual (`NowPlayingScreen.java:262-278`): icono y texto de salida de audio a la izquierda («Altavoz») y «Centro: opciones» a la derecha.

## Target

1. **Fondo = portada desenfocada**, calculada **una vez por álbum** en un hilo aparte (nunca en `onDraw`), del tamaño exacto de la pantalla (480 × 360) para dibujarla 1:1:
   - recorte centrado de la portada a 4:3, reducido a **120 × 90**;
   - desenfoque con `android.renderscript.ScriptIntrinsicBlur` (API 17, del sistema, sin dependencias) de **radio 12** sobre ese tamaño pequeño, dos pasadas;
   - escalado a 480 × 360 con filtrado (`Bitmap.createScaledBitmap(..., true)`): el desenfoque oculta el escalado;
   - oscurecido encima: negro al **50 %** en toda la pantalla y un degradado vertical de negro **0 % en y = 160 a 45 % en y = 360**, para que la barra y el pie se lean (contraste ≥ 4,5:1 con texto crema `#FCF9F5`);
   - si RenderScript falla: reducir a **24 × 18** y volver a escalar a 480 × 360 con filtrado (desenfoque barato).
   - Sin portada: el degradado de color actual (`drawBackground`), pero con el `LinearGradient` creado una sola vez por color.
2. **Fundido cruzado de 180 ms** con la curva `Ease.OUT` (0.23, 1, 0.32, 1) al cambiar de fondo: el fondo anterior se dibuja debajo y el nuevo encima con opacidad animada desde el valor actual (`Anim`). También la portada nítida: la anterior se desvanece debajo mientras entra la nueva (sustituye al fundido desde 20 % solo para la portada; título y artista conservan el fundido actual).
3. **Pie como la referencia**: a la izquierda el glifo ▶/⏸ del estado (18 px, crema), en el centro «•••» (tres puntos de 4 px de diámetro separados 8 px, crema 66 %) que indica «centro: opciones»; a la derecha el icono de salida de audio (bt/headphones/speaker, 16 px, crema 66 %) seguido de los indicadores Me gusta / aleatorio / repetir que ya existen. Se elimina el texto «Centro: opciones» y «Altavoz».
4. Caché: un `LruCache<Long, Bitmap>` de **2 entradas** (actual y anterior) por id de álbum.

## Repo conventions to follow

- Trabajo en hilo aparte y vuelta al hilo principal: `firmware/android/app/src/main/java/app/liquidy1/library/ArtCache.java` (ejecutor de un hilo + `Handler(Looper.getMainLooper())` + `who.invalidate()`). Imítalo.
- Animación: `app.liquidy1.ui.Anim` (`to(valor, ms, Ease.OUT)`, `get()`, `running()`), que parte siempre del valor visible.
- Todo se dibuja a 1:1 en 480 × 360 (`Look.W`, `Look.H`).

## Steps

1. Crea `firmware/android/app/src/main/java/app/liquidy1/library/Backdrop.java`:
   - `public static Bitmap get(Library.Album a, View who)`: devuelve el fondo si está en la caché; si no, lo encola y devuelve `null` (como `ArtCache.get`).
   - Para obtener la portada fuente usa `ArtCache.get(a, 150, 0, null)` en el hilo de trabajo **no**: `ArtCache` decodifica en su propio hilo. En su lugar, en el hilo de `Backdrop`, decodifica `a.artPath` con `BitmapFactory` (`inSampleSize` hasta ≥ 120 px) o, si no hay `artPath`, `MediaMetadataRetriever.getEmbeddedPicture()` del primer `a.tracks.get(0).path` (copia la lógica de `ArtCache.decode`).
   - Recorte 4:3 centrado → `createScaledBitmap(…, 120, 90, true)` → desenfoque:
     ```java
     RenderScript rs = RenderScript.create(ctx);
     ScriptIntrinsicBlur blur = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs));
     Allocation in = Allocation.createFromBitmap(rs, small), out = Allocation.createTyped(rs, in.getType());
     blur.setRadius(12f); blur.setInput(in); blur.forEach(out); out.copyTo(small);
     blur.setInput(out); blur.forEach(in); in.copyTo(small);   // segunda pasada
     rs.destroy();
     ```
     (`small` debe ser `ARGB_8888` y mutable: `small = small.copy(Bitmap.Config.ARGB_8888, true)`). Envuelve en `try/catch (RuntimeException)` con el plan B de 24 × 18.
   - Escala a 480 × 360 con filtrado, y pinta encima en un `Canvas` sobre ese bitmap: `drawColor(0x80000000)` y un rectángulo de y = 160 a 360 con `LinearGradient(0, 160, 0, 360, 0x00000000, 0x73000000, CLAMP)`. Así el oscurecido queda horneado y en `onDraw` solo hay un `drawBitmap`.
   - `Backdrop` necesita un `Context` de aplicación: añade `public static void init(Context c)` y llámalo desde `LiquidActivity.onCreate` junto a `Look.init(this)`.
2. En `NowPlayingScreen.java`:
   - Campos nuevos: `private Bitmap bgNow, bgPrev, artPrev; private final Anim bgA = new Anim(1); private long bgAlbum = Long.MIN_VALUE;` y un `Shader` cacheado para el degradado con su `int shaderColor`.
   - En `onDraw`, sustituye las líneas 186-188 por: pedir `Bitmap bd = Backdrop.get(a, this);`; si `bd != null && bd != bgNow` → `bgPrev = bgNow; bgNow = bd; bgA.snap(0); bgA.to(1, 180, Ease.OUT);`. Dibuja: si `bgPrev != null && bgA.running()` → `c.drawBitmap(bgPrev, 0, 0, null)`; luego `bgNow` con un `Paint` de alpha `(int)(255 * bgA.get())` (Paint reutilizado, campo). Si `bgNow == null`, `drawBackground(c)` con el shader cacheado (crea el `LinearGradient` solo cuando cambia `bgColor`). Llama a `postInvalidateOnAnimation()` mientras `bgA.running()`.
   - Al cambiar de canción (bloque de la línea 179), guarda `artPrev` = la portada nítida que se estaba mostrando. En `drawTrack`, durante el fundido (`f < 1`), dibuja `artPrev` con alpha `1 − f` debajo y la nueva con alpha `f`, en vez del `saveLayerAlpha` para la portada (el título y el artista siguen en la capa con el fundido actual).
   - Reescribe `drawFooter` según el punto 3 del Target. Coordenadas: ▶ en (22, 292) 18 px; «•••» centrado en x = 240, y = 300; icono de salida en x = 440 − (indicadores), y = 292.
3. `LiquidActivity.onCreate`: `Backdrop.init(this);` tras `Look.init(this);`.

## Boundaries

- No cambies la posición ni el tamaño de la portada nítida (150 px en (22, 60)), del título, del artista ni de la barra.
- No cambies la fila de acciones (Me gusta, Aleatorio, Letras, Repetir) ni la cara de letras.
- No desenfoques nada más (ni el fondo de pantalla del tema ni listas): `APRENDIZAJES.md` advierte de que los fondos desenfocados del tema se ven borrosos en el Y1. Esto es solo para Now Playing.
- Sin dependencias nuevas (RenderScript es del sistema en API 17).
- Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` en `firmware/android` — compila, sin `id="NewApi"`.
- **Captura** (build de depuración): `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`.
- **Feel check** en el Y1 con música:
  - Al reproducir, el fondo es la portada desenfocada y oscura; el texto y la barra se leen bien.
  - ⏭: el fondo y la portada **funden** de una canción a otra en ~180 ms; no hay ningún cuadro con el fondo cambiado de golpe.
  - Al pasar a una canción del mismo álbum, el fondo no parpadea (mismo bitmap).
  - Pulsa ⏭ varias veces seguidas: cada fundido parte del estado visible, sin saltos.
  - Pie: ▶ o ⏸ según el estado, «•••» en el centro, icono de salida a la derecha.
  - Canción sin portada: fondo degradado, sin errores.
- **Done when**: Now Playing coincide con la referencia del usuario (portada de fondo desenfocada) y el cambio de canción no tiene saltos.

## Estado 23-11-2026

- Hecho:
  - Nuevo `library/Backdrop.java`: hilo propio, `LruCache<Long, Bitmap>` de 2 entradas por id de álbum, conjunto de «sin portada». Portada fuente como `ArtCache.decode` (carátula → incrustada → folder/cover), recorte 4:3 → 120 × 90 → `ScriptIntrinsicBlur` radio 12 en dos pasadas (plan B: 24 × 18 si RenderScript lanza `RuntimeException`) → 480 × 360 con filtrado, y el oscurecido horneado (negro 50 % + degradado 0 → 45 % de y = 160 a 360).
  - `LiquidActivity.onCreate` llama a `Backdrop.init(this)` tras `Look.init(this)` (nombre completo, sin tocar los imports).
  - `NowPlayingScreen`: fundido cruzado de 180 ms con `Anim` + `Ease.OUT` entre fondos (portada desenfocada o degradado si el álbum no tiene portada; mientras se calcula el nuevo, se sigue viendo el anterior). El degradado crea su `LinearGradient` solo al cambiar el color. La portada nítida se dibuja fuera de la capa del título: la anterior se desvanece debajo mientras entra la nueva; título y artista conservan el fundido desde 20 %.
  - Pie nuevo: ▶/⏸ (18 px, crema) en (22, 292), «•••» (puntos de 4 px, centros cada 12 px) en x = 240, y = 300, indicadores a la derecha y el icono de salida a su izquierda (x = 440 sin indicadores). Fuera «Altavoz» y «Centro: opciones».
  - Compila (`assembleDebug`).
- Decisiones: «separados 8 px» se interpretó como hueco entre puntos (centros a 12 px). Al primer dibujo no hay fundido de fondo (no hay anterior). Un fundido interrumpido parte de 0 con el fondo que estaba encima como «anterior» (`snap(0)`, como dice el paso 2).
- Pendiente en el Y1: captura y todas las comprobaciones de «Feel check» (legibilidad sobre la portada, fundidos con ⏭ seguidos, mismo álbum sin parpadeo, canción sin portada), que RenderScript funcione en el MT6572 (si no, se verá el plan B), memoria (2 × 675 KB) y `lintDebug` sin `NewApi`.

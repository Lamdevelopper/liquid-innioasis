# Revisión: memoria e hilos

Rutas relativas a `firmware/android/app/src/main/java/app/liquidy1/`.

## Arreglado
- **ui/Look.java:54** — la caché `glass` (paneles, cápsula, lente) era un `HashMap` sin límite. `Overlay.drawPeek` (ui/Overlay.java:319) pide un panel de 474 × (h + 20) con `h` animado, y `Overlay.drawPill` (ui/Overlay.java:309), uno por cada ancho de texto: cada valor nuevo horneaba y guardaba otro bitmap ARGB (~0,5 MB el asomo). Con el uso, OutOfMemoryError. Ahora es un `LruCache` de 8 MB medido en bytes (`evictAll()` al cambiar de fondo). Lo expulsado se vuelve a hornear; no se recicla (en 4.2 los píxeles están en el heap de Java y los recoge el GC).
- **library/ArtCache.java:198** — el `OutOfMemoryError` solo se capturaba al decodificar; `rounded()` (createBitmap size × size) quedaba fuera. Un OOM en el hilo del ejecutor mata el proceso. Ahora el trabajo entero va dentro del try/catch (vacía la caché y marca la portada como que falta).

## Revisado sin problemas
- **library/Backdrop.java** — OOM capturado en todo `build()`; `RenderScript` destruido en `finally` (:93); `ScriptIntrinsicBlur` es API 17; la caché de 2 y los `HashSet` se tocan solo en el hilo principal (`main.post`); `invalidate()` se llama desde el hilo principal. `LruCache.evictAll()` desde el hilo de fondo es seguro (sincronizado).
- **library/ArtCache.java** — caché LRU de 6 MB por bytes; `missing`/`pending` solo en el hilo principal.
- **screens/CargaScreen.java** — lee `Library.scanCovers` (CopyOnWriteArrayList) y contadores `volatile` (library/Library.java:73-81): correcto. `postInvalidateDelayed` desde onDraw.
- **ui/Tiles.java:26** — `HashMap` sin límite, pero las claves son (carpeta, baldosa, tamaño) de un conjunto fijo de assets: acotado en la práctica.

## Pendiente (no tocado, riesgo bajo o dudoso)
- **ui/Look.java:200** (drawLens) y **ui/Look.java:117** (drawPanel): la clave del panel incluye `tint` como float y `panelH` (screens/ListScreen.java:146); si alguno se anima, se hornea un bitmap por cuadro (ahora acotado por la LRU, pero caro en CPU). Conviene redondear o no animarlos.
- **screens/ListScreen.java:311** — `phShaders` sin límite, pero el espacio es 360 tonos × pocos tamaños de objetos pequeños (LinearGradient): bajo riesgo.
- **library/Backdrop.java:79-100** — los intermedios (`src`, `crop`, `small`, `blurred`) no se reciclan; en 4.2 los recoge el GC, pero en un pico pueden sumar ~1 MB. Se podría `recycle()` con cuidado (createBitmap/createScaledBitmap pueden devolver el mismo objeto).
- **library/ArtCache.java** y **Backdrop.java** — si una vista ya se desmontó, `who.invalidate()` es inofensivo; el ejecutor guarda referencias a la vista hasta terminar (fuga breve, aceptable).
- **library/ArtCache.java:281** `average()` crea un bitmap de 1 × 1 por llamada (en el hilo principal); barato.
- **CargaScreen.java:87** — si una portada falta, `b == null` deja `moving = true` para siempre y la pantalla se redibuja a 30 fps aun con «Menos movimiento». Solo gasto de batería mientras dura la carga.

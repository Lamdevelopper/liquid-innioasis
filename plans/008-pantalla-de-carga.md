# 008 — Pantalla de carga: barra constante, textos honestos y tu biblioteca apareciendo

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: LOW (barra y textos) + oportunidad (portadas)
- **Category**: Easing & duration / Missed opportunities
- **Estimated scope**: 3 archivos, ~120 líneas

## Problem

«Preparando tu música» (`firmware/android/app/src/main/java/app/liquidy1/screens/CargaScreen.java`) aparece cuando hay más de 20 canciones nuevas que leer (la primera vez tarda ~16 s con 706 canciones en el Y1).

1. La barra re-arranca su curva de salida ~25 veces por segundo (una por archivo leído), así que avanza a tirones; un progreso debe moverse de forma constante:
   ```java
   // CargaScreen.java:60-61 — actual
        float target = lib.scanNew > 0 ? Math.min(1f, lib.newDone / (float) lib.scanNew) : 0f;
        if (target != lastTarget) { bar.to(target, 300); lastTarget = target; }
   ```
2. El texto dice «Solo la primera vez» también cuando aparece tras copiar música nueva:
   ```java
   // CargaScreen.java:75-76 — actual
        Look.text(Look.medium, 12, Look.CREAM_2);
        Look.drawTextCentered(c, "Solo la primera vez · ↩ para usar Liquid mientras tanto", 240, 334, 440);
   ```
3. No dice cuánto falta.
4. **Oportunidad**: es un momento raro (primera vez, o tras copiar un disco), con margen para algo de alegría. Mientras se lee, la biblioteca no se ve.
5. Al terminar, `LiquidActivity.onLibrary` hace un fundido a la pantalla anterior aunque la barra no haya llegado visualmente al final.

## Target

1. **Barra**: suavizado exponencial con constante de tiempo **τ = 120 ms**, que nunca retrocede: `shown += (target − shown) · (1 − e^(−dt/0,12))` por cuadro, con `dt` real en segundos. Sin curvas que re-arrancan.
2. **Textos**:
   - si `Library.fresh` → «La primera vez tarda un poco · ↩ para usar Liquid mientras tanto»;
   - si no → «Hay canciones nuevas en la tarjeta · ↩ para usar Liquid mientras tanto».
3. **Tiempo restante** en la línea de detalle, tras ≥ 10 canciones y ≥ 2 s: `ritmo = newDone / segundosDesdeLaPrimera`; `resto = (scanNew − newDone) / ritmo`. Formato: `< 10 s` → «unos segundos»; `< 60 s` → «unos N s» (N redondeado a múltiplos de 5); si no → «unos N min». Ejemplo: «309 de 706 canciones nuevas · unos 10 s».
4. **Portadas que aparecen**: una fila de hasta **8** portadas de **40 px** (radio 8), separadas 8 px, centrada (x0 = 52), con su borde superior en y = 258. Son las portadas de los álbumes que el escáner va encontrando. Cada una entra con fundido y escala **0,94 → 1** en **240 ms** `Ease.OUT` (cubic-bezier 0.23, 1, 0.32, 1), escalonadas: una portada no empieza antes de **60 ms** después de la anterior. Nunca bloquea nada. Con «Menos movimiento»: solo fundido.
5. **Final**: cuando la biblioteca termina, la barra completa su recorrido hasta 1 (con el mismo suavizado), espera **250 ms** y entonces se hace el fundido a la pantalla anterior con el aviso «N canciones listas». ↩ durante esa espera sale al instante.

## Repo conventions to follow

- Escáner: `library/Library.java`, método `scan()`; los contadores visibles desde la interfaz son `volatile` (`scanDone`, `scanNew`, `newDone`, `fresh`).
- Carátulas asíncronas: `library/ArtCache.get(Album, size, radius, View)` decodifica en otro hilo, empezando por `album.artPath`; un `Album` con `tracks` vacía es válido.
- Animaciones: `ui/Anim.java`.

## Steps

1. `Library.java`:
   - Campo: `public final java.util.concurrent.CopyOnWriteArrayList<String> scanCovers = new java.util.concurrent.CopyOnWriteArrayList<>();` y `public volatile long firstNewAt;`.
   - En `load()`, junto a los demás contadores: `scanCovers.clear(); firstNewAt = 0;`.
   - En `scan()`, donde se lee un archivo nuevo (`tg = read(mmr, f); readNow++;`): si `firstNewAt == 0` → `firstNewAt = SystemClock.uptimeMillis();`.
   - Donde se crea un `Album` nuevo y se asigna `a.artPath`: si `a.artPath != null && scanCovers.size() < 8 && !scanCovers.contains(a.artPath)` → `scanCovers.add(a.artPath)`.
2. `CargaScreen.java`:
   - Sustituye `Anim bar` por `float shown; long lastDraw;` y aplica el suavizado del Target en `onDraw` (con `Math.max(shown, …)` para que no retroceda).
   - Textos del punto 2 y tiempo restante del punto 3 (función privada `String eta(Library lib)`).
   - Portadas: por cada ruta de `lib.scanCovers` (índice i), crea una vez un `Library.Album` provisional (`id = path.hashCode()`, `artPath = path`, `title = ""`) y guárdalo en una lista del campo. Calcula su hora de aparición `max(horaEnQueLlegó, aparicionAnterior + 60)`. Dibuja `ArtCache.get(album, 40, 8, this)` cuando no sea null, con alpha y escala según `Ease.OUT` sobre 240 ms desde su hora de aparición (escala alrededor de su centro; sin escala si `Prefs.reduced()`).
   - Método `public void finishThen(Runnable after)`: marca `done = true`; en `onDraw`, cuando `done` y `shown ≥ 0,999`, espera 250 ms (`postDelayed(after, 250)`, una sola vez).
   - Mantén el `postInvalidateDelayed(33)` mientras haya algo animándose.
3. `LiquidActivity.java`, en `onLibrary()`: si `nav.top() instanceof CargaScreen`, en vez de quitarla al momento, llama `((CargaScreen) nav.top()).finishThen(...)` con un `Runnable` que hace lo que hoy se hace (quitar la pantalla con `Nav.FADE` y mostrar el aviso «N canciones listas»). Si para entonces la `CargaScreen` ya no está arriba (el usuario pulsó ↩), solo muestra el aviso.

## Boundaries

- No cambies el umbral de aparición (> 20 canciones nuevas) ni el escáner más allá de lo indicado.
- No cambies el fondo, el icono de cinco barras ni el título.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Forzar la carga** en el Y1 (con la tarjeta montada en Android, no en modo USB):
  ```powershell
  adb shell rm /data/data/app.liquidy1/files/biblioteca.tsv
  adb shell am force-stop app.liquidy1
  adb shell am start -n app.liquidy1/.LiquidActivity
  ```
- **Captura** a mitad: `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`.
- **Feel check**:
  - La barra avanza de forma continua, sin acelerones ni tirones.
  - Aparece «… · unos N s» y la estimación es razonable.
  - Las portadas entran una a una, sin aparecer todas a la vez.
  - Al terminar, la barra llega al final, hay una pausa breve y luego el fundido a Home con «706 canciones listas».
  - ↩ en cualquier momento entra en Liquid sin esperar.
  - Con «Menos movimiento»: portadas solo con fundido.
- **Done when**: la carga informa del progreso real y de cuánto falta, y deja ver la biblioteca mientras aparece.

## Estado 23-11-2026

Hecho (sin probar en el Y1), compila con `assembleDebug`:
- `Library.java`: `scanCovers` (hasta 8 rutas) y `firstNewAt`, reiniciados en `load()`; se rellenan en `scan()`.
- `CargaScreen.java`: barra con suavizado exponencial τ = 120 ms que no retrocede (sin `Anim`); textos según `Library.fresh`; tiempo restante («unos segundos», «unos N s» en múltiplos de 5, «unos N min»); fila de portadas de 40 px (radio 8, 8 px de hueco, centrada, y = 258) con fundido y escala 0,94 → 1 en 240 ms `Ease.OUT`, escalonadas ≥ 60 ms (solo fundido con «Menos movimiento»); `finishThen(Runnable)` lleva la barra a 1 y espera 250 ms.
- `LiquidActivity.onLibrary()`: si arriba está la `CargaScreen`, usa `finishThen` y el `Runnable` la quita con `Nav.FADE` solo si sigue arriba, y muestra «N canciones listas»; si no, solo el aviso.

Pendiente de verificar en el Y1:
- Todo el «Feel check» del plan y `lintDebug` sin `NewApi`.
- Caso límite: si se pulsa ↩ durante los 250 ms, el `postDelayed` de una vista ya quitada podría no ejecutarse en 4.2 y perderse el aviso «N canciones listas». Lo mismo si la pantalla está apagada (no se dibuja y la barra no llega a 1). Si pasa, mover el `postDelayed` al `Handler` de la actividad.
- La fila de portadas está centrada según el número de portadas que hay (con 8 da x0 = 52, como pide el plan).

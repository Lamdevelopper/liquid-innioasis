# 010 — Marquesina: volver al inicio con fundido y bordes difuminados

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: LOW
- **Category**: Cohesion & tokens (pulido)
- **Estimated scope**: 1 archivo, ~35 líneas

## Problem

El texto de la fila elegida que no cabe se desplaza como en el iPod. Al terminar el ciclo **salta de golpe** al principio, y el recorte tiene bordes duros:

```java
// firmware/android/app/src/main/java/app/liquidy1/screens/ListScreen.java:234-248 — actual
    private void drawMarquee(Canvas c, String label, float x, float y, float avail) {
        float w = Look.text.measureText(label);
        if (w <= avail || Prefs.reduced()) { Look.drawText(c, label, x, y + 27, avail); return; }
        long now = android.os.SystemClock.uptimeMillis();
        if (marqueeSel != sel) { marqueeSel = sel; marqueeStart = now; }
        float over = w - avail + 10;
        long scroll = (long) (over / 30f * 1000), wait = 900;
        long t = (now - marqueeStart) % (wait + scroll + wait + 300);
        float off = t < wait ? 0 : t < wait + scroll ? over * (t - wait) / scroll : t < wait + scroll + wait ? over : 0;
        c.save();
        c.clipRect(x, y, x + avail, y + Look.ROW_H);
        c.drawText(label, x - off, y + 27, Look.text);
        c.restore();
        if (!app.isSleeping()) postInvalidateDelayed(t < wait ? wait - t : 33);
    }
```

## Target

- Ciclo (ms): espera **900** → desplazamiento a **30 px/s** constante (lineal) → espera **900** → fundido de salida **150** (alpha 1 → 0, quieto al final) → vuelta a 0 invisible → fundido de entrada **150** (alpha 0 → 1, al principio) → repetir. Fundidos con `Ease.OUT` (cubic-bezier 0.23, 1, 0.32, 1).
- Bordes: degradado de **12 px** a la derecha mientras queda texto por ese lado, y a la izquierda cuando `off > 0`, con una capa del tamaño de la fila (`saveLayer`) y un rectángulo con `LinearGradient` y `PorterDuff.Mode.DST_OUT`.
- «Menos movimiento»: sin cambios (se corta con «…» y no se mueve).

## Repo conventions to follow

- Objetos de dibujo como campos reutilizados (ejemplo: `ui/Look.java`, `glowRect`). El degradado se crea una vez por ancho.
- Curva: `app.liquidy1.ui.Ease.OUT.getInterpolation(t)`.

## Steps

1. Campos en `ListScreen`:
   ```java
    private final Paint fadePaint = new Paint();
    private android.graphics.Shader fadeR, fadeL;
    private float fadeFor = -1;
   ```
   y en el constructor: `fadePaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));`
2. Sustituye el cálculo de `t` y `off` por:
   ```java
        long fade = 150, cycle = wait + scroll + wait + fade + fade;
        long t = (now - marqueeStart) % cycle;
        float off, alpha = 1f;
        if (t < wait) off = 0;
        else if (t < wait + scroll) off = over * (t - wait) / scroll;
        else if (t < wait + scroll + wait) off = over;
        else if (t < wait + scroll + wait + fade) { off = over; alpha = 1f - Ease.OUT.getInterpolation((t - wait - scroll - wait) / (float) fade); }
        else { off = 0; alpha = Ease.OUT.getInterpolation((t - wait - scroll - wait - fade) / (float) fade); }
   ```
3. Sustituye `c.save(); … c.restore();` por:
   ```java
        int layer = c.saveLayer(x, y, x + avail, y + Look.ROW_H, null, Canvas.ALL_SAVE_FLAG);
        c.clipRect(x, y, x + avail, y + Look.ROW_H);
        int oldA = Look.text.getAlpha();
        Look.text.setAlpha((int) (oldA * alpha));
        c.drawText(label, x - off, y + 27, Look.text);
        Look.text.setAlpha(oldA);
        if (fadeFor != avail) {
            fadeR = new android.graphics.LinearGradient(avail - 12, 0, avail, 0, 0x00000000, 0xFF000000, android.graphics.Shader.TileMode.CLAMP);
            fadeL = new android.graphics.LinearGradient(0, 0, 12, 0, 0xFF000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP);
            fadeFor = avail;
        }
        c.translate(x, y);
        if (off < over - 0.5f) { fadePaint.setShader(fadeR); c.drawRect(avail - 12, 0, avail, Look.ROW_H, fadePaint); }
        if (off > 0.5f) { fadePaint.setShader(fadeL); c.drawRect(0, 0, 12, Look.ROW_H, fadePaint); }
        c.restoreToCount(layer);
   ```
4. Redibujo: durante desplazamiento y fundidos `postInvalidateDelayed(33)`; en las esperas, solo cuando empieza el siguiente tramo (como hoy). Conserva `if (!app.isSleeping())`.
5. Actualiza el comentario de `drawMarquee` con el ciclo nuevo.

## Boundaries

- No cambies la velocidad (30 px/s), las esperas (900 ms) ni el caso «Menos movimiento».
- No cambies las filas no seleccionadas.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Feel check** en el Y1, en Canciones, con un título largo («432 Hz Raise Positive Energy»):
  - Se desplaza a velocidad constante, espera, **se desvanece** y reaparece desde el principio con fundido. Nunca salta.
  - Bordes difuminados, sin corte duro.
  - Cambiar de fila reinicia el ciclo.
- **Done when**: ningún cuadro muestra el texto saltando del final al principio.

## Estado 23-11-2026

- Hecho en `ListScreen.drawMarquee`: ciclo espera 900 → desplazamiento 30 px/s → espera 900 → fundido de salida 150 (`Ease.OUT`) → vuelta a 0 invisible → fundido de entrada 150. Bordes de 12 px con `saveLayer` + `LinearGradient` + `DST_OUT` (derecha mientras queda texto, izquierda con `off > 0`); degradados creados una vez por ancho. Redibujo a 33 ms en desplazamiento y fundidos; en las dos esperas, solo al empezar el tramo siguiente. «Menos movimiento» sin cambios. Se añadió `import app.liquidy1.ui.Ease` (el campo `app` tapa el nombre de paquete). Compila (`assembleDebug`).
- Pendiente en el Y1: en Canciones, con un título largo, comprobar que nunca salta, que los bordes se ven difuminados, que cambiar de fila reinicia el ciclo y el coste del `saveLayer` en el MT6572 (fps).

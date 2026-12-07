# 011 — «Reanudar» muestra dónde vas a seguir

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: LOW
- **Category**: Missed opportunities (UX, mock 66)
- **Estimated scope**: 2 archivos, ~20 líneas

## Problem

En Home, la primera fila dice «Reanudar» cuando hay algo guardado y no suena nada. La vista previa muestra portada, título y artista, pero no **dónde** se seguirá. El mock `fotos/firmware/mockups-demo/66-reanudar.png` añade la posición («1:23») en grande bajo el artista.

```java
// firmware/android/app/src/main/java/app/liquidy1/screens/HomeScreen.java:67-73 — actual (final de drawNowCard)
        Look.text(Look.semibold, 18, Look.CREAM);
        captionShadow();
        Look.drawTextCentered(c, t.title, x + size / 2f, y + size + 34, 250);
        Look.text(Look.medium, 15, Look.CREAM_2);
        captionShadow();
        Look.drawTextCentered(c, t.artist, x + size / 2f, y + size + 56, 250);
        Look.text.clearShadowLayer();
```

La posición guardada está en `media/Player.java` (`SharedPreferences` «reproductor», clave `"pos"`, escrita en `save()`), sin forma pública de leerla si la cola no está cargada.

## Target

- Si **no suena** (`!app.player.playing`) y hay pista (actual o guardada) con posición > 0: bajo el artista, la posición en `m:ss` (`Library.fmt`), Inter SemiBold **20 px**, crema `#FCF9F5`, centrada en x = 348, línea base **y = 330** (`y + size + 82` con y = 38 y size = 210), con la sombra de rótulo.
- Si suena, como hoy.

## Repo conventions to follow

- Rótulos: `Look.text(...)` y **después** `captionShadow()` (`Look.text` borra la sombra).

## Steps

1. `Player.java`:
   ```java
    /** Posición para mostrar: la real si hay pista cargada; si no, la guardada. */
    public int shownPosition() {
        return current() != null ? position() : sp.getInt("pos", 0);
    }
   ```
2. `HomeScreen.drawNowCard`, justo antes de `Look.text.clearShadowLayer();`:
   ```java
        int pos = app.player.shownPosition();
        if (!app.player.playing && pos > 0) {
            Look.text(Look.semibold, 20, Look.CREAM);
            captionShadow();
            Look.drawTextCentered(c, Library.fmt(pos), x + size / 2f, y + size + 82, 250);
        }
   ```

## Boundaries

- No cambies la etiqueta «Reanudar» / «Now Playing» ni `lastSaved()`.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Feel check** en el Y1: reproduce, pausa a mitad (⏯) y vuelve a Home (↩ mantenido): se ve la posición. Reproduce: desaparece. Tras reiniciar, con «Reanudar», se ve la guardada.
- **Captura**: `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`. El texto cabe (línea base 330 de 360).
- **Done when**: «Reanudar» dice dónde se seguirá.

## Estado 23-11-2026

- Hecho: `Player.shownPosition()` (real con pista cargada; si no, la guardada en `"pos"`) y, en `HomeScreen.drawNowCard`, la posición en `m:ss` (Inter SemiBold 20, crema, sombra de rótulo, línea base `y + size + 82` = 330) solo cuando no suena y la posición es > 0. Compila (`assembleDebug`).
- Pendiente en el Y1: pausar a mitad y volver a Home (se ve la posición), reproducir (desaparece), reiniciar con «Reanudar» (se ve la guardada) y comprobar en captura que el texto cabe.

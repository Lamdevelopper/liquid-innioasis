# Desarrollo

`android/` es el launcher: Java para Android 4.2 (API 17), sin AndroidX. Cada pantalla se dibuja a mano en un `Canvas` de 480 × 360. `rom/` construye el `rom.zip` para Updater CE.

## Compilar e instalar

```sh
cd firmware/android
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Para fijarlo como pantalla de inicio:

```sh
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

En el selector, elige **Liquid Y1** y luego **Always**.

## Dónde está cada cosa

| Paquete | Qué hay |
| --- | --- |
| `app.liquidy1` | `LiquidActivity` (la app), `Inicio` (la pantalla de inicio fijada), `Atajo` (el guardián que devuelve a Liquid) y `Prefs` |
| `input` | `KeyRouter`: traduce los botones del Y1 por su código físico; `WheelClick`: el clic de la rueda |
| `nav` | la pila de pantallas y sus transiciones |
| `screens` | Home, listas, Now Playing, Apps, Ajustes, el recorrido de bienvenida… |
| `ui` | vidrio (`Look`, `GlassBake`), Centro de control, hojas de brillo y ecualizador, iconos, textos en inglés y español (`L`) |
| `media`, `audio` | reproductor y motor de audio (perfiles, ecualizador, ReplayGain) |
| `library` | lectura de la tarjeta, portadas y letras |
| `books` | lector de EPUB y PDF |

## Perfiles de sonido propios

Copia `audio/PerfilesPersonales.java.ejemplo` como `PerfilesPersonales.java` para añadir perfiles tuyos. Git ignora ese archivo.

## Fondos

Hay tres orígenes, en este orden en el selector:

1. Los que se dibujan por código: Liquid y Liquid claro (`Look.GENERATED`).
2. Los que van dentro del APK: `fotos/fondos-ia/` (públicos) y, si existe, `fotos/fondos/NN-nombre/escritorio.png` (no se publica).
3. Los del usuario: PNG o JPG en `Liquid/Wallpapers` de la tarjeta. Se recortan a 4:3 desde el centro y se leen reducidos para no agotar la memoria.

Las carpetas que toca el usuario en la tarjeta van en inglés: `Liquid/Wallpapers` y `Liquid/Backup`.

## Capturas

En una build de depuración, `adb shell am broadcast -a app.liquidy1.CAPTURA` guarda la pantalla en `/data/data/app.liquidy1/files/captura.png`. En el MT6572, `screencap` sale en negro.

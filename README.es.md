# Liquid Y1

[English](README.md) · **Español**

Un launcher para el Innioasis Y1 con la navegación de Apple y materiales Liquid Glass. Funciona sobre el Android 4.2 del propio Y1, encima del software original o de Better-Y, que siguen instalados debajo.

| | | |
| --- | --- | --- |
| ![Home](docs/capturas/home.png) | ![Centro de control](docs/capturas/control-center.png) | ![Now Playing](docs/capturas/now-playing.png) |
| Home | Centro de control | Now Playing |
| ![Apps](docs/capturas/apps.png) | ![Música](docs/capturas/music.png) | ![Centro de control con fondo oscuro](docs/capturas/control-center-dark.png) |
| Apps | Música | Centro de control, fondo oscuro |

## Qué hace

- Home tiene siete filas que nunca cambian de sitio, así que se usa sin mirar. A la derecha se ve una vista previa de la fila elegida.
- El Centro de control se abre girando la rueda tres muescas hacia arriba en la primera fila de Home. Tiene el bloqueo, la linterna, el temporizador, el brillo, el Bluetooth, el sonido y la canción que suena.
- Now Playing muestra la portada, la canción, el álbum y la posición en la cola. La rueda cambia el volumen. Mantén el centro para Me gusta, Aleatorio, Letra (`.lrc`) y Repetir.
- El motor de audio decodifica y ecualiza en 64 bits. Los perfiles de sonido pueden seguir el género de cada canción (Auto) o elegirse a mano.
- El vidrio se adapta al fondo. Sobre zonas claras se vuelve claro con texto oscuro; sobre zonas oscuras sigue ahumado con texto claro.
- El software original siempre está. Mantén ↩ cinco segundos para ir a él (o a Rockbox) y otros cinco para volver.
- El primer arranque abre un recorrido corto: idioma, controles, Centro de control y cómo cargar música.
- Inglés y español.

## Instalar

Liquid Y1 aparecerá en [Updater CE](https://github.com/y1-community/updater-ce-neo) como instalación limpia. Todavía no está en la lista.

Mientras tanto, instala el APK con adb en un Y1 con el software original o Better-Y:

```sh
adb install -r LiquidY1.apk
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

En el selector, elige **Liquid Y1** y luego **Siempre**.

## Compilar

Hace falta JDK 17 y el SDK de Android.

```sh
cd firmware/android
./gradlew assembleDebug
```

El APK queda en `firmware/android/app/build/outputs/apk/debug/`. Los fondos salen de `fotos/fondos-ia/`; otros dos (Liquid y Liquid claro) se dibujan por código.

`firmware/rom/` construye el `rom.zip` que instala Updater CE: mete el APK en la imagen del sistema del software original o de Better-Y. GitHub Actions lo ejecuta al subir una etiqueta `v*`. Los detalles están en [firmware/rom/README.md](firmware/rom/README.md).

## Cómo funciona

![Cómo funciona Liquid Y1](docs/blueprint/liquid-y1.png)

1. Android 4.2 arranca y busca la pantalla de inicio.
2. El software original (o Better-Y y Rockbox) sigue instalado como base y como vía de vuelta.
3. Inicio es la pantalla de inicio que elige Android. No dibuja nada: abre Liquid o el launcher que elegiste.
4. LiquidActivity dibuja cada pantalla a mano, a 480 × 360.
5. KeyRouter lee cada botón por su código físico, porque cada launcher carga un mapa de teclas distinto.
6. El motor de audio procesa la música hasta los auriculares.
7. Atajo mira cada medio segundo qué hay en pantalla. Si una pantalla de serie (la radio, por ejemplo) te dejó en el launcher original, te devuelve a Liquid.

## Créditos

- [Better-Y](https://github.com/Leska1337/better-Y), de Leska1337, y [Rockbox para el Y1](https://github.com/rockbox-y1/rockbox), con los que convive Liquid.
- [y1-community](https://github.com/y1-community), por Updater CE y el archivo del software original.
- [Inter](https://github.com/rsms/inter), con la SIL Open Font License 1.1.
- Los fondos Nácar y Ónix se generaron con IA para este proyecto.

## Licencia

El código está bajo la [licencia MIT](LICENSE). La tipografía Inter conserva su propia licencia, en `fotos/componentes/tipografia/`.

Liquid Y1 no está afiliado a Apple ni a Innioasis.

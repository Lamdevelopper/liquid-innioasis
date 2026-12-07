# Liquid Y1

[English](README.md) · **Español**

Un launcher para el Innioasis Y1 con la navegación de Apple y materiales Liquid Glass. Funciona sobre el Android 4.2 del propio Y1, encima del software original o de Better-Y, que siguen instalados debajo.

<table>
<tr><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/home.png"><img src="docs/capturas/claro/home.png" width="260" alt="Home"></picture><br><sub>Home</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/control-center.png"><img src="docs/capturas/claro/control-center.png" width="260" alt="Centro de control"></picture><br><sub>Centro de control</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/now-playing.png"><img src="docs/capturas/now-playing.png" width="260" alt="Now Playing"></picture><br><sub>Now Playing</sub></td></tr>
<tr><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/apps.png"><img src="docs/capturas/claro/apps.png" width="260" alt="Apps"></picture><br><sub>Apps</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/music.png"><img src="docs/capturas/claro/music.png" width="260" alt="Música"></picture><br><sub>Música</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/menu.png"><img src="docs/capturas/claro/menu.png" width="260" alt="Centro mantenido: opciones"></picture><br><sub>Centro mantenido: opciones</sub></td></tr>
<tr><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/settings.png"><img src="docs/capturas/claro/settings.png" width="260" alt="Ajustes"></picture><br><sub>Ajustes</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/walkthrough.png"><img src="docs/capturas/claro/walkthrough.png" width="260" alt="Primer arranque"></picture><br><sub>Primer arranque</sub></td></tr>
</table>

Las capturas siguen el tema de tu GitHub. Abre una sección para ver todas las pantallas en el otro modo.

<details>
<summary>Modo claro (fondo Nácar)</summary>

<table>
<tr><td align="center"><img src="docs/capturas/claro/home.png" width="260" alt="Home"><br><sub>Home</sub></td><td align="center"><img src="docs/capturas/claro/control-center.png" width="260" alt="Centro de control"><br><sub>Centro de control</sub></td><td align="center"><img src="docs/capturas/now-playing.png" width="260" alt="Now Playing"><br><sub>Now Playing</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/claro/apps.png" width="260" alt="Apps"><br><sub>Apps</sub></td><td align="center"><img src="docs/capturas/claro/music.png" width="260" alt="Música"><br><sub>Música</sub></td><td align="center"><img src="docs/capturas/claro/menu.png" width="260" alt="Centro mantenido: opciones"><br><sub>Centro mantenido: opciones</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/claro/settings.png" width="260" alt="Ajustes"><br><sub>Ajustes</sub></td><td align="center"><img src="docs/capturas/claro/walkthrough.png" width="260" alt="Primer arranque"><br><sub>Primer arranque</sub></td></tr>
</table>

</details>

<details>
<summary>Modo oscuro (fondo Ónix)</summary>

<table>
<tr><td align="center"><img src="docs/capturas/oscuro/home.png" width="260" alt="Home"><br><sub>Home</sub></td><td align="center"><img src="docs/capturas/oscuro/control-center.png" width="260" alt="Centro de control"><br><sub>Centro de control</sub></td><td align="center"><img src="docs/capturas/now-playing.png" width="260" alt="Now Playing"><br><sub>Now Playing</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/oscuro/apps.png" width="260" alt="Apps"><br><sub>Apps</sub></td><td align="center"><img src="docs/capturas/oscuro/music.png" width="260" alt="Música"><br><sub>Música</sub></td><td align="center"><img src="docs/capturas/oscuro/menu.png" width="260" alt="Centro mantenido: opciones"><br><sub>Centro mantenido: opciones</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/oscuro/settings.png" width="260" alt="Ajustes"><br><sub>Ajustes</sub></td><td align="center"><img src="docs/capturas/oscuro/walkthrough.png" width="260" alt="Primer arranque"><br><sub>Primer arranque</sub></td></tr>
</table>

</details>

## Instalación rápida

Necesitas un Y1 con el software original o Better-Y, un cable USB y [adb](https://developer.android.com/tools/releases/platform-tools) en el ordenador. La instalación desde Updater CE está en camino (ver la lista de pendientes más abajo).

1. Consigue `LiquidY1.apk`. La primera versión aún no está publicada, así que por ahora compílalo (ver [Compilar](#compilar)).
2. Conecta el Y1 e instálalo:
   ```sh
   adb install -r LiquidY1.apk
   ```
3. Ponlo como pantalla de inicio:
   ```sh
   adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
   ```
   En el selector, elige **Liquid Y1** y luego **Siempre**.
4. Sigue el recorrido en el Y1 y copia tu música a la tarjeta.

Para volver al software original cuando quieras, mantén ↩ cinco segundos.

Si la instalación falla:

- `INSTALL_FAILED_UPDATE_INCOMPATIBLE` o `INCONSISTENT_CERTIFICATES`: el Liquid que ya tienes está firmado con otra clave (por ejemplo, el de una release y uno compilado por ti). Desinstálalo primero con `adb uninstall app.liquidy1`; se pierden sus ajustes, no la música.
- Después de actualizar con `adb install -r`, Android 4.2 olvida la elección «Siempre» de pantalla de inicio: repite el paso 3. (Instalado con el Actualizador no pasa: Liquid va en `/system/app`.)
- `INSTALL_FAILED_VERSION_DOWNGRADE`: ya tienes una versión más nueva. Instala la última release.
- Un vídeo con emoji en el nombre no lo puede abrir el Y1 (Android 4.2 no lee esos caracteres). Renómbralos con `python herramientas/limpiar_emojis.py E:\Videos --aplicar` (la ruta de la tarjeta); sin `--aplicar` solo muestra qué cambiaría.
- El Y1 no aparece en `adb devices`: activa la depuración USB en los ajustes de Android del Y1 y prueba otro cable (muchos solo cargan).

## Qué hace

- Home tiene siete filas que nunca cambian de sitio, así que se usa sin mirar. A la derecha se ve una vista previa de la fila elegida.
- El Centro de control se abre girando la rueda tres muescas hacia arriba en la primera fila de Home. Tiene el bloqueo, la linterna, el temporizador, el brillo, el Bluetooth, el sonido y la canción que suena.
- Now Playing muestra la portada, la canción, el álbum y la posición en la cola. La rueda cambia el volumen. Mantén el centro para Me gusta, Aleatorio, Letra (`.lrc`) y Repetir.
- El motor de audio decodifica y ecualiza en 64 bits. Los perfiles de sonido pueden seguir el género de cada canción (Auto) o elegirse a mano.
- El vidrio se adapta al fondo. Sobre zonas claras se vuelve claro con texto oscuro; sobre zonas oscuras sigue ahumado con texto claro.
- El software original siempre está. Mantén ↩ cinco segundos para ir a él (o a Rockbox) y otros cinco para volver.
- El primer arranque abre un recorrido corto: idioma, controles, Centro de control y cómo cargar música.
- Vídeos con reproductor propio (Apps → Vídeos): MP4 y los formatos que decodifica el Y1, desde la carpeta `Videos/` de la tarjeta. Recuerda dónde te quedaste. ⏮ ⏭ saltan 10 s, la rueda cambia el volumen. Corre en un proceso aparte: un archivo dañado no tumba el launcher.
- Inglés y español.

## Controles

El Y1 tiene una rueda, el botón central, ↩ (atrás), ⏮, ⏭ y ⏯. La pulsación corta actúa al soltar; la mantenida empieza a los 0,4 s.

| Botón | Pulsar | Mantener |
| --- | --- | --- |
| Rueda | Recorre las listas. En Now Playing, cambia el volumen. | |
| Centro | Elige. Despierta la pantalla si está apagada. | Soltar pasados 0,4 s: opciones de la pantalla (menú ⋯). 2 s: apaga la pantalla y la música sigue. 5 s: apaga el Y1. |
| ↩ | Vuelve una pantalla atrás. | Va directo a Home. 5 s: pasa al software original (o a Rockbox); mantenlo 5 s allí para volver. |
| ⏮ ⏭ | Canción anterior o siguiente. En listas ordenadas por nombre, salta a la letra anterior o siguiente. | Retrocede o avanza de 5 en 5 s. |
| ⏯ | Reproduce o pausa. | Abre Now Playing; vuelve a mantenerlo para regresar adonde estabas. |
| Volumen | Cambia el volumen, también con la pantalla apagada. | |

Gestos y pantallas:

- Para abrir el Centro de control, gira la rueda tres muescas hacia arriba en la primera fila de cualquier lista.
- En Now Playing, el centro muestra Me gusta, Aleatorio, Letra y Repetir. La rueda elige, el centro aplica y ↩ cierra la fila.
- En el Centro de control, la rueda pasa de un botón a otro y el centro actúa. Brillo y Sonido abren una hoja que se ajusta con la rueda.
- Bloquear botones, en el menú ⋯, hace que ningún botón responda hasta que mantienes ↩. Mantener el centro sigue apagando la pantalla.
- Con la pantalla apagada siguen funcionando ⏮ ⏭ ⏯ y el volumen.

## Tus propios fondos

1. Conecta el Y1 al ordenador y abre su tarjeta.
2. Crea la carpeta `Liquid/Wallpapers` (puede que ya exista).
3. Copia ahí tus imágenes en PNG o JPG. Sirve cualquier tamaño: Liquid las recorta a 4:3 desde el centro y las escala a la pantalla de 480 × 360.
4. En el Y1, ve a Ajustes → Pantalla → Fondo. Tus imágenes salen al final de la lista, con el nombre del archivo y una vista previa. Pulsa el centro para usar una.

El vidrio y el texto se adaptan solos a cada imagen. Para quitar un fondo, borra su archivo.

## Compilar

Para compilar no hace falta el historial: `git clone --depth 1 https://github.com/Lamdevelopper/liquid-innioasis` baja solo la última versión.

Hace falta JDK 17 y el SDK de Android.

```sh
cd firmware/android
./gradlew assembleDebug
```

El APK queda en `firmware/android/app/build/outputs/apk/debug/`. Los fondos salen de `fotos/fondos-ia/`; otros dos (Liquid y Liquid claro) se dibujan por código.

`firmware/rom/` construye el ROM que instala Updater CE (`liquid-y1_<versión>.zip`): mete el APK en la imagen del sistema del software original o de Better-Y. GitHub Actions lo ejecuta al subir una etiqueta `v*`. Los detalles están en [firmware/rom/README.md](firmware/rom/README.md).

## Cómo funciona

```mermaid
flowchart TD
    A["Android 4.2"] --> I{"Inicio"}
    I -->|por defecto| L["LiquidActivity<br/>dibuja cada pantalla"]
    I -->|"↩ mantenido 5 s"| S["Software original<br/>Better-Y · Rockbox"]
    B["Rueda y botones"] --> K["KeyRouter<br/>códigos físicos"] --> L
    L --> M["Motor de audio<br/>EQ de 64 bits"] --> H["Auriculares"]
    S -. "pantalla de serie abierta" .-> G["Atajo<br/>mira cada 0,5 s"] -.-> L
```

- Inicio es la pantalla de inicio que abre Android. No dibuja nada: abre Liquid o el launcher al que cambiaste.
- LiquidActivity dibuja cada pantalla a mano, a 480 × 360.
- KeyRouter lee los botones por su código físico, porque cada launcher carga un mapa de teclas distinto.
- Atajo te devuelve a Liquid cuando una pantalla de serie (la radio, por ejemplo) te deja en el launcher original.

## Pendientes, con la comunidad

Cualquier ayuda es bienvenida. Abre un issue para contar qué estás probando.

- [x] Launcher, Centro de control, Now Playing y motor de audio probados en un Y1 con Better-Y
- [x] Construcción del `rom.zip` para Updater CE (GitHub Actions), sobre el software original 3.1.2 y sobre Better-Y
- [ ] Flashear un `rom.zip` y confirmar que el Y1 arranca directo en Liquid, sin selector de inicio
- [ ] Probar sobre el software original 3.1.2: pantallas de serie (radio, fotos, vídeos, calendario), root para la vuelta con ↩ 5 s, Rockbox
- [ ] Probar en un Y1 tipo B
- [ ] Permiso de Leska1337 para publicar el ROM basado en Better-Y
- [ ] Primera versión firmada (etiqueta `v*`) y la página de primeros pasos en GitHub Pages
- [ ] Aparecer en Updater CE: un pull request al [catálogo comunitario](https://github.com/y1-community/innioasis-updater/blob/main/slidia_manifest.xml) (entradas en [`firmware/rom/catalogo.xml`](firmware/rom/catalogo.xml))
- [ ] Códigos de botones y tacto de la rueda en más unidades del Y1
- [ ] Más idiomas además de inglés y español (los textos están en `ui/L.java`)

## Créditos

- [Better-Y](https://github.com/Leska1337/better-Y), de Leska1337, y [Rockbox para el Y1](https://github.com/rockbox-y1/rockbox), con los que convive Liquid.
- [y1-community](https://github.com/y1-community), por Updater CE y el archivo del software original.
- [Inter](https://github.com/rsms/inter), con la SIL Open Font License 1.1.
- Los fondos Nácar y Ónix se generaron con IA para este proyecto.

## Licencia

El código está bajo la [licencia MIT](LICENSE). La tipografía Inter conserva su propia licencia, en `fotos/componentes/tipografia/`.

Liquid Y1 es un proyecto independiente, sin relación con Apple Inc. ni con Innioasis, que no lo patrocinan ni lo respaldan. Apple, iPod e iOS son marcas de Apple Inc. «Liquid Glass» es el nombre del lenguaje de diseño de Apple; este proyecto se inspira en él y no contiene código, tipografías, iconos ni imágenes de Apple.

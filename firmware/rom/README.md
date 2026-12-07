# ROM para el Actualizador (Updater CE)

Liquid Y1 se instala desde el Actualizador como cualquier firmware de la comunidad: el usuario lo elige en la lista, el Actualizador descarga el zip de la release y lo flashea. Es una instalación limpia y, al encender, el Y1 arranca en Liquid con el recorrido de bienvenida.

## Dos versiones

| Entrada del catálogo | Base | Archivos de la release | Y1 |
| --- | --- | --- | --- |
| Liquid Y1 | software original 3.1.2 (`y1-community/y1-stock-rom`) | `liquid-y1_<v>.zip` | tipo A |
| Liquid Y1 (Better-Y) | Better-Y v1.2.1 (`Leska1337/better-Y`) | `liquid-y1-better-y_<v>.zip`, `liquid-y1-better-y_<v>_type_b.zip` | tipo A y tipo B |

Las dos llevan el mismo APK, hecho para el Android 4.2 del Y1 (solo se ha probado sobre Better-Y; ver «Pendiente de confirmar»). La versión original no depende de nadie y la comunidad ya publica ese ROM. La de Better-Y trae Rockbox y cubre el tipo B, para el que no hay 3.1.2. Sus ROM solo se adjuntan a la release cuando la variable del repositorio `LIQUID_PUBLICAR_BETTERY` vale `true`; mientras, quedan como artefacto de cada ejecución para probarlos.

## Cómo encuentra el Actualizador un firmware

- Lee el catálogo `slidia_manifest.xml` de [y1-community/innioasis-updater](https://github.com/y1-community/innioasis-updater/blob/main/slidia_manifest.xml): una línea `<package>` por firmware y modelo.
- De cada entrada toma el repositorio (`repo`) y descarga de su release más reciente el archivo que nombra `package_name_y1` (tipo A) o `package_name_y1_type_b` (tipo B). Así dos entradas comparten una release.
- `package_name_*` acepta comodines (`fnmatch` en `catalog.py` de updater-ce-neo). Los nombres llevan la versión porque el Actualizador guarda lo que extrae en `.<nombre>_extracted` y lo reutiliza si encuentra un zip con el mismo nombre: con un `rom.zip` fijo, una versión nueva podría flashear las imágenes viejas.
- El zip es un ROM de MediaTek: el scatter (`MT6572_Android_scatter.txt`) y las imágenes que lista (`system.img`, `userdata.img`, `boot.img`…).
- `do_not_keep_data="true"` lo instala borrando ajustes y apps; `post_install` abre una página al terminar.

## Qué hace cada archivo

| Archivo | Para qué |
| --- | --- |
| `construir_rom.sh` | Mete `LiquidY1.apk` en `/system/app` de `system.img` con `debugfs` (sin montar la imagen) y vuelve a empaquetar el ROM base. Además: pasa `system`, `userdata` y `cache` de sparse a ext4, comprueba las tres con `e2fsck`, exige que estén todas las imágenes del scatter, añade `fw_package.ini` y `updater.png`, y comprime con Deflate al máximo. Solo Linux. |
| `../../.github/workflows/rom.yml` | Al subir una etiqueta `v*`: compila el APK de release, descarga las dos bases, construye los tres ROM y los publica en la release. |
| `catalogo.xml` | Las dos líneas `<package>` que hay que proponer al catálogo comunitario. |
| `updater.png` | Icono de 128 px para el Actualizador. |
| `../../docs/instalar/` | Página de primeros pasos (`post_install`), en inglés por defecto y con español. |

## Publicar una versión

1. Una vez: crea la clave de firma y guárdala en los secretos del repositorio (`LIQUID_KEYSTORE_B64`, `LIQUID_KEYSTORE_PASSWORD`, `LIQUID_KEY_ALIAS`, `LIQUID_KEY_PASSWORD`). Sin ella, el workflow se niega a publicar una release: con la clave de depuración de cada runner, las actualizaciones posteriores no podrían reemplazar el APK. El `versionCode` lo pone el workflow (100 + número de ejecución) y el `versionName` sale de la etiqueta.
2. Una vez: activa GitHub Pages desde la carpeta `docs/` de `main`, para que exista `https://lamdevelopper.github.io/liquid-innioasis/instalar/`.
3. Sube la etiqueta: `git tag v0.2.0 && git push origin v0.2.0`. El workflow publica la release.
4. Una vez: propone la entrada «Liquid Y1» de `catalogo.xml` con un pull request a `y1-community/innioasis-updater`. La de Better-Y, cuando Leska1337 dé permiso: entonces pon `LIQUID_PUBLICAR_BETTERY` en `true` (Settings → Secrets and variables → Actions → Variables), publica otra etiqueta y propón la segunda entrada.

Para probar sin publicar, lanza el workflow a mano desde Actions: deja los tres ROM como artefacto.

## Pendiente de confirmar

- **Inicio sin selector.** El filtro HOME de `.Inicio` lleva `android:priority="1"`. En Android 4.2, con Liquid en `/system/app`, el sistema debería elegirlo sin preguntar. Hay que comprobarlo flasheando un Y1 con el `rom.zip` resultante.
- **Software original 3.1.2.** Liquid se probó sobre Better-Y. En la 3.1.2 falta comprobar que abran las pantallas de serie (radio, fotos, vídeos, calendario), si hay `su` (Atajo lo usa para volver con ↩ 5 s desde el launcher de serie) y si trae Rockbox.
- **Better-Y.** Hace falta permiso de Leska1337 para redistribuirlo.
- **Tipo B.** `rom_better-y_type_b.zip` sale del `rom_type_b.zip` de Better-Y; falta probarlo en un Y1 tipo B.

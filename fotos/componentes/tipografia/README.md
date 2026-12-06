# Tipografía Liquid Glass

Este tema usa `Inter-Medium.ttf` como sustituto tipográfico moderno cercano a San Francisco. Es una fuente estática de código abierto, legible a 480 × 360 y con cobertura para español. `Inter-SemiBold.ttf` queda como alternativa para títulos si una prueba visual demuestra que conviene aumentar el énfasis. El motor de temas carga una sola cara por tema, así que el archivo elegido se aplica globalmente.

## Cifras tabulares (Inter LG)

El tema distribuye `InterLG-Medium.ttf`: Inter Medium con la función `tnum` congelada en el `cmap`, para que `9:59 → 10:00` y los números de pista no cambien de ancho. El firmware no activa funciones OpenType. Por la OFL, la fuente modificada lleva otro nombre (`Inter LG`). Para regenerarla:

```powershell
pip install opentype-feature-freezer
```
```powershell
python -c "import sys; from opentype_feature_freezer.cli import main; sys.argv=['pyftfeatfreeze','-f','tnum','-S','-U','LG','Inter-Medium.ttf','InterLG-Medium.ttf']; main()"
```

`crear_temas.py` comprueba que los diez dígitos midan lo mismo.

## Integración

Los archivos viven junto a `config.json`, dentro de la carpeta del tema:

```text
LiquidGlass/
├── config.json
├── Inter-Medium.ttf
├── LICENSE.txt
├── escritorio.png
├── global.png
└── …
```

En la raíz de `config.json`:

```json
{
  "fontFamily": "InterLG-Medium.ttf"
}
```

`fontFamily` no es el nombre de la familia tipográfica. Es el nombre o ruta relativa del archivo dentro de la carpeta del tema. Debe coincidir exactamente con el archivo, incluido el uso de mayúsculas. Se distribuye `LICENSE.txt` junto al tema porque Inter usa SIL Open Font License 1.1 y esa licencia debe acompañar a la fuente.

## Cómo lo integró Minecraft

Las cinco variantes publicadas el 22 de noviembre de 2026 declaran la misma clave y el mismo nombre de archivo:

| Variante | `fontFamily` | `fontScale` | Archivo |
| --- | --- | --- | --- |
| `Minecraft` | `minecraft.ttf` | Ausente | `minecraft.ttf` |
| `Minecraft_Black` | `minecraft.ttf` | Ausente | `minecraft.ttf` |
| `Minecraft_Classic` | `minecraft.ttf` | Ausente | `minecraft.ttf` |
| `Minecraft_snow_dark` | `minecraft.ttf` | Ausente | `minecraft.ttf` |
| `Minecraft_v2.0_lunen` | `minecraft.ttf` | Ausente | `minecraft.ttf` |

Los cinco binarios son idénticos. Tienen 21 808 bytes y SHA-256 `0978efb8361f1c756d8bad6d00989240c826b10d4bb588881f8cc0d4624f93fc`. Sus metadatos identifican la cara como `Minecraft Rus Regular`, versión 1.1, copyright de Bogdan Software, peso 400, 273 glifos y 272 puntos de código. El archivo no incorpora un campo de licencia utilizable. Por eso no se copia ni se redistribuye con Liquid Glass.

La integración de Minecraft confirma el mecanismo práctico: colocar un TTF en la carpeta del tema, escribir su nombre en `fontFamily` y omitir una escala de fuente. No confirma que esa misma fuente se dibuje en todos los firmwares o en todas las pantallas.

## Inter verificada

Los dos TTF locales son los archivos estáticos oficiales del archivo `Inter-4.1.zip`:

| Archivo | Versión | Peso | Glifos | Cobertura | SHA-256 |
| --- | --- | --- | --- | --- | --- |
| `Inter-Medium.ttf` | 4.001; git `9221beed3` | 500 | 2 937 | 2 852 puntos de código | `97ad806f526e41546d46365bb3a393145f75b7b1568913db74549ad8b8dba872` |
| `Inter-SemiBold.ttf` | 4.001; git `9221beed3` | 600 | 2 937 | 2 852 puntos de código | `78a843fade9d4612a5567302fb595b56976eb5fcebf4fea5a5912d638bafcde3` |

Las dos caras cubren `ÁÉÍÓÚÑáéíóúñ¿¡`. Son fuentes estáticas, no variables. `LICENSE.txt` coincide byte por byte con la licencia de Inter 4.1 y confirma SIL OFL 1.1.

Inter incluye las funciones tipográficas `tnum`, `case`, `frac`, `zero` y varias alternativas estilísticas. El motor del tema no expone un ajuste de funciones OpenType ni una clave para activarlas, por lo que no conviene depender de `tnum` para alinear tiempos o números de canción.

## Límites de layout

Las métricas de Inter y Minecraft son distintas. Con un tamaño nominal de 16 px, sin espaciado añadido y sin las particularidades del motor:

| Texto | Minecraft | Inter Medium |
| --- | ---: | ---: |
| `Now playing` | 110.0 px | 95.1 px |
| `Last Train Through the Blue Valley` | 334.0 px | 263.1 px |
| `Harbor Lights` | 136.0 px | 103.9 px |
| `20:34` | 52.0 px | 45.6 px |

Inter ocupa menos ancho horizontal, lo que ayuda con títulos largos. Su caja vertical es mayor: a 16 px declara aproximadamente 15.5 px de ascenso y 3.9 px de descenso, frente a 14.0 px y 2.0 px en Minecraft. Las filas con altura rígida necesitan revisarse para evitar recortes o un ritmo vertical demasiado ajustado.

El avance de los dígitos de Inter no es uniforme por defecto. Los tiempos y números de pista pueden cambiar de ancho mientras avanzan o al pasar de una cifra a dos. La prueba física debe incluir `9:59 → 10:00`, listas con pistas de dos y tres cifras, títulos largos y el nombre `Now playing`.

## `fontScale`

`Cupertino/config.json` contiene `"fontScale": 1.0`, pero su valor es 1.0 y no hay evidencia de que se lea en el cargador revisado. La referencia de claves del firmware no menciona `fontScale`, y `ThemeManager.getThemeFont()` solo consulta `fontFamily`. Tampoco Minecraft lo declara en ninguna de sus cinco variantes.

Trata `fontScale` como una clave sin soporte universal. Añadirla al tema puede no producir efecto y transmite una falsa sensación de control. Cualquier escala necesaria debe alcanzarse probando Medium o SemiBold en el firmware objetivo. La referencia de Better-Y habla de fuentes anchas y ajusta el ancho de algunas columnas, pero no publica una clave de escala configurable.

## Qué está verificado

| Comprobación | Estado |
| --- | --- |
| Los cinco configs de Minecraft apuntan a `minecraft.ttf` | Verificado en el repositorio publicado |
| Los cinco archivos Minecraft son idénticos | Verificado por SHA-256 y tabla `name` |
| Los dos TTF de Inter son de la versión oficial 4.1 | Verificado contra `Inter-4.1.zip` |
| Inter carga mediante `fontFamily` en Solar | Verificado en código fuente, con `Typeface.createFromFile()` |
| Inter se dibuja en el Y1 del usuario | No probado físicamente |
| Todas las pantallas aplican la fuente | No probado físicamente |
| `fontScale` ajusta el texto en stock o Better-Y | No comprobado físicamente y sin respaldo en el cargador revisado |

El código fuente de Solar carga la ruta declarada y cae a `Typeface.DEFAULT` si el archivo falta o no se puede abrir. La compatibilidad visual del firmware Original 3.1.x y Better-Y requiere una prueba en el dispositivo.

## Prueba necesaria en el Y1

1. Copiar la fuente y su licencia dentro de la carpeta del tema. No usar subcarpetas para la fuente.
2. Aplicar el tema y reiniciar el reproductor si la fuente no aparece inmediatamente.
3. Revisar Home, artistas, álbumes, canciones, Now Playing, Lyrics, Settings, Bluetooth, diálogos y USB.
4. Comprobar `Now playing`, `Álbum`, `Música`, `Corazón`, `20:34`, `9:59` y `10:00`.
5. Revisar portadas, barras de progreso, flechas y filas con valores alineados a la derecha por recortes o desplazamientos.
6. Abrir Lyrics con pistas de título y artista largos, incluida una línea de letra que roce el ancho disponible.
7. Probar una salida a la pantalla de inicio o al menú durante la reproducción para detectar fallos de recarga de la fuente.
8. Comparar Medium y SemiBold en los mismos estados. Elegir una sola cara y conservar la otra como alternativa documentada.

Una prueba válida exige observar la fuente en el panel del Y1. Un resultado correcto en el previsualizador, en Windows o en una captura generada no demuestra que el firmware la haya cargado.

## Fuente elegida

`Inter-Medium.ttf` se mantiene como la elección principal. No hay evidencia de que otra familia libre sea claramente mejor para estas condiciones. Cambiar a otra fuente requeriría comparar métricas, legibilidad a 480 × 360, cobertura latina y licencia de redistribución antes de modificar el tema. SF Pro no es redistribuible como archivo del tema fuera de las condiciones de la licencia de Apple.

## Referencias

- [Minecraft en Innioasis Themes](https://themes.innioasis.app/Minecraft/)
- [Recursos publicados de Minecraft](https://github.com/y1-community/InnioasisY1Themes/tree/main/Minecraft)
- [Cargador de fuentes de Solar](https://github.com/thesolarproject/solar/blob/main/app/src/main/java/com/solar/launcher/theme/ThemeManager.java#L2529-L2548)
- [Puente de fuentes de Solar](https://github.com/thesolarproject/solar/blob/main/app/src/main/java/com/solar/launcher/theme/SystemFontBridge.java#L84-L90)
- [Claves de temas del Y1](https://github.com/y1-community/Innioasis-Updater/blob/main/skills/theme-authoring/reference/y1-stock-themes.md)
- [Inter 4.1](https://github.com/rsms/inter/releases/tag/v4.1)
- [Licencia de las fuentes de Apple](https://developer.apple.com/fonts/)

# 017 — Iconos con el lenguaje de iOS 26 (tema y firmware)

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: HIGH (petición del usuario: «los iconos están mid», «iconos más iOS»)
- **Category**: Craft / Cohesion
- **Estimated scope**: módulo Python nuevo + cambios en `liquid_glass.py` y `crear_temas.py` + 1 clase Java + Gradle; ~400 líneas y 17 iconos dibujados

## Problem

Comparados con la referencia del usuario (rejilla de iconos de iOS 18 frente a iOS 26), los iconos actuales del tema (`dist/LiquidGlass*/main_*.png`, generados por `liquid_glass.py`) se ven pobres por cuatro motivos verificados:

1. **Todos del mismo color.** El tema llama a `home_icon(name, palette)` con la paleta del fondo (`crear_temas.py:533`: `palette = lg.wallpaper_palette(wallpaper)`), así que todas las baldosas salen en el mismo pizarra desaturado (modo «tintado»). En iOS cada app tiene su color y se reconoce por él. La paleta de color ya existe y no se usa:
   ```python
   # liquid_glass.py:276 — existe, sin uso en el tema
   TILE_COLORS = {"nowPlaying": SYSTEM_DARK["pink"], "music": SYSTEM_DARK["red"], ...}
   ```
   ```python
   # liquid_glass.py:675-684 — actual
   def home_icon(name: str, palette: dict | None = None) -> Image.Image:
       ...
           color = palette["accent"] if name == "nowPlaying" else palette["tile"]
       ...
           color, ink = TILE_COLORS[name], None
       canvas, (x0, y0) = color_tile(color)
       glyph = glass_glyph(draw_glyph(name, 72), color, ink)
   ```
2. **Forma de cojín y contorno blanco completo.** `color_tile` dibuja un filo especular y un reflejo interior que recorren todo el borde; a tamaño real se lee como un contorno blanco que abomba los lados.
3. **Glifos planos y pequeños.** Un único color gris-blanco, peso uniforme y 72 px en una baldosa de 128 (56 %). En iOS 26 el primer plano son **formas rellenas que se solapan, en capas con distinta opacidad**, con bordes nítidos.
4. **El firmware no usa estas baldosas**: dibuja sus «baldosas» como un panel de vidrio genérico con un icono de trazo (`ListScreen.drawTile`: `Look.drawPanel` + `Icons.draw`).

### Lo que dice Apple (HIG «App icons», leído el 22-11-2026)

- Icono = **una capa de fondo + una o más capas de primer plano**. En iOS, el sistema añade los efectos de Liquid Glass: brillos especulares, refracción, translucidez y sombras. **En el Y1 no hay sistema que los ponga, así que hay que hornearlos**, con moderación.
- Fondo: **color sólido o degradado suave** que destaque el primer plano.
- Primer plano: **formas rellenas que se solapan**, con **opacidad variable** entre capas para dar profundidad; **bordes nítidos** (nada de bordes difuminados).
- Simplicidad: un concepto y pocas formas. **Evitar líneas muy finas y esquinas agudas** (se pierden en tamaños pequeños). Sin texto, sin fotos, sin copiar componentes de interfaz.
- Contenido principal **centrado**. Lienzo de **1024 × 1024 px**, cuadrado; la máscara de esquinas continuas la pone el sistema.
- Apariencias: **predeterminada, oscura, transparente y tintada**, con **los mismos rasgos** en todas (sin cambiar elementos de una a otra).
- Principios de diseño (HIG): propósito, agencia, responsabilidad, familiaridad, flexibilidad, simplicidad, oficio y alegría. «Oficio: cuida cada detalle.»

**Marcas**: no se copian iconos de Apple (Música, Fotos, Ajustes…) ni su forma exacta registrada. Conceptos propios, mismo lenguaje.

## Target

### 1. Arte en capas, por icono (lienzo 1024 × 1024)

Cada icono es un SVG con **fondo** + **2 o 3 capas de primer plano**, cada una con su opacidad. Ancho mínimo de cualquier trazo o hueco: **72 px de 1024** (7 %), para que sobreviva a 36 px. El conjunto del primer plano ocupa **58–62 %** del lado, centrado ópticamente.

| Slot (tema) | Color de fondo (`SYSTEM_DARK`) | Concepto propio del primer plano (capas y opacidades) |
| --- | --- | --- |
| nowPlaying | pink | 5 barras de onda redondeadas: las 3 centrales al 100 %, las 2 exteriores al 60 % |
| music | red | dos corcheas unidas: la delantera 100 %, la trasera 65 % |
| shuffleQuick | teal | dos flechas que se cruzan, gruesas: una 100 %, otra 70 % |
| audiobooks | orange | libro abierto: página izquierda 100 %, derecha 75 %, auricular pequeño 100 % |
| fm | purple | cuerpo de radio 100 % con dial circular hueco; antena 70 % |
| video | indigo (no negro: el HIG lo desaconseja) | pantalla redondeada 75 % con triángulo de reproducción 100 % |
| photos | yellow (glifo oscuro del mismo tono, ver `glyph_ink`) | dos colinas solapadas 100 % / 60 % y un sol 100 % |
| bluetooth | blue | runa gruesa en dos mitades 100 % / 80 % |
| settings | gray | engranaje de 8 dientes 80 % con anillo interior 100 % |
| calendar | red | hoja de calendario blanca 100 % con banda superior 70 % y rejilla de 6 puntos (sin números: el HIG desaconseja texto) |
| calculator | gray2 | teclado 3 × 3 de teclas redondeadas 90 % con una tecla de acento naranja 100 % |
| ebook | brown | libro cerrado 100 % con cinta marcapáginas 70 % |
| fileManager | cyan | carpeta: solapa trasera 70 %, frente 100 % |
| Firmware: Tu música | indigo | tres barras de estadística 100 / 80 / 60 % |
| Firmware: Cronómetro | orange | esfera 100 % con aguja y botón 70 % |
| Firmware: Radio, Podcasts y libros, Ajustes | los mismos que fm, audiobooks y settings | — |

### 2. Fondo y efectos horneados (porque el Y1 no tiene sistema que los ponga)

- **Fondo** (apariencia predeterminada): degradado vertical `arriba = color mezclado con blanco al 18 %`, `abajo = color mezclado con negro al 8 %`, y un brillo amplio muy suave arriba a la izquierda (blanco 10 %, gaussiano del 45 % del lado).
- **Especular**: solo en el **canto superior**, con su máximo arriba a la izquierda (luz de arriba, como Icon Composer). Una línea de 1/128 del lado, blanco al 70 % en el centro superior, que cae a 0 a mitad de los lados. **Se elimina el contorno blanco completo**.
- **Canto inferior**: contraluz de 1/128 del lado con negro al 12 %.
- **Capas de primer plano** (vidrio esmerilado): degradado vertical blanco 96 % → 82 %; filo superior de 1/128 del lado blanco 100 % donde el borde mira hacia arriba; filo inferior teñido con el color del fondo al 35 %; sombra corta bajo cada capa, desplazada 2 % del lado y desenfocada 2,5 %, color del fondo al 60 % de oscuridad y 25 % de opacidad. Bordes de capa nítidos.
- **Sombra exterior** del icono: desplazada 2 % del lado, desenfoque 4 %, negro 28 %.
- **Forma**: superelipse de exponente 5 sobre el lado completo (máscara continua), con supermuestreo ×4. Comprueba que no abomba superponiendo la plantilla de iconos de Apple Design Resources (descárgala tú; no se redistribuye).

### 3. Apariencias (las mismas formas en todas)

- **Predeterminada** (la nueva por defecto): fondo de color por app (tabla).
- **Oscura**: fondo `#1C1C1E` → `#2C2C2E`; primer plano en el color de la app (con su degradado), en lugar de blanco.
- **Tintada** (la actual): fondo con el tono del fondo de pantalla (`wallpaper_palette`), primer plano claro del mismo tono.
- **Transparente**: fondo de vidrio blanco al 18 % sobre lo que haya detrás (se compone en tiempo de dibujo en el firmware; en el tema, sobre el `escritorio.png` correspondiente) y primer plano blanco 92 %.

### 4. Tamaños de salida (siempre 1:1, nunca escalados al dibujar)

- Tema: lo actual (`PREVIEW_BOX` 150 × 166, `PLATE` 128).
- Firmware: **36, 52, 64, 104 y 112 px** por apariencia, en `assets/baldosas/<apariencia>/<nombre>_<tamaño>.png`.
- Reducción desde 1024 con LANCZOS. Revisa a mano cada icono a 36 px: si algún detalle se pierde, se simplifica el arte, no se afila.

## Repo conventions to follow

- Pipeline de iconos: `fotos/componentes/iconos-runtime/` (`limpiar_entrada.py` y `generar.py`) y el material en `liquid_glass.py` (`color_tile`, `glass_glyph`, `specular_rim`, `soft_shadow`, `squircle_mask`, `SS = 4`). Reutiliza esas funciones; ajústalas en lugar de duplicarlas.
- Errores ya vividos (`APRENDIZAJES.md`): no ignores `fill-rule="evenodd"` al rasterizar SVG; los PNG llevan **hash de contenido en el nombre** (`fingerprint_assets`) porque el firmware de serie cachea por nombre; nada de `.9.png`.
- Assets del firmware: `firmware/android/app/build.gradle`, tarea `copyLiquidAssets` (ya copia fondos y fuentes desde `fotos/`).

## Steps

1. Crea `fotos/componentes/iconos-ios/` con un SVG por icono (1024 × 1024) siguiendo la tabla. Cada capa es un `<g data-capa="fondo|1|2|3" opacity="…">` con formas **rellenas** y bordes nítidos. Añade un `README.md` corto con la tabla.
2. En `liquid_glass.py`:
   - `color_tile`: implementa el fondo, el especular solo arriba, el contraluz inferior y la sombra del punto 2 del Target; quita el contorno completo y el `inner_line` alrededor.
   - Nueva `layered_glyph(svg_path, color, appearance, side)`: rasteriza cada capa (respetando `fill-rule`), aplica el vidrio esmerilado del punto 2 por capa y las compone con sus opacidades.
   - `home_icon(name, palette=None, appearance="predeterminada")`: usa los SVG nuevos; con `"tintada"` se comporta como hoy (paleta del fondo).
3. `crear_temas.py`: opción `--iconos {predeterminada,oscura,tintada,transparente}` (por defecto **predeterminada**) y que la llamada de la línea 533 solo pase `palette` cuando sea `tintada`.
4. Nuevo `fotos/componentes/iconos-ios/exportar_firmware.py`: genera los PNG del punto 4 en `fotos/componentes/iconos-ios/salida/<apariencia>/<nombre>_<tamaño>.png`.
5. `firmware/android/app/build.gradle`: en `copyLiquidAssets`, copia `fotos/componentes/iconos-ios/salida/**` a `baldosas/` dentro de los assets generados.
6. Nueva `firmware/android/app/src/main/java/app/liquidy1/ui/Tiles.java`: `draw(Canvas c, String name, float x, float y, int size)` que carga `baldosas/<apariencia>/<nombre>_<size>.png` (caché en memoria, `inScaled = false`) y la dibuja 1:1. Si falta, cae al dibujo actual (`Look.drawPanel` + `Icons.draw`). La apariencia sale de `Prefs.str("iconos", "predeterminada")`; para «transparente», dibuja un panel de vidrio claro y encima el primer plano.
7. Usa `Tiles` en `ListScreen.drawTile` (vistas previas de Home y Ajustes, 112 px) y en el carrusel de Extras (plan 015: 36 y 104 px). Los iconos de **filas** (18 px, de trazo, como los símbolos de iOS en las listas) **se quedan como están**.
8. Ajustes → Pantalla → «Iconos»: recorre las cuatro apariencias (valor en la vista previa).
9. Regenera: `python fotos/componentes/iconos-ios/exportar_firmware.py` y `python crear_temas.py --check` seguido de `python crear_temas.py`.

## Boundaries

- No copies iconos, glifos ni nombres de Apple; conceptos propios de la tabla.
- No cambies los iconos de trazo de las filas ni los botones del Centro de control (son controles, no apps).
- No cambies nombres de slots del tema ni la estructura de `config.json`.
- No pongas texto ni números dentro de los iconos.
- Sin dependencias nuevas fuera de las ya instaladas (Pillow, numpy, OpenCV, svgpathtools).
- Si una función citada no coincide, PARA e informa.

## Verification

- **Mechanical**: `python crear_temas.py --check` sin errores; `python crear_temas.py` genera las cuatro variantes; en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` compila sin `id="NewApi"`, y el APK contiene `assets/baldosas/predeterminada/music_104.png` (`unzip -l app\build\outputs\apk\debug\app-debug.apk | Select-String baldosas`).
- **Hoja de contacto**: genera una imagen con los 17 iconos en las cuatro apariencias, a 128 px y a 36 px, y compárala con la referencia del usuario (iOS 26): colores propios por app, especular solo arriba, sin contorno, primer plano con profundidad en capas.
- **En el Y1**: copia el tema `dist/LiquidGlassMarea` a `D:\Themes\` (antes compara su `theme_info.title`, como dice `CLAUDE.md`) y aplica el tema; instala el APK y abre Home de Liquid y Extras.
- **Feel check**:
  - A un brazo de distancia, cada icono se reconoce por color y forma sin leer el nombre.
  - A 36 px no se pierde ningún detalle ni aparecen dientes de sierra.
  - Las cuatro apariencias conservan las mismas formas.
  - Contraste glifo/fondo ≥ 3:1 (gráficos) en todas, incluido amarillo con glifo oscuro.
- **Done when**: los iconos, puestos junto a la referencia de iOS 26, pertenecen a la misma familia sin copiar ninguno.

## Estado 23-11-2026

Hecho (sin probar en el Y1):
- Pasos 1–6 y 8: 15 SVG en capas en `fotos/componentes/iconos-ios/` (+ `README.md`); en `liquid_glass.py`, `tile_face` (fondo, especular solo arriba, contraluz, sin contorno), `drop_shadow`, `color_tile` reescrita sobre ellos, `layered_glyph`, `ios_icon`/`ios_icon_full` (1024 → LANCZOS, en caché) y `home_icon(name, palette, appearance)`; Vídeos pasa a indigo y se añaden `tuMusica` y `cronometro`. `crear_temas.py --iconos` (por defecto predeterminada; la paleta del fondo solo con tintada). `exportar_firmware.py` (la sombra va horneada en un margen de `round(tamaño · 0,08)`; tintada sale por fondo en `salida/tintada-<fondo>/`; transparente solo lleva el primer plano). `build.gradle` copia `salida/**` a `baldosas/`. Nueva `ui/Tiles.java` (mapa icono de trazo → baldosa, caché, `inScaled = false`, 1:1, vuelta al vidrio + trazo si falta). Ajustes → Pantalla → «Iconos» (clave `iconos`).
- Paso 7: `ListScreen.drawTile` usa `Tiles` (112 px). El carrusel de Extras (plan 015) queda para quien haga 015 (`Tiles.draw(c, icon, x, y, 36|104)`).
- `assembleDebug` compila.

Paso 9 hecho: `exportar_firmware.py` terminó (525 PNG en 7 carpetas) y el APK los lleva (`assets/baldosas/predeterminada/music_104.png` comprobado); `python crear_temas.py --check` y `python crear_temas.py` regeneraron las cuatro variantes en `dist/` con la apariencia predeterminada.

Pendiente:
- Revisar la hoja de contacto (128 y 36 px, cuatro apariencias) a mano: el arte es una primera versión y puede necesitar ajustes (sobre todo calendario, audiolibros y cronómetro a 36 px). Medir contraste glifo/fondo ≥ 3:1 (amarillo con glifo oscuro).
- `lintDebug` sin `NewApi` y `unzip -l app-debug.apk | Select-String baldosas` tras exportar.
- `settings_tile` hereda la nueva `color_tile` (sin contorno): revisar los iconos de Ajustes del tema.
- En el Y1: tema Marea y Home/Extras del APK; las cuatro apariencias.

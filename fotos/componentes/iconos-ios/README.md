# Iconos en capas (estilo iOS 26)

Un SVG por icono, lienzo 1024 × 1024. Cada capa es un `<g data-capa="fondo|1|2|3" opacity="…">` con formas rellenas (`rect`, `circle`, `ellipse`, `path`; se respeta `fill-rule="evenodd"`). La capa `fondo` la pone la apariencia; `data-color="orange"` tiñe una capa con un color de sistema (tecla de acento de la calculadora). Trazo o hueco mínimo: 72 px; primer plano ≈ 58–62 % del lado.

| Icono | Fondo | Primer plano |
| --- | --- | --- |
| nowPlaying | pink | 5 barras: 3 centrales 100 %, exteriores 60 % |
| music | red | dos corcheas unidas: delantera 100 %, trasera 65 % |
| shuffleQuick | teal | dos flechas que se cruzan: 100 % / 70 % |
| audiobooks | orange | libro abierto (100 % / 75 %) y auricular 100 % |
| fm | purple | cuerpo de radio con dial hueco 100 %, antena 70 % |
| video | indigo | pantalla 75 %, triángulo 100 % |
| photos | yellow (glifo oscuro) | colinas 100 % / 60 % y sol 100 % |
| bluetooth | blue | runa en dos mitades 100 % / 80 % |
| settings | gray | engranaje de 8 dientes 80 %, anillo 100 % |
| calendar | red | hoja 100 % con banda 70 % y 6 puntos |
| calculator | gray2 | teclado 3 × 3 al 90 % con tecla naranja 100 % |
| ebook | brown | libro cerrado 100 %, cinta 70 % |
| fileManager | cyan | carpeta: solapa 70 %, frente 100 % |
| tuMusica (firmware) | indigo | tres barras 100 / 80 / 60 % |
| cronometro (firmware) | orange | esfera 100 %, aguja y botón 70 % |

- Primer plano estilo iOS 26 (23-11-2026): vidrio esmerilado (100 % → 70 % de arriba abajo, deja ver el color), canto de vidrio de 2/128 del lado (blanco arriba, 55 % abajo por contraluz) y sombra corta teñida al 34 %. La baldosa brilla también en el canto de abajo. Referencias en `referencias/ipodos26/`.
- Material: `liquid_glass.py` (`tile_face`, `layered_glyph`, `ios_icon`, `home_icon`).
- Tema: `python crear_temas.py --iconos {predeterminada,oscura,tintada,transparente}`.
- Firmware: `python fotos/componentes/iconos-ios/exportar_firmware.py` → `salida/<apariencia>/<nombre>_<tamaño>.png` (36, 52, 64, 104, 112; margen de sombra `round(tamaño · 0,08)`), que Gradle copia a `assets/baldosas/`.

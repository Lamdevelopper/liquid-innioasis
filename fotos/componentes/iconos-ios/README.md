# Baldosas de app

`salida/<apariencia>/<nombre>_<tamaño>.png`: las baldosas que dibuja el launcher (`Tiles.java`), ya horneadas en 36, 52, 64, 104 y 112 px con la sombra en un margen de `round(tamaño · 0,08)`. Gradle las copia a `assets/baldosas/`.

Los SVG en capas y el script que las genera (`exportar_firmware.py`, que usa `liquid_glass.py`) están en el repositorio del tema, [Lamdevelopper/liquid-y1](https://github.com/Lamdevelopper/liquid-y1). Para cambiar un icono, edítalo allí, vuelve a exportar y copia `salida/` aquí.

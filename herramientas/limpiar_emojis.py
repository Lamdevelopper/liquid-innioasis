"""Quita los emojis de los nombres de archivo de una carpeta.

Android 4.2 (el Y1) no puede abrir archivos cuyo nombre lleve caracteres de
4 bytes en UTF-8: los emojis. Al listar una carpeta con uno, Dalvik además
aborta la app entera. Este script los renombra a algo legible y seguro:

    GIVE GOD 3 DAYS ⚡️🗝️ [240p].mp4  ->  GIVE GOD 3 DAYS [240p].mp4

También quita el selector de variación (U+FE0F), los separadores invisibles
(ZWJ) y los tonos de piel, y deja un solo espacio donde había huecos. Si dos
archivos quedaran con el mismo nombre, añade « (2)», « (3)»…

Uso:
    python herramientas/limpiar_emojis.py <carpeta>              # solo muestra qué haría
    python herramientas/limpiar_emojis.py <carpeta> --aplicar    # renombra
    python herramientas/limpiar_emojis.py <carpeta> --aplicar --solo-videos

Pensado para la tarjeta del Y1 (por ejemplo E:\\Videos) o una carpeta local.
"""

from __future__ import annotations

import argparse
import re
import sys
import unicodedata
from pathlib import Path

# Rangos de emoji (Unicode 15) que Android 4.2 no puede representar.
EMOJI = re.compile(
    "["
    "\U0001F000-\U0001FAFF"   # pictogramas, caras, símbolos, comida…
    "\U0001F1E6-\U0001F1FF"   # banderas (pares regionales)
    "\u2190-\u21FF"           # flechas
    "\u2300-\u23FF"           # relojes, teclas
    "\u25A0-\u27BF"           # formas y símbolos varios
    "\u2900-\u297F"           # flechas suplementarias
    "\u2B00-\u2BFF"           # más símbolos
    "\u3030\u303D\u3297\u3299"
    "\uFE0E\uFE0F"            # selectores de variación
    "\u200D"                  # ZWJ
    "\u20E3"                  # tecla combinada
    "\U000E0020-\U000E007F"   # etiquetas (banderas de isla)
    "]"
)
# Tonos de piel: se quitan como modificadores que son, no como texto.
TONO = re.compile("[\U0001F3FB-\U0001F3FF]")
# Todo lo que no pueda ir en un nombre seguro para Android 4.2: fuera del BMP
# (4 bytes en UTF-8) o control.
NO_SEGURO = re.compile("[\U00010000-\U0010FFFF\u0000-\u001F\u007F]")

ESPACIOS = re.compile(r"\s+")

VIDEOS = {".mp4", ".m4v", ".3gp", ".3g2", ".mkv", ".webm", ".avi", ".mov", ".flv"}


def limpiar(nombre: str) -> str:
    """El nombre sin emojis ni invisibles, conservando la extensión."""
    p = Path(nombre)
    base, ext = p.stem, p.suffix
    base = EMOJI.sub(" ", base)
    base = TONO.sub("", base)
    base = NO_SEGURO.sub(" ", base)
    base = ESPACIOS.sub(" ", base).strip(" .")
    if not base:
        base = "archivo"
    return base + ext


def cambiar(archivo: Path) -> str:
    """El nombre limpio; si ya está limpio, el mismo."""
    return limpiar(archivo.name)


def main(argv: list[str] | None = None) -> int:
    # La consola de Windows usa cp1252 y no sabe imprimir emojis: se muestra el
    # nombre tal cual solo si se puede; si no, con su código. El renombrado no cambia.
    for flujo in (sys.stdout, sys.stderr):
        try:
            flujo.reconfigure(encoding="utf-8", errors="backslashreplace")
        except (AttributeError, ValueError):
            pass
    ap = argparse.ArgumentParser(description="Quita los emojis de los nombres de archivo.")
    ap.add_argument("carpeta", type=Path, help="carpeta a revisar (por ejemplo E:\\Videos)")
    ap.add_argument("--aplicar", action="store_true", help="renombra de verdad (por defecto solo muestra)")
    ap.add_argument("--solo-videos", action="store_true", help="solo archivos de vídeo")
    ap.add_argument("--recursivo", action="store_true", help="también dentro de las subcarpetas")
    args = ap.parse_args(argv)

    raiz: Path = args.carpeta
    if not raiz.is_dir():
        print(f"No existe la carpeta: {raiz}", file=sys.stderr)
        return 2

    patron = raiz.rglob("*") if args.recursivo else raiz.iterdir()
    archivos = [f for f in patron if f.is_file()]
    if args.solo_videos:
        archivos = [f for f in archivos if f.suffix.lower() in VIDEOS]

    # Primero se decide el destino de todos, por carpeta, para no chocar.
    usados: dict[Path, set[str]] = {}
    cambios: list[tuple[Path, Path]] = []
    for f in sorted(archivos):
        nuevo = cambiar(f)
        if nuevo == f.name:
            continue
        carpeta = f.parent
        tomados = usados.setdefault(carpeta, {x.name.lower() for x in carpeta.iterdir()})
        destino = nuevo
        n = 2
        while destino.lower() in tomados:
            destino = f"{Path(nuevo).stem} ({n}){Path(nuevo).suffix}"
            n += 1
        tomados.add(destino.lower())
        tomados.discard(f.name.lower())
        cambios.append((f, carpeta / destino))

    if not cambios:
        print("No hay nombres con emojis." + ("" if args.solo_videos else ""))
        return 0

    for origen, destino in cambios:
        flecha = "  ->  "
        if args.aplicar:
            try:
                origen.rename(destino)
                print(f"{origen.name}{flecha}{destino.name}")
            except OSError as e:
                print(f"{origen.name}: no se pudo renombrar ({e})", file=sys.stderr)
        else:
            print(f"[simulación] {origen.name}{flecha}{destino.name}")

    n = len(cambios)
    if args.aplicar:
        print(f"\n{n} archivo{'s' if n != 1 else ''} renombrado{'s' if n != 1 else ''}.")
    else:
        print(f"\n{n} archivo{'s' if n != 1 else ''} por renombrar. Añade --aplicar para hacerlo.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

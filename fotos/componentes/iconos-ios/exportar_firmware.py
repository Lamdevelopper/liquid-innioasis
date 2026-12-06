"""Baldosas de app para el firmware Liquid Y1 (plan 017).

Salida: salida/<apariencia>/<nombre>_<tamaño>.png, con la sombra exterior
horneada en un margen de round(tamaño · 0,08) por lado (Tiles.java dibuja el
PNG 1:1 en x − margen, y − margen). La apariencia «tintada» depende del fondo
de pantalla, así que sale una carpeta por fondo: salida/tintada-<fondo>/.
«transparente» lleva solo el primer plano: el firmware pone el vidrio en vivo.

Uso: python fotos/componentes/iconos-ios/exportar_firmware.py
"""

from __future__ import annotations

import shutil
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
import liquid_glass as lg  # noqa: E402

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
OUT = HERE / "salida"
SIZES = (36, 52, 64, 104, 112)
NAMES = ("nowPlaying", "music", "shuffleQuick", "audiobooks", "fm", "video", "photos",
         "bluetooth", "settings", "calendar", "calculator", "ebook", "fileManager",
         "tuMusica", "cronometro")
FONDOS = ROOT / "fotos" / "fondos"


def pad(size: int) -> int:
    return round(size * 0.08)


def export(folder: str, appearance: str, palette: dict | None = None) -> None:
    target = OUT / folder
    target.mkdir(parents=True, exist_ok=True)
    for name in NAMES:
        full = lg.ios_icon_full(name, appearance, palette, face=appearance != "transparente")
        for size in SIZES:
            face = full.resize((size, size), Image.Resampling.LANCZOS)
            p = pad(size)
            canvas = (size + 2 * p, size + 2 * p)
            if appearance == "transparente":
                out = Image.new("RGBA", canvas)
                out.alpha_composite(face, (p, p))
            else:
                out = lg.drop_shadow(face, canvas, (p, p))
            out.save(target / f"{name}_{size}.png", optimize=True)


# Apps (antes Extras): como en la pantalla de inicio del iPhone, color vivo y
# plano (un degradado suave, más claro arriba) y el glifo en blanco liso,
# minimalista: sin capas esmeriladas ni canto de vidrio. Solo se usan en Apps;
# Home lleva glifos sin baldosa. (arriba, abajo) de cada baldosa.
COLOR_TILES = {
    "graficadora": ((0, 0, 0), (0, 0, 0)),   # dibujo propio (apps_iconos)
    "bloques": ((0, 0, 0), (0, 0, 0)),
    "tuMusica": ((0x8E, 0x8C, 0xFF), (0x5E, 0x5C, 0xE6)),     # Estadísticas: índigo
    "cronometro": ((0xFF, 0xB3, 0x40), (0xFF, 0x7A, 0x00)),   # Cronómetro: naranja
    "photos": ((0xFF, 0x7A, 0x95), (0xFF, 0x2D, 0x55)),       # Fotos: rosa
    "video": ((0x6A, 0xD0, 0xFF), (0x0A, 0x7A, 0xFF)),        # Vídeos: azul cielo
    "ebook": ((0xFF, 0xC8, 0x4A), (0xFF, 0x95, 0x00)),        # E-book: ámbar (Libros)
    "calculator": ((0x5E, 0xE0, 0x7A), (0x24, 0xB0, 0x4A)),   # Calculadora: verde
    "calendar": ((0xFF, 0x6E, 0x66), (0xFF, 0x3B, 0x30)),     # Calendario: rojo
    "fileManager": ((0x4D, 0xB0, 0xFF), (0x0A, 0x84, 0xFF)),  # Archivos: azul
    "bluetooth": ((0x4D, 0xB0, 0xFF), (0x0A, 0x84, 0xFF)),
}


def flat_icon(name: str, top, bottom) -> Image.Image:
    """Baldosa de 1024 como las de iOS: color vivo con degradado vertical, brillo
    suave arriba (como un barniz), destello fino en el canto de arriba y
    contraluz abajo, y el glifo blanco con un leve degradado hacia el color de
    la baldosa (capa delantera al 100 %, la de atrás al 72 %)."""
    import numpy as np
    r = lg.ICON_R
    c = (np.arange(r, dtype=np.float32) + 0.5) / r * 2 - 1
    d = np.abs(c)[None, :] ** 5 + np.abs(c)[:, None] ** 5
    shape = np.clip((1 - d) * r / 10 + 0.5, 0, 1).astype(np.float32)
    t, btm = np.asarray(top, np.float32), np.asarray(bottom, np.float32)
    y = np.linspace(0, 1, r, dtype=np.float32)[:, None]
    x = np.linspace(0, 1, r, dtype=np.float32)[None, :]
    rgb = (t + (btm - t) * y[..., None]) * np.ones((r, r, 1), np.float32)
    # Barniz: luz amplia arriba, algo hacia la izquierda, que se apaga a media altura.
    gloss = np.clip(1 - y / 0.55, 0, 1) ** 1.6 * (0.22 - 0.06 * x)
    rgb = rgb + (255 - rgb) * gloss[..., None]
    # Glifo: blanco arriba, 12 % del color de la baldosa abajo (como el de Música).
    ink = 255 + (btm - 255) * (0.12 * y[..., None])
    for mask, opacity, _accent in lg.svg_layers(lg.ICON_ART / f"{name}.svg"):
        a = (mask * (1.0 if opacity >= 0.99 else 0.72))[..., None]
        rgb = rgb * (1 - a) + ink * a
    # Destello del canto: fino y brillante arriba, contraluz tenue abajo.
    dist, nx, ny = lg._edge_field(shape)
    line = r * 0.014
    band = np.clip((line + 0.5 - dist) / line, 0, 1) * shape
    up = np.clip(-ny, 0, 1) * (1 - 0.4 * x)
    down = np.clip(ny, 0, 1) * (0.6 + 0.4 * x)
    rim = band * (up * 0.55 + down * 0.22)
    rgb = rgb + (255 - rgb) * rim[..., None]
    out = np.dstack((np.clip(rgb, 0, 255), shape * 255)).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


def glow(face: Image.Image, color, size: int) -> Image.Image:
    """Halo del color de la baldosa (no sombra negra), un poco hacia abajo."""
    import numpy as np
    import cv2
    p = pad(size)
    canvas = (size + 2 * p, size + 2 * p)
    a = np.zeros((canvas[1], canvas[0]), np.float32)
    a[p:p + size, p:p + size] = np.asarray(face.getchannel("A"), np.float32) / 255
    halo = cv2.GaussianBlur(np.roll(a, round(size * 0.03), axis=0), (0, 0), size * 0.05) * 0.55
    rgb = np.ones((canvas[1], canvas[0], 3), np.float32) * np.asarray(color, np.float32)
    out = Image.fromarray(np.dstack((rgb, np.clip(halo * 255, 0, 255))).astype(np.uint8), "RGBA")
    out.alpha_composite(face, (p, p))
    return out


def export_color() -> None:
    target = OUT / "color"
    target.mkdir(parents=True, exist_ok=True)
    import apps_iconos
    for name, (top, bottom) in COLOR_TILES.items():
        if name in apps_iconos.ICONS:        # diseño propio de Apps: plano, sobrio, un acento
            full = apps_iconos.ICONS[name]()
            for size in SIZES:
                face = full.resize((size, size), Image.Resampling.LANCZOS)
                p = pad(size)
                lg.drop_shadow(face, (size + 2 * p, size + 2 * p), (p, p)).save(target / f"{name}_{size}.png", optimize=True)
            continue
        full = flat_icon(name, top, bottom)
        for size in SIZES:
            face = full.resize((size, size), Image.Resampling.LANCZOS)
            p = pad(size)
            glow(face, bottom, size).save(target / f"{name}_{size}.png", optimize=True)
    print("Listo: color")


def main() -> None:
    if "--solo-color" in sys.argv:          # sin borrar lo demás (exportarlo todo tarda minutos)
        export_color()
        return
    if OUT.exists():
        shutil.rmtree(OUT)
    for appearance in ("predeterminada", "oscura", "transparente"):
        export(appearance, appearance)
        print("Listo:", appearance)
    for source in sorted(FONDOS.glob("*/escritorio.png")):
        fondo = source.parent.name.split("-", 1)[-1]
        with Image.open(source) as wallpaper:
            palette = lg.wallpaper_palette(wallpaper)
        export(f"tintada-{fondo}", "tintada", palette)
        print("Listo: tintada-" + fondo)
    export_color()


if __name__ == "__main__":
    main()

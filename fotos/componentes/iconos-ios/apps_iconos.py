"""Iconos de Apps (24-11-2026), en el lenguaje de las apps Pro de Apple.

Todas comparten la baldosa: grafito oscuro con un bisel claro alrededor (más
luz arriba). La identidad la da el glifo: un color propio por app, con volumen.
Cada pieza del glifo se ilumina de verdad:
  · degradado vertical de su color (claro arriba, saturado abajo);
  · canto según hacia dónde mira (luz arriba a la izquierda): filo blanco donde
    mira a la luz, más oscuro donde no;
  · barniz en la mitad de arriba del interior;
  · sombra corta y oscura debajo, y un halo leve de su color sobre la baldosa;
  · piezas de atrás translúcidas: se ve la de delante a través (como Freeform).
Se dibuja a 2048 y se reduce a 1024.

Lo usa exportar_firmware.py (carpeta «color»). Vista previa suelta:
    python fotos/componentes/iconos-ios/apps_iconos.py <salida.png>
"""

from __future__ import annotations

import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
import liquid_glass as lg  # noqa: E402

R = 1024
K = 2
LX, LY = -0.36, -0.93                       # luz: arriba, algo a la izquierda
GLYPH_SCALE = 1.12                          # el glifo llena ~70 % de la baldosa, como las Pro


def _mask(draw_fn, smooth: float = 0) -> np.ndarray:
    img = Image.new("L", (R * K, R * K))
    d = ImageDraw.Draw(img)

    def s(v):
        return [round(x * K) for x in v] if isinstance(v, (list, tuple)) else round(v * K)

    draw_fn(d, s)
    a = np.asarray(img, np.float32)
    m = cv2.getRotationMatrix2D((R * K / 2, R * K / 2), 0, GLYPH_SCALE)
    a = cv2.warpAffine(a, m, (R * K, R * K), flags=cv2.INTER_LINEAR)
    if smooth:
        a = cv2.GaussianBlur(a, (0, 0), smooth * K)
        a = np.where(a > 127, 255.0, 0.0)
    return cv2.resize(a, (R, R), interpolation=cv2.INTER_AREA) / 255.0


def _over(rgb, a, color, alpha):
    """Pinta color (H×W×3 o tripleta) con alfa sobre (rgb, a), ambos sin premultiplicar."""
    col = np.broadcast_to(np.asarray(color, np.float32), rgb.shape)
    out_a = alpha + a * (1 - alpha)
    out = (col * alpha[..., None] + rgb * (a * (1 - alpha))[..., None]) / np.maximum(out_a, 1e-6)[..., None]
    return out, out_a


def tile() -> tuple[np.ndarray, np.ndarray]:
    """Baldosa grafito con bisel claro alrededor (más luz arriba) y sombra interior abajo."""
    c = (np.arange(R, dtype=np.float32) + 0.5) / R * 2 - 1
    d = np.abs(c)[None, :] ** 5 + np.abs(c)[:, None] ** 5
    shape = np.clip((1 - d) * R / 10 + 0.5, 0, 1).astype(np.float32)
    y = np.linspace(0, 1, R, dtype=np.float32)[:, None, None]
    top, bottom = np.array((0x34, 0x34, 0x38), np.float32), np.array((0x17, 0x17, 0x1A), np.float32)
    rgb = (top + (bottom - top) * y) * np.ones((R, R, 1), np.float32)
    # Normal analítica de la superelipse (la de la transformada de distancia daba
    # saltos en las esquinas: muescas en el canto).
    gx = np.sign(c)[None, :] * np.abs(c)[None, :] ** 4 * np.ones((R, 1), np.float32)
    gy = np.sign(c)[:, None] * np.abs(c)[:, None] ** 4 * np.ones((1, R), np.float32)
    gn = np.hypot(gx, gy) + 1e-6
    nx, ny = gx / gn, gy / gn
    # Con un marco de ceros: la baldosa toca el borde de la imagen y, sin él, la
    # distancia al canto salía enorme en el tramo recto de cada lado (sin filo).
    padded = cv2.copyMakeBorder((shape > 0.5).astype(np.uint8), 4, 4, 4, 4, cv2.BORDER_CONSTANT, value=0)
    dist = cv2.distanceTransform(padded, cv2.DIST_L2, cv2.DIST_MASK_PRECISE)[4:-4, 4:-4].astype(np.float32)
    facing = nx * LX + ny * LY
    rim_w = R * 0.016
    rim = np.clip((rim_w + 0.5 - dist) / rim_w, 0, 1) * shape
    light = 0.20 + 0.32 * np.clip(facing, 0, 1)            # todo el canto un poco, arriba bastante
    rgb = rgb + (255 - rgb) * (rim * light)[..., None]
    # Bisel: una línea oscura justo dentro del filo claro.
    inner = np.clip(1 - np.abs(dist - rim_w * 1.6) / (rim_w * 0.6), 0, 1) * shape
    rgb = rgb * (1 - (inner * 0.35)[..., None])
    return rgb, shape


def _light(color) -> np.ndarray:
    """El tono claro de un color (para la luz que atraviesa el vidrio)."""
    c = np.asarray(color, np.float32)
    return c + (255 - c) * 0.55


class Icon:
    def __init__(self):
        self.rgb, self.a = tile()
        self.shape = self.a.copy()
        self.g = np.zeros((R, R), np.float32)          # cobertura del glifo dibujado hasta ahora

    def part(self, mask: np.ndarray, top, bottom, opacity: float = 1.0, shadow: float = 1.0, glow: float = 1.0,
             bevel: float = 0.03):
        """Una pieza del glifo con volumen (ver la cabecera del módulo)."""
        top, bottom = np.asarray(top, np.float32), np.asarray(bottom, np.float32)
        ys = np.where(mask.max(axis=1) > 0.5)[0]
        y0, y1 = (ys[0], ys[-1]) if len(ys) else (0, R - 1)
        yy = np.clip((np.arange(R, dtype=np.float32)[:, None] - y0) / max(1, y1 - y0), 0, 1)
        # Sombra corta y oscura, y halo de su color: sobre la baldosa, recortados a ella.
        if shadow:
            sh = cv2.GaussianBlur(np.roll(mask, round(R * 0.018), axis=0), (0, 0), R * 0.016) * 0.55 * shadow * opacity
            self.rgb, self.a = _over(self.rgb, self.a, (0, 0, 0), sh * self.shape * (1 - mask))
        if glow:
            gl = cv2.GaussianBlur(mask, (0, 0), R * 0.05) * 0.30 * glow * opacity
            self.rgb, self.a = _over(self.rgb, self.a, bottom, gl * self.shape * (1 - mask))
        # Color con volumen.
        base = (top + (bottom - top) * yy[..., None]) * np.ones((R, R, 1), np.float32)
        inside = (mask > 0.5).astype(np.uint8)
        dist = cv2.distanceTransform(inside, cv2.DIST_L2, cv2.DIST_MASK_PRECISE).astype(np.float32)
        sm = cv2.GaussianBlur(dist, (0, 0), 2.0)
        gy, gx = np.gradient(sm)
        norm = np.hypot(gx, gy) + 1e-6
        nx, ny = -gx / norm, -gy / norm                      # normal hacia fuera
        facing = nx * LX + ny * LY
        bw = R * bevel
        edge = np.clip(1 - dist / bw, 0, 1) ** 1.4
        up = np.clip(facing, 0, 1)
        down = np.clip(-facing, 0, 1)
        # Luz de vidrio: el canto que mira a la luz se aclara mucho; el de abajo
        # también se ilumina (la luz atraviesa la pieza y sale por abajo, tomando
        # su color claro), y la sombra queda dentro, como un núcleo, no en el canto.
        col = base + (255 - base) * (up * edge * 0.72)[..., None]
        glow_in = (down * edge * 0.45)[..., None]
        col = col + (_light(top) - col) * glow_in
        core = down * np.exp(-((dist - bw * 1.25) / (bw * 0.55)) ** 2) * 0.22
        col = col * (1 - core[..., None])
        # Barniz amplio arriba (reflejo de una ventana), suave y que se apaga hacia abajo.
        gloss = np.clip(1 - yy / 0.55, 0, 1) ** 1.8 * 0.26 * np.clip(dist / bw, 0, 1)
        col = col + (255 - col) * gloss[..., None]
        # Filo fino brillante en los cantos de arriba; más tenue en los de abajo.
        fil = np.clip((2.4 - dist) / 2.4, 0, 1) * (up * 0.65 + down * 0.25)
        col = col + (255 - col) * fil[..., None]
        # Vidrio sobre vidrio: donde esta pieza cruza otra ya dibujada, la luz se suma.
        if opacity < 1 or self.g.max() > 0:
            col = col + (255 - col) * (self.g * mask * 0.16)[..., None]
        # El vidrio translúcido brilla: sobre la baldosa oscura, solo bajar el alfa
        # lo enturbia; se aclara el cuerpo en proporción a lo que deja pasar.
        if opacity < 1:
            col = col + (_light(top) - col) * ((1 - opacity) * 0.9 * (1 - edge))[..., None]
        # Transparencia de vidrio: el cuerpo deja ver lo de detrás, el canto no.
        alpha = mask * (opacity + (1 - opacity) * edge)
        self.rgb, self.a = _over(self.rgb, self.a, np.clip(col, 0, 255), alpha)
        self.g = np.maximum(self.g, mask)
        return self

    def image(self) -> Image.Image:
        a = self.a * self.shape
        return Image.fromarray(np.dstack((np.clip(self.rgb, 0, 255), a * 255)).astype(np.uint8), "RGBA")


def bez(p0, p1, p2, n=48):
    t = np.linspace(0, 1, n)[:, None]
    p0, p1, p2 = (np.asarray(p, np.float32) for p in (p0, p1, p2))
    return [tuple(v) for v in (1 - t) ** 2 * p0 + 2 * (1 - t) * t * p1 + t ** 2 * p2]


def poly(d, s, pts):
    d.polygon([tuple(s(p)) for p in pts], fill=255)


# --- Glifos -----------------------------------------------------------------
GREEN = ((0x9B, 0xF5, 0x6E), (0x10, 0xA0, 0x30))
LIME = ((0xD8, 0xFF, 0x7A), (0x7A, 0xD8, 0x22))


def stats():
    ic = Icon()
    for x, top in ((262, 520), (452, 300), (642, 430)):
        ic.part(_mask(lambda d, s, x=x, top=top: d.rounded_rectangle(s((x, top, x + 124, 742)), radius=s(30), fill=255)),
                *GREEN)
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((236, 778, 788, 822)), radius=s(22), fill=255)), *LIME, glow=0.6)
    return ic.image()


def stopwatch():
    ic = Icon()
    orange = ((0xFF, 0xC2, 0x5A), (0xFF, 0x52, 0x14))
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((448, 196, 576, 246)), radius=s(25), fill=255)), *orange, glow=0.4)
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((490, 236, 534, 300)), radius=s(10), fill=255)), *orange, glow=0)
    ic.part(_mask(lambda d, s: d.ellipse(s((272, 316, 752, 796)), outline=255, width=s(66))), *orange)
    hand = ((0xFF, 0xF1, 0xB8), (0xFF, 0xC4, 0x3A))
    ic.part(_mask(lambda d, s: (d.line(s((512, 556, 618, 450)), fill=255, width=s(48)),
                                d.ellipse(s((594, 426, 642, 474)), fill=255),
                                d.ellipse(s((476, 520, 548, 592)), fill=255))), *hand, glow=0.5)
    return ic.image()


def photos():
    ic = Icon()
    ic.part(_mask(lambda d, s: d.ellipse(s((560, 224, 760, 424)), fill=255)),
            (0xFF, 0xD0, 0x8A), (0xFF, 0x8A, 0x5C), opacity=0.9)
    hills = bez((206, 760), (300, 470), (430, 470)) + bez((430, 470), (510, 470), (575, 600)) \
        + bez((575, 600), (620, 520), (690, 520)) + bez((690, 520), (790, 520), (818, 760))
    ic.part(_mask(lambda d, s: (poly(d, s, hills + [(818, 760), (206, 760)]),
                                d.rounded_rectangle(s((206, 680, 818, 800)), radius=s(50), fill=255)), smooth=16),
            (0xFF, 0x7E, 0x96), (0xE0, 0x18, 0x48), opacity=0.74)
    return ic.image()


def video():
    ic = Icon()
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((206, 278, 818, 714)), radius=s(84), fill=255)),
            (0xB8, 0x9C, 0xFF), (0x62, 0x30, 0xE6), opacity=0.66)
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((392, 744, 632, 790)), radius=s(23), fill=255)),
            (0xB8, 0x9C, 0xFF), (0x7A, 0x4C, 0xF0), glow=0.4)
    ic.part(_mask(lambda d, s: poly(d, s, ((444, 372), (444, 620), (650, 496))), smooth=18),
            (0xFF, 0xFF, 0xFF), (0xE2, 0xD6, 0xFF), glow=0.3)
    return ic.image()


def book():
    ic = Icon()
    gold = ((0xFF, 0xEA, 0x96), (0xE6, 0x9A, 0x10))
    left = bez((206, 316), (360, 270), (494, 340)) + [(494, 806)] + bez((494, 806), (360, 744), (206, 772))
    right = [(1024 - x, y) for x, y in left]
    ic.part(_mask(lambda d, s: poly(d, s, right), smooth=10), (0xFF, 0xD9, 0x6A), (0xC8, 0x7E, 0x08), opacity=0.72)
    ic.part(_mask(lambda d, s: poly(d, s, left), smooth=10), *gold)
    return ic.image()


def calculator():
    ic = Icon()
    # El aparato entero (como la calculadora de iOS): cuerpo de vidrio azul,
    # pantalla dentro y las teclas encima; el 0 es una cápsula doble.
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((262, 170, 762, 854)), radius=s(90), fill=255)),
            (0x6F, 0xB4, 0xFF), (0x12, 0x4C, 0xC8), opacity=0.58, bevel=0.035)
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((310, 218, 714, 378)), radius=s(46), fill=255)),
            (0xC8, 0xE8, 0xFF), (0x5C, 0xA8, 0xFF), opacity=0.75, glow=0.3, shadow=0.5)
    white = ((0xFF, 0xFF, 0xFF), (0xB8, 0xD8, 0xFF))
    orange = ((0xFF, 0xC6, 0x6A), (0xFF, 0x7A, 0x12))
    r_key = 54
    for y in (476, 624):
        for x, col in ((362, white), (512, white), (662, orange)):
            ic.part(_mask(lambda d, s, x=x, y=y: d.ellipse(s((x - r_key, y - r_key, x + r_key, y + r_key)), fill=255)),
                    *col, glow=0.4, shadow=0.7)
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((308, 772 - r_key, 566, 772 + r_key)), radius=s(r_key), fill=255)),
            *white, glow=0.4, shadow=0.7)
    ic.part(_mask(lambda d, s: d.ellipse(s((662 - r_key, 772 - r_key, 662 + r_key, 772 + r_key)), fill=255)),
            *orange, glow=0.4, shadow=0.7)
    return ic.image()


def calendar():
    ic = Icon()
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((214, 262, 810, 800)), radius=s(84), fill=255)),
            (0x7F, 0xF0, 0xE2), (0x0C, 0x9C, 0x96), opacity=0.66)
    ic.part(_mask(lambda d, s: (d.rounded_rectangle(s((214, 262, 810, 470)), radius=s(84), fill=255),
                                d.rectangle(s((214, 400, 810, 470)), fill=0))),
            (0xFF, 0x8C, 0x78), (0xE6, 0x2E, 0x26))
    for x in (380, 644):
        ic.part(_mask(lambda d, s, x=x: d.rounded_rectangle(s((x - 22, 206, x + 22, 316)), radius=s(22), fill=255)),
                (0xFF, 0xFF, 0xFF), (0xC8, 0xF4, 0xEE), glow=0)
    for y in (560, 690):
        for x in (360, 512, 664):
            ic.part(_mask(lambda d, s, x=x, y=y: d.ellipse(s((x - 42, y - 42, x + 42, y + 42)), fill=255)),
                    (0xFF, 0xFF, 0xFF), (0xC4, 0xF2, 0xEC), glow=0, shadow=0.6)
    return ic.image()


def files():
    ic = Icon()
    ic.part(_mask(lambda d, s: (d.rounded_rectangle(s((214, 262, 540, 470)), radius=s(56), fill=255),
                                poly(d, s, ((460, 262), (520, 262), (606, 352), (460, 352))),
                                d.rounded_rectangle(s((214, 330, 810, 600)), radius=s(60), fill=255)), smooth=8),
            (0x7F, 0xE4, 0xFF), (0x14, 0x8E, 0xD6), opacity=0.7)
    ic.part(_mask(lambda d, s: d.rounded_rectangle(s((214, 420, 810, 780)), radius=s(64), fill=255)),
            (0xB4, 0xF0, 0xFF), (0x2C, 0xB0, 0xEE), opacity=0.72)
    return ic.image()


def graph():
    ic = Icon()
    # Ejes finos y translúcidos; la curva, un tubo magenta que acaba en una bola.
    ic.part(_mask(lambda d, s: (d.rounded_rectangle(s((224, 586, 800, 614)), radius=s(14), fill=255),
                                d.rounded_rectangle(s((316, 220, 344, 800)), radius=s(14), fill=255))),
            (0xFF, 0xFF, 0xFF), (0xB8, 0xC0, 0xD0), opacity=0.45, glow=0, shadow=0.4, bevel=0.012)
    xs = np.linspace(244, 712, 80)
    pts = [(float(x), float(560 - 190 * np.sin((x - 244) / 468 * 1.6 * np.pi))) for x in xs]

    def wave(d, s):
        sp = [tuple(s(p)) for p in pts]
        d.line(sp, fill=255, width=s(54), joint="curve")
        for p in (sp[0], sp[-1]):
            w = s(27)
            d.ellipse((p[0] - w, p[1] - w, p[0] + w, p[1] + w), fill=255)

    ic.part(_mask(wave), (0xFF, 0x9C, 0xE6), (0xD8, 0x2C, 0xB0), bevel=0.022)
    ex, ey = pts[-1]
    ic.part(_mask(lambda d, s: d.ellipse(s((ex - 66, ey - 66, ex + 66, ey + 66)), fill=255)),
            (0xFF, 0xC8, 0xF2), (0xE0, 0x4C, 0xC4), opacity=0.82)
    return ic.image()


def blocks():
    ic = Icon()
    n, g, x0, y0 = 120, 12, 248, 248          # rejilla de 4 × 4 celdas de 120 px

    def cell(c, r):
        x, y = x0 + c * (n + g), y0 + r * (n + g)
        return lambda d, s: d.rounded_rectangle(s((x, y, x + n, y + n)), radius=s(28), fill=255)

    pieces = [
        ([(0, 0), (1, 0), (2, 0), (1, 1)], (0xD6, 0xB8, 0xFF), (0x8A, 0x4C, 0xF0)),   # violeta
        ([(0, 2), (0, 3), (1, 3), (2, 3)], (0xFF, 0xD0, 0x80), (0xFF, 0x7A, 0x1A)),   # naranja
        ([(3, 0), (3, 1), (3, 2), (3, 3)], (0xA8, 0xEC, 0xFF), (0x1E, 0x9E, 0xE8)),   # cian
    ]
    for cells, top, bottom in pieces:
        for c, r in cells:
            ic.part(_mask(cell(c, r)), top, bottom, glow=0.5, shadow=0.7, bevel=0.024)
    return ic.image()


ICONS = {
    "graficadora": graph,
    "bloques": blocks,
    "tuMusica": stats,
    "cronometro": stopwatch,
    "photos": photos,
    "video": video,
    "ebook": book,
    "calculator": calculator,
    "calendar": calendar,
    "fileManager": files,
}


if __name__ == "__main__":
    big = Image.new("RGBA", (len(ICONS) * 300, 300), (0, 0, 0, 255))
    small = Image.new("RGBA", (len(ICONS) * 120, 120), (24, 30, 40, 255))
    for i, fn in enumerate(ICONS.values()):
        full = fn()
        big.alpha_composite(lg.drop_shadow(full.resize((256, 256), Image.Resampling.LANCZOS), (300, 300), (22, 18)), (i * 300, 0))
        small.alpha_composite(lg.drop_shadow(full.resize((104, 104), Image.Resampling.LANCZOS), (120, 120), (8, 6)), (i * 120, 0))
    big.save(sys.argv[1])
    small.save(sys.argv[1].replace(".png", "_104.png"))

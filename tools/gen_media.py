#!/usr/bin/env python3
"""Draw Runeboard's original offline GIF and sticker assets.

Everything is generated procedurally with Pillow: no downloaded art, fonts, or
third-party image assets. The script also emits MediaData.kt so the catalog and
the files in app/src/main/assets always stay in sync.

Usage: python tools/gen_media.py
"""
from __future__ import annotations

import io
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
GIF_DIR = ROOT / "app/src/main/assets/gifs"
STICKER_DIR = ROOT / "app/src/main/assets/stickers"
KOTLIN_OUT = ROOT / "app/src/main/java/com/runeboard/keyboard/core/MediaData.kt"

INK = (23, 23, 27, 255)
DARK = (24, 24, 29, 255)
DARKER = (13, 13, 16, 255)
WHITE = (250, 250, 251, 255)
RED = (215, 25, 33, 255)
BRIGHT_RED = (255, 77, 85, 255)
GOLD = (255, 209, 102, 255)
PINK = (255, 138, 160, 255)
BLUE = (91, 192, 235, 255)
GREEN = (76, 201, 138, 255)
ORANGE = (255, 140, 66, 255)
BROWN = (184, 126, 82, 255)
CREAM = (255, 236, 204, 255)

# The white and red tile cells of the launcher mark (9x9 lattice).
RUNE_WHITE = [
    (0, 0), (2, 0), (8, 0), (2, 1), (3, 1), (4, 1), (2, 2), (5, 2),
    (2, 3), (4, 3), (5, 3), (2, 4), (3, 4), (2, 5), (3, 5), (2, 6),
    (4, 6), (2, 7), (5, 7), (0, 8), (2, 8), (8, 8),
]
RUNE_RED = [(6, 2), (6, 8)]


# ---------------------------------------------------------------------------
# small drawing helpers (coordinates are 0..100 on a square canvas)
# ---------------------------------------------------------------------------
def px(s: float, v: float) -> float:
    return v * s / 100.0


def lw(s: float, v: float) -> int:
    return max(1, int(round(v * s / 100.0)))


def rr(d, s, x0, y0, x1, y1, r, fill=None, outline=None, width=0):
    d.rounded_rectangle(
        [px(s, x0), px(s, y0), px(s, x1), px(s, y1)],
        radius=px(s, r), fill=fill, outline=outline, width=lw(s, width) if width else 0,
    )


def ell(d, s, cx, cy, rx, ry, fill=None, outline=None, width=0):
    d.ellipse(
        [px(s, cx - rx), px(s, cy - ry), px(s, cx + rx), px(s, cy + ry)],
        fill=fill, outline=outline, width=lw(s, width) if width else 0,
    )


def poly(d, s, pts, fill=None, outline=None, width=0):
    p = [(px(s, x), px(s, y)) for x, y in pts]
    d.polygon(p, fill=fill)
    if outline and width:
        d.line(p + [p[0]], fill=outline, width=lw(s, width), joint="curve")


def stroke(d, s, pts, fill, width, joint="curve"):
    d.line([(px(s, x), px(s, y)) for x, y in pts], fill=fill, width=lw(s, width), joint=joint)


def arc(d, s, cx, cy, rx, ry, start, end, fill, width):
    d.arc(
        [px(s, cx - rx), px(s, cy - ry), px(s, cx + rx), px(s, cy + ry)],
        start, end, fill=fill, width=lw(s, width),
    )


def rot(x, y, cx, cy, angle):
    a = math.radians(angle)
    ca, sa = math.cos(a), math.sin(a)
    dx, dy = x - cx, y - cy
    return cx + dx * ca - dy * sa, cy + dx * sa + dy * ca


def heart_pts(cx, cy, size, angle=0, squash=1.0):
    raw = []
    for i in range(80):
        t = 2 * math.pi * i / 80
        x = 16 * math.sin(t) ** 3
        y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        raw.append((x, y))
    xs = [p[0] for p in raw]
    ys = [p[1] for p in raw]
    mx = (min(xs) + max(xs)) / 2
    my = (min(ys) + max(ys)) / 2
    span = max(max(xs) - min(xs), max(ys) - min(ys))
    out = []
    for x, y in raw:
        nx = (x - mx) / span * size * squash
        ny = (y - my) / span * size
        out.append(rot(cx + nx, cy + ny, cx, cy, angle))
    return out


def draw_heart(d, s, cx, cy, size, fill, angle=0, squash=1.0, outline=INK, width=3.2, shine=True):
    pts = heart_pts(cx, cy, size, angle, squash)
    poly(d, s, pts, fill, outline if width else None, width)
    if shine:
        hx, hy = rot(cx - size * 0.20, cy - size * 0.20, cx, cy, angle)
        ell(d, s, hx, hy, size * 0.10, size * 0.065, (255, 255, 255, 105))


def star_pts(cx, cy, r, inner=0.46, points=5, angle=0):
    out = []
    for i in range(points * 2):
        radius = r if i % 2 == 0 else r * inner
        a = math.radians(angle - 90 + i * 180 / points)
        out.append((cx + radius * math.cos(a), cy + radius * math.sin(a)))
    return out


def draw_star(d, s, cx, cy, r, fill, angle=0, outline=INK, width=3.0, shine=True):
    pts = star_pts(cx, cy, r, angle=angle)
    poly(d, s, pts, fill, outline if width else None, width)
    if shine:
        ell(d, s, cx - r * 0.18, cy - r * 0.16, r * 0.14, r * 0.09, (255, 255, 255, 115))


def sparkle_pts(cx, cy, r, angle=0):
    out = []
    for i in range(8):
        radius = r if i % 2 == 0 else r * 0.27
        a = math.radians(angle - 90 + i * 45)
        out.append((cx + radius * math.cos(a), cy + radius * math.sin(a)))
    return out


def draw_sparkle(d, s, cx, cy, r, fill, angle=0, outline=None, width=0):
    poly(d, s, sparkle_pts(cx, cy, r, angle), fill, outline, width)


def flame_pts(cx, cy, w, h, sway=0.0):
    return [
        (cx + sway, cy - h * 0.52),
        (cx + w * 0.20 + sway * 0.3, cy - h * 0.20),
        (cx + w * 0.43, cy + h * 0.08),
        (cx + w * 0.45, cy + h * 0.28),
        (cx + w * 0.24, cy + h * 0.49),
        (cx, cy + h * 0.54),
        (cx - w * 0.24, cy + h * 0.48),
        (cx - w * 0.44, cy + h * 0.26),
        (cx - w * 0.40, cy + h * 0.06),
        (cx - w * 0.18, cy - h * 0.14),
        (cx - w * 0.06 + sway * 0.5, cy - h * 0.31),
    ]


def draw_flame(d, s, cx, cy, w, h, sway=0.0, outline=INK):
    poly(d, s, flame_pts(cx, cy, w, h, sway), RED, outline, 3.2)
    poly(d, s, flame_pts(cx, cy + h * 0.12, w * 0.64, h * 0.64, sway * 0.6), GOLD)
    poly(d, s, flame_pts(cx, cy + h * 0.22, w * 0.30, h * 0.34, sway * 0.3), CREAM)


def draw_rune_logo(d, s, cx, cy, size, glow=False):
    unit = size / (9 + 8 * 0.28)
    gap = unit * 0.28
    total = 9 * unit + 8 * gap
    x0, y0 = cx - total / 2, cy - total / 2
    if glow:
        ell(d, s, cx, cy, size * 0.62, size * 0.62, (215, 25, 33, 38))
    for cells, colour in ((RUNE_WHITE, WHITE), (RUNE_RED, RED)):
        for c, r in cells:
            x = x0 + c * (unit + gap)
            y = y0 + r * (unit + gap)
            rr(d, s, x, y, x + unit, y + unit, unit * 0.24, colour)


def draw_tile(d, s, pad=7.0, radius=21.0, outline=WHITE):
    rr(d, s, pad, pad, 100 - pad, 100 - pad, radius, DARK, outline, 3.4)
    rr(d, s, pad + 3, pad + 3, 100 - pad - 3, 100 - pad - 3, radius - 2.5, None, INK, 2.2)


def draw_hand_layer(s, fill=GOLD, angle=0.0, flip=False, cuff=RED):
    layer = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    # finger tips
    for i, x in enumerate((37, 45, 53, 61)):
        rr(d, s, x, 23 + (i % 2) * 1.5, x + 7.8, 52, 4.2, fill, INK, 3.2)
    # thumb
    rr(d, s, 24, 52, 39, 63, 5.5, fill, INK, 3.2)
    # palm
    rr(d, s, 35, 43, 66, 82, 12, fill, INK, 3.4)
    ell(d, s, 50, 61, 7.5, 7.5, (255, 255, 255, 55))
    # cuff
    rr(d, s, 35, 76, 66, 86, 4, cuff, INK, 3.2)
    if flip:
        layer = layer.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    if angle:
        layer = layer.rotate(angle, resample=Image.Resampling.BICUBIC, center=(s * 0.5, s * 0.82))
    return layer


def gif_base(s, red_glow=0.0):
    img = Image.new("RGBA", (s, s))
    px_data = img.load()
    for y in range(s):
        f = y / max(1, s - 1)
        r = int(38 + (15 - 38) * f)
        g = int(38 + (15 - 38) * f)
        b = int(45 + (18 - 45) * f)
        for x in range(s):
            px_data[x, y] = (r, g, b, 255)
    d = ImageDraw.Draw(img, "RGBA")
    # faint rune-lattice corner tiles
    for gx, gy in ((4, 4), (80, 4), (4, 80), (80, 80)):
        rr(d, s, gx, gy, gx + 16, gy + 16, 4, (255, 255, 255, 9))
    if red_glow > 0:
        ell(d, s, 74, 24, 30 + red_glow * 10, 30 + red_glow * 10, (215, 25, 33, int(38 + 35 * red_glow)))
    return img


def face_base(d, s, cx, cy, r, fill=GOLD, tilt=0.0):
    ell(d, s, cx, cy, r, r, fill, INK, 4.0)
    ell(d, s, cx - r * 0.36, cy - r * 0.40, r * 0.18, r * 0.11, (255, 255, 255, 100))
    return tilt


def draw_tear(d, s, x, y, r=4.2, rot_angle=0):
    ell(d, s, x, y, r, r * 1.2, BLUE, INK, 2.2)
    p = [(x, y - r * 2.1), (x - r * 0.8, y - r * 0.6), (x + r * 0.8, y - r * 0.6)]
    poly(d, s, p, BLUE, INK, 2.0)
    ell(d, s, x - r * 0.3, y - r * 0.35, r * 0.25, r * 0.35, (255, 255, 255, 150))


def pulse(t, lo=0.0, hi=1.0):
    return lo + (hi - lo) * (0.5 - 0.5 * math.cos(2 * math.pi * t))


def bounce(t):
    return abs(math.sin(math.pi * t))


# ---------------------------------------------------------------------------
# GIF scenes: draw function receives (img, S, t) with t in [0, 1)
# ---------------------------------------------------------------------------
def gif_heart_beat(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    beat = max(0.0, math.cos(4 * math.pi * t))
    size = 50 + 8 * beat
    if beat > 0:
        for k in (1, 2):
            ell(d, s, 50, 52, size * (0.56 + 0.18 * k * (1 - beat * 0.5)), size * (0.56 + 0.18 * k * (1 - beat * 0.5)),
                None, (255, 77, 85, int(90 * beat / k)), 2.0)
    draw_heart(d, s, 50, 52, size, RED, angle=-3, width=3.6)
    for x, y, r in ((17, 26, 4), (82, 68, 5), (21, 70, 3)):
        draw_sparkle(d, s, x, y, r + 1.5 * beat, WHITE, angle=0)


def gif_laugh_cry(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    y = 50 + 2.5 * math.sin(2 * math.pi * t)
    face_base(d, s, 50, y, 31)
    # closed laughing eyes
    for ex in (38, 62):
        arc(d, s, ex, y - 6, 6.2, 5.2, 200, 340, INK, 4.2)
    # open laughing mouth
    d.chord([px(s, 35), px(s, y + 2), px(s, 65), px(s, y + 32)], 0, 180, fill=INK)
    d.chord([px(s, 45), px(s, y + 19), px(s, 55), px(s, y + 31)], 0, 180, fill=BRIGHT_RED)
    rr(d, s, 43, y + 4, 57, y + 9.5, 2.5, WHITE, INK, 2.0)
    # bouncing tears
    ty = y + 4 + 6 * math.sin(2 * math.pi * t)
    draw_tear(d, s, 16 - 3 * math.sin(2 * math.pi * t), ty)
    draw_tear(d, s, 84 + 3 * math.sin(2 * math.pi * t), ty)
    for angle, x, y0 in ((-22, 22, 26), (22, 78, 26)):
        stroke(d, s, [(x, y0), (x + (3 if x > 50 else -3), y0 - 6)], GOLD, 3.2)


def gif_thumbs_up(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    dy = -3.5 * bounce(t)
    ang = -6 + 5 * math.sin(2 * math.pi * t)
    layer = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    # thumb
    rr(ld, s, 31, 24, 48, 55, 10, GOLD, INK, 3.6)
    # fist / palm
    rr(ld, s, 41, 40, 75, 80, 14, GOLD, INK, 3.8)
    # curled fingers
    for y in (49, 60, 71):
        arc(ld, s, 58, y, 12, 5, 10, 170, INK, 3.0)
    # cuff
    rr(ld, s, 41, 74, 75, 86, 5, RED, INK, 3.4)
    layer = layer.rotate(ang, resample=Image.Resampling.BICUBIC, center=(s * 0.52, s * 0.62))
    img.alpha_composite(layer, dest=(0, int(px(s, dy))))
    for x, y, r, ph in ((20, 25, 5, 0.0), (82, 28, 4, 0.3), (80, 70, 3.5, 0.55)):
        draw_sparkle(d, s, x, y, r * (0.6 + 0.6 * pulse((t + ph) % 1)), WHITE if x < 50 else GOLD)


def gif_party_popper(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    # burst cone
    poly(d, s, [(20, 82), (42, 74), (29, 53)], GOLD, INK, 3.4)
    stroke(d, s, [(27, 70), (35, 68)], RED, 3.0)
    # confetti burst
    colors = (RED, GOLD, WHITE, BLUE, PINK, GREEN)
    for i in range(22):
        a = math.radians(-88 + i * 3.9 + 6 * math.sin(i * 1.7))
        r = 15 + (44 + (i % 5) * 5) * t
        x = 33 + r * math.cos(a)
        y = 61 + r * math.sin(a) + 12 * t * t
        size = (7.5 - 3.5 * t) * (0.7 + 0.3 * ((i % 3) / 2))
        ang = i * 37 + t * 150
        if i % 3 == 0:
            ell(d, s, x, y, size * 0.45, size * 0.45, colors[i % len(colors)])
        else:
            p = [rot(x + dx, y + dy, x, y, ang) for dx, dy in ((-size, -size * 0.35), (size, -size * 0.35), (size, size * 0.35), (-size, size * 0.35))]
            poly(d, s, p, colors[i % len(colors)])
    # two curling streamers
    for phase, color in ((0.0, BRIGHT_RED), (0.5, GOLD)):
        p = []
        for k in range(12):
            u = k / 11
            p.append((40 + 36 * u + 4 * math.sin(6 * u + (t + phase) * 6.28), 45 - 30 * u + 5 * math.cos(5 * u + t * 6.28)))
        stroke(d, s, p, color, 2.6, joint="curve")


def gif_fire(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    sway = 4.5 * math.sin(2 * math.pi * t)
    h = 58 + 5 * math.sin(4 * math.pi * t)
    draw_flame(d, s, 50, 54, 38, h, sway, INK)
    # embers
    for phase, x in ((0.0, 24), (0.35, 76), (0.65, 66)):
        u = (t + phase) % 1
        ey = 70 - 58 * u
        r = 3.2 * (1 - u * 0.6)
        draw_sparkle(d, s, x + 4 * math.sin(u * 6.28), ey, r, GOLD if u < 0.5 else BRIGHT_RED, angle=u * 60)
    ell(d, s, 50, 78, 24, 4, (0, 0, 0, 70))


def gif_wave(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    angle = 16 * math.sin(2 * math.pi * t)
    layer = draw_hand_layer(s, GOLD, angle=angle)
    img.alpha_composite(layer, dest=(0, int(px(s, -2 + 2 * math.sin(2 * math.pi * t)))))
    for side in (-1, 1):
        cx = 50 + side * 34
        arc(d, s, cx, 38, 8, 12, 200 if side < 0 else 270, 340 if side < 0 else 410, WHITE, 3.0)
    ell(d, s, 17, 20, 2.4, 2.4, GOLD)
    ell(d, s, 83, 64, 2.2, 2.2, BRIGHT_RED)


def gif_kiss_heart(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    u = t
    size = 46 + 5 * math.sin(2 * math.pi * t)
    draw_heart(d, s, 46, 52, size, RED, angle=-6)
    # small floating hearts
    for phase, x0, col in ((0.0, 70, PINK), (0.5, 78, BRIGHT_RED)):
        p = (t + phase) % 1
        hx = x0 - 8 * p
        hy = 72 - 48 * p
        draw_heart(d, s, hx, hy, 12 * (1 - 0.25 * p), col, angle=10, width=2.2, shine=False)
    # kiss lips
    rr(d, s, 63, 56, 79, 63, 3.5, BRIGHT_RED, INK, 2.4)
    rr(d, s, 65, 66, 77, 71, 2.5, RED, INK, 2.0)
    ell(d, s, 71, 62, 7, 1.5, INK)


def gif_hearts_float(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    for i, (x, col, size, phase) in enumerate((
        (26, RED, 27, 0.0), (50, PINK, 36, 0.33), (74, BRIGHT_RED, 25, 0.66), (38, GOLD, 17, 0.82), (64, RED, 18, 0.16),
    )):
        p = (t + phase) % 1
        y = 92 - 82 * p
        x2 = x + 5 * math.sin(2 * math.pi * (p + i * 0.2))
        draw_heart(d, s, x2, y, size * (0.75 + 0.25 * math.sin(math.pi * p)), col, angle=8 * math.sin(p * 6.28 + i), width=2.8)
    for x, y, r, ph in ((16, 22, 4, 0.0), (85, 32, 3.4, 0.4), (18, 72, 3, 0.7)):
        draw_sparkle(d, s, x, y, r * (0.6 + 0.6 * pulse((t + ph) % 1)), WHITE)


def gif_rose_bloom(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    grow = 0.82 + 0.18 * (0.5 - 0.5 * math.cos(2 * math.pi * t))
    sway = 4 * math.sin(2 * math.pi * t)
    stroke(d, s, [(50, 88), (50 + sway * 0.4, 66), (50 + sway, 48)], GREEN, 5.0, joint="curve")
    # leaves
    poly(d, s, [(50, 74), (30, 66), (38, 79)], GREEN, INK, 2.6)
    poly(d, s, [(51, 68), (70, 59), (63, 74)], GREEN, INK, 2.6)
    # outer petals
    cx, cy = 50 + sway, 40
    for i in range(6):
        a = math.radians(i * 60 - 90)
        x = cx + 13 * grow * math.cos(a)
        y = cy + 13 * grow * math.sin(a)
        ell(d, s, x, y, 11 * grow, 11 * grow, PINK, INK, 3.0)
    ell(d, s, cx, cy, 13.5 * grow, 13.5 * grow, RED, INK, 3.2)
    arc(d, s, cx, cy, 8 * grow, 8 * grow, 20, 300, INK, 2.6)
    ell(d, s, cx - 2, cy - 2, 5 * grow, 5 * grow, BRIGHT_RED)
    ell(d, s, cx - 4, cy - 5, 2.2, 1.5, (255, 255, 255, 140))


def gif_hug(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    squeeze = 2.5 * math.sin(4 * math.pi * t)
    lx, rx = 35 + squeeze, 65 - squeeze
    # bodies
    ell(d, s, lx, 62, 21, 23, WHITE, INK, 3.6)
    ell(d, s, rx, 62, 21, 23, GOLD, INK, 3.6)
    # faces
    for cx, eyes_closed in ((lx, False), (rx, False)):
        ell(d, s, cx - 6, 58, 2.4, 3.0, INK)
        ell(d, s, cx + 6, 58, 2.4, 3.0, INK)
        arc(d, s, cx, 65, 5.5, 4.6, 20, 160, INK, 2.6)
    ell(d, s, lx - 10, 66, 4.2, 2.8, PINK)
    ell(d, s, rx + 10, 66, 4.2, 2.8, PINK)
    # hugging arms
    arc(d, s, 50, 70, 26, 13, 10, 170, INK, 5.0)
    arc(d, s, 50, 69, 26, 13, 10, 170, WHITE, 2.4)
    # heart above
    hy = 24 - 3 * bounce(t)
    draw_heart(d, s, 50, hy, 20 + 3 * bounce(t), RED, width=2.8)


def gif_blush(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    y = 50 + 2 * math.sin(2 * math.pi * t)
    face_base(d, s, 50, y, 31)
    for ex in (37, 63):
        arc(d, s, ex, y - 5, 6.5, 5.5, 200, 340, INK, 4.2)
    arc(d, s, 50, y + 8, 7, 5, 20, 160, INK, 3.6)
    blush = 5.5 + 1.8 * pulse(t)
    ell(d, s, 27, y + 10, blush + 2, blush, PINK)
    ell(d, s, 73, y + 10, blush + 2, blush, PINK)
    for x, yy, ph in ((15, 25, 0.0), (85, 28, 0.4), (82, 75, 0.7)):
        draw_heart(d, s, x, yy, 9 + 2 * pulse((t + ph) % 1), BRIGHT_RED, width=2.0, shine=False)


def gif_broken_heart(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    gap = 4.5 * (0.4 + 0.6 * pulse(t))
    ang = 4 * math.sin(2 * math.pi * t)
    draw_heart(d, s, 50 - gap, 52, 52, RED, angle=ang, width=3.6)
    # dark jagged crack
    crack = [(50, 25), (45, 39), (54, 47), (46, 57), (55, 66), (50, 82)]
    stroke(d, s, crack, DARK, 5.0, joint="curve")
    stroke(d, s, crack, (255, 255, 255, 80), 1.4, joint="curve")
    # tear drops
    ty = 66 + 5 * math.sin(2 * math.pi * t)
    draw_tear(d, s, 29, ty, 3.6)
    draw_tear(d, s, 73, 42 - 4 * math.sin(2 * math.pi * t), 3.2)


def gif_star_spin(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    angle = 72 * t
    size = 38 + 4 * pulse(t)
    draw_star(d, s, 50, 52, size, GOLD, angle=angle, width=3.6)
    for i, (x, y, r, ph) in enumerate(((17, 24, 4.2, 0.0), (82, 30, 3.6, 0.25), (78, 76, 4.4, 0.5), (20, 72, 3.2, 0.75))):
        draw_sparkle(d, s, x, y, r * (0.6 + 0.6 * pulse((t + ph) % 1)), WHITE if i % 2 else BRIGHT_RED, angle=angle * 0.5)


def gif_rocket(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    # scrolling stars imply upward motion
    for i, (x, y0, r) in enumerate(((15, 15, 1.6), (28, 55, 1.2), (78, 20, 1.8), (86, 66, 1.3), (64, 86, 1.2), (12, 84, 1.2))):
        y = (y0 + 30 * t) % 92 + 4
        ell(d, s, x, y, r, r, (255, 255, 255, 170))
    bob = 4 * math.sin(2 * math.pi * t)
    cy = 48 + bob
    # flame
    fl = 14 + 5 * math.sin(6 * math.pi * t)
    poly(d, s, [(42, cy + 22), (58, cy + 22), (50 + 3 * math.sin(8 * math.pi * t), cy + 22 + fl + 10)], ORANGE, INK, 2.8)
    poly(d, s, [(46, cy + 22), (54, cy + 22), (50, cy + 22 + fl)], GOLD)
    # fins
    poly(d, s, [(37, cy + 10), (24, cy + 30), (39, cy + 25)], RED, INK, 3.2)
    poly(d, s, [(63, cy + 10), (76, cy + 30), (61, cy + 25)], RED, INK, 3.2)
    # body
    body = [(50, cy - 34), (61, cy - 15), (63, cy + 20), (37, cy + 20), (39, cy - 15)]
    poly(d, s, body, WHITE, INK, 3.8)
    ell(d, s, 50, cy - 4, 8, 8, BLUE, INK, 3.0)
    ell(d, s, 47.5, cy - 7, 2.4, 2.4, (255, 255, 255, 170))
    # nose and stripe
    poly(d, s, [(50, cy - 34), (39, cy - 15), (61, cy - 15)], RED, INK, 3.2)
    stroke(d, s, [(38, cy + 13), (62, cy + 13)], RED, 4.0)


def gif_dance(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    # two bouncing music notes
    for i, (x, col, phase) in enumerate(((36, BRIGHT_RED, 0.0), (64, GOLD, 0.5))):
        u = (t + phase) % 1
        y = 55 - 9 * bounce(u)
        ang = 10 * math.sin(2 * math.pi * u)
        layer = Image.new("RGBA", (s, s), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer)
        ell(ld, s, x - 6, y + 18, 9, 7, col, INK, 3.2)
        stroke(ld, s, [(x + 2, y + 16), (x + 2, y - 18)], INK, 4.0)
        stroke(ld, s, [(x + 2, y - 18), (x + 18, y - 11), (x + 18, y + 2)], INK, 4.0)
        stroke(ld, s, [(x + 2, y + 8), (x + 18, y - 1)], col, 3.2)
        stroke(ld, s, [(x + 2, y + 1), (x + 18, y - 8)], col, 3.2)
        layer = layer.rotate(ang, resample=Image.Resampling.BICUBIC, center=(s * 0.5, s * 0.6))
        img.alpha_composite(layer)
    for x, y, r, ph in ((18, 28, 4, 0.0), (82, 32, 3.5, 0.3), (80, 74, 3.5, 0.6)):
        draw_sparkle(d, s, x, y, r * (0.6 + 0.6 * pulse((t + ph) % 1)), WHITE, angle=0)


def gif_cat_wave(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    cx, cy = 44, 54
    # ears
    poly(d, s, [(22, 38), (28, 14), (43, 30)], GOLD, INK, 3.4)
    poly(d, s, [(66, 38), (60, 14), (45, 30)], GOLD, INK, 3.4)
    poly(d, s, [(27, 34), (30, 21), (38, 30)], PINK)
    poly(d, s, [(61, 34), (58, 21), (50, 30)], PINK)
    # head
    ell(d, s, cx, cy, 29, 27, GOLD, INK, 3.8)
    # eyes / nose / mouth
    for ex in (33, 55):
        arc(d, s, ex, cy - 4, 5.5, 4.6, 200, 340, INK, 3.8)
    poly(d, s, [(44, cy + 4), (50, cy + 4), (47, cy + 9)], PINK, INK, 2.0)
    arc(d, s, 44, cy + 10, 4, 4, 0, 180, INK, 2.6)
    arc(d, s, 50, cy + 10, 4, 4, 0, 180, INK, 2.6)
    for yy in (-3, 4, 11):
        stroke(d, s, [(19, cy + yy), (29, cy + yy - 2)], INK, 2.0)
        stroke(d, s, [(69, cy + yy), (59, cy + yy - 2)], INK, 2.0)
    # waving paw
    layer = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    rr(ld, s, 62, 56, 82, 72, 8, GOLD, INK, 3.2)
    ell(ld, s, 72, 62, 7, 6, PINK, INK, 2.2)
    layer = layer.rotate(22 * math.sin(2 * math.pi * t), resample=Image.Resampling.BICUBIC, center=(s * 0.64, s * 0.70))
    img.alpha_composite(layer)
    ell(d, s, 14, 22, 2.2, 2.2, BRIGHT_RED)


def gif_rune_pulse(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    size = 62 + 6 * pulse(t)
    draw_rune_logo(d, s, 50, 50, size, glow=True)
    for x, y, r, ph in ((18, 24, 3.5, 0.0), (82, 24, 4.2, 0.35), (84, 76, 3.2, 0.6)):
        draw_sparkle(d, s, x, y, r * (0.6 + 0.6 * pulse((t + ph) % 1)), WHITE, angle=15)


def gif_sparkles(img, s, t):
    d = ImageDraw.Draw(img, "RGBA")
    items = (
        (50, 50, 27, GOLD, 0.0), (24, 30, 13, WHITE, 0.25), (77, 33, 15, BRIGHT_RED, 0.5),
        (72, 74, 11, GOLD, 0.75), (28, 72, 12, WHITE, 0.9), (50, 14, 6, PINK, 0.4),
    )
    for x, y, r, col, ph in items:
        size = r * (0.45 + 0.65 * pulse((t + ph) % 1))
        draw_sparkle(d, s, x, y, size, col, angle=12 * math.sin(2 * math.pi * (t + ph)))


# ---------------------------------------------------------------------------
# sticker illustrations: draw function receives (d, S) on a transparent canvas
# ---------------------------------------------------------------------------
def sticker_smile(d, s):
    face_base(d, s, 50, 52, 36)
    ell(d, s, 37, 47, 4.6, 6.0, INK)
    ell(d, s, 63, 47, 4.6, 6.0, INK)
    ell(d, s, 35.5, 45, 1.5, 2.0, WHITE)
    ell(d, s, 61.5, 45, 1.5, 2.0, WHITE)
    arc(d, s, 50, 57, 16, 13, 20, 160, INK, 4.6)
    ell(d, s, 27, 64, 7, 4.2, PINK)
    ell(d, s, 73, 64, 7, 4.2, PINK)


def sticker_laugh(d, s):
    face_base(d, s, 50, 50, 35)
    for ex in (36, 64):
        arc(d, s, ex, 42, 8, 6.5, 200, 340, INK, 4.8)
    d.chord([px(s, 31), px(s, 50), px(s, 69), px(s, 88)], 0, 180, fill=INK)
    d.chord([px(s, 43), px(s, 69), px(s, 57), px(s, 86)], 0, 180, fill=BRIGHT_RED)
    rr(d, s, 40, 53, 60, 60, 3, WHITE, INK, 2.4)
    draw_tear(d, s, 14, 56, 5.5)
    draw_tear(d, s, 86, 56, 5.5)


def sticker_love(d, s):
    face_base(d, s, 50, 52, 35)
    draw_heart(d, s, 36, 45, 18, RED, width=2.6, shine=False)
    draw_heart(d, s, 64, 45, 18, RED, width=2.6, shine=False)
    arc(d, s, 50, 59, 15, 12, 20, 160, INK, 4.6)
    ell(d, s, 27, 65, 6, 3.8, PINK)
    ell(d, s, 73, 65, 6, 3.8, PINK)


def sticker_cool(d, s):
    face_base(d, s, 50, 52, 35)
    # sunglasses
    rr(d, s, 21, 41, 47, 56, 6, INK)
    rr(d, s, 53, 41, 79, 56, 6, INK)
    rr(d, s, 45, 45, 55, 49, 2, INK)
    stroke(d, s, [(26, 44), (38, 44)], (255, 255, 255, 120), 2.2)
    stroke(d, s, [(58, 44), (70, 44)], (255, 255, 255, 120), 2.2)
    arc(d, s, 53, 62, 13, 9, 25, 135, INK, 4.6)
    poly(d, s, [(30, 53), (35, 50), (40, 53)], GOLD)


def sticker_sad(d, s):
    face_base(d, s, 50, 52, 35)
    ell(d, s, 37, 50, 4.6, 6.2, INK)
    ell(d, s, 63, 50, 4.6, 6.2, INK)
    stroke(d, s, [(26, 38), (42, 42)], INK, 4.2)
    stroke(d, s, [(58, 42), (74, 38)], INK, 4.2)
    arc(d, s, 50, 72, 13, 11, 200, 340, INK, 4.6)
    draw_tear(d, s, 36, 66, 6.0)


def sticker_angry(d, s):
    face_base(d, s, 50, 52, 35, fill=(255, 170, 92, 255))
    stroke(d, s, [(25, 38), (43, 46)], INK, 5.2)
    stroke(d, s, [(57, 46), (75, 38)], INK, 5.2)
    ell(d, s, 37, 52, 4.6, 5.6, INK)
    ell(d, s, 63, 52, 4.6, 5.6, INK)
    arc(d, s, 50, 74, 15, 12, 200, 340, INK, 4.8)
    arc(d, s, 25, 46, 5.5, 4.5, 170, 280, RED, 3.2)
    arc(d, s, 75, 46, 5.5, 4.5, 260, 370, RED, 3.2)


def sticker_ok(d, s):
    ell(d, s, 50, 52, 38, 38, RED, INK, 4.2)
    ell(d, s, 50, 52, 29, 29, WHITE, INK, 3.0)
    stroke(d, s, [(33, 52), (45, 64), (68, 38)], RED, 8.0, joint="curve")
    draw_sparkle(d, s, 84, 20, 9, GOLD, outline=INK, width=2.2)
    draw_sparkle(d, s, 15, 78, 6, GOLD, outline=INK, width=2.0)


def sticker_thanks(d, s):
    # two hands pressed together with a small heart
    left = [(20, 78), (34, 58), (46, 34), (54, 38), (50, 62), (42, 86), (28, 90)]
    right = [(80, 78), (66, 58), (54, 34), (46, 38), (50, 62), (58, 86), (72, 90)]
    poly(d, s, left, GOLD, INK, 3.8)
    poly(d, s, right, CREAM, INK, 3.8)
    rr(d, s, 25, 79, 45, 91, 4, RED, INK, 3.0)
    rr(d, s, 55, 79, 75, 91, 4, RED, INK, 3.0)
    draw_heart(d, s, 50, 18, 18, BRIGHT_RED, width=2.6, shine=False)


def sticker_wow(d, s):
    face_base(d, s, 50, 52, 35)
    ell(d, s, 36, 44, 9, 11, WHITE, INK, 3.4)
    ell(d, s, 64, 44, 9, 11, WHITE, INK, 3.4)
    ell(d, s, 36, 46, 4.2, 5.2, INK)
    ell(d, s, 64, 46, 4.2, 5.2, INK)
    ell(d, s, 50, 72, 8.5, 10.5, INK)
    ell(d, s, 50, 75, 5.0, 5.5, RED)
    stroke(d, s, [(27, 26), (41, 30)], INK, 3.6)
    stroke(d, s, [(73, 26), (59, 30)], INK, 3.6)


def sticker_sleep(d, s):
    face_base(d, s, 43, 58, 32)
    for ex in (31, 55):
        arc(d, s, ex, 54, 6.2, 5.0, 200, 340, INK, 4.2)
    ell(d, s, 43, 68, 4.5, 5.5, INK)
    # Z letters as strokes
    for x, y, z in ((67, 34, 13), (81, 18, 16)):
        stroke(d, s, [(x, y), (x + z, y), (x, y + z), (x + z, y + z)], WHITE, 4.0, joint="curve")
    ell(d, s, 20, 33, 3.2, 3.2, GOLD)


def sticker_hi(d, s):
    img_layer = draw_hand_layer(s, GOLD, angle=-12)
    d._image.alpha_composite(img_layer)
    # This function is called with the shared sticker draw; drawing after composite is done below.
    for side in (-1, 1):
        cx = 50 + side * 35
        arc(d, s, cx, 36, 8, 12, 200 if side < 0 else 270, 340 if side < 0 else 410, INK, 4.0)
    draw_sparkle(d, s, 18, 22, 7, WHITE, outline=INK, width=2.0)


def sticker_clap(d, s):
    left = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    right = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    ld, rd = ImageDraw.Draw(left), ImageDraw.Draw(right)
    # simplified palms
    rr(ld, s, 20, 40, 49, 80, 12, GOLD, INK, 3.8)
    rr(rd, s, 51, 40, 80, 80, 12, GOLD, INK, 3.8)
    for y in (47, 58, 69):
        arc(ld, s, 34.5, y, 9, 4.5, 10, 170, INK, 2.8)
        arc(rd, s, 65.5, y, 9, 4.5, 10, 170, INK, 2.8)
    left = left.rotate(14, resample=Image.Resampling.BICUBIC, center=(s * 0.38, s * 0.6))
    right = right.rotate(-14, resample=Image.Resampling.BICUBIC, center=(s * 0.62, s * 0.6))
    d._image.alpha_composite(left)
    d._image.alpha_composite(right)
    for x, y, r in ((50, 20, 8), (25, 26, 5), (75, 26, 5)):
        draw_sparkle(d, s, x, y, r, GOLD, outline=INK, width=2.0)
    stroke(d, s, [(15, 56), (8, 52)], INK, 3.2)
    stroke(d, s, [(85, 56), (92, 52)], INK, 3.2)


def sticker_heart(d, s):
    ell(d, s, 50, 54, 42, 42, (255, 77, 85, 38))
    draw_heart(d, s, 50, 52, 72, RED, angle=-4, width=4.2)
    draw_sparkle(d, s, 82, 20, 10, GOLD, outline=INK, width=2.4)
    draw_sparkle(d, s, 14, 78, 7, WHITE, outline=INK, width=2.0)


def sticker_flower(d, s):
    stroke(d, s, [(50, 92), (50, 52)], GREEN, 6.0)
    poly(d, s, [(50, 78), (28, 68), (38, 84)], GREEN, INK, 3.0)
    poly(d, s, [(51, 70), (74, 59), (64, 78)], GREEN, INK, 3.0)
    cx, cy = 50, 40
    for i in range(6):
        a = math.radians(i * 60 - 90)
        x, y = cx + 20 * math.cos(a), cy + 20 * math.sin(a)
        ell(d, s, x, y, 13, 13, PINK, INK, 3.6)
    ell(d, s, cx, cy, 16, 16, GOLD, INK, 3.8)
    ell(d, s, cx - 4, cy - 4, 4, 3, (255, 255, 255, 130))


def sticker_cat(d, s):
    poly(d, s, [(18, 36), (26, 10), (43, 28)], GOLD, INK, 3.8)
    poly(d, s, [(82, 36), (74, 10), (57, 28)], GOLD, INK, 3.8)
    poly(d, s, [(24, 32), (28, 18), (37, 28)], PINK, INK, 2.0)
    poly(d, s, [(76, 32), (72, 18), (63, 28)], PINK, INK, 2.0)
    ell(d, s, 50, 55, 35, 32, GOLD, INK, 4.0)
    for ex in (36, 64):
        arc(d, s, ex, 50, 6.2, 5.2, 200, 340, INK, 4.2)
    poly(d, s, [(46, 60), (54, 60), (50, 66)], PINK, INK, 2.2)
    arc(d, s, 45, 68, 5, 5, 0, 180, INK, 3.0)
    arc(d, s, 55, 68, 5, 5, 0, 180, INK, 3.0)
    for yy in (58, 66, 74):
        stroke(d, s, [(15, yy), (30, yy - 2)], INK, 2.4)
        stroke(d, s, [(85, yy), (70, yy - 2)], INK, 2.4)
    ell(d, s, 28, 68, 6, 3.8, PINK)
    ell(d, s, 72, 68, 6, 3.8, PINK)


def sticker_bear(d, s):
    ell(d, s, 24, 26, 14, 14, BROWN, INK, 3.8)
    ell(d, s, 76, 26, 14, 14, BROWN, INK, 3.8)
    ell(d, s, 24, 26, 7, 7, CREAM, INK, 2.4)
    ell(d, s, 76, 26, 7, 7, CREAM, INK, 2.4)
    ell(d, s, 50, 56, 35, 32, BROWN, INK, 4.0)
    ell(d, s, 50, 68, 20, 16, CREAM, INK, 2.8)
    ell(d, s, 36, 52, 4.2, 5.2, INK)
    ell(d, s, 64, 52, 4.2, 5.2, INK)
    ell(d, s, 50, 62, 6.0, 4.6, INK)
    arc(d, s, 50, 73, 7, 5, 20, 160, INK, 3.0)
    ell(d, s, 26, 68, 6, 3.8, PINK)
    ell(d, s, 74, 68, 6, 3.8, PINK)


def sticker_rainbow(d, s):
    for r, col in ((40, RED), (32, GOLD), (24, BLUE)):
        d.arc([px(s, 50 - r), px(s, 68 - r), px(s, 50 + r), px(s, 68 + r)], 180, 360, fill=INK, width=lw(s, 11.5))
        d.arc([px(s, 50 - r), px(s, 68 - r), px(s, 50 + r), px(s, 68 + r)], 180, 360, fill=col, width=lw(s, 7.0))
    # clouds
    for cx in (18, 82):
        ell(d, s, cx, 72, 15, 11, WHITE, INK, 3.4)
        ell(d, s, cx - 8, 68, 9, 9, WHITE, INK, 3.2)
        ell(d, s, cx + 8, 68, 9, 9, WHITE, INK, 3.2)
        ell(d, s, cx, 72, 15, 11, WHITE)
        ell(d, s, cx - 8, 69, 8, 8, WHITE)
        ell(d, s, cx + 8, 69, 8, 8, WHITE)


def sticker_sun(d, s):
    for i in range(12):
        a = math.radians(i * 30)
        x0, y0 = 50 + 34 * math.cos(a), 52 + 34 * math.sin(a)
        x1, y1 = 50 + 45 * math.cos(a), 52 + 45 * math.sin(a)
        stroke(d, s, [(x0, y0), (x1, y1)], GOLD if i % 2 else ORANGE, 5.0)
    ell(d, s, 50, 52, 29, 29, GOLD, INK, 4.0)
    ell(d, s, 40, 48, 4.0, 5.2, INK)
    ell(d, s, 60, 48, 4.0, 5.2, INK)
    arc(d, s, 50, 56, 13, 11, 20, 160, INK, 4.2)
    ell(d, s, 31, 61, 5.5, 3.4, PINK)
    ell(d, s, 69, 61, 5.5, 3.4, PINK)


def sticker_rune_tile(d, s):
    draw_tile(d, s, 5, 22)
    draw_rune_logo(d, s, 50, 50, 66)


def _rune_badge(d, s, icon):
    draw_tile(d, s, 5, 22)
    # faint rune corner accents
    for x, y in ((15, 15), (73, 15), (15, 73), (73, 73)):
        rr(d, s, x, y, x + 12, y + 12, 3, (255, 255, 255, 28))
    icon(d, s)


def _icon_check(d, s):
    ell(d, s, 50, 50, 27, 27, RED, INK, 3.0)
    stroke(d, s, [(35, 51), (46, 62), (67, 38)], WHITE, 7.5, joint="curve")


def _icon_cross(d, s):
    ell(d, s, 50, 50, 27, 27, WHITE, INK, 3.0)
    stroke(d, s, [(37, 37), (63, 63)], RED, 8.0)
    stroke(d, s, [(63, 37), (37, 63)], RED, 8.0)


def _icon_heart(d, s):
    draw_heart(d, s, 50, 50, 52, RED, angle=-4, width=3.6)


def _icon_star(d, s):
    draw_star(d, s, 50, 50, 31, GOLD, angle=8, width=3.2)


def _icon_fire(d, s):
    draw_flame(d, s, 50, 51, 34, 54, 2.5, INK)


# ---------------------------------------------------------------------------
# catalog (order here is the order shown in the keyboard)
# ---------------------------------------------------------------------------
GIF_CATEGORIES = [
    ("reactions", "Reactions", [
        ("heart_beat", "heart_beat.gif", "pulsing heart", "heart love beat pulse ask sevgi kalp atis kalp atisi", "❤️ 💓", gif_heart_beat, 12, 70),
        ("laugh_cry", "laugh_cry.gif", "laughing face", "laugh funny lol smile happy kahkaha komik gulmek gulumseme", "😂 🤣", gif_laugh_cry, 12, 70),
        ("thumbs_up", "thumbs_up.gif", "thumbs up", "ok yes like approve good onay begendim harika tamam", "👍 ✅", gif_thumbs_up, 12, 70),
        ("party_popper", "party_popper.gif", "party popper", "party celebrate congrats confetti kutlama tebrikler parti eglence", "🎉 🥳", gif_party_popper, 14, 65),
        ("fire", "fire.gif", "fire", "fire hot lit flame ates harika yaniyor alev", "🔥", gif_fire, 12, 70),
        ("wave", "wave.gif", "waving hand", "hello hi wave bye merhaba selam hosca kal", "👋", gif_wave, 12, 70),
    ]),
    ("love", "Love", [
        ("kiss_heart", "kiss_heart.gif", "kiss heart", "kiss love hearts opucuk ask sevgi kalp", "💋 💕 😘", gif_kiss_heart, 12, 75),
        ("hearts_float", "hearts_float.gif", "floating hearts", "hearts love floating ask sevgi kalpler", "💖 💕 ❤️", gif_hearts_float, 14, 70),
        ("rose_bloom", "rose_bloom.gif", "blooming rose", "rose flower bloom gul cicek ask sevgi", "🌹 🌸", gif_rose_bloom, 12, 80),
        ("hug", "hug.gif", "hug", "hug support sarilma saril kucak dostluk", "🤗 🫂", gif_hug, 12, 75),
        ("blush", "blush.gif", "blushing face", "shy blush cute utangac kizarmis tatli sevimli", "😊 😳", gif_blush, 12, 75),
        ("broken_heart", "broken_heart.gif", "broken heart", "sad broken heart cry uzgun kirik kalp uzuntu", "💔 😢", gif_broken_heart, 12, 75),
    ]),
    ("fun", "Fun", [
        ("star_spin", "star_spin.gif", "spinning star", "star spin shine wow yildiz parlak harika", "⭐ 🌟", gif_star_spin, 12, 65),
        ("rocket", "rocket.gif", "rocket launch", "rocket launch space roket firlat uzay", "🚀", gif_rocket, 12, 70),
        ("dance", "dance.gif", "dancing notes", "dance music party notes dans muzik eglence", "💃 🕺 🎵", gif_dance, 12, 75),
        ("cat_wave", "cat_wave.gif", "waving cat", "cat cute wave kedi sevimli kedi pati", "🐱 🐈", gif_cat_wave, 12, 75),
        ("rune_pulse", "rune_pulse.gif", "Runeboard rune", "rune runeboard logo tile mark logo runeboard", "🟥 ⬛ ✨", gif_rune_pulse, 12, 80),
        ("sparkles", "sparkles.gif", "sparkles", "sparkle magic shine stars isilti sihir parildamak", "✨", gif_sparkles, 12, 70),
    ]),
]

STICKER_CATEGORIES = [
    ("faces", "Faces", [
        ("smile", "smile.png", "smiling face", "smile happy mutlu gulumseme gulumsemek", "😊 🙂", sticker_smile),
        ("laugh", "laugh.png", "laughing face", "laugh lol funny kahkaha komik gulmek", "😂 🤣", sticker_laugh),
        ("love", "love.png", "heart eyes", "love heart eyes ask kalp sevgi asik", "😍 😘", sticker_love),
        ("cool", "cool.png", "cool face", "cool sunglasses havali harika sakin", "😎", sticker_cool),
        ("sad", "sad.png", "sad face", "sad cry upset uzgun uzuntu aglamak", "😢 😞", sticker_sad),
        ("angry", "angry.png", "angry face", "angry mad kizgin ofke sinirli", "😠 😡", sticker_angry),
    ]),
    ("reactions", "Reactions", [
        ("ok", "ok.png", "ok badge", "ok yes approve check tamam onay evet", "👌 ✅", sticker_ok),
        ("thanks", "thanks.png", "thank you hands", "thanks thank you please tesekkurler tesekkur lutfen rica ederim", "🙏 💖", sticker_thanks),
        ("wow", "wow.png", "surprised face", "wow surprised shock sasirma vay inanamamak", "😮 😲", sticker_wow),
        ("sleep", "sleep.png", "sleepy face", "sleep tired good night uyku yorgun iyi geceler", "😴", sticker_sleep),
        ("hi", "hi.png", "waving hand", "hi hello wave merhaba selam", "👋", sticker_hi),
        ("clap", "clap.png", "clapping hands", "clap applause bravo alkis tebrikler", "👏", sticker_clap),
    ]),
    ("cute", "Cute", [
        ("heart", "heart.png", "heart", "heart love kalp ask sevgi", "❤️ 💖", sticker_heart),
        ("flower", "flower.png", "flower", "flower bloom cicek gul bahar", "🌸 🌹", sticker_flower),
        ("cat", "cat.png", "cat face", "cat kitten kedi sevimli", "🐱 🐈", sticker_cat),
        ("bear", "bear.png", "bear face", "bear teddy ayi sevimli", "🐻 🧸", sticker_bear),
        ("rainbow", "rainbow.png", "rainbow", "rainbow colors gokkusagi renkli", "🌈", sticker_rainbow),
        ("sun", "sun.png", "sun", "sun sunny day gunes sicak", "☀️ 🌞", sticker_sun),
    ]),
    ("rune", "Rune", [
        ("rune_tile", "rune_tile.png", "Runeboard mark", "rune runeboard logo tile mark", "🟥 ⬛", sticker_rune_tile),
        ("rune_check", "rune_check.png", "rune check", "done ok check tamam onay evet", "✅", lambda d, s: _rune_badge(d, s, _icon_check)),
        ("rune_cross", "rune_cross.png", "rune cross", "no cancel cross hayir iptal yanlis", "❌", lambda d, s: _rune_badge(d, s, _icon_cross)),
        ("rune_heart", "rune_heart.png", "rune heart", "love heart kalp ask sevgi", "❤️", lambda d, s: _rune_badge(d, s, _icon_heart)),
        ("rune_star", "rune_star.png", "rune star", "star favorite yildiz favori", "⭐", lambda d, s: _rune_badge(d, s, _icon_star)),
        ("rune_fire", "rune_fire.png", "rune fire", "fire flame ates alev", "🔥", lambda d, s: _rune_badge(d, s, _icon_fire)),
    ]),
]


def render_gif(draw_fn, frames: int, duration: int, out: Path, size=96):
    big = size * 4
    images = []
    for i in range(frames):
        t = i / frames
        img = gif_base(big)
        draw_fn(img, big, t)
        images.append(img.convert("RGB").resize((size, size), Image.Resampling.LANCZOS))
    images[0].save(
        out, save_all=True, append_images=images[1:], duration=duration, loop=0,
        optimize=True, disposal=2,
    )


def render_sticker(draw_fn, out: Path, size=128):
    big = size * 4
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    draw_fn(d, big)
    img = img.resize((size, size), Image.Resampling.LANCZOS)
    img.save(out, optimize=True)


def kotlin_escape(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")


def write_kotlin():
    lines = [
        "// Copyright (c) 2026 Rıdvan. MIT License.",
        "// Generated by tools/gen_media.py; rerun the generator after editing the catalog.",
        "package com.runeboard.keyboard.core",
        "",
        "/** A bundled, offline GIF or sticker. [asset] is relative to app/src/main/assets. */",
        "data class MediaItem(",
        "    val id: String,",
        "    val asset: String,",
        "    val mime: String,",
        "    val label: String,",
        "    /** English and Turkish search words, space separated. */",
        "    val tags: String,",
        "    /** Emoji whose localized CLDR names also describe this item. */",
        "    val emojiTags: String,",
        ")",
        "",
        "/** [key] maps to a localized title in the keyboard UI. */",
        "data class MediaCategory(val key: String, val items: List<MediaItem>)",
        "",
        "object GifData {",
        "    val categories: List<MediaCategory> = listOf(",
    ]
    for key, _title, items in GIF_CATEGORIES:
        lines.append(f'        MediaCategory("{key}", listOf(')
        for item_id, filename, label, tags, emojis, *_ in items:
            lines.append(
                f'            MediaItem("{item_id}", "gifs/{filename}", "image/gif", "{kotlin_escape(label)}", '
                f'"{kotlin_escape(tags)}", "{kotlin_escape(emojis)}"),'
            )
        lines.append("        )),")
    lines += [
        "    )",
        "    val all: List<MediaItem> get() = categories.flatMap { it.items }",
        "}",
        "",
        "object StickerData {",
        "    val categories: List<MediaCategory> = listOf(",
    ]
    for key, _title, items in STICKER_CATEGORIES:
        lines.append(f'        MediaCategory("{key}", listOf(')
        for item_id, filename, label, tags, emojis, _fn in items:
            lines.append(
                f'            MediaItem("{item_id}", "stickers/{filename}", "image/png", "{kotlin_escape(label)}", '
                f'"{kotlin_escape(tags)}", "{kotlin_escape(emojis)}"),'
            )
        lines.append("        )),")
    lines += [
        "    )",
        "    val all: List<MediaItem> get() = categories.flatMap { it.items }",
        "}",
        "",
    ]
    KOTLIN_OUT.write_text("\n".join(lines), encoding="utf-8")


def main():
    GIF_DIR.mkdir(parents=True, exist_ok=True)
    STICKER_DIR.mkdir(parents=True, exist_ok=True)
    for old in list(GIF_DIR.glob("*.gif")) + list(STICKER_DIR.glob("*.png")):
        old.unlink()
    gif_count = 0
    for _key, _title, items in GIF_CATEGORIES:
        for item_id, filename, _label, _tags, _emojis, fn, frames, duration in items:
            render_gif(fn, frames, duration, GIF_DIR / filename)
            gif_count += 1
    sticker_count = 0
    for _key, _title, items in STICKER_CATEGORIES:
        for _item_id, filename, _label, _tags, _emojis, fn in items:
            render_sticker(fn, STICKER_DIR / filename)
            sticker_count += 1
    write_kotlin()
    print(f"Wrote {gif_count} GIFs, {sticker_count} stickers, and {KOTLIN_OUT.name}")


if __name__ == "__main__":
    main()

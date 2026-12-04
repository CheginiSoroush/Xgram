#!/usr/bin/env python3
# Generates the signature chat wallpapers assets/theme-wallpapers/xg_<family>_<night|day>.png.
# Deep family-tinted diagonal gradient + a field of X lettermarks drawn with many
# different system fonts, sizes and rotations - the Xgram take on the classic
# patterned Telegram wallpaper. Output PNGs are committed; bun assets/scripts/gen-xg-theme.ts
# embeds them into the xg_*.attheme files after the WPS marker.
# Usage: python3 assets/scripts/gen-xg-wallpapers.py

import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'assets' / 'theme-wallpapers'

W, H = 1080, 2340

# 3-stop diagonal gradients, top-left -> bottom-right
GRADIENTS = {
    'blue': {
        'night': ((0x0D, 0x14, 0x20), (0x12, 0x1B, 0x27), (0x1A, 0x25, 0x31)),
        'day': ((0xF1, 0xF4, 0xF8), (0xE1, 0xE7, 0xEF), (0xD4, 0xDB, 0xE6)),
    },
    'violet': {
        'night': ((0x0E, 0x0B, 0x16), (0x15, 0x11, 0x1F), (0x1D, 0x18, 0x29)),
        'day': ((0xF2, 0xEE, 0xF9), (0xE3, 0xDC, 0xF0), (0xD6, 0xCC, 0xE8)),
    },
    'emerald': {
        'night': ((0x09, 0x12, 0x0D), (0x0F, 0x1A, 0x13), (0x16, 0x22, 0x19)),
        'day': ((0xED, 0xF4, 0xEF), (0xDA, 0xE9, 0xDD), (0xCB, 0xE0, 0xD0)),
    },
    'rose': {
        'night': ((0x16, 0x0D, 0x12), (0x20, 0x14, 0x19), (0x2A, 0x1D, 0x22)),
        'day': ((0xF7, 0xEF, 0xF2), (0xE8, 0xD8, 0xDF), (0xDC, 0xC7, 0xD0)),
    },
    'gold': {
        'night': ((0x15, 0x0E, 0x04), (0x20, 0x18, 0x0B), (0x2A, 0x22, 0x13)),
        'day': ((0xF6, 0xF2, 0xE6), (0xE6, 0xE0, 0xCD), (0xDA, 0xD3, 0xBC)),
    },
    'cyan': {
        'night': ((0x06, 0x13, 0x17), (0x0D, 0x1E, 0x21), (0x15, 0x28, 0x2B)),
        'day': ((0xEE, 0xF5, 0xF6), (0xDB, 0xE9, 0xEB), (0xCE, 0xDE, 0xE1)),
    },
}

# glyph tint colors: neutral + family accent
TINTS = {
    'blue': {'night': ((255, 255, 255), (156, 203, 244)), 'day': ((42, 48, 60), (27, 120, 196))},
    'violet': {'night': ((255, 255, 255), (180, 156, 255)), 'day': ((46, 40, 62), (126, 82, 216))},
    'emerald': {'night': ((255, 255, 255), (127, 220, 178)), 'day': ((34, 52, 42), (18, 138, 89))},
    'rose': {'night': ((255, 255, 255), (255, 156, 187)), 'day': ((62, 42, 50), (194, 72, 110))},
    'gold': {'night': ((255, 255, 255), (239, 210, 126)), 'day': ((58, 50, 30), (160, 124, 16))},
    'cyan': {'night': ((255, 255, 255), (127, 221, 233)), 'day': ((30, 48, 52), (14, 138, 156))},
}

FONTS = [
    '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',
    '/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf',
    '/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf',
    '/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf',
    '/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf',
    '/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf',
    '/usr/share/fonts/truetype/freefont/FreeSansBold.ttf',
    '/usr/share/fonts/truetype/freefont/FreeSerifBold.ttf',
    '/usr/share/fonts/truetype/freefont/FreeSerifBoldItalic.ttf',
    '/usr/share/fonts/truetype/freefont/FreeSansOblique.ttf',
    '/usr/share/fonts/opentype/urw-base35/NimbusRoman-BoldItalic.otf',
    '/usr/share/fonts/opentype/urw-base35/NimbusSansNarrow-Bold.otf',
    '/usr/share/fonts/opentype/urw-base35/C059-Bold.otf',
    '/usr/share/fonts/opentype/urw-base35/C059-Italic.otf',
    '/usr/share/fonts/opentype/urw-base35/P052-Italic.otf',
    '/usr/share/fonts/opentype/urw-base35/URWBookman-Demi.otf',
    '/usr/share/fonts/opentype/urw-base35/URWGothic-DemiOblique.otf',
    '/usr/share/fonts/opentype/urw-base35/Z003-MediumItalic.otf',
    '/usr/share/fonts/opentype/urw-base35/NimbusMonoPS-BoldItalic.otf',
    '/usr/share/fonts/truetype/noto-serif-sc/NotoSerifSC-Black.ttf',
    '/usr/share/fonts/truetype/lxgw-wenkai/LXGWWenKai-Medium.ttf',
    '/usr/share/fonts/truetype/chinese/SarasaMonoSC-Bold.ttf',
]

# base pattern alpha per mode (0-255) - hero Xs are drawn far fainter on top
ALPHA_BASE = {'night': 30, 'day': 26}
HERO_ALPHA = {'night': 14, 'day': 12}


def gradient(mode, family):
    c0, c1, c2 = GRADIENTS[family][mode]
    img = Image.new('RGB', (W, H))
    px = img.load()
    for y in range(H):
        for x in range(0, W, 4):
            # 135-degree diagonal progress with a soft mid stop
            t = (x / W * 0.5 + y / H * 0.5)
            if t < 0.5:
                k = t / 0.5
                c = [c0[i] + (c1[i] - c0[i]) * k for i in range(3)]
            else:
                k = (t - 0.5) / 0.5
                c = [c1[i] + (c2[i] - c1[i]) * k for i in range(3)]
            # 1-level dither keeps large PNGs band-free without inflating size
            n = ((x * 7 + y * 13) % 3) - 1
            for dx in range(4):
                v = [max(0, min(255, round(ch + n))) for ch in c]
                px[x + dx, y] = tuple(v)
    return img.convert('RGB')


def glyph_layer(text, font_path, size):
    font = ImageFont.truetype(font_path, size)
    box = font.getbbox(text)
    w = box[2] - box[0] + 8
    h = box[3] - box[1] + 8
    layer = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.text((4 - box[0], 4 - box[1]), text, font=font, fill=(255, 255, 255, 255))
    return layer


def stamp(base, layer, cx, cy, rot, color, alpha):
    l = layer.rotate(rot, expand=True, resample=Image.BICUBIC)
    r, g, b, a = l.split()
    solid = Image.new('RGBA', l.size, color + (255,))
    solid.putalpha(a.point(lambda v: v * alpha // 255))
    base.alpha_composite(solid, (int(cx - l.width / 2), int(cy - l.height / 2)))


def pattern(mode, family, seed):
    rnd = random.Random(f'{family}-{mode}-{seed}')
    base = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    neutral, accent = TINTS[family][mode]
    fonts = FONTS[:]
    rnd.shuffle(fonts)

    # jittered grid so Xs never clump or collide
    cols, rows = 7, 15
    cw, ch = W / cols, H / rows
    count = 0
    for gy in range(rows):
        for gx in range(cols):
            if rnd.random() < 0.12:
                continue
            cx = (gx + 0.5) * cw + rnd.uniform(-0.30, 0.30) * cw
            cy = (gy + 0.5) * ch + rnd.uniform(-0.30, 0.30) * ch
            roll = rnd.random()
            if roll < 0.04:
                size = rnd.randint(190, 300)
                alpha = int(ALPHA_BASE[mode] * 0.30)
            elif roll < 0.16:
                size = rnd.randint(110, 180)
                alpha = int(ALPHA_BASE[mode] * rnd.uniform(0.55, 0.85))
            else:
                size = rnd.randint(40, 100)
                alpha = int(ALPHA_BASE[mode] * rnd.uniform(0.75, 1.25))
            alpha = min(alpha, 255)
            font = fonts[count % len(fonts)]
            text = 'X' if rnd.random() < 0.85 else 'x'
            layer = glyph_layer(text, font, size)
            color = accent if rnd.random() < 0.30 else neutral
            rot = rnd.uniform(-32, 32)
            stamp(base, layer, cx, cy, rot, color, alpha)
            count += 1

    # three huge, almost-invisible lettermarks for depth
    for _ in range(3):
        size = rnd.randint(380, 560)
        cx = rnd.uniform(0.15, 0.85) * W
        cy = rnd.uniform(0.12, 0.88) * H
        layer = glyph_layer('X', rnd.choice(fonts), size)
        stamp(base, layer, cx, cy, rnd.uniform(-30, 30), neutral, HERO_ALPHA[mode])

    return base.filter(ImageFilter.GaussianBlur(0.4))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for family, modes in GRADIENTS.items():
        for mode in modes:
            bg = gradient(mode, family).convert('RGBA')
            pat = pattern(mode, family, 7)
            out = Image.alpha_composite(bg, pat).convert('RGB')
            dest = OUT / f'xg_{family}_{mode}.png'
            out.save(dest, optimize=True)
            print(f'{dest.name}: {dest.stat().st_size // 1024} KB')


if __name__ == '__main__':
    main()

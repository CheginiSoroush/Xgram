#!/usr/bin/env python3
"""Verify the hand-written Xgram vector set against every previous logo.

Renders ORIGINAL vs HAND-WRITTEN with the same chromium engine as the
approved previews, diffs them pixel-by-pixel, writes parity-report.json,
a contact sheet (all 24 hand-written logos) and a compare sheet
(original | hand-written pairs) as WYSIWYG proof for the admin.
"""
import base64
import io
import json
import os
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont
from playwright.sync_api import sync_playwright

# xgram: BRAND root + candidate originals live in the dev sandbox, not in this repo.
# Override via env so the parity tooling is runnable from anywhere:
#   XG_BRAND_ROOT=/path/to/xgram-brand  XG_ORIGINALS=/path/to/scripts/brand/out
BRAND = Path(os.environ.get('XG_BRAND_ROOT', '/home/z/my-project/xgram-brand'))
# xgram: the ORIGINALS default is relative to the BRAND root (scripts/brand/out), not the CWD —
# a cwd-relative default resolved differently depending on the invocation directory
ORIGINALS = Path(os.environ.get('XG_ORIGINALS') or (BRAND / 'scripts/brand/out'))
HAND = BRAND / 'handwritten'
OUT = HAND / '_proof'
OUT.mkdir(parents=True, exist_ok=True)
(OUT / 'photos').mkdir(exist_ok=True)
REPO = Path(os.environ.get('XG_REPO', '/home/z/Xgram'))

# (original path, hand-written path, render width, render height)
PAIRS = [
    (BRAND / 'prism-master.svg',            HAND / 'prism-flagship.svg',            512, 512),
    (BRAND / 'prism-squircle-final.svg',    HAND / 'prism-squircle.svg',            512, 512),
    (BRAND / 'prism-sunset-final.svg',      HAND / 'prism-sunset.svg',              512, 512),
    (BRAND / 'prism-light-final.svg',       HAND / 'prism-light.svg',               512, 512),
    (BRAND / 'prism-mono.svg',              HAND / 'prism-mono.svg',                432, 432),
    (BRAND / 'prism-mark-dark.svg',         HAND / 'prism-mark-dark.svg',           512, 512),
    (BRAND / 'prism-mark-mono-black.svg',   HAND / 'prism-mark-mono-black.svg',     512, 512),
    (BRAND / 'prism-mark-mono-white.svg',   HAND / 'prism-mark-mono-white.svg',     512, 512),
    (BRAND / 'prism-fg-only.svg',           HAND / 'prism-adaptive-fg.svg',         512, 512),
    (BRAND / 'prism-bg-only.svg',           HAND / 'prism-adaptive-bg.svg',         512, 512),
    (ORIGINALS / 'candA-crossed-planes.svg',      HAND / 'candidate-a-crossed-planes.svg',      512, 512),
    (ORIGINALS / 'candB-origami-x.svg',           HAND / 'candidate-b-origami-knot.svg',        512, 512),
    (ORIGINALS / 'candB2-origami-connected.svg',  HAND / 'candidate-b2-origami-connected.svg',  512, 512),
    (ORIGINALS / 'candB3-woven-x.svg',            HAND / 'candidate-b3-woven-x.svg',            512, 512),
    (ORIGINALS / 'candC-ribbon-x-plane-head.svg', HAND / 'candidate-c-ribbon-plane-head.svg',   512, 512),
    (ORIGINALS / 'candC2-woven-x-plane-head.svg', HAND / 'candidate-c2-woven-plane-head.svg',   512, 512),
    (ORIGINALS / 'candD-woven-head.svg',          HAND / 'candidate-d-woven-head.svg',          512, 512),
    (ORIGINALS / 'candE-pure-woven.svg',          HAND / 'candidate-e-pure-woven.svg',          512, 512),
    (REPO / 'src/res/launcher/icon.svg',       HAND / 'legacy-icon-x.svg',           512, 512),
    (REPO / 'src/res/launcher/icon-mono.svg',  HAND / 'legacy-icon-x-mono.svg',      512, 512),
    (REPO / 'src/res/launcher/icon-old.svg',   HAND / 'legacy-icon-circle-x.svg',    512, 512),
    (REPO / 'src/res/launcher/icon-old-mono.svg', HAND / 'legacy-icon-circle-x-mono.svg', 512, 512),
    (REPO / 'assets/logo.svg',                 HAND / 'repo-logo.svg',               512, 512),
    (REPO / 'assets/banner.svg',               HAND / 'repo-banner.svg',            1280, 320),
]

DARK = (22, 22, 46)          # tile background for transparent renders
DIFF_THRESHOLD = 8           # per-channel delta considered a real difference

try:
    FONT = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 18)
    FONT_S = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 14)
except OSError:
    FONT = FONT_S = ImageFont.load_default()


def render(svg_path: Path, width: int, height: int) -> Image.Image:
    b64 = base64.b64encode(svg_path.read_bytes()).decode()
    html = ('<html><body style="margin:0;background:transparent">'
            f'<img src="data:image/svg+xml;base64,{b64}" width="{width}" height="{height}" '
            'style="display:block">'
            '</body></html>')
    page.set_viewport_size({'width': width, 'height': height})
    page.set_content(html)
    page.wait_for_timeout(250)
    png = page.screenshot(omit_background=True)
    img = Image.open(io.BytesIO(png)).convert('RGBA')
    assert img.size == (width, height), f'{svg_path.name}: got {img.size}'
    return Image.alpha_composite(Image.new('RGBA', img.size, DARK + (255,)), img).convert('RGB')


def diff_pct(a: Image.Image, b: Image.Image):
    if a.size != b.size:
        b = b.resize(a.size)
    pa, pb = a.load(), b.load()
    w, h = a.size
    bad = total = 0
    max_delta = 0
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            ra, ga, ba = pa[x, y]
            rb, gb, bb = pb[x, y]
            d = max(abs(ra - rb), abs(ga - gb), abs(ba - bb))
            max_delta = max(max_delta, d)
            total += 1
            if d > DIFF_THRESHOLD:
                bad += 1
    return round(100 * bad / max(total, 1), 3), max_delta


report = []
renders_orig, renders_hand = {}, {}

with sync_playwright() as p:
    browser = p.chromium.launch()
    page = browser.new_page(viewport={'width': 512, 'height': 512})
    for orig, hand, w, h in PAIRS:
        name = hand.stem
        img_o = render(orig, w, h)
        img_h = render(hand, w, h)
        pct, mx = diff_pct(img_o, img_h)
        report.append({'logo': name, 'original': str(orig), 'handwritten': str(hand),
                       'size': [w, h], 'diff_pct': pct, 'max_channel_delta': mx})
        renders_orig[name] = img_o
        renders_hand[name] = img_h
        renders_hand[name].save(OUT / 'photos' / f'{name}.png')
        print(f'{name:38s} diff {pct:6.3f}%  maxDelta {mx}')
    browser.close()

(OUT / 'parity-report.json').write_text(json.dumps(report, indent=2))

# ---------- contact sheet: all 24 hand-written logos ----------
TILE, LABEL, COLS = 300, 34, 4
rows = (len(PAIRS) + COLS - 1) // COLS
sheet = Image.new('RGB', (COLS * TILE, rows * (TILE + LABEL)), (10, 10, 20))
draw = ImageDraw.Draw(sheet)
for i, (orig, hand, w, h) in enumerate(PAIRS):
    name = hand.stem
    img = renders_hand[name]
    tile_w = TILE - 16
    scale = tile_w / img.width if img.width >= img.height else tile_w / img.height
    # wide banner: fit width
    scale = min(tile_w / img.width, tile_w / img.height)
    im2 = img.resize((max(1, int(img.width * scale)), max(1, int(img.height * scale))))
    cx, cy = (i % COLS) * TILE + (TILE - im2.width) // 2, (i // COLS) * (TILE + LABEL) + (TILE - im2.height) // 2
    sheet.paste(im2, (cx, cy))
    label = name.replace('candidate-', 'cand-').replace('legacy-icon-', 'legacy-')
    tw = draw.textlength(label, font=FONT_S)
    draw.text(((i % COLS) * TILE + (TILE - tw) / 2, (i // COLS) * (TILE + LABEL) + TILE + 6),
              label, fill=(200, 200, 220), font=FONT_S)
sheet.save(OUT / 'contact-sheet.png')

# ---------- compare sheet: original | hand-written pairs ----------
CTILE = 260
crows = (len(PAIRS) + 1) // 2
csheet = Image.new('RGB', (2 * (2 * CTILE + 12) + 20, crows * (CTILE + LABEL)), (10, 10, 20))
cdraw = ImageDraw.Draw(csheet)
for i, (orig, hand, w, h) in enumerate(PAIRS):
    name = hand.stem
    col = i % 2
    row = i // 2
    x0 = 10 + col * (2 * CTILE + 12)
    for j, img in enumerate((renders_orig[name], renders_hand[name])):
        scale = min((CTILE - 10) / img.width, (CTILE - 30) / img.height)
        im2 = img.resize((max(1, int(img.width * scale)), max(1, int(img.height * scale))))
        px = x0 + j * CTILE + (CTILE - im2.width) // 2
        py = row * (CTILE + LABEL) + 20 + (CTILE - 30 - im2.height) // 2
        csheet.paste(im2, (px, py))
    cdraw.text((x0 + 4, row * (CTILE + LABEL) + 2), name, fill=(160, 220, 255), font=FONT_S)
    cdraw.text((x0 + 4 + CTILE - 60, row * (CTILE + LABEL) + 2), 'orig|new',
               fill=(220, 160, 160), font=FONT_S)
csheet.save(OUT / 'compare-sheet.png')

worst = max(report, key=lambda r: r['diff_pct'])
avg = round(sum(r['diff_pct'] for r in report) / len(report), 4)
print(f'\nAVG diff {avg}%  | worst: {worst["logo"]} {worst["diff_pct"]}% (maxDelta {worst["max_channel_delta"]})')
print(f'PASS' if worst['diff_pct'] <= 0.5 else 'CHECK NEEDED')

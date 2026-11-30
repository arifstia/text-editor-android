#!/usr/bin/env python3
"""Buat aset ikon aplikasi. Dijalankan dari akar proyek: python3 tools/generate_icons.py."""

from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
ART = ROOT / "artwork"

NAVY = (16, 26, 46, 255)
INK = (43, 63, 94, 255)
WHITE = (255, 255, 255, 255)
CYAN = (34, 211, 238, 255)


def rounded(draw, box, radius, fill):
    draw.rounded_rectangle(box, radius=radius, fill=fill)


def draw_glyph(draw, s, left, top, right, bottom, with_background):
    """Gambar dokumen dan kursor. Semua koordinat relatif terhadap kanvas s."""
    if with_background:
        pad = int(s * 0.02)
        rounded(draw, (pad, pad, s - pad, s - pad), int(s * 0.22), NAVY)

    rounded(draw, (left, top, right, bottom), int(s * 0.035), WHITE)

    line_x = left + int((right - left) * 0.18)
    line_h = max(2, int(s * 0.018))
    area = bottom - top
    for offset, length in ((0.20, 0.64), (0.42, 0.54), (0.64, 0.60)):
        y = top + int(area * offset)
        rounded(draw, (line_x, y, line_x + int((right - left) * length), y + line_h),
                line_h // 2, INK)

    # Kursor teks berwarna cyan di ujung baris ketiga.
    caret_x = line_x + int((right - left) * 0.60)
    caret_y = top + int(area * 0.64) - int(s * 0.012)
    rounded(draw, (caret_x, caret_y, caret_x + max(2, int(s * 0.016)),
                   caret_y + int(s * 0.075)), max(1, int(s * 0.006)), CYAN)


def make_icon(size, round_mask=False):
    scale = 4
    s = size * scale
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    draw_glyph(d, s, int(s * 0.30), int(s * 0.22), int(s * 0.70), int(s * 0.80), True)
    img = img.resize((size, size), Image.LANCZOS)
    if round_mask:
        mask = Image.new("L", (size * 4, size * 4), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
        img.putalpha(mask.resize((size, size), Image.LANCZOS))
    return img


def make_foreground(size):
    scale = 4
    s = size * scale
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Konten dipusatkan di zona aman 66/108 dari adaptive icon.
    draw_glyph(d, s, int(s * 0.28), int(s * 0.25), int(s * 0.72), int(s * 0.75), False)
    return img.resize((size, size), Image.LANCZOS)


def save_png(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    print(path.relative_to(ROOT), img.size)


DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
FOREGROUND_DENSITIES = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}

for density, size in DENSITIES.items():
    directory = RES / f"mipmap-{density}"
    save_png(make_icon(size), directory / "ic_launcher.png")
    save_png(make_icon(size, round_mask=True), directory / "ic_launcher_round.png")

for density, size in FOREGROUND_DENSITIES.items():
    save_png(make_foreground(size), RES / f"drawable-{density}" / "ic_launcher_foreground.png")

save_png(make_icon(512), ART / "logo.png")

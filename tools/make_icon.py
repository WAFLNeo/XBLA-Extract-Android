#!/usr/bin/env python3
"""Renders the launcher icon (a green disc with a folder + Xbox-style X) into mipmap folders."""
import os
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "res")
SIZES = {"mipmap-mdpi": 48, "mipmap-hdpi": 72, "mipmap-xhdpi": 96,
         "mipmap-xxhdpi": 144, "mipmap-xxxhdpi": 192}

GREEN = (16, 124, 16, 255)
GREEN_DARK = (9, 84, 9, 255)
INK = (14, 17, 22, 255)
WHITE = (237, 241, 247, 255)


def render(size):
    scale = 8  # supersample for smooth edges
    s = size * scale
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # Rounded square background with a subtle vertical gradient.
    for y in range(s):
        t = y / s
        color = tuple(int(GREEN[i] * (1 - t) + GREEN_DARK[i] * t) for i in range(3)) + (255,)
        d.line([(0, y), (s, y)], fill=color)
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, s - 1, s - 1], radius=int(s * 0.22), fill=255)
    img.putalpha(mask)

    # Folder glyph.
    left, right = int(s * 0.20), int(s * 0.80)
    top, bottom = int(s * 0.36), int(s * 0.74)
    tab_h = int(s * 0.09)
    tab_w = int(s * 0.34)
    d.rounded_rectangle([left, top - tab_h, left + tab_w, top + tab_h],
                        radius=int(s * 0.03), fill=WHITE)
    d.rounded_rectangle([left, top, right, bottom], radius=int(s * 0.05), fill=WHITE)

    # X cut into the folder.
    pad = int(s * 0.05)
    stroke = int(s * 0.055)
    cx0, cy0 = left + int((right - left) * 0.28), top + int((bottom - top) * 0.22)
    cx1, cy1 = right - int((right - left) * 0.28), bottom - pad
    d.line([(cx0, cy0), (cx1, cy1)], fill=INK, width=stroke)
    d.line([(cx1, cy0), (cx0, cy1)], fill=INK, width=stroke)

    return img.resize((size, size), Image.LANCZOS)


def main():
    for folder, size in SIZES.items():
        target = os.path.join(OUT, folder)
        os.makedirs(target, exist_ok=True)
        path = os.path.join(target, "ic_launcher.png")
        render(size).save(path)
        print(path, size)


if __name__ == "__main__":
    main()

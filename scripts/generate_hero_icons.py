#!/usr/bin/env python3
"""Generate the «icon heroes» launcher resources (build 1.2.71).

Input: the approved masters (1024x1024 full-bleed PNGs, the M
character WITHOUT the gold plus — the doctor's approved seasonal
icon exception, 2 Dec 2026) in a masters directory, named
NN-<variant>.png.

Output (into app/src/main/res):
  - mipmap-anydpi-v26/ic_launcher_hero_<variant>.xml (+ _round):
    adaptive icon; background = a vertical gradient sampled from
    the master's own corner colours, foreground = the master
    itself at 432x432 (full-bleed: launcher masks crop only the
    decorative corners, the character sits inside every mask's
    safe area — verified against the masters' geometry).
  - drawable/ic_launcher_hero_<variant>_background.xml (gradient)
  - drawable-nodpi/ic_launcher_hero_<variant>_foreground.png
  - mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_hero_
    <variant>.webp (+ _round.webp, circle-masked) for API < 26.

Usage: generate_hero_icons.py <masters_dir> <res_dir>
The generated resources are committed; CI never re-runs this.
"""
import os
import sys

from PIL import Image, ImageDraw

DENSITIES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}
FOREGROUND_PX = 432


def hex_of(rgb):
    return "#%02X%02X%02X" % rgb


def avg(pixels):
    n = len(pixels)
    return tuple(sum(p[i] for p in pixels) // n for i in range(3))


def main():
    masters_dir, res_dir = sys.argv[1], sys.argv[2]
    variants = []
    for name in sorted(os.listdir(masters_dir)):
        if not name.endswith(".png"):
            continue
        variant = name.split("-", 1)[1].rsplit(".png", 1)[0]
        variants.append((variant, os.path.join(masters_dir, name)))

    for variant, path in variants:
        master = Image.open(path).convert("RGB")
        w, h = master.size
        top = avg([master.getpixel((4, 4)), master.getpixel((w - 5, 4))])
        bottom = avg([master.getpixel((4, h - 5)), master.getpixel((w - 5, h - 5))])

        # Adaptive background: vertical gradient of the master's
        # own edge colours (only ever visible behind the
        # full-bleed foreground if a launcher insets it).
        bg_xml = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Hero icon background ({variant}, 1.2.71): a vertical gradient
     sampled from the approved master's own corner colours. -->
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <gradient
        android:angle="270"
        android:startColor="{hex_of(top)}"
        android:endColor="{hex_of(bottom)}"
        android:type="linear" />
</shape>
"""
        with open(os.path.join(res_dir, "drawable", f"ic_launcher_hero_{variant}_background.xml"), "w") as f:
            f.write(bg_xml)

        # Adaptive foreground: the master itself, full-bleed.
        fg = master.resize((FOREGROUND_PX, FOREGROUND_PX), Image.LANCZOS)
        fg.save(os.path.join(res_dir, "drawable-nodpi", f"ic_launcher_hero_{variant}_foreground.png"))

        adaptive = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Hero launcher icon «{variant}» (1.2.71): the doctor's approved
     M-character artwork (masters, icon-heroes-2026-12-02), the M
     alone without the gold plus per the seasonal-icons exception.
     The official logo resources are never touched. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_hero_{variant}_background" />
    <foreground android:drawable="@drawable/ic_launcher_hero_{variant}_foreground" />
</adaptive-icon>
"""
        for suffix in ("", "_round"):
            with open(os.path.join(res_dir, "mipmap-anydpi-v26", f"ic_launcher_hero_{variant}{suffix}.xml"), "w") as f:
                f.write(adaptive)

        # Legacy (API < 26) densities: square + circle-masked round.
        for folder, px in DENSITIES.items():
            icon = master.resize((px, px), Image.LANCZOS)
            icon.save(os.path.join(res_dir, folder, f"ic_launcher_hero_{variant}.webp"), "WEBP", quality=92)
            round_icon = master.convert("RGBA").resize((px, px), Image.LANCZOS)
            mask = Image.new("L", (px, px), 0)
            ImageDraw.Draw(mask).ellipse((0, 0, px, px), fill=255)
            round_icon.putalpha(mask)
            round_icon.save(os.path.join(res_dir, folder, f"ic_launcher_hero_{variant}_round.webp"), "WEBP", quality=92)
        print("generated", variant)

    print("variants:", ", ".join(v for v, _ in variants))


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Puts the computer images of README.md in a window frame (title bar like KDE Plasma's Breeze dark,
rounded corners, shadow) on a background, as if they were real screenshots of the desktop.

The images come from the Roborazzi references (desktop/src/screenshots/Readme_*.png, recorded by
ReadmeScreenshotTest); the framed ones go to docs/readme/, with docs/readme/sources.sha256 (the
fingerprints of the references and of the framed images) that `:desktop:checkReadmeFrames` (in
`:desktop:check`) compares. Run by `./gradlew updatePublishedScreenshots`, after the references;
alone:

    python3 -I scripts/readme-desktop-frames.py

Needs Pillow and the Noto Sans font.
"""

import hashlib
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
SOURCES = ROOT / "desktop/src/screenshots"
OUT = ROOT / "docs/readme"
ICON = ROOT / "documentation/static/img/logo.png"
FONT = "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf"

IMAGES = {
    "Readme_editor_dark.png": "desktop_note.png",
    "Readme_list_dark.png": "desktop_list.png",
    "Readme_documents_dark.png": "desktop_documents.png",
}
MANIFEST = OUT / "sources.sha256"

# Drawn at SCALE times the size, then reduced: smooth corners and glyphs
SCALE = 3
MARGIN = 56
TITLE_BAR = 32
RADIUS = 10
TITLE_COLOR = (42, 46, 50)
TITLE_TEXT = (220, 222, 224)
GLYPH = (200, 202, 205)
BACKGROUND_FROM = (58, 72, 140)
BACKGROUND_TO = (126, 74, 140)


def gradient(width, height):
    """A diagonal gradient between the two background colours."""
    small = Image.new("RGB", (64, 64))
    pixels = small.load()
    for y in range(64):
        for x in range(64):
            t = (x + y) / 126
            pixels[x, y] = tuple(
                round(a + (b - a) * t) for a, b in zip(BACKGROUND_FROM, BACKGROUND_TO)
            )
    return small.resize((width, height), Image.BICUBIC)


def frame(source: Image.Image) -> Image.Image:
    s = SCALE
    content = source.convert("RGB").resize((source.width * s, source.height * s), Image.NEAREST)
    win_w = content.width
    win_h = content.height + TITLE_BAR * s
    width = win_w + 2 * MARGIN * s
    height = win_h + 2 * MARGIN * s
    canvas = gradient(width, height).convert("RGBA")

    left, top = MARGIN * s, MARGIN * s
    mask = Image.new("L", (win_w, win_h), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, win_w - 1, win_h - 1), RADIUS * s, fill=255)

    # Shadow under the window
    shadow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    shadow_mask = Image.new("L", (width, height), 0)
    shadow_mask.paste(mask, (left, top + 8 * s))
    shadow_mask = shadow_mask.filter(ImageFilter.GaussianBlur(18 * s))
    shadow.putalpha(shadow_mask.point(lambda v: v * 0.55))
    canvas = Image.alpha_composite(canvas, shadow)

    window = Image.new("RGB", (win_w, win_h), TITLE_COLOR)
    window.paste(content, (0, TITLE_BAR * s))
    draw = ImageDraw.Draw(window)

    # Icon and title, centred
    font = ImageFont.truetype(FONT, 13 * s)
    title = "Notes"
    text_w = draw.textlength(title, font=font)
    icon_size = 16 * s
    gap = 8 * s
    start = (win_w - (icon_size + gap + text_w)) / 2
    mid = TITLE_BAR * s / 2
    icon = Image.open(ICON).convert("RGBA").resize((icon_size, icon_size), Image.LANCZOS)
    window.paste(icon, (round(start), round(mid - icon_size / 2)), icon)
    draw.text((start + icon_size + gap, mid), title, font=font, fill=TITLE_TEXT, anchor="lm")

    # Minimise, maximise, close on the right
    stroke = round(1.5 * s)
    half = 4.5 * s
    for index, kind in enumerate(("close", "maximise", "minimise")):
        cx = win_w - (18 + index * 28) * s
        cy = mid
        if kind == "close":
            draw.line((cx - half, cy - half, cx + half, cy + half), fill=GLYPH, width=stroke)
            draw.line((cx - half, cy + half, cx + half, cy - half), fill=GLYPH, width=stroke)
        elif kind == "maximise":
            draw.line((cx - half, cy + half / 2, cx, cy - half / 2), fill=GLYPH, width=stroke)
            draw.line((cx, cy - half / 2, cx + half, cy + half / 2), fill=GLYPH, width=stroke)
        else:
            draw.line((cx - half, cy - half / 2, cx, cy + half / 2), fill=GLYPH, width=stroke)
            draw.line((cx, cy + half / 2, cx + half, cy - half / 2), fill=GLYPH, width=stroke)

    canvas.paste(window, (left, top), mask)
    # Thin border around the window
    ImageDraw.Draw(canvas).rounded_rectangle(
        (left, top, left + win_w - 1, top + win_h - 1),
        RADIUS * s,
        outline=(0, 0, 0, 90),
        width=s,
    )
    return canvas.convert("RGB").resize((width // s, height // s), Image.LANCZOS)


def fingerprint(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest() + "  " + path.relative_to(ROOT).as_posix()


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    lines = []
    for source, target in IMAGES.items():
        framed = frame(Image.open(SOURCES / source))
        framed.save(OUT / target, optimize=True)
        lines += [fingerprint(SOURCES / source), fingerprint(OUT / target)]
        print(f"{OUT / target} ({framed.width}x{framed.height})")
    MANIFEST.write_text("\n".join(sorted(lines, key=lambda line: line.split("  ", 1)[1])) + "\n")


if __name__ == "__main__":
    main()

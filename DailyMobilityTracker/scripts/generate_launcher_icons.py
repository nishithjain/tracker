#!/usr/bin/env python3
"""Generate Android launcher icons from resources/icon.png (dev-only tool)."""

from __future__ import annotations

import sys
from pathlib import Path

try:
    from PIL import Image
except ImportError as exc:  # pragma: no cover
    raise SystemExit(
        "Pillow is required to generate launcher icons. Install with: pip install Pillow"
    ) from exc

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "resources" / "icon.png"
RES = ROOT / "app" / "src" / "main" / "res"

LEGACY_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}

FOREGROUND_SIZES = {
    "mipmap-mdpi": 108,
    "mipmap-hdpi": 162,
    "mipmap-xhdpi": 216,
    "mipmap-xxhdpi": 324,
    "mipmap-xxxhdpi": 432,
}

# ~18% padding on each side keeps artwork inside adaptive safe zone.
ADAPTIVE_PADDING_RATIO = 0.18


def validate_source(path: Path) -> Image.Image:
    if not path.exists():
        raise FileNotFoundError(f"Source icon not found: {path}")
    image = Image.open(path)
    image.load()
    if image.format != "PNG":
        raise ValueError(f"Source must be PNG, got {image.format}")
    width, height = image.size
    if width != height:
        raise ValueError(f"Source must be square, got {width}x{height}")
    if width < 512:
        raise ValueError(f"Source must be at least 512x512, got {width}x{height}")
    if image.mode != "RGBA":
        image = image.convert("RGBA")
    if width != 512:
        image = image.resize((512, 512), Image.Resampling.LANCZOS)
    return image


def resize_contain(image: Image.Image, size: int) -> Image.Image:
    return image.resize((size, size), Image.Resampling.LANCZOS)


def make_adaptive_foreground(image: Image.Image, canvas_size: int) -> Image.Image:
    pad = int(round(canvas_size * ADAPTIVE_PADDING_RATIO))
    content = max(canvas_size - (pad * 2), 1)
    scaled = image.resize((content, content), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    offset = (canvas_size - content) // 2
    canvas.paste(scaled, (offset, offset), scaled)
    return canvas


def save_png(image: Image.Image, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, format="PNG", optimize=True)
    print(path.relative_to(ROOT).as_posix())


def main() -> int:
    source = validate_source(SOURCE)
    print(f"Source OK: {SOURCE.relative_to(ROOT).as_posix()} ({source.size[0]}x{source.size[1]}, {source.mode})")

    for folder, size in LEGACY_SIZES.items():
        icon = resize_contain(source, size)
        save_png(icon, RES / folder / "ic_launcher.png")
        # Round legacy icons keep full artwork; the launcher applies the round mask.
        save_png(icon, RES / folder / "ic_launcher_round.png")

    for folder, size in FOREGROUND_SIZES.items():
        foreground = make_adaptive_foreground(source, size)
        save_png(foreground, RES / folder / "ic_launcher_foreground.png")

    print("Launcher icon generation complete.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

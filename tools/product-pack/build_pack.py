"""Turns the raw generated pictures into app assets and review sheets.

    py -3.11 -I tools/product-pack/build_pack.py                 build every raw image
    py -3.11 -I tools/product-pack/build_pack.py --sheet out.png  also write a contact sheet of the built assets

Each raw image is centre-cropped to a square, resized to 256x256 and saved as WebP in
android/app/src/main/assets/products/<key>.webp. Needs Pillow with WebP support.
"""
import argparse
import json
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
RAW_DIR = HERE / "raw"
OUT_DIR = ROOT / "android" / "app" / "src" / "main" / "assets" / "products"
SIZE = 256
TILE_BG = (0x0A, 0x0A, 0x0A)


def build(keys):
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    built = []
    for raw in sorted(RAW_DIR.glob("*")):
        key = raw.stem
        if key not in keys:
            print(f"skip {raw.name}: not in products.json")
            continue
        with Image.open(raw) as im:
            im = im.convert("RGB")
            side = min(im.size)
            left = (im.width - side) // 2
            top = (im.height - side) // 2
            im = im.crop((left, top, left + side, top + side)).resize((SIZE, SIZE), Image.LANCZOS)
            out = OUT_DIR / f"{key}.webp"
            im.save(out, "WEBP", quality=82, method=6)
        built.append(key)
        print(f"{key}.webp {out.stat().st_size // 1024} KB")
    return built


def sheet(keys, path):
    files = [OUT_DIR / f"{k}.webp" for k in keys if (OUT_DIR / f"{k}.webp").exists()]
    cols, cell, label = 6, 180, 22
    rows = max(1, (len(files) + cols - 1) // cols)
    canvas = Image.new("RGB", (cols * cell, rows * (cell + label)), TILE_BG)
    draw = ImageDraw.Draw(canvas)
    for i, f in enumerate(files):
        x, y = (i % cols) * cell, (i // cols) * (cell + label)
        with Image.open(f) as im:
            canvas.paste(im.resize((cell - 12, cell - 12), Image.LANCZOS), (x + 6, y + 6))
        draw.text((x + 8, y + cell - 2), f.stem, fill=(200, 200, 200))
    canvas.save(path)
    print(f"sheet: {path}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--sheet", help="write a contact sheet PNG of the built assets")
    args = parser.parse_args()
    keys = json.loads((HERE / "products.json").read_text(encoding="utf-8")).keys()
    built = build(set(keys))
    if args.sheet:
        sheet(built, args.sheet)


if __name__ == "__main__":
    main()

"""Turns the raw generated pictures into app assets and review sheets.

    py -3.11 -I tools/product-pack/build_pack.py                 build every raw image
    py -3.11 -I tools/product-pack/build_pack.py --only milk,flour
    py -3.11 -I tools/product-pack/build_pack.py --sheet out.png  also write a contact sheet of the built assets

Each raw image is a product on (almost) white. The near-white ground is made pure white, so no edge shows on
the app's white tile; the picture is cropped to the product with an even margin, so all of them look the same
size; then it is saved as a 400x400 WebP in android/app/src/main/assets/products/<key>.webp.
Needs Pillow with WebP support.
"""
import argparse
import json
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
RAW_DIR = HERE / "raw"
OUT_DIR = ROOT / "android" / "app" / "src" / "main" / "assets" / "products"
SIZE = 400
MARGIN = 0.04
# Ground darker than this is part of the product; from here up to white it fades out.
GROUND_FROM, GROUND_TO = 236, 250
# The model must have kept to the white ground: this much of the frame's edge has to be near white.
WHITE_EDGE = 0.97


def white_edge_share(im):
    grey = im.convert("L")
    w, h = grey.size
    edge = Image.new("L", (2 * w + 2 * h, 1))
    edge.paste(grey.crop((0, 0, w, 1)), (0, 0))
    edge.paste(grey.crop((0, h - 1, w, h)), (w, 0))
    edge.paste(grey.crop((0, 0, 1, h)).transpose(Image.ROTATE_90), (2 * w, 0))
    edge.paste(grey.crop((w - 1, 0, w, h)).transpose(Image.ROTATE_90), (2 * w + h, 0))
    return sum(edge.histogram()[GROUND_FROM:]) / edge.width


def whiten(im):
    """Fades the brightest, colourless pixels to pure white."""
    r, g, b = im.split()
    darkest = ImageChops.darker(ImageChops.darker(r, g), b)
    span = GROUND_TO - GROUND_FROM
    mask = darkest.point(lambda v: max(0, min(255, round((v - GROUND_FROM) * 255 / span))))
    return Image.composite(Image.new("RGB", im.size, (255, 255, 255)), im, mask)


def crop_to_product(im):
    ink = im.convert("L").point(lambda v: 255 if v < 232 else 0)
    box = ink.getbbox() or (0, 0, *im.size)
    side = max(box[2] - box[0], box[3] - box[1])
    side = round(side * (1 + 2 * MARGIN))
    cx, cy = (box[0] + box[2]) // 2, (box[1] + box[3]) // 2
    canvas = Image.new("RGB", (side, side), (255, 255, 255))
    canvas.paste(im, (side // 2 - cx, side // 2 - cy))
    return canvas


def build(keys, only):
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    built = []
    for raw in sorted(RAW_DIR.glob("*")):
        key = raw.stem
        if raw.suffix.lower() not in (".png", ".jpg", ".jpeg", ".webp") or (only and key not in only):
            continue
        if key not in keys:
            print(f"skip {raw.name}: not in products.json")
            continue
        with Image.open(raw) as im:
            im = im.convert("RGB")
            share = white_edge_share(im)
            if share < WHITE_EDGE:
                print(f"CHECK {key}: only {share:.0%} of the edge is white")
            im = crop_to_product(whiten(im)).resize((SIZE, SIZE), Image.LANCZOS)
            out = OUT_DIR / f"{key}.webp"
            im.save(out, "WEBP", quality=82, method=6)
        built.append(key)
        print(f"{key}.webp {out.stat().st_size // 1024} KB")
    return built


def sheet(keys, path):
    files = [OUT_DIR / f"{k}.webp" for k in keys if (OUT_DIR / f"{k}.webp").exists()]
    cols, cell, label = 8, 180, 22
    rows = max(1, (len(files) + cols - 1) // cols)
    canvas = Image.new("RGB", (cols * cell, rows * (cell + label)), (10, 10, 10))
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
    parser.add_argument("--only", help="comma-separated product keys")
    parser.add_argument("--sheet", help="write a contact sheet PNG of the built assets")
    args = parser.parse_args()
    keys = json.loads((HERE / "products.json").read_text(encoding="utf-8")).keys()
    only = {s.strip() for s in args.only.split(",")} if args.only else None
    built = build(set(keys), only)
    if args.sheet:
        sheet(built, args.sheet)


if __name__ == "__main__":
    main()

"""Turns the raw generated recipe photos into app assets and a review sheet.

    py -3.11 -I tools/recipe-photos/build_photos.py                  build every raw photo
    py -3.11 -I tools/recipe-photos/build_photos.py --zoom 0.12      smart safe zoom up to 12% (default)
    py -3.11 -I tools/recipe-photos/build_photos.py --only rec_pl_rosol,rec_it_tiramisu
    py -3.11 -I tools/recipe-photos/build_photos.py --only rec_borscht --replace-real   also over a real photo
    py -3.11 -I tools/recipe-photos/build_photos.py --sheet sheet.png also write a contact sheet to look through

Each raw image is centre-cropped to 4:3, optionally zoomed in safely without clipping the vessel edges,
resized to 720x540 (the size of the app's existing photos) and saved as WebP in
android/app/src/main/assets/recipes/<recipe id>.webp. A recipe that already has a real photo credited in
CREDITS.json is skipped, so a Wikimedia photo is only overwritten when asked for. Needs Pillow with WebP support.
Afterwards run `node tools/recipe-photos/apply.mjs` to point the recipes at the new files.
"""
import argparse
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
RAW_DIR = HERE / "raw"
OUT_DIR = ROOT / "android" / "app" / "src" / "main" / "assets" / "recipes"
WIDTH, HEIGHT = 720, 540


def real_photo_assets():
    credits = json.loads((OUT_DIR / "CREDITS.json").read_text(encoding="utf-8-sig"))
    return {c["asset"] for c in credits if c.get("source") != "generated"}


def crop_4_3(im):
    target = WIDTH / HEIGHT
    if im.width / im.height > target:
        w = round(im.height * target)
        left = (im.width - w) // 2
        return im.crop((left, 0, left + w, im.height))
    h = round(im.width / target)
    top = (im.height - h) // 2
    return im.crop((0, top, im.width, top + h))


def smart_zoom_4_3(im, max_zoom=0.12, min_margin=0.045):
    im = crop_4_3(im)
    if max_zoom <= 0:
        return im
    sw, sh = 288, 216
    edges = im.convert("L").resize((sw, sh), Image.BILINEAR).filter(ImageFilter.FIND_EDGES)
    px = edges.load()
    min_x, min_y, max_x, max_y = sw, sh, -1, -1
    for y in range(4, sh - 4):
        for x in range(4, sw - 4):
            if px[x, y] > 35:
                if x < min_x:
                    min_x = x
                if x > max_x:
                    max_x = x
                if y < min_y:
                    min_y = y
                if y > max_y:
                    max_y = y
    if max_x < 0:
        return im
    ml = min_x / sw
    mr = (sw - 1 - max_x) / sw
    mt = min_y / sh
    mb = (sh - 1 - max_y) / sh
    avail = min(ml, mr, mt, mb)
    inset = max(0.0, min(max_zoom / 2.0, avail - min_margin))
    if inset <= 0.002:
        return im
    dx = round(im.width * inset)
    dy = round(im.height * inset)
    return im.crop((dx, dy, im.width - dx, im.height - dy))


def build(only, replace_real, max_zoom):
    taken = set() if replace_real else real_photo_assets()
    built = []
    zoomed = 0
    for raw in sorted(RAW_DIR.glob("*")):
        if raw.suffix.lower() not in (".png", ".jpg", ".jpeg", ".webp"):
            continue
        rid = raw.stem
        if only and rid not in only:
            continue
        if f"recipes/{rid}.webp" in taken:
            print(f"skip {rid}: has a real photo")
            continue
        with Image.open(raw) as im:
            rgb = im.convert("RGB")
            base_w = crop_4_3(rgb).width
            cropped = smart_zoom_4_3(rgb, max_zoom=max_zoom)
            if cropped.width < base_w:
                zoomed += 1
            out_im = cropped.resize((WIDTH, HEIGHT), Image.LANCZOS)
            out = OUT_DIR / f"{rid}.webp"
            out_im.save(out, "WEBP", quality=82, method=6)
        built.append(rid)
        if only or len(built) % 50 == 0:
            print(f"{rid}.webp {out.stat().st_size // 1024} KB")
    print(f"zoomed {zoomed}/{len(built)} photo(s) (max_zoom={max_zoom:.2f})")
    return built


def sheet(ids, path):
    files = [OUT_DIR / f"{i}.webp" for i in ids if (OUT_DIR / f"{i}.webp").exists()]
    cols, cw, ch, label = 5, 288, 216, 20
    rows = max(1, (len(files) + cols - 1) // cols)
    canvas = Image.new("RGB", (cols * cw, rows * (ch + label)), (24, 24, 24))
    draw = ImageDraw.Draw(canvas)
    for n, f in enumerate(files):
        x, y = (n % cols) * cw, (n // cols) * (ch + label)
        with Image.open(f) as im:
            canvas.paste(im.resize((cw - 8, ch - 8), Image.LANCZOS), (x + 4, y + 4))
        draw.text((x + 6, y + ch + 2), f.stem, fill=(220, 220, 220))
    canvas.save(path)
    print(f"sheet: {path}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--only", help="comma-separated recipe ids")
    parser.add_argument("--replace-real", action="store_true", help="overwrite photos credited to a real author too")
    parser.add_argument("--zoom", type=float, default=0.12, help="max symmetric zoom fraction (default: 0.12)")
    parser.add_argument("--sheet", help="write a contact sheet PNG of the built photos")
    args = parser.parse_args()
    only = {s.strip() for s in args.only.split(",")} if args.only else None
    built = build(only, args.replace_real, args.zoom)
    if args.sheet:
        sheet(built, args.sheet)
    print(f"built {len(built)} photo(s); next: node tools/recipe-photos/apply.mjs")


if __name__ == "__main__":
    main()

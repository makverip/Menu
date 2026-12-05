#!/usr/bin/env python3
"""
OCR every page of an image-only PDF leaflet (e.g. Auchan's weekly gazetka) with RapidOCR —
free PaddleOCR models running on ONNX Runtime, CPU only, no API keys — and write the raw text
boxes as JSON. Grouping the boxes into offers happens in Node (pdf-leaflets.mjs), where it is
unit-tested together with the rest of the promo pipeline.

    python ocr_leaflet.py leaflet.pdf out.json [--dpi 150] [--pages 1-5]

Output:
    {"pages": [{"page": 1, "width": 1896, "height": 2896,
                "boxes": [{"x0": .., "y0": .., "x1": .., "y1": .., "text": "..", "conf": 0.97,
                           "alt": "1 99"  # big price digits only: re-read from a 300 dpi crop
                          }, ...]}]}
"""
import argparse
import json
import re
import sys
import time

import numpy as np
import pymupdf
from rapidocr_onnxruntime import RapidOCR


def parse_pages(spec, count):
    if not spec:
        return list(range(1, count + 1))
    pages = []
    for part in spec.split(","):
        if "-" in part:
            a, b = part.split("-", 1)
            pages.extend(range(int(a), int(b) + 1))
        else:
            pages.append(int(part))
    return [p for p in pages if 1 <= p <= count]


def to_bgr(pix):
    img = np.frombuffer(pix.samples, dtype=np.uint8).reshape(pix.height, pix.width, pix.n)
    return np.ascontiguousarray(img[:, :, ::-1])  # RGB -> BGR, the order RapidOCR expects


REFINE_DPI = 300
DIGIT_TOKEN = re.compile(r"^\d{1,4}$")


def refine_price_boxes(engine, page, data, dpi):
    """
    Big stylised price digits ("1⁹⁹" in white on red) are what full-page OCR gets wrong most often
    ("66T"). Re-read every large box holding digits from a 300 dpi crop that also takes in the
    superscript decimals, and keep the digit tokens left to right as `alt` ("1 99"); the offer
    extractor falls back to it when the first reading does not fit the old price.
    """
    boxes = data["boxes"]
    if not boxes:
        return
    heights = sorted(b["y1"] - b["y0"] for b in boxes)
    median = heights[len(heights) // 2] or 1
    scale = 72 / dpi
    for b in boxes:
        h = b["y1"] - b["y0"]
        if h < 1.6 * median or "%" in b["text"] or not any(c.isdigit() for c in b["text"]):
            continue
        pad = h * 0.3
        rect = pymupdf.Rect((b["x0"] - pad) * scale, (b["y0"] - pad) * scale,
                            (b["x1"] + h * 1.0) * scale, (b["y1"] + pad) * scale)
        try:
            result, _ = engine(to_bgr(page.get_pixmap(dpi=REFINE_DPI, clip=rect, alpha=False)))
        except Exception:  # a failed crop must not lose the page
            continue
        tokens = []
        for quad, text, _conf in sorted(result or [], key=lambda r: min(p[0] for p in r[0])):
            t = text.replace(" ", "")
            if DIGIT_TOKEN.match(t):
                tokens.append(t)
        if tokens:
            b["alt"] = " ".join(tokens[:2])


def ocr_page(engine, page, dpi):
    pix = page.get_pixmap(dpi=dpi, alpha=False)
    result, _ = engine(to_bgr(pix))
    boxes = []
    for quad, text, conf in result or []:
        xs = [p[0] for p in quad]
        ys = [p[1] for p in quad]
        boxes.append({
            "x0": round(min(xs)), "y0": round(min(ys)),
            "x1": round(max(xs)), "y1": round(max(ys)),
            "text": text, "conf": round(float(conf), 3),
        })
    data = {"width": pix.width, "height": pix.height, "boxes": boxes}
    refine_price_boxes(engine, page, data, dpi)
    return data


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser()
    ap.add_argument("pdf")
    ap.add_argument("out")
    ap.add_argument("--dpi", type=int, default=150)
    ap.add_argument("--pages", default="")
    args = ap.parse_args()

    doc = pymupdf.open(args.pdf)
    engine = RapidOCR()
    pages = []
    started = time.time()
    for n in parse_pages(args.pages, doc.page_count):
        t = time.time()
        data = ocr_page(engine, doc[n - 1], args.dpi)
        data["page"] = n
        pages.append(data)
        print(f"page {n}/{doc.page_count}: {len(data['boxes'])} boxes in {time.time() - t:.1f}s", flush=True)

    with open(args.out, "w", encoding="utf-8") as f:
        json.dump({"pages": pages}, f, ensure_ascii=False)
    print(f"done: {len(pages)} pages in {time.time() - started:.0f}s -> {args.out}")


if __name__ == "__main__":
    main()

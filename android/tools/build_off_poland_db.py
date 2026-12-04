"""
Build android/app/src/main/assets/off_poland_ean.db from Open Food Facts (ODbL 1.0).

Streams the official Open Food Facts CSV export (or a local copy: build_off_poland_db.py FILE.csv.gz) and keeps
products sold in Poland, at chains present in Poland, and imports of Polish-market brands,
maps OFF categories to Spiżarnia canonical ingredients using assets/off_category_map.json,
and writes a compact SQLite table keyed by EAN.

Usage:  python android/tools/build_off_poland_db.py
"""
import json
import os
import re
import sqlite3
import sys
import time

import requests

sys.stdout.reconfigure(encoding="utf-8")

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "app", "src", "main", "assets")
DB_PATH = os.path.join(ASSETS, "off_poland_ean.db")
MAP_PATH = os.path.join(ASSETS, "off_category_map.json")

UA = "SpizarniaDataBuild/1.1 (open-source pantry app; offline EAN extract)"

with open(MAP_PATH, encoding="utf-8") as f:
    CAT_MAP = json.load(f)


def map_ingredient(tags):
    tags = set(tags or [])
    for rule in CAT_MAP["rules"]:
        if tags.intersection(rule["any"]) and not tags.intersection(rule["none"]):
            return rule["id"]
    return None


def map_aisle(tags):
    tags = set(tags or [])
    for rule in CAT_MAP["aisles"]:
        if tags.intersection(rule["any"]):
            return rule["aisle"]
    return "pantry_spices"


QTY_RX = re.compile(r"(?:(\d+)\s*[x×*]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|g|gr|ml|cl|l|szt|pcs|sztuk)\b", re.I)

IMG_REV_RX = re.compile(r"/products/[0-9/]+/([a-z0-9_]+\.\d+)\.\d+\.jpg$", re.I)


def extract_img_rev(p):
    """'.../products/590.../front_pl.3.400.jpg' -> 'front_pl.3'; empty string if no match."""
    for key in ("image_small_url", "image_url", "image_front_small_url"):
        m = IMG_REV_RX.search(p.get(key) or "")
        if m:
            return m.group(1)
    return ""


def parse_quantity(raw):
    """'500 g' -> (500,'g'); '1,5 l' -> (1500,'ml'); '6 x 1,5 l' -> (1500,'ml') per pack; '10 szt' -> (10,'pcs')."""
    if not raw:
        return 0.0, ""
    m = QTY_RX.search(raw)
    if not m:
        return 0.0, ""
    num = float(m.group(2).replace(",", "."))
    unit = m.group(3).lower()
    if unit == "kg":
        return num * 1000, "g"
    if unit in ("g", "gr"):
        return num, "g"
    if unit == "l":
        return num * 1000, "ml"
    if unit == "cl":
        return num * 10, "ml"
    if unit == "ml":
        return num, "ml"
    return num, "pcs"


DUMP_URL = "https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz"


PL_CHAINS = ("biedronka", "lidl", "kaufland", "auchan", "carrefour", "dino", "netto", "aldi", "zabka", "żabka",
             "lewiatan", "stokrotka", "intermarche", "polomarket", "spar", "freshmarket", "selgros", "makro")
NEIGHBOURS = ("en:poland", "en:germany", "en:czech-republic", "en:slovakia", "en:lithuania", "en:ukraine", "en:austria")
MIN_PL_PRODUCTS_PER_BRAND = 3


def iter_dump_rows(session, path=None):
    """Yield rows of the OFF CSV export, streamed from the web (~1.5 GB gz) or read from a local .csv.gz/.tsv.gz."""
    import csv
    import gzip
    import io
    csv.field_size_limit(10**8)
    if path:
        with gzip.open(path, "rt", encoding="utf-8", errors="replace", newline="") as f:
            yield from csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)
        return
    with session.get(DUMP_URL, stream=True, timeout=120) as r:
        r.raise_for_status()
        r.raw.decode_content = False
        text = io.TextIOWrapper(gzip.GzipFile(fileobj=r.raw), encoding="utf-8", errors="replace", newline="")
        yield from csv.DictReader(text, delimiter="\t", quoting=csv.QUOTE_NONE)


def to_row(p):
    code = re.sub(r"\D", "", str(p.get("code", "")))
    if len(code) not in (8, 12, 13, 14):
        return None
    name = re.sub(r"\s+", " ", (p.get("product_name") or p.get("generic_name") or "").strip())
    if len(name) < 2:
        return None
    tags = [t for t in (p.get("categories_tags") or "").split(",") if t]
    qty, unit = parse_quantity(p.get("quantity", ""))
    brand = (p.get("brands") or "").split(",")[0].strip()
    img_rev = extract_img_rev(p)
    return (code, name[:120], brand[:60], qty, unit, map_ingredient(tags), map_aisle(tags), img_rev)


def main():
    """
    Keeps what Polish shoppers actually scan:
      A. products sold in Poland (countries tag Poland or GS1 Poland prefix 590)
      B. products listed for chains present in Poland (Lidl, Kaufland, Aldi, Auchan, ... private labels)
      C. products from neighbouring countries of brands that have >= 3 products sold in Poland (imports)
    """
    s = requests.Session()
    s.headers["User-Agent"] = UA
    src = sys.argv[1] if len(sys.argv) > 1 else None

    rows = {}
    pl_brand_counts = {}
    neighbour_rows = []
    seen = 0
    for p in iter_dump_rows(s, src):
        seen += 1
        if seen % 500000 == 0:
            print(f"scanned {seen} products, kept {len(rows)}", flush=True)
        code = p.get("code") or ""
        countries = p.get("countries_tags") or ""
        stores = (p.get("stores") or "").lower()
        is_pl = code.startswith("590") or "en:poland" in countries
        if is_pl:
            for b in (p.get("brands_tags") or "").split(","):
                if b:
                    pl_brand_counts[b] = pl_brand_counts.get(b, 0) + 1
        if is_pl or any(c in stores for c in PL_CHAINS):
            row = to_row(p)
            if row:
                rows[row[0]] = row
        elif any(c in countries for c in NEIGHBOURS) and p.get("brands_tags"):
            row = to_row(p)
            if row:
                neighbour_rows.append((set(p["brands_tags"].split(",")), row))

    strong = {b for b, n in pl_brand_counts.items() if n >= MIN_PL_PRODUCTS_PER_BRAND}
    for brands, row in neighbour_rows:
        if row[0] not in rows and brands & strong:
            rows[row[0]] = row
    print(f"scanned {seen} products, kept {len(rows)} ({len(strong)} Polish-market brands)", flush=True)

    tmp = DB_PATH + ".tmp"
    if os.path.exists(tmp):
        os.remove(tmp)
    db = sqlite3.connect(tmp)
    db.executescript("""
      CREATE TABLE metadata (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);
      CREATE TABLE ean_products (
        ean TEXT PRIMARY KEY NOT NULL,
        name_pl TEXT NOT NULL,
        brand TEXT NOT NULL DEFAULT '',
        quantity REAL NOT NULL,
        unit_code TEXT NOT NULL,
        ingredient_id TEXT,
        aisle_id TEXT NOT NULL,
        img_rev TEXT NOT NULL DEFAULT ''
      ) WITHOUT ROWID;
    """)
    db.executemany("INSERT INTO ean_products VALUES (?,?,?,?,?,?,?,?)", rows.values())
    mapped = sum(1 for r in rows.values() if r[5])
    meta = {
        "source": "Open Food Facts (https://world.openfoodfacts.org)",
        "license": "Open Database License (ODbL 1.0)",
        "built_at": time.strftime("%Y-%m-%d"),
        "products": str(len(rows)),
        "mapped_to_ingredient": str(mapped),
    }
    db.executemany("INSERT INTO metadata VALUES (?,?)", meta.items())
    db.commit()
    db.execute("VACUUM")
    db.close()
    os.replace(tmp, DB_PATH)
    print(f"Wrote {DB_PATH}: {len(rows)} products, {mapped} mapped, {os.path.getsize(DB_PATH)/1e6:.1f} MB")


if __name__ == "__main__":
    main()

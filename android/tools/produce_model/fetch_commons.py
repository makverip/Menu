import os, sys, time, json, hashlib
from concurrent.futures import ThreadPoolExecutor
import requests

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "commons")
PER_CLASS = 80

Q = {
    "apples": ["apples fruit", "red apple", "green apple fruit", "jabłka"],
    "avocado": ["avocado fruit", "avocados", "awokado"],
    "banana": ["bananas bunch", "banana fruit", "banany"],
    "kiwi": ["kiwifruit", "kiwi fruit cut"],
    "lemon": ["lemon fruit", "lemons", "cytryna owoc", "lemon on table"],
    "orange": ["orange fruit", "oranges", "pomarańcze"],
    "mandarin": ["mandarin oranges", "tangerines", "mandarynki", "clementines"],
    "pear": ["pear fruit", "pears", "gruszki"],
    "peach": ["peach fruit", "nectarines", "peaches"],
    "plum": ["plums fruit", "śliwki", "plum fruit"],
    "pineapple": ["pineapple fruit", "pineapples"],
    "watermelon": ["watermelon", "melon fruit", "cantaloupe"],
    "grapes": ["grapes fruit", "table grapes", "winogrona"],
    "berries": ["strawberries", "blueberries", "raspberries fruit", "truskawki"],
    "tomatoes": ["tomatoes", "tomato fruit", "pomidory", "cherry tomatoes"],
    "cucumber": ["cucumbers", "cucumber vegetable", "ogórki"],
    "bell_pepper": ["bell pepper", "red bell pepper", "papryka warzywo"],
    "potatoes": ["potatoes", "potato tubers", "ziemniaki"],
    "onion": ["onions", "onion bulb", "cebula"],
    "carrot": ["carrots", "carrot vegetable", "marchew"],
    "garlic": ["garlic bulbs", "garlic", "czosnek"],
    "ginger": ["ginger root", "ginger rhizome"],
    "beetroot": ["beetroot", "beets vegetable", "buraki"],
    "cabbage": ["cabbage head", "white cabbage", "kapusta"],
    "zucchini": ["zucchini", "courgette", "cukinia"],
    "mushrooms": ["button mushrooms", "champignon mushrooms", "pieczarki", "agaricus bisporus"],
    "broccoli": ["broccoli", "broccoli vegetable"],
    "cauliflower": ["cauliflower", "kalafior"],
    "lettuce": ["lettuce", "iceberg lettuce", "sałata"],
    "spinach": ["spinach leaves", "spinach"],
    "radish": ["radishes", "radish vegetable", "rzodkiewki"],
    "corn": ["corn on the cob", "sweet corn cob", "maize ears"],
    "pumpkin": ["pumpkin", "hokkaido pumpkin", "dynia"],
    "herbs": ["parsley bunch", "dill herb", "fresh herbs bunch", "koperek"],
}

S = requests.Session()
S.headers["User-Agent"] = "ProduceDatasetBuilder/1.0 (research; small thumbnail sample) python-requests"
API = "https://commons.wikimedia.org/w/api.php"


def search(query, offset):
    for attempt in range(4):
        try:
            r = S.get(API, params={
                "action": "query", "format": "json", "generator": "search",
                "gsrsearch": f"{query} filetype:bitmap", "gsrnamespace": 6, "gsrlimit": 50, "gsroffset": offset,
                "prop": "imageinfo", "iiprop": "url|mime|size", "iiurlwidth": 400,
            }, timeout=30)
            if r.ok and r.headers.get("content-type", "").startswith("application/json"):
                return r.json()
        except requests.RequestException:
            pass
        time.sleep(3 * (attempt + 1))
    return {}


def collect(label):
    urls = []
    for q in Q[label]:
        for off in (0, 50):
            data = search(q, off)
            pages = sorted(data.get("query", {}).get("pages", {}).values(), key=lambda p: p.get("index", 999))
            for p in pages:
                ii = (p.get("imageinfo") or [{}])[0]
                t = p.get("title", "").lower()
                if ii.get("mime") not in ("image/jpeg", "image/png"):
                    continue
                if any(b in t for b in ("illustration", "drawing", "map", "logo", "botanical", "plate", "herbarium", "stamp", "painting")):
                    continue
                if min(ii.get("width", 0), ii.get("height", 0)) < 250:
                    continue
                u = ii.get("thumburl")
                if u and u not in urls:
                    urls.append(u)
            time.sleep(0.5)
        if len(urls) >= PER_CLASS * 1.4:
            break
    return urls[: int(PER_CLASS * 1.4)]


def download(args):
    label, url = args
    d = os.path.join(OUT, label)
    fn = os.path.join(d, hashlib.md5(url.encode()).hexdigest()[:16] + ".jpg")
    if os.path.exists(fn):
        return 1
    for attempt in range(3):
        try:
            r = S.get(url, timeout=30)
            if r.status_code == 200 and len(r.content) > 3000:
                open(fn, "wb").write(r.content)
                return 1
            if r.status_code == 429:
                time.sleep(5 * (attempt + 1))
                continue
            return 0
        except requests.RequestException:
            time.sleep(2)
    return 0


MISSING = ["grapes","berries","broccoli","cauliflower","lettuce","spinach","radish","corn","pumpkin","herbs"]
for label in MISSING + [l for l in Q if l not in MISSING]:
    os.makedirs(os.path.join(OUT, label), exist_ok=True)
    have = len(os.listdir(os.path.join(OUT, label)))
    if have >= PER_CLASS:
        print(label, "cached", have, flush=True)
        continue
    urls = collect(label)
    with ThreadPoolExecutor(6) as ex:
        ok = sum(ex.map(download, [(label, u) for u in urls]))
    print(label, len(urls), "urls ->", ok, "images", flush=True)

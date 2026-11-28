"""Train the fruit & vegetable head on MobileNetV3-Large embeddings with 'bad phone camera' augmentation."""
import os, sys, json, glob, struct, shutil
import numpy as np
import cv2
from common import Embedder, gsd_split, load_rgb, center_square, softmax_train, topk_acc, MODEL

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
COMMONS = os.path.join(HERE, "commons")
ASSETS = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "out")
AUGS = 6
rng = np.random.default_rng(42)


def bad_camera(img):
    h, w = img.shape[:2]
    # random framing: off-centre crop at 35-100% of the short side, slight aspect change
    s = int(min(h, w) * rng.uniform(0.35, 1.0))
    ar = rng.uniform(0.8, 1.25)
    cw, ch = min(w, int(s * ar)), min(h, int(s / ar))
    x0 = rng.integers(0, w - cw + 1); y0 = rng.integers(0, h - ch + 1)
    out = img[y0:y0 + ch, x0:x0 + cw]
    out = cv2.resize(out, (256, 256), interpolation=cv2.INTER_AREA)
    if rng.random() < 0.5:
        out = out[:, ::-1]
    if rng.random() < 0.6:  # tilted phone
        M = cv2.getRotationMatrix2D((128, 128), rng.uniform(-35, 35), rng.uniform(1.0, 1.25))
        out = cv2.warpAffine(out, M, (256, 256), borderMode=cv2.BORDER_REFLECT)
    f = out.astype(np.float32)
    f *= rng.uniform(0.45, 1.35)                                   # exposure
    f = (f - 128) * rng.uniform(0.6, 1.3) + 128                    # contrast
    f *= np.array([rng.uniform(0.82, 1.18), 1.0, rng.uniform(0.82, 1.18)], np.float32)  # white balance
    f = 255 * np.clip(f / 255, 0, 1) ** rng.uniform(0.7, 1.4)      # gamma
    if rng.random() < 0.45:
        f += rng.normal(0, rng.uniform(3, 14), f.shape)             # sensor noise
    out = np.clip(f, 0, 255).astype(np.uint8)
    if rng.random() < 0.5:
        out = cv2.GaussianBlur(out, (0, 0), rng.uniform(0.6, 2.8))  # out of focus
    if rng.random() < 0.25:                                         # hand shake
        k = int(rng.integers(5, 13))
        ker = np.zeros((k, k), np.float32); ker[k // 2, :] = 1.0 / k
        ker = cv2.warpAffine(ker, cv2.getRotationMatrix2D((k / 2, k / 2), rng.uniform(0, 180), 1), (k, k))
        out = cv2.filter2D(out, -1, ker / max(ker.sum(), 1e-6))
    if rng.random() < 0.4:                                          # cheap sensor / digital zoom
        lo = int(rng.integers(48, 140))
        out = cv2.resize(cv2.resize(out, (lo, lo), interpolation=cv2.INTER_AREA), (256, 256), interpolation=cv2.INTER_LINEAR)
    if rng.random() < 0.6:                                          # heavy JPEG
        ok, enc = cv2.imencode(".jpg", out[:, :, ::-1], [cv2.IMWRITE_JPEG_QUALITY, int(rng.integers(12, 70))])
        out = cv2.imdecode(enc, cv2.IMREAD_COLOR)[:, :, ::-1]
    return np.ascontiguousarray(out)


emb = Embedder("unit")

# ---- data ----
gsd_train = gsd_split("train") + gsd_split("val")
gsd_test = gsd_split("test")
commons = {}
for d in sorted(glob.glob(os.path.join(COMMONS, "*"))):
    files = sorted(glob.glob(os.path.join(d, "*.jpg")))
    if files:
        commons[os.path.basename(d)] = files
labels = sorted(set(l for _, l in gsd_train) | set(commons))
idx = {l: i for i, l in enumerate(labels)}
print(len(labels), "classes:", labels, flush=True)

# clean Commons: drop images far from their class centroid (wrong search hits, drawings, dishes)
commons_train, commons_test = [], []
for label, files in commons.items():
    imgs, vecs = [], []
    for f in files:
        im = load_rgb(f)
        if im is None or min(im.shape[:2]) < 120:
            continue
        imgs.append(f); vecs.append(emb(center_square(im)))
    if len(vecs) < 8:
        continue
    V = np.array(vecs)
    gsd_vecs = [emb(center_square(load_rgb(p))) for p, l in gsd_train if l == label][:40]
    ref = np.mean(gsd_vecs, 0) if gsd_vecs else np.median(V, 0)
    for _ in range(2):
        ref = ref / np.linalg.norm(ref)
        sims = V @ ref
        keep = sims >= np.quantile(sims, 0.25)
        ref = V[keep].mean(0)
    kept = [f for f, k in zip(imgs, keep) if k]
    rng.shuffle(kept)
    n_test = max(3, len(kept) // 6)
    commons_test += [(f, label) for f in kept[:n_test]]
    commons_train += [(f, label) for f in kept[n_test:]]
    print(f"{label}: {len(files)} downloaded, {len(kept)} kept", flush=True)

train_items = gsd_train + commons_train
X, y = [], []
for n, (p, l) in enumerate(train_items):
    im = load_rgb(p)
    if im is None:
        continue
    X.append(emb(center_square(im))); y.append(idx[l])
    for _ in range(AUGS):
        X.append(emb(bad_camera(im))); y.append(idx[l])
    if n % 500 == 0:
        print(f"embedded {n}/{len(train_items)}", flush=True)
X = np.array(X, np.float32); y = np.array(y)


def eval_set(items, augment):
    Xe, ye = [], []
    for p, l in items:
        im = load_rgb(p)
        if im is None:
            continue
        Xe.append(emb(bad_camera(im) if augment else center_square(im))); ye.append(idx[l])
    return np.array(Xe, np.float32), np.array(ye)


# cache features for head experiments (clean + bad-camera eval sets)
_ev = {}
for _name, _items in (("gsd", gsd_test), ("commons", commons_test)):
    for _aug in (False, True):
        _ev[f"{_name}_{int(_aug)}"] = eval_set(_items, _aug)
np.savez(os.path.join(HERE, "features.npz"), X=X, y=y, labels=np.array(labels),
         **{f"{k}_X": v[0] for k, v in _ev.items()}, **{f"{k}_y": v[1] for k, v in _ev.items()})
W, b = softmax_train(X, y, len(labels), l2=3e-4, epochs=600, lr=0.03)
for name, items in (("GSD test (in-store)", gsd_test), ("Commons held-out", commons_test)):
    for aug in (False, True):
        Xe, ye = eval_set(items, aug)
        print(f"{name:22s} {'bad-camera' if aug else 'clean':10s} top1={topk_acc(W, b, Xe, ye, 1):.3f} top3={topk_acc(W, b, Xe, ye, 3):.3f} n={len(ye)}", flush=True)

# per-class recall on bad-camera held-out (commons + gsd)
Xe, ye = eval_set(gsd_test[::3] + commons_test, True)
pred = np.argmax(Xe @ W + b, 1)
print("per-class bad-camera top1:", {labels[c]: round(float(np.mean(pred[ye == c] == c)), 2) for c in range(len(labels)) if np.any(ye == c)})

# ---- export ----
os.makedirs(os.path.join(ASSETS, "ml"), exist_ok=True)
shutil.copyfile(MODEL, os.path.join(ASSETS, "ml", "produce_embedder_mnv3_large.tflite"))
with open(os.path.join(ASSETS, "ml", "produce_head.bin"), "wb") as f:
    f.write(b"SPH1")
    f.write(struct.pack("<ii", len(labels), X.shape[1]))
    f.write(np.ascontiguousarray(W.T, dtype="<f4").tobytes())   # [C][D]
    f.write(np.ascontiguousarray(b, dtype="<f4").tobytes())
with open(os.path.join(ASSETS, "ml", "produce_labels.json"), "w", encoding="utf-8") as f:
    json.dump({
        "embedder": "MediaPipe image_embedder MobileNetV3-Large float32 (Apache-2.0), input 224x224 RGB in [0,1]",
        "head": "softmax regression on L2-normalised 1280-d embeddings",
        "training_data": "GroceryStoreDataset (MIT) + Wikimedia Commons thumbnails, with bad-camera augmentation",
        "classes": labels,
    }, f, ensure_ascii=False, indent=2)
print("exported", len(labels), "classes to", ASSETS)

import os
import numpy as np
import cv2
from ai_edge_litert.interpreter import Interpreter

HERE = os.path.dirname(os.path.abspath(__file__))
MODEL = os.path.join(HERE, "dl", "mobilenet_v3_large.tflite")
GSD = os.path.join(HERE, "gsd", "GroceryStoreDataset-master", "dataset")

# GroceryStoreDataset coarse class -> Spiżarnia ingredient id (fruits & vegetables only)
GSD_MAP = {
    "Apple": "apples", "Avocado": "avocado", "Banana": "banana", "Kiwi": "kiwi", "Lemon": "lemon",
    "Lime": "lemon", "Melon": "watermelon", "Nectarine": "peach", "Peach": "peach", "Orange": "orange",
    "Satsumas": "mandarin", "Pear": "pear", "Pineapple": "pineapple", "Plum": "plum",
    "Cabbage": "cabbage", "Carrots": "carrot", "Cucumber": "cucumber", "Garlic": "garlic", "Ginger": "ginger",
    "Mushroom": "mushrooms", "Onion": "onion", "Pepper": "bell_pepper", "Potato": "potatoes",
    "Red-Beet": "beetroot", "Tomato": "tomatoes", "Zucchini": "zucchini",
}


class Embedder:
    def __init__(self, norm="unit"):
        self.it = Interpreter(model_path=MODEL, num_threads=8)
        self.it.allocate_tensors()
        self.inp = self.it.get_input_details()[0]["index"]
        self.out = self.it.get_output_details()[0]["index"]
        self.norm = norm

    def prep(self, rgb):
        x = cv2.resize(rgb, (224, 224), interpolation=cv2.INTER_AREA).astype(np.float32)
        if self.norm == "unit":
            x = x / 255.0
        elif self.norm == "sym":
            x = x / 127.5 - 1.0
        return x[None]

    def __call__(self, rgb):
        self.it.set_tensor(self.inp, self.prep(rgb))
        self.it.invoke()
        v = self.it.get_tensor(self.out)[0].astype(np.float32)
        return v / (np.linalg.norm(v) + 1e-8)


def center_square(rgb, frac=1.0):
    h, w = rgb.shape[:2]
    side = int(min(h, w) * frac)
    y0 = (h - side) // 2
    x0 = (w - side) // 2
    return rgb[y0:y0 + side, x0:x0 + side]


def load_rgb(path):
    arr = np.fromfile(path, dtype=np.uint8)
    bgr = cv2.imdecode(arr, cv2.IMREAD_COLOR)
    if bgr is None:
        return None
    return cv2.cvtColor(bgr, cv2.COLOR_BGR2RGB)


def gsd_split(name):
    out = []
    coarse = {}
    with open(os.path.join(GSD, "classes.csv"), encoding="utf-8") as f:
        next(f)
        for line in f:
            parts = line.strip().split(",")
            coarse[int(parts[1])] = parts[2]
    with open(os.path.join(GSD, f"{name}.txt"), encoding="utf-8") as f:
        for line in f:
            rel, cid, _ = [p.strip() for p in line.split(",")]
            label = GSD_MAP.get(coarse[int(cid)])
            if label:
                out.append((os.path.join(GSD, rel), label))
    return out


def softmax_train(X, y, n_cls, l2=1e-3, epochs=400, lr=0.05, seed=0):
    """Multinomial logistic regression with Adam (numpy only)."""
    rng = np.random.default_rng(seed)
    d = X.shape[1]
    W = rng.normal(0, 0.01, (d, n_cls)).astype(np.float32)
    b = np.zeros(n_cls, np.float32)
    mW = np.zeros_like(W); vW = np.zeros_like(W); mb = np.zeros_like(b); vb = np.zeros_like(b)
    Y = np.eye(n_cls, dtype=np.float32)[y]
    # class-balanced weights
    counts = np.bincount(y, minlength=n_cls).astype(np.float32)
    sw = (len(y) / (n_cls * np.maximum(counts, 1)))[y][:, None]
    for t in range(1, epochs + 1):
        z = X @ W + b
        z -= z.max(1, keepdims=True)
        p = np.exp(z); p /= p.sum(1, keepdims=True)
        g = (p - Y) * sw / len(y)
        gW = X.T @ g + l2 * W
        gb = g.sum(0)
        for prm, grd, m, v in ((W, gW, mW, vW), (b, gb, mb, vb)):
            m *= 0.9; m += 0.1 * grd
            v *= 0.999; v += 0.001 * grd * grd
            prm -= lr * (m / (1 - 0.9 ** t)) / (np.sqrt(v / (1 - 0.999 ** t)) + 1e-8)
    return W, b


def topk_acc(W, b, X, y, k):
    z = X @ W + b
    top = np.argsort(-z, 1)[:, :k]
    return float(np.mean([y[i] in top[i] for i in range(len(y))]))

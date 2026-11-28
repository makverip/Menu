"""Compare classifier heads on cached embeddings; export the best as produce_head.bin (SPH1 linear / SPH2 MLP)."""
import os, sys, struct
import numpy as np
from common import softmax_train

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = sys.argv[1]
F = np.load(os.path.join(HERE, "features.npz"))
X, y, labels = F["X"], F["y"], list(F["labels"])
C = len(labels)
sets = {k[:-2]: (F[k], F[k[:-2] + "_y"]) for k in F.files if k.endswith("_X") and k != "X"}


def mlp_train(X, y, hidden=512, l2=1e-4, epochs=40, lr=2e-3, bs=256, seed=0):
    rng = np.random.default_rng(seed)
    d = X.shape[1]
    P = {"W1": rng.normal(0, np.sqrt(2 / d), (d, hidden)).astype(np.float32), "b1": np.zeros(hidden, np.float32),
         "W2": rng.normal(0, np.sqrt(1 / hidden), (hidden, C)).astype(np.float32), "b2": np.zeros(C, np.float32)}
    M = {k: np.zeros_like(v) for k, v in P.items()}; V = {k: np.zeros_like(v) for k, v in P.items()}
    counts = np.bincount(y, minlength=C).astype(np.float32)
    cw = len(y) / (C * np.maximum(counts, 1))
    t = 0
    for ep in range(epochs):
        order = rng.permutation(len(y))
        for s in range(0, len(y), bs):
            i = order[s:s + bs]
            xb = X[i] + rng.normal(0, 0.01, (len(i), d)).astype(np.float32)  # feature noise
            h = np.maximum(xb @ P["W1"] + P["b1"], 0)
            if True:  # dropout 0.3
                mask = (rng.random(h.shape) > 0.3).astype(np.float32) / 0.7
                h = h * mask
            z = h @ P["W2"] + P["b2"]; z -= z.max(1, keepdims=True)
            p = np.exp(z); p /= p.sum(1, keepdims=True)
            g = p; g[np.arange(len(i)), y[i]] -= 1; g *= cw[y[i]][:, None] / len(i)
            G = {"W2": h.T @ g + l2 * P["W2"], "b2": g.sum(0)}
            gh = (g @ P["W2"].T) * (h > 0) * mask
            G["W1"] = xb.T @ gh + l2 * P["W1"]; G["b1"] = gh.sum(0)
            t += 1
            lr_t = lr * 0.5 * (1 + np.cos(np.pi * ep / epochs))
            for k in P:
                M[k] = 0.9 * M[k] + 0.1 * G[k]; V[k] = 0.999 * V[k] + 0.001 * G[k] ** 2
                P[k] -= lr_t * (M[k] / (1 - 0.9 ** t)) / (np.sqrt(V[k] / (1 - 0.999 ** t)) + 1e-8)
    return P


def logits_linear(W, b, Xe): return Xe @ W + b
def logits_mlp(P, Xe): return np.maximum(Xe @ P["W1"] + P["b1"], 0) @ P["W2"] + P["b2"]


def report(name, fn):
    row = [name]
    score = 0
    for k in sorted(sets):
        Xe, ye = sets[k]
        z = fn(Xe); top = np.argsort(-z, 1)[:, :3]
        t1 = np.mean(top[:, 0] == ye); t3 = np.mean([ye[i] in top[i] for i in range(len(ye))])
        row.append(f"{k}:{t1:.3f}/{t3:.3f}"); score += t1 + t3
    lem = labels.index("lemon")
    Xe, ye = sets["commons_1"]; z = fn(Xe)
    row.append(f"lemon_bad_top1={np.mean(np.argmax(z[ye == lem], 1) == lem):.2f}")
    print("  ".join(row), flush=True)
    return score


results = {}
for l2 in (1e-4, 3e-4, 1e-3):
    W, b = softmax_train(X, y, C, l2=l2, epochs=600, lr=0.03)
    results[("lin", l2)] = (report(f"linear l2={l2}", lambda Z: logits_linear(W, b, Z)), ("lin", W, b))
for hidden, l2 in ((512, 1e-4), (768, 3e-4)):
    P = mlp_train(X, y, hidden=hidden, l2=l2)
    results[("mlp", hidden, l2)] = (report(f"mlp h={hidden} l2={l2}", lambda Z: logits_mlp(P, Z)), ("mlp", P))

best_key = max(results, key=lambda k: results[k][0])
print("best:", best_key, flush=True)
kind = results[best_key][1]
with open(os.path.join(OUT, "ml", "produce_head.bin"), "wb") as f:
    if kind[0] == "lin":
        _, W, b = kind
        f.write(b"SPH1"); f.write(struct.pack("<ii", C, W.shape[0]))
        f.write(np.ascontiguousarray(W.T, "<f4").tobytes()); f.write(np.ascontiguousarray(b, "<f4").tobytes())
    else:
        P = kind[1]
        d, h = P["W1"].shape
        f.write(b"SPH2"); f.write(struct.pack("<iii", C, d, h))
        f.write(np.ascontiguousarray(P["W1"].T, "<f4").tobytes())   # [H][D]
        f.write(np.ascontiguousarray(P["b1"], "<f4").tobytes())
        f.write(np.ascontiguousarray(P["W2"].T, "<f4").tobytes())   # [C][H]
        f.write(np.ascontiguousarray(P["b2"], "<f4").tobytes())
print("wrote", kind[0], "head", os.path.getsize(os.path.join(OUT, "ml", "produce_head.bin")), "bytes")

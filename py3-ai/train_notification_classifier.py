import argparse
import json
import math
import os
from dataclasses import dataclass
from typing import Dict, List, Tuple


# Pure-Python baseline trainer for notification classification.
# - Feature: hashing bag-of-words over character n-grams (good default for Chinese)
# - Classifier: multinomial logistic regression trained with SGD
# - Output: JSON model consumable by Android (Kotlin)


LABELS = ["新闻", "广告", "社交", "系统", "其他"]
LABEL_TO_ID = {name: i for i, name in enumerate(LABELS)}


@dataclass
class Example:
    text: str
    label_id: int


def read_jsonl(path: str) -> List[Example]:
    items: List[Example] = []
    with open(path, "r", encoding="utf-8") as f:
        for line_no, line in enumerate(f, start=1):
            line = line.strip()
            if not line:
                continue
            obj = json.loads(line)
            label = obj.get("label")
            text = obj.get("text")
            if not isinstance(text, str) or not isinstance(label, str):
                raise ValueError(f"Invalid jsonl at line {line_no}")
            if label not in LABEL_TO_ID:
                raise ValueError(f"Unknown label '{label}' at line {line_no}")
            items.append(Example(text=text, label_id=LABEL_TO_ID[label]))
    if not items:
        raise ValueError("No training data found")
    return items


def _fnv1a_32(s: str) -> int:
    # FNV-1a 32-bit
    h = 2166136261
    for ch in s:
        h ^= ord(ch) & 0xFF
        h = (h * 16777619) & 0xFFFFFFFF
    return h


def extract_features(text: str, num_buckets: int, char_ngrams: Tuple[int, int]) -> Dict[int, float]:
    t = text.strip().lower()
    feats: Dict[int, float] = {}

    min_n, max_n = char_ngrams
    if min_n <= 0 or max_n < min_n:
        raise ValueError("Invalid char_ngrams")

    # character ngrams
    t2 = t[:400]
    L = len(t2)
    for n in range(min_n, max_n + 1):
        if L < n:
            continue
        for i in range(0, L - n + 1):
            gram = t2[i : i + n]
            if gram.isspace():
                continue
            idx = _fnv1a_32(gram) % num_buckets
            feats[idx] = feats.get(idx, 0.0) + 1.0

    # word-ish tokens (for latin/digits/_-.)
    buf: List[str] = []
    for ch in t2:
        if ch.isalnum() or ch in ["_", "-", "."]:
            buf.append(ch)
        else:
            if buf:
                tok = "".join(buf)
                idx = _fnv1a_32("w:" + tok) % num_buckets
                feats[idx] = feats.get(idx, 0.0) + 1.0
                buf = []
    if buf:
        tok = "".join(buf)
        idx = _fnv1a_32("w:" + tok) % num_buckets
        feats[idx] = feats.get(idx, 0.0) + 1.0

    # L2 normalize
    norm = math.sqrt(sum(v * v for v in feats.values()))
    if norm > 0:
        for k in list(feats.keys()):
            feats[k] = feats[k] / norm

    return feats


def softmax(logits: List[float]) -> List[float]:
    m = max(logits)
    exps = [math.exp(x - m) for x in logits]
    s = sum(exps)
    return [e / s for e in exps]


def train(
    data: List[Example],
    num_buckets: int,
    char_ngrams: Tuple[int, int],
    lr: float,
    epochs: int,
    l2: float,
    seed: int,
) -> Tuple[List[float], List[List[float]]]:
    import random

    random.seed(seed)

    num_classes = len(LABELS)
    W = [[0.0 for _ in range(num_buckets)] for _ in range(num_classes)]
    b = [0.0 for _ in range(num_classes)]

    indices = list(range(len(data)))

    for _ep in range(epochs):
        random.shuffle(indices)
        for idx in indices:
            ex = data[idx]
            x = extract_features(ex.text, num_buckets=num_buckets, char_ngrams=char_ngrams)

            logits = [b[c] for c in range(num_classes)]
            for c in range(num_classes):
                s = logits[c]
                wc = W[c]
                for j, v in x.items():
                    s += wc[j] * v
                logits[c] = s

            probs = softmax(logits)
            y = ex.label_id

            # gradients: (p - y_onehot)
            for c in range(num_classes):
                grad = probs[c] - (1.0 if c == y else 0.0)
                b[c] -= lr * grad
                wc = W[c]
                for j, v in x.items():
                    wc[j] -= lr * (grad * v + l2 * wc[j])

    return b, W


def evaluate(data: List[Example], b: List[float], W: List[List[float]], num_buckets: int, char_ngrams: Tuple[int, int]) -> float:
    correct = 0
    for ex in data:
        x = extract_features(ex.text, num_buckets=num_buckets, char_ngrams=char_ngrams)
        logits = [b[c] for c in range(len(LABELS))]
        for c in range(len(LABELS)):
            s = logits[c]
            wc = W[c]
            for j, v in x.items():
                s += wc[j] * v
            logits[c] = s
        pred = max(range(len(LABELS)), key=lambda c: logits[c])
        if pred == ex.label_id:
            correct += 1
    return correct / max(len(data), 1)


def export_model(path: str, b: List[float], W: List[List[float]], num_buckets: int, char_ngrams: Tuple[int, int]) -> None:
    obj = {
        "version": 1,
        "labels": LABELS,
        "num_buckets": num_buckets,
        "char_ngrams": [char_ngrams[0], char_ngrams[1]],
        "bias": b,
        "weights": W,
    }
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--train", default="notification_train.jsonl")
    ap.add_argument("--out", default="out/notify_cls_kotlin/notification_model.json")
    ap.add_argument("--num-buckets", type=int, default=2048)
    ap.add_argument("--min-n", type=int, default=2)
    ap.add_argument("--max-n", type=int, default=3)
    ap.add_argument("--lr", type=float, default=0.5)
    ap.add_argument("--epochs", type=int, default=60)
    ap.add_argument("--l2", type=float, default=1e-4)
    ap.add_argument("--seed", type=int, default=42)

    args = ap.parse_args()

    data = read_jsonl(args.train)
    b, W = train(
        data=data,
        num_buckets=args.num_buckets,
        char_ngrams=(args.min_n, args.max_n),
        lr=args.lr,
        epochs=args.epochs,
        l2=args.l2,
        seed=args.seed,
    )

    acc = evaluate(data, b=b, W=W, num_buckets=args.num_buckets, char_ngrams=(args.min_n, args.max_n))
    # stdout may be swallowed in some environments; keep print anyway.
    print(f"train_acc={acc:.3f}")

    export_model(args.out, b=b, W=W, num_buckets=args.num_buckets, char_ngrams=(args.min_n, args.max_n))
    print(f"wrote {args.out}")


if __name__ == "__main__":
    main()

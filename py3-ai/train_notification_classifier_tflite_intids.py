"""Train a notification classifier and export a TFLite model WITHOUT Select TF Ops.

This version avoids TextVectorization/Ragged/Flex ops (which can be unstable on some Android runtimes)
by exporting a model that takes int32 token ids as input.

Labels (fixed order): courier, food, social, news, ads

Data CSV format:
text,label
...

Output:
  out_dir/
    - model_intids.tflite
    - labels.txt
    - vocab.txt

Tokenizer:
- lower
- strip punctuation (simple regex)
- split whitespace
- vocab built from training data tokens
- ids: 0=PAD, 1=OOV, 2..N vocab
- input shape: [1, seq_len] int32

Usage:
  python train_notification_classifier_tflite_intids.py \
    --train_csv data/notifications_train.sample.csv \
    --out_dir out/notify_cls_intids
"""

from __future__ import annotations

import argparse
import os
import re
from dataclasses import dataclass

import numpy as np
import pandas as pd
import tensorflow as tf

LABELS = ["courier", "food", "social", "news", "ads"]


@dataclass
class Config:
    vocab_size: int = 8000  # includes PAD/OOV internally; effective tokens will be min(vocab_size, unique+2)
    seq_len: int = 48
    embed_dim: int = 64
    dropout: float = 0.2
    batch_size: int = 64
    epochs: int = 8
    lr: float = 3e-4
    seed: int = 42


_PUNCT_RE = re.compile(r"[^\w\s]", re.UNICODE)


def normalize(text: str) -> str:
    text = text.lower()
    text = _PUNCT_RE.sub(" ", text)
    text = re.sub(r"\s+", " ", text).strip()
    return text


def tokenize(text: str) -> list[str]:
    t = normalize(text)
    if not t:
        return []
    return t.split(" ")


def read_csv(path: str) -> tuple[list[str], np.ndarray]:
    df = pd.read_csv(path)
    if "text" not in df.columns or "label" not in df.columns:
        raise ValueError("CSV must have columns: text,label")

    texts = df["text"].astype(str).tolist()
    label_strs = df["label"].astype(str).tolist()

    label_to_idx = {l: i for i, l in enumerate(LABELS)}
    try:
        y = np.array([label_to_idx[s] for s in label_strs], dtype=np.int64)
    except KeyError as e:
        raise ValueError(f"Unknown label in data: {e}. Allowed: {LABELS}")

    return texts, y


def build_vocab(texts: list[str], max_vocab: int) -> list[str]:
    # Reserve: 0=PAD, 1=OOV
    freq: dict[str, int] = {}
    for tx in texts:
        for tok in tokenize(tx):
            freq[tok] = freq.get(tok, 0) + 1

    # sort by (freq desc, token asc)
    items = sorted(freq.items(), key=lambda kv: (-kv[1], kv[0]))
    tokens = [t for (t, _) in items][: max(0, max_vocab - 2)]
    return tokens


def encode(text: str, vocab_index: dict[str, int], seq_len: int) -> np.ndarray:
    ids = np.zeros((seq_len,), dtype=np.int32)
    toks = tokenize(text)
    for i, tok in enumerate(toks[:seq_len]):
        ids[i] = vocab_index.get(tok, 1)  # OOV=1
    return ids


def make_xy(texts: list[str], y: np.ndarray, vocab_index: dict[str, int], seq_len: int) -> tuple[np.ndarray, np.ndarray]:
    x = np.stack([encode(t, vocab_index, seq_len) for t in texts], axis=0)
    return x, y


def make_dataset(x: np.ndarray, y: np.ndarray, batch_size: int, seed: int, shuffle: bool) -> tf.data.Dataset:
    ds = tf.data.Dataset.from_tensor_slices((x, y))
    if shuffle:
        ds = ds.shuffle(buffer_size=min(len(x), 20000), seed=seed, reshuffle_each_iteration=True)
    ds = ds.batch(batch_size).prefetch(tf.data.AUTOTUNE)
    return ds


def build_model(cfg: Config, vocab_size_effective: int) -> tf.keras.Model:
    inputs = tf.keras.Input(shape=(cfg.seq_len,), dtype=tf.int32, name="token_ids")
    x = tf.keras.layers.Embedding(vocab_size_effective, cfg.embed_dim, name="embed")(inputs)
    x = tf.keras.layers.GlobalAveragePooling1D()(x)
    x = tf.keras.layers.Dropout(cfg.dropout)(x)
    x = tf.keras.layers.Dense(64, activation="relu")(x)
    x = tf.keras.layers.Dropout(cfg.dropout)(x)
    outputs = tf.keras.layers.Dense(len(LABELS), activation="softmax", name="probs")(x)
    return tf.keras.Model(inputs=inputs, outputs=outputs, name="notify_text_classifier_intids")


def export_saved_model(model: tf.keras.Model, out_dir: str) -> str:
    saved_dir = os.path.join(out_dir, "saved_model")
    if tf.io.gfile.exists(saved_dir):
        tf.io.gfile.rmtree(saved_dir)
    model.export(saved_dir)
    return saved_dir


def export_tflite(saved_model_dir: str, out_path: str) -> None:
    converter = tf.lite.TFLiteConverter.from_saved_model(saved_model_dir)
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
    tflite = converter.convert()
    with open(out_path, "wb") as f:
        f.write(tflite)


def write_labels(out_dir: str) -> None:
    with open(os.path.join(out_dir, "labels.txt"), "w", encoding="utf-8") as f:
        for l in LABELS:
            f.write(l + "\n")


def write_vocab(out_dir: str, vocab_tokens: list[str]) -> None:
    with open(os.path.join(out_dir, "vocab.txt"), "w", encoding="utf-8") as f:
        f.write("<PAD>\n")
        f.write("<OOV>\n")
        for t in vocab_tokens:
            f.write(t + "\n")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--train_csv", required=True)
    ap.add_argument("--val_csv", required=False)
    ap.add_argument("--out_dir", required=True)

    ap.add_argument("--epochs", type=int, default=Config.epochs)
    ap.add_argument("--batch_size", type=int, default=Config.batch_size)
    ap.add_argument("--vocab_size", type=int, default=Config.vocab_size)
    ap.add_argument("--seq_len", type=int, default=Config.seq_len)
    ap.add_argument("--embed_dim", type=int, default=Config.embed_dim)
    ap.add_argument("--dropout", type=float, default=Config.dropout)
    ap.add_argument("--lr", type=float, default=Config.lr)

    args = ap.parse_args()
    cfg = Config(
        vocab_size=args.vocab_size,
        seq_len=args.seq_len,
        embed_dim=args.embed_dim,
        dropout=args.dropout,
        batch_size=args.batch_size,
        epochs=args.epochs,
        lr=args.lr,
    )

    os.makedirs(args.out_dir, exist_ok=True)
    tf.keras.utils.set_random_seed(cfg.seed)

    train_texts, train_y = read_csv(args.train_csv)

    if args.val_csv:
        val_texts, val_y = read_csv(args.val_csv)
    else:
        n = len(train_texts)
        idx = np.arange(n)
        np.random.shuffle(idx)
        cut = int(n * 0.9)
        tr, va = idx[:cut], idx[cut:]
        val_texts = [train_texts[i] for i in va]
        val_y = train_y[va]
        train_texts = [train_texts[i] for i in tr]
        train_y = train_y[tr]

    vocab_tokens = build_vocab(train_texts, cfg.vocab_size)
    vocab_size_effective = len(vocab_tokens) + 2
    vocab_index = {tok: i + 2 for i, tok in enumerate(vocab_tokens)}

    model = build_model(cfg, vocab_size_effective=vocab_size_effective)
    model.compile(
        optimizer=tf.keras.optimizers.Adam(learning_rate=cfg.lr),
        loss=tf.keras.losses.SparseCategoricalCrossentropy(),
        metrics=["accuracy"],
    )

    x_train, y_train = make_xy(train_texts, train_y, vocab_index, cfg.seq_len)
    x_val, y_val = make_xy(val_texts, val_y, vocab_index, cfg.seq_len)

    ds_train = make_dataset(x_train, y_train, batch_size=cfg.batch_size, seed=cfg.seed, shuffle=True)
    ds_val = make_dataset(x_val, y_val, batch_size=cfg.batch_size, seed=cfg.seed, shuffle=False)

    callbacks = [
        tf.keras.callbacks.EarlyStopping(monitor="val_accuracy", patience=2, restore_best_weights=True)
    ]

    model.fit(ds_train, validation_data=ds_val, epochs=cfg.epochs, callbacks=callbacks, verbose=2)

    def eval_split(name: str, x: np.ndarray, y: np.ndarray) -> None:
        probs = model.predict(x, batch_size=cfg.batch_size, verbose=0)
        pred = probs.argmax(axis=1)

        acc = float((pred == y).mean()) if len(y) else 0.0
        print(f"\n[{name}] accuracy={acc:.4f}  n={len(y)}")

        # Confusion matrix
        cm = np.zeros((len(LABELS), len(LABELS)), dtype=np.int64)
        for yt, yp in zip(y, pred):
            cm[int(yt), int(yp)] += 1

        print(f"[{name}] confusion_matrix rows=true cols=pred")
        header = "          " + " ".join([f"{l:>8}" for l in LABELS])
        print(header)
        for i, l in enumerate(LABELS):
            row = " ".join([f"{cm[i, j]:8d}" for j in range(len(LABELS))])
            print(f"{l:>8}  {row}")

        # Per-class precision/recall
        print(f"[{name}] per-class metrics")
        for i, l in enumerate(LABELS):
            tp = cm[i, i]
            fp = cm[:, i].sum() - tp
            fn = cm[i, :].sum() - tp
            prec = tp / (tp + fp) if (tp + fp) > 0 else 0.0
            rec = tp / (tp + fn) if (tp + fn) > 0 else 0.0
            print(f"  {l:>8}  precision={prec:.3f} recall={rec:.3f} support={cm[i, :].sum()}")

    eval_split("train", x_train, y_train)
    eval_split("val", x_val, y_val)

    # Sanity-check a few predictions before exporting
    print("\n[samples] predictions")
    sample_texts = [
        "你的快递已送达，请到驿站取件",
        "外卖已送达，请及时取餐",
        "好友发来新消息",
        "突发新闻：本地发布最新通知",
        "限时优惠：点击领取红包",
    ]
    sample_x = np.stack([encode(t, vocab_index, cfg.seq_len) for t in sample_texts], axis=0)
    sample_probs = model.predict(sample_x, batch_size=cfg.batch_size, verbose=0)
    for t, p in zip(sample_texts, sample_probs):
        top = int(p.argmax())
        print(f"  text={t} -> {LABELS[top]}  probs={np.round(p, 3)}")

    write_labels(args.out_dir)
    write_vocab(args.out_dir, vocab_tokens)

    saved_dir = export_saved_model(model, args.out_dir)
    export_tflite(saved_dir, os.path.join(args.out_dir, "model_intids.tflite"))

    print("done")
    print("out_dir:", args.out_dir)


if __name__ == "__main__":
    main()

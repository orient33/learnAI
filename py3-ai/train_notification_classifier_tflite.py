"""Train a small notification text classifier and export a TFLite model.

Labels (fixed order):
- courier  (快递)
- food     (外卖)
- social   (社交)
- news     (新闻)
- ads      (广告)

Data format (CSV):
text,label
"您的快递已放入驿站，凭取件码领取",courier
"外卖已送达，请及时取餐",food
...

Usage:
  python train_notification_classifier_tflite.py \
    --train_csv data/notifications_train.csv \
    --val_csv data/notifications_val.csv \
    --out_dir out/notify_cls

Outputs:
  out/notify_cls/
    - saved_model/            (TF SavedModel)
    - model_fp32.tflite       (TFLite float)
    - model_int8.tflite       (TFLite int8, optional)
    - labels.txt              (labels in index order)

Notes:
- This script embeds TextVectorization inside the model, so Android can feed STRING input.
- Keep texts short and domain-specific for best results.
"""

from __future__ import annotations

import argparse
import os
from dataclasses import dataclass

import numpy as np
import pandas as pd
import tensorflow as tf

LABELS = ["courier", "food", "social", "news", "ads"]


@dataclass
class Config:
    vocab_size: int = 8000
    seq_len: int = 48
    embed_dim: int = 64
    dropout: float = 0.2
    batch_size: int = 64
    epochs: int = 8
    lr: float = 3e-4
    seed: int = 42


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


def make_dataset(texts: list[str], y: np.ndarray, batch_size: int, shuffle: bool) -> tf.data.Dataset:
    ds = tf.data.Dataset.from_tensor_slices((texts, y))
    if shuffle:
        ds = ds.shuffle(buffer_size=min(len(texts), 20000), seed=42, reshuffle_each_iteration=True)
    ds = ds.batch(batch_size)
    ds = ds.prefetch(tf.data.AUTOTUNE)
    return ds


def build_model(cfg: Config) -> tuple[tf.keras.Model, tf.keras.layers.TextVectorization]:
    text_vec = tf.keras.layers.TextVectorization(
        max_tokens=cfg.vocab_size,
        output_mode="int",
        output_sequence_length=cfg.seq_len,
        standardize="lower_and_strip_punctuation",
        split="whitespace",
    )

    inputs = tf.keras.Input(shape=(), dtype=tf.string, name="text")
    x = text_vec(inputs)
    x = tf.keras.layers.Embedding(cfg.vocab_size, cfg.embed_dim, name="embed")(x)
    x = tf.keras.layers.GlobalAveragePooling1D()(x)
    x = tf.keras.layers.Dropout(cfg.dropout)(x)
    x = tf.keras.layers.Dense(64, activation="relu")(x)
    x = tf.keras.layers.Dropout(cfg.dropout)(x)
    outputs = tf.keras.layers.Dense(len(LABELS), activation="softmax", name="probs")(x)

    model = tf.keras.Model(inputs=inputs, outputs=outputs, name="notify_text_classifier")
    return model, text_vec


def export_saved_model(model: tf.keras.Model, out_dir: str) -> str:
    saved_dir = os.path.join(out_dir, "saved_model")

    # TF 2.16 + Keras 3: prefer `model.export()` for SavedModel.
    # This avoids some Trackable/DictWrapper edge cases seen with tf.saved_model.save(model,...).
    if tf.io.gfile.exists(saved_dir):
        tf.io.gfile.rmtree(saved_dir)

    model.export(saved_dir)
    return saved_dir


def export_tflite_fp32(saved_model_dir: str, out_path: str) -> None:
    converter = tf.lite.TFLiteConverter.from_saved_model(saved_model_dir)
    converter.target_spec.supported_ops = [
        tf.lite.OpsSet.TFLITE_BUILTINS,
        tf.lite.OpsSet.SELECT_TF_OPS,  # for TextVectorization/string ops
    ]
    tflite = converter.convert()
    with open(out_path, "wb") as f:
        f.write(tflite)


def export_tflite_int8(saved_model_dir: str, out_path: str, rep_texts: list[str], cfg: Config) -> None:
    # NOTE: With SELECT_TF_OPS/string input, full int8 may not be achievable.
    # This keeps the hook here; if conversion fails, stick to fp32.
    converter = tf.lite.TFLiteConverter.from_saved_model(saved_model_dir)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.target_spec.supported_ops = [
        tf.lite.OpsSet.TFLITE_BUILTINS,
        tf.lite.OpsSet.SELECT_TF_OPS,
    ]

    def rep_dataset():
        for t in rep_texts[:500]:
            yield [tf.convert_to_tensor(t)]

    converter.representative_dataset = rep_dataset
    tflite = converter.convert()
    with open(out_path, "wb") as f:
        f.write(tflite)


def write_labels(out_dir: str) -> None:
    with open(os.path.join(out_dir, "labels.txt"), "w", encoding="utf-8") as f:
        for l in LABELS:
            f.write(l + "\n")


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
        # quick split
        n = len(train_texts)
        idx = np.arange(n)
        np.random.shuffle(idx)
        cut = int(n * 0.9)
        tr, va = idx[:cut], idx[cut:]
        val_texts = [train_texts[i] for i in va]
        val_y = train_y[va]
        train_texts = [train_texts[i] for i in tr]
        train_y = train_y[tr]

    model, text_vec = build_model(cfg)
    text_vec.adapt(tf.data.Dataset.from_tensor_slices(train_texts).batch(256))

    model.compile(
        optimizer=tf.keras.optimizers.Adam(learning_rate=cfg.lr),
        loss=tf.keras.losses.SparseCategoricalCrossentropy(),
        metrics=["accuracy"],
    )

    ds_train = make_dataset(train_texts, train_y, cfg.batch_size, shuffle=True)
    ds_val = make_dataset(val_texts, val_y, cfg.batch_size, shuffle=False)

    callbacks = [
        tf.keras.callbacks.EarlyStopping(monitor="val_accuracy", patience=2, restore_best_weights=True)
    ]

    model.fit(
        ds_train,
        validation_data=ds_val,
        epochs=cfg.epochs,
        callbacks=callbacks,
        verbose=2,
    )

    # Export
    write_labels(args.out_dir)
    saved_dir = export_saved_model(model, args.out_dir)

    export_tflite_fp32(saved_dir, os.path.join(args.out_dir, "model_fp32.tflite"))

    try:
        export_tflite_int8(saved_dir, os.path.join(args.out_dir, "model_int8.tflite"), train_texts, cfg)
    except Exception as e:
        print("[warn] int8 export failed, keep fp32 only:", e)

    print("done")
    print("out_dir:", args.out_dir)


if __name__ == "__main__":
    main()

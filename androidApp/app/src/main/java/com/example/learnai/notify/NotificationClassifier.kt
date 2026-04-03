package com.example.learnai.notify

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

data class NotificationClassScore(
    val label: String,
    val score: Float,
)

data class NotificationClassifierModel(
    val version: Int,
    val labels: List<String>,
    val numBuckets: Int,
    val charNgrams: IntRange,
    val bias: FloatArray,
    val weights: Array<FloatArray>,
)

class NotificationClassifier(
    private val model: NotificationClassifierModel,
) {
    fun predictTopK(text: String, k: Int = 3): List<NotificationClassScore> {
        val feats = extractFeatures(text)

        val numClasses = model.labels.size
        val logits = FloatArray(numClasses) { c -> model.bias[c] }

        for (c in 0 until numClasses) {
            val wc = model.weights[c]
            var s = logits[c]

            // feats is [idx0, val0, idx1, val1, ...]
            var i = 0
            while (i + 1 < feats.size) {
                val idx = feats[i].toInt()
                val v = feats[i + 1]
                if (idx in 0 until wc.size) {
                    s += wc[idx] * v
                }
                i += 2
            }

            logits[c] = s
        }

        val probs = softmax(logits)

        val pairs = model.labels.mapIndexed { i, label ->
            NotificationClassScore(label = label, score = probs[i])
        }

        return pairs.sortedByDescending { it.score }.take(k.coerceIn(1, pairs.size))
    }

    /**
     * Returns a compact array [idx0, val0, idx1, val1, ...] with L2-normalized feature values.
     */
    private fun extractFeatures(text: String): FloatArray {
        val t = text.trim().lowercase()
        val t2 = if (t.length > 400) t.substring(0, 400) else t

        val counts = HashMap<Int, Float>(256)

        // char n-grams
        val minN = model.charNgrams.first
        val maxN = model.charNgrams.last
        val L = t2.length
        for (n in minN..maxN) {
            if (L < n) continue
            for (i in 0..(L - n)) {
                val gram = t2.substring(i, i + n)
                if (gram.isBlank()) continue
                val idx = (fnv1a32(gram) % model.numBuckets).toInt()
                counts[idx] = (counts[idx] ?: 0f) + 1f
            }
        }

        // word-ish tokens for latin/digits/_-.
        val buf = StringBuilder()
        fun flush() {
            if (buf.isEmpty()) return
            val tok = buf.toString()
            buf.clear()
            val idx = (fnv1a32("w:$tok") % model.numBuckets).toInt()
            counts[idx] = (counts[idx] ?: 0f) + 1f
        }

        for (ch in t2) {
            if (ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '.') {
                buf.append(ch)
            } else {
                flush()
            }
        }
        flush()

        // L2 normalize
        var sumSq = 0.0
        for (v in counts.values) {
            sumSq += (v * v)
        }
        val norm = sqrt(sumSq).toFloat()

        val out = FloatArray(counts.size * 2)
        var p = 0
        for ((idx, v) in counts) {
            out[p++] = idx.toFloat()
            out[p++] = if (norm > 0f) v / norm else v
        }
        return out
    }

    private fun softmax(logits: FloatArray): FloatArray {
        var max = Float.NEGATIVE_INFINITY
        for (x in logits) if (x > max) max = x

        var sum = 0.0
        val exps = FloatArray(logits.size)
        for (i in logits.indices) {
            val e = exp((logits[i] - max).toDouble()).toFloat()
            exps[i] = e
            sum += e
        }

        if (sum <= 0.0) {
            val uni = 1f / logits.size
            return FloatArray(logits.size) { uni }
        }

        val inv = (1.0 / sum).toFloat()
        return FloatArray(logits.size) { i -> exps[i] * inv }
    }

    private fun fnv1a32(s: String): Long {
        var h = 2166136261L
        for (ch in s) {
            h = h xor (ch.code and 0xFF).toLong()
            h = (h * 16777619L) and 0xFFFFFFFFL
        }
        return h
    }
}

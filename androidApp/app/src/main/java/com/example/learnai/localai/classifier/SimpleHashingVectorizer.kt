package com.example.learnai.localai.classifier

/**
 * Minimal, model-agnostic text -> float vector preprocessor.
 *
 * This is intentionally simple to make the demo runnable with a public TFLite model that
 * expects a fixed-size float input. For a production notification classifier you will likely
 * replace this with a proper tokenizer (WordPiece/SentencePiece/etc.) that matches your model.
 */
object SimpleHashingVectorizer {
    fun vectorize(text: String, dim: Int, maxLen: Int, lowerCase: Boolean): FloatArray {
        if (dim <= 0) return FloatArray(0)

        val normalized = if (lowerCase) text.lowercase() else text
        val tokens = normalized
            .split(Regex("\\s+"))
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(maxLen)
            .toList()

        val v = FloatArray(dim)
        if (tokens.isEmpty()) return v

        for (t in tokens) {
            val idx = (t.hashCode() and Int.MAX_VALUE) % dim
            v[idx] += 1f
        }

        // L2 normalize (avoid div-by-zero)
        var norm = 0f
        for (x in v) norm += x * x
        norm = kotlin.math.sqrt(norm)
        if (norm > 0f) {
            for (i in v.indices) v[i] /= norm
        }

        return v
    }
}

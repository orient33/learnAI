package com.example.learnai.localai.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TfliteFloatVectorTextClassifierTest {
    @Test
    fun buildTopK_filtersByThreshold_sortsAndTakesTopK() {
        val labels = listOf("a", "b", "c", "d")
        val probs = floatArrayOf(0.1f, 0.9f, 0.2f, 0.8f)

        val out = TfliteFloatVectorTextClassifier.buildTopK(
            labels = labels,
            probs = probs,
            topK = 2,
            threshold = 0.15f,
        )

        assertEquals(2, out.size)
        assertEquals("b", out[0].label)
        assertEquals(0.9f, out[0].score)
        assertEquals("d", out[1].label)
        assertEquals(0.8f, out[1].score)
    }

    @Test
    fun vectorize_isDeterministic_andNormalized() {
        val v1 = SimpleHashingVectorizer.vectorize("hello world hello", dim = 16, maxLen = 256, lowerCase = true)
        val v2 = SimpleHashingVectorizer.vectorize("hello world hello", dim = 16, maxLen = 256, lowerCase = true)
        assertTrue(v1.contentEquals(v2))

        var norm = 0f
        for (x in v1) norm += x * x
        norm = kotlin.math.sqrt(norm)
        assertTrue(norm == 0f || (norm > 0.99f && norm < 1.01f))
    }
}

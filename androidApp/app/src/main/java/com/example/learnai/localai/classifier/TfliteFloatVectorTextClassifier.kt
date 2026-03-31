package com.example.learnai.localai.classifier

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.Closeable

/**
 * Text classifier for a TFLite model that takes int32 token ids input.
 *
 * Input:  [1, seqLen] int32 (token_ids)
 * Output: [1, numLabels] float32 (probabilities)
 */
class TfliteFloatVectorTextClassifier(
    context: Context,
    modelAssetPath: String = AssetTextClassifierModel.DEFAULT_MODEL_ASSET,
    labelsAssetPath: String = AssetTextClassifierModel.DEFAULT_LABELS_ASSET,
    vocabAssetPath: String = AssetTextClassifierModel.DEFAULT_VOCAB_ASSET,
    private val seqLen: Int = 48,
) : TextClassifier, Closeable {

    companion object {
        fun buildTopK(
            labels: List<String>,
            probs: FloatArray,
            topK: Int,
            threshold: Float,
        ): List<ClassScore> {
            if (labels.isEmpty() || probs.isEmpty()) return emptyList()

            val n = minOf(labels.size, probs.size)
            val indexed = (0 until n).map { i -> ClassScore(labels[i], probs[i]) }
            return indexed
                .filter { it.score >= threshold }
                .sortedByDescending { it.score }
                .take(maxOf(1, topK))
        }
    }

    private val appContext = context.applicationContext
    private val labels: List<String> = AssetTextClassifierModel.readLabels(appContext, labelsAssetPath)
    private val vocabIndex: Map<String, Int> = VocabTokenizer.buildIndex(
        AssetTextClassifierModel.readVocab(appContext, vocabAssetPath),
    )

    private val interpreter: Interpreter by lazy {
        val modelFile = AssetTextClassifierModel.ensureModelOnDisk(appContext, modelAssetPath)
        Interpreter(modelFile)
    }

    override suspend fun classify(text: String, config: ClassifierConfig): List<ClassScore> {
        return withContext(Dispatchers.Default) {
            val ids = VocabTokenizer.encode(text, vocabIndex = vocabIndex, seqLen = seqLen)

            // Interpreter input: [1, seqLen] int32
            val input = arrayOf(ids)
            val output = Array(1) { FloatArray(labels.size) }
            interpreter.run(input, output)

            val probs = output[0]
            buildTopK(labels = labels, probs = probs, topK = config.topK, threshold = config.threshold)
        }
    }

    override fun close() {
        runCatching { interpreter.close() }
    }
}

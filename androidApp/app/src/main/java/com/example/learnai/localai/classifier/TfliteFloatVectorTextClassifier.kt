package com.example.learnai.localai.classifier

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.Closeable

/**
 * Demo classifier for public TFLite models that take a fixed-size float vector input.
 *
 * Input:  [1, inputDim] float32
 * Output: [1, numLabels] float32 (probabilities or logits)
 */
class TfliteFloatVectorTextClassifier(
    context: Context,
    modelAssetPath: String = AssetTextClassifierModel.DEFAULT_MODEL_ASSET,
    labelsAssetPath: String = AssetTextClassifierModel.DEFAULT_LABELS_ASSET,
    private val inputDim: Int = 256,
) : TextClassifier, Closeable {

    private val appContext = context.applicationContext
    private val labels: List<String> = AssetTextClassifierModel.readLabels(appContext, labelsAssetPath)

    private val interpreter: Interpreter by lazy {
        val modelFile = AssetTextClassifierModel.ensureModelOnDisk(appContext, modelAssetPath)
        Interpreter(modelFile)
    }

    override suspend fun classify(text: String, config: ClassifierConfig): List<ClassScore> {
        return withContext(Dispatchers.Default) {
            val inputVec = SimpleHashingVectorizer.vectorize(
                text = text,
                dim = inputDim,
                maxLen = config.maxLen,
                lowerCase = config.lowerCase,
            )

            val input = arrayOf(inputVec)
            val output = Array(1) { FloatArray(labels.size) }
            interpreter.run(input, output)

            val probs = output[0]
            buildTopK(labels = labels, probs = probs, topK = config.topK, threshold = config.threshold)
        }
    }

    override fun close() {
        // 'by lazy' has no isInitialized; closing an unused Interpreter is not needed.
        runCatching { interpreter.close() }
    }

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
}

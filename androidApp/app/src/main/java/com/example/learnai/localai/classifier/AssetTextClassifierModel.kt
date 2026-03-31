package com.example.learnai.localai.classifier

import android.content.Context
import java.io.File

object AssetTextClassifierModel {
    const val DEFAULT_MODEL_ASSET = "localai/text_classification.tflite"
    const val DEFAULT_LABELS_ASSET = "localai/text_classification_labels.txt"
    const val DEFAULT_VOCAB_ASSET = "localai/text_classification_vocab.txt"

    fun ensureModelOnDisk(context: Context, assetPath: String = DEFAULT_MODEL_ASSET): File {
        val target = File(context.filesDir, assetPath)

        // Always refresh from assets: during development the model can change (e.g. STRING -> INT32 input).
        // If we keep the old cached file, TFLite will load the wrong model and crash at runtime.
        target.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        return target
    }

    fun readLines(context: Context, assetPath: String): List<String> {
        return context.assets.open(assetPath).bufferedReader().useLines { lines ->
            lines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        }
    }

    fun readLabels(context: Context, assetPath: String = DEFAULT_LABELS_ASSET): List<String> {
        return readLines(context, assetPath)
    }

    fun readVocab(context: Context, assetPath: String = DEFAULT_VOCAB_ASSET): List<String> {
        return readLines(context, assetPath)
    }
}

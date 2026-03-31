package com.example.learnai.localai.classifier

import android.content.Context
import java.io.File

object AssetTextClassifierModel {
    const val DEFAULT_MODEL_ASSET = "localai/text_classification.tflite"
    const val DEFAULT_LABELS_ASSET = "localai/text_classification_labels.txt"

    fun ensureModelOnDisk(context: Context, assetPath: String = DEFAULT_MODEL_ASSET): File {
        val target = File(context.filesDir, assetPath)
        if (target.exists()) return target

        target.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return target
    }

    fun readLabels(context: Context, assetPath: String = DEFAULT_LABELS_ASSET): List<String> {
        return context.assets.open(assetPath).bufferedReader().useLines { lines ->
            lines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        }
    }
}

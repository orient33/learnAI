package com.example.learnai.notify

import android.content.Context
import org.json.JSONObject

object NotificationModelLoader {
    fun loadFromAssets(ctx: Context, assetPath: String = "notification_model.json"): NotificationClassifierModel {
        val json = ctx.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val obj = JSONObject(json)

        val version = obj.getInt("version")
        val labelsJson = obj.getJSONArray("labels")
        val labels = List(labelsJson.length()) { i -> labelsJson.getString(i) }

        val numBuckets = obj.getInt("num_buckets")
        val ngrams = obj.getJSONArray("char_ngrams")
        val minN = ngrams.getInt(0)
        val maxN = ngrams.getInt(1)

        val biasJson = obj.getJSONArray("bias")
        val bias = FloatArray(biasJson.length()) { i -> biasJson.getDouble(i).toFloat() }

        val weightsJson = obj.getJSONArray("weights")
        val weights = Array(labels.size) {
            FloatArray(numBuckets)
        }

        // weights is expected as [C][D]
        if (weightsJson.length() == labels.size) {
            for (c in 0 until labels.size) {
                val row = weightsJson.getJSONArray(c)
                val wc = weights[c]
                val lim = minOf(row.length(), numBuckets)
                for (j in 0 until lim) {
                    wc[j] = row.getDouble(j).toFloat()
                }
            }
        }

        return NotificationClassifierModel(
            version = version,
            labels = labels,
            numBuckets = numBuckets,
            charNgrams = (minN..maxN),
            bias = bias,
            weights = weights,
        )
    }
}

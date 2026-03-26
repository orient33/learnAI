package com.example.learnai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class CollectionsApi {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    data class ListResult(
        val collections: List<String>,
    )

    data class ClearResult(
        val collection: String,
        val deleted: Int,
    )

    suspend fun list(
        baseUrl: String,
    ): Result<ListResult> {
        return withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("baseUrl is blank"))

            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/collections")
                .get()
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val bodyText = resp.body?.string()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IOException("HTTP ${resp.code}: $bodyText"))
                    }

                    val obj = JSONObject(bodyText ?: "{}")
                    val arr = obj.optJSONArray("collections")
                    val cols = mutableListOf<String>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            cols.add(arr.optString(i))
                        }
                    }
                    return@withContext Result.success(ListResult(collections = cols))
                }
            } catch (_: IOException) {
                return@withContext Result.failure(IOException("network"))
            }
        }
    }

    suspend fun clear(
        baseUrl: String,
        collection: String,
    ): Result<ClearResult> {
        return withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("baseUrl is blank"))

            val json = JSONObject().apply {
                put("collection", collection)
            }

            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/collections/clear")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val bodyText = resp.body?.string()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IOException("HTTP ${resp.code}: $bodyText"))
                    }

                    val obj = JSONObject(bodyText ?: "{}")
                    val col = obj.optString("collection", collection)
                    val deleted = obj.optInt("deleted", 0)
                    return@withContext Result.success(ClearResult(collection = col, deleted = deleted))
                }
            } catch (_: IOException) {
                return@withContext Result.failure(IOException("network"))
            }
        }
    }
}

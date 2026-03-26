package com.example.learnai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.InterruptedIOException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class IngestApi {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    data class IngestResult(
        val collection: String,
        val chunksAdded: Int,
    )

    suspend fun ingest(
        baseUrl: String,
        sourceId: String,
        content: String,
        contentType: String,
        collection: String,
        chunkSize: Int,
        chunkOverlap: Int,
    ): Result<IngestResult> {
        return withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("baseUrl is blank"))

            val json = JSONObject().apply {
                put("collection", collection)
                put("chunk_size", chunkSize)
                put("chunk_overlap", chunkOverlap)
                put(
                    "items",
                    JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("source_id", sourceId)
                                put("content", content)
                                put("content_type", contentType)
                            },
                        )
                    },
                )
            }

            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/ingest")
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
                    val added = obj.optInt("chunks_added", 0)
                    return@withContext Result.success(IngestResult(collection = col, chunksAdded = added))
                }
            } catch (_: SocketTimeoutException) {
                return@withContext Result.failure(IOException("timeout"))
            } catch (_: InterruptedIOException) {
                return@withContext Result.failure(IOException("timeout"))
            } catch (_: ConnectException) {
                return@withContext Result.failure(IOException("network"))
            } catch (_: IOException) {
                return@withContext Result.failure(IOException("network"))
            }
        }
    }
}

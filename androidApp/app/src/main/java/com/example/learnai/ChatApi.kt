package com.example.learnai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.BufferedSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ChatApi(
    private val baseUrl: String,
) {
    private val buffer = Buffer()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // streaming
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun streamV3(
        messages: List<ChatMessage>,
        onChunk: (String) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        withContext(Dispatchers.IO) {
            val json = JSONObject().apply {
                put("messages", JSONArray().apply {
                    messages.forEach { msg ->
                        put(JSONObject().apply {
                            put("role", if (msg.role == Role.User) "user" else "assistant")
                            put("content", msg.content)
                        })
                    }
                })
            }

            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/chat/stream/v3")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}: ${resp.body?.string()}")
                }

                val body = resp.body ?: throw IOException("empty body")
                val source: BufferedSource = body.source()

                while (!isCancelled()) {
                    val bytesRead = source.read(buffer, 8_192)
                    if (bytesRead == -1L) break

                    val chunk = buffer.readUtf8()
                    if (chunk.isNotEmpty()) onChunk(chunk)
                }
            }
        }
    }
}

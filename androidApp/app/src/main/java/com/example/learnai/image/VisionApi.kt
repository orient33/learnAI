package com.example.learnai.image

import com.example.learnai.ChatError
import com.example.learnai.StreamResult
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
import java.io.InterruptedIOException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class VisionApi {
    private val buffer = Buffer()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // streaming
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun streamV3Vision(
        baseUrl: String,
        prompt: String,
        imageBase64: String,
        imageMime: String?,
        onChunk: (String) -> Unit,
        isCancelled: () -> Boolean,
        path: String = "/chat/stream/v3_vision",
    ): StreamResult {
        return withContext(Dispatchers.IO) {
            val json = JSONObject().apply {
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
                put("image_base64", imageBase64)
                if (!imageMime.isNullOrBlank()) put("image_mime", imageMime)
            }

            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + path)
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext StreamResult.Failed(
                            ChatError.Http(code = resp.code, body = resp.body?.string()),
                        )
                    }

                    val body = resp.body ?: return@withContext StreamResult.Failed(ChatError.Unknown("Empty response"))
                    val source: BufferedSource = body.source()

                    while (!isCancelled()) {
                        val bytesRead = source.read(buffer, 8_192)
                        if (bytesRead == -1L) break

                        val chunk = buffer.readUtf8()
                        if (chunk.isNotEmpty()) onChunk(chunk)
                    }

                    if (isCancelled()) {
                        return@withContext StreamResult.Cancelled
                    }

                    return@withContext StreamResult.Completed
                }
            } catch (_: SocketTimeoutException) {
                return@withContext StreamResult.Failed(ChatError.Timeout())
            } catch (_: InterruptedIOException) {
                return@withContext StreamResult.Failed(ChatError.Timeout())
            } catch (_: ConnectException) {
                return@withContext StreamResult.Failed(ChatError.Network())
            } catch (_: IOException) {
                return@withContext StreamResult.Failed(ChatError.Network())
            } catch (e: Exception) {
                return@withContext StreamResult.Failed(ChatError.Unknown(e.message ?: "Unexpected error"))
            }
        }
    }
}

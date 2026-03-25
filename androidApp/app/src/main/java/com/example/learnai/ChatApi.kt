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
import java.io.InterruptedIOException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class ChatApi {
    private val buffer = Buffer()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // streaming
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun streamV3(
        baseUrl: String,
        messages: List<ChatMessage>,
        maxHistoryChars: Int,
        maxOutputTokens: Int,
        onChunk: (String) -> Unit,
        isCancelled: () -> Boolean,
        path: String = "/chat/stream/v3",
    ): StreamResult {
        return withContext(Dispatchers.IO) {
            val trimmedMessages = trimMessagesByChars(messages, maxHistoryChars)

            val json = JSONObject().apply {
                put("messages", JSONArray().apply {
                    trimmedMessages.forEach { msg ->
                        put(JSONObject().apply {
                            put("role", if (msg.role == Role.User) "user" else "assistant")
                            put("content", msg.content)
                        })
                    }
                })
                put("max_completion_tokens", maxOutputTokens)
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

    private fun trimMessagesByChars(
        messages: List<ChatMessage>,
        maxChars: Int,
    ): List<ChatMessage> {
        if (maxChars <= 0) return emptyList()
        if (messages.isEmpty()) return emptyList()

        var total = 0
        val out = ArrayList<ChatMessage>(messages.size)

        for (i in messages.indices.reversed()) {
            val msg = messages[i]
            val cost = msg.content.length

            if (out.isEmpty() && msg.role == Role.Assistant && msg.content.isBlank()) {
                // Keep the placeholder assistant message out of the history.
                continue
            }

            if (total + cost > maxChars) {
                if (out.isEmpty()) {
                    // Keep at least the latest message with a hard cut.
                    val truncated = msg.copy(content = msg.content.takeLast(maxChars))
                    out.add(truncated)
                }
                break
            }

            out.add(msg)
            total += cost
        }

        out.reverse()
        return out
    }
}

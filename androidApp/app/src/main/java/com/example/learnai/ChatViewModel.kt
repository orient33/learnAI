package com.example.learnai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.learnai.data.ChatRepository
import com.example.learnai.db.DbProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    // TODO: make configurable (settings screen / BuildConfig)
    // For real devices during development, use `adb reverse tcp:8000 tcp:8000`.
    private val api = ChatApi(baseUrl = "http://127.0.0.1:8000")

    private val repo = ChatRepository(DbProvider.get(app).chatDao())

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming

    private var streamJob: Job? = null
    private var conversationId: Long? = null

    init {
        viewModelScope.launch {
            conversationId = repo.getOrCreateConversationId()
            val cid = conversationId ?: return@launch

            repo.observeMessages(cid).collect { rows ->
                _messages.value = rows.map { row ->
                    ChatMessage(
                        role = if (row.role == "user") Role.User else Role.Assistant,
                        content = row.content,
                        id = row.id,
                    )
                }
            }
        }
    }

    fun send(text: String) {
        if (text.isBlank() || _isStreaming.value) return

        val cid = conversationId
        if (cid == null) return

        _isStreaming.value = true

        streamJob = viewModelScope.launch {
            val userMsgId = repo.addMessage(cid, role = "user", content = text)
            val assistantMsgId = repo.addMessage(cid, role = "assistant", content = "")

            try {
                api.streamV3(
                    messages = _messages.value + ChatMessage(Role.User, text, id = userMsgId),
                    onChunk = { chunk ->
                        viewModelScope.launch {
                            val current = _messages.value.lastOrNull { it.id == assistantMsgId }
                            val updated = (current?.content ?: "") + chunk
                            repo.updateMessageContent(assistantMsgId, updated)
                        }
                    },
                    isCancelled = { streamJob?.isCancelled == true },
                )
            } catch (e: Exception) {
                val msg = e.message ?: "(no message)"
                repo.updateMessageContent(assistantMsgId, "[error] ${e::class.java.simpleName}: $msg")
            } finally {
                _isStreaming.value = false
            }
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
    }
}
